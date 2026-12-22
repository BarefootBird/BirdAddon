package com.barefootbird.birdaddon.features

import com.barefootbird.birdaddon.state.Boss
import com.barefootbird.birdaddon.core.Color
import com.barefootbird.birdaddon.core.Colors
import com.barefootbird.birdaddon.core.hud.HudElement
import com.barefootbird.birdaddon.core.settings.StringSetting
import com.barefootbird.birdaddon.core.toFixed
import com.barefootbird.birdaddon.core.Module
import com.barefootbird.birdaddon.core.events.EntityEvent
import com.barefootbird.birdaddon.core.events.LevelEvent
import com.barefootbird.birdaddon.core.events.RenderExtractEvent
import com.barefootbird.birdaddon.core.events.ServerTick
import com.barefootbird.birdaddon.core.events.TickEvent
import com.barefootbird.birdaddon.core.events.on
import com.barefootbird.birdaddon.core.events.onReceive
import com.barefootbird.birdaddon.core.Ping
import com.barefootbird.birdaddon.core.mc
import com.barefootbird.birdaddon.core.render.BoxStyle
import com.barefootbird.birdaddon.core.render.drawLine
import com.barefootbird.birdaddon.core.render.drawStyledBox
import com.barefootbird.birdaddon.core.settings.BooleanSetting
import com.barefootbird.birdaddon.core.settings.ColorSetting
import com.barefootbird.birdaddon.core.settings.NumberSetting
import com.barefootbird.birdaddon.core.settings.SelectorSetting
import com.barefootbird.birdaddon.core.settings.withDependency
import com.barefootbird.birdaddon.mixin.MoveEntityPacketAccessor
import com.barefootbird.birdaddon.state.Mobs
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket
import net.minecraft.network.protocol.game.VecDeltaCodec
import net.minecraft.util.Mth
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.animal.chicken.Chicken
import net.minecraft.world.entity.animal.cow.Cow
import net.minecraft.world.entity.animal.sheep.Sheep
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import java.util.concurrent.ConcurrentHashMap

object Trajectories : Module(
    name = "Trajectories",
    description = "Shows where cannon-fired cows and sheep will fly, where to aim to hit them, when the cannons fire, and where chickens will land",
) {
    private val renderStyle by SelectorSetting("Render Style", BoxStyle.OUTLINE, desc = "Style of the landing boxes.")
    private val cows by BooleanSetting("Cows", true, desc = "Show the flight path of cows")
    private val sheep by BooleanSetting("Sheep", true, desc = "Show the flight path of sheep")
    private val chicken by BooleanSetting("Chicken", true, desc = "Highlight where chickens will land")
    private val depth by BooleanSetting("Depth", false, desc = "Hide paths and boxes behind blocks")

    private val cannonLines by BooleanSetting("Cannon lines", true, desc = "Faint lines showing where each of the 8 cannons fires cows and sheep, from 3 seconds before each M4 cannon wave until it ends")
    private val cannonColor by ColorSetting("Cannon line color", Color(255, 255, 255, 0.25f), true, desc = "Color of the cannon lines")
        .withDependency { cannonLines }

    private val cannonHud: HudElement by TextHUD(
        "Cannon countdown",
        "Displays the time until the second cannon wave fires in M4",
        color = Colors.WHITE,
        example = { "§e$cannonText 3.25s" },
    ) { cannonLine() }
    private val cannonDecimals by NumberSetting("Cannon decimals", 2, 1..2, 1, "How many decimals the cannon countdown shows")
        .withDependency { cannonHud.enabled }
    private val cannonSecondsBefore by NumberSetting("Cannon seconds before", 5, 1..20, 1, "How many seconds before the cannons fire to show the countdown")
        .withDependency { cannonHud.enabled }
    private val cannonText by StringSetting(
        "Cannon display text:",
        "Cannons firing in",
        placeholder = "Cannons firing in",
        desc = "Countdown text shown before the time"
    ).withDependency { cannonHud.enabled }

    private val showAim by BooleanSetting("Aim hitbox", true, desc = "Shows the animal's hitbox where an arrow fired now would meet it")
    private val aimColor by ColorSetting("Aim hitbox color", Colors.WHITE, true, desc = "Color of the aim hitbox")
        .withDependency { showAim }
    private val compensateDrop by BooleanSetting("Account for arrow drop", false, desc = "Raises the aim hitbox by how far the arrow falls on the way, which moves it off the path")
        .withDependency { showAim }
    private val pingOverride by NumberSetting("Ping override", 0, 0..500, 5, desc = "Round trip time to use instead of the measured one. 0 uses the measured ping", unit = "ms")
        .withDependency { showAim }
    private val extraDelay by NumberSetting("Extra delay", 0.0, -3.0..3.0, 0.25, desc = "Ticks to add to the shot's timing. Raise it if arrows pass in front of the animal, lower it if behind", unit = "t")
        .withDependency { showAim }

    /** Slower than this (blocks per tick, horizontally) and an animal is walking, not thrown. */
    private const val LAUNCH_SPEED = 0.5
    /** How far a velocity update can be from the predicted one before the animal counts as pushed again. */
    private const val VELOCITY_TOLERANCE = 0.02

    /**
     * What the server has told us about one cow or sheep. Only changed on the network thread, where packets
     * arrive in order with the server's ticks.
     */
    private class Track(val sheep: Boolean) {
        /** The last position the server sent, and the tick it was sent on. */
        val codec = VecDeltaCodec()
        var baseTick = 0L

        /** A velocity that didn't match the prediction, waiting for the rest of its tick's packets. */
        var pendingTick = -1L
        var pendingVelocity: Vec3? = null

        /** Velocity at [launchTick], once thrown: the velocity its next move will use. */
        @Volatile var launchTick = -1L
        var launchVelocity: Vec3? = null

        fun velocityAt(tick: Long): Vec3? {
            var v = launchVelocity ?: return null
            repeat((tick - launchTick).toInt().coerceIn(0, Flight.MAX_TICKS)) { v = Flight.drag(v) }
            return v
        }

        /** Where the animal was at [tick], from the last position the server sent. */
        fun positionAt(tick: Long): Vec3 {
            var pos = codec.base
            var v = velocityAt(baseTick) ?: return pos
            repeat((tick - baseTick).toInt().coerceIn(0, Flight.MAX_TICKS)) {
                pos = pos.add(v)
                v = Flight.drag(v)
            }
            return pos
        }
    }

    /** A predicted flight. [centres] has the middle of the animal's body for each tick from [startTick]. */
    private class Path(
        val sheep: Boolean,
        val startTick: Long,
        val centres: List<Vec3>,
        val curve: List<Vec3>,
        val landing: Vec3?,
        val width: Double,
        val height: Double,
    )

    /** The cannons' lines, worked out once per world when the arena is loaded. Game thread only. */
    private var cannonCurves: List<List<Vec3>>? = null

    private val tracks = ConcurrentHashMap<Int, Track>()
    private val paths = ConcurrentHashMap<Int, Path>()

    init {
        // Following cows and sheep from their packets, on the network thread.

        onReceive<ClientboundAddEntityPacket> {
            val isSheep = when (type) {
                EntityTypes.COW -> false
                EntityTypes.SHEEP -> true
                else -> return@onReceive
            }
            val track = Track(isSheep)
            track.codec.setBase(Vec3(x, y, z))
            track.baseTick = ServerTick.now
            tracks[id] = track
            // Animals are sometimes spawned already flying.
            if (movement.horizontalDistance() > LAUNCH_SPEED) {
                Cannons.lastLaunch = ServerTick.now
                track.pendingTick = ServerTick.now
                track.pendingVelocity = movement
            }
        }

        onReceive<ClientboundSetEntityMotionPacket> {
            val track = tracks[id()] ?: return@onReceive
            val v = movement()
            val expected = track.velocityAt(ServerTick.now)
            if (expected != null && expected.distanceTo(v) < VELOCITY_TOLERANCE) return@onReceive
            if (expected == null && v.horizontalDistance() < LAUNCH_SPEED) return@onReceive
            if (expected == null) Cannons.lastLaunch = ServerTick.now
            track.pendingTick = ServerTick.now
            track.pendingVelocity = v
        }

        onReceive<ClientboundMoveEntityPacket> {
            if (!hasPosition()) return@onReceive
            val id = (this as MoveEntityPacketAccessor).`birdaddon$getEntityId`()
            val track = tracks[id] ?: return@onReceive
            moved(id, track, positionDelta.decode(track.codec).endPosition(), isOnGround)
        }

        onReceive<ClientboundEntityPositionSyncPacket> {
            if (!hasPosition()) return@onReceive
            val track = tracks[id()] ?: return@onReceive
            moved(id(), track, position().endPosition(), onGround())
        }

        onReceive<ClientboundTeleportEntityPacket> {
            if (relatives().isNotEmpty()) return@onReceive
            val track = tracks[id()] ?: return@onReceive
            moved(id(), track, change().position(), onGround())
        }

        // Every packet from the previous tick is in by the time the next tick starts.
        on<TickEvent.Server> {
            val now = ServerTick.now
            for ((id, track) in tracks) {
                val v = track.pendingVelocity ?: continue
                val tick = track.pendingTick
                if (tick >= now) continue
                track.pendingVelocity = null
                // With no position sent that tick, the animal moved once with its new velocity before drag.
                val pos = if (track.baseTick == tick) track.codec.base else track.positionAt(tick - 1).add(Flight.undrag(v))
                track.launchTick = tick
                track.launchVelocity = v
                mc.execute { buildPath(id, track, tick, pos, v) }
            }
        }

        // Animals that were already here before tracking started.
        on<EntityEvent.Load> {
            val isSheep = when (entity) {
                is Cow -> false
                is Sheep -> true
                else -> return@on
            }
            tracks.computeIfAbsent(entity.id) {
                Track(isSheep).apply {
                    codec.setBase(entity.positionCodec.base)
                    baseTick = ServerTick.now
                }
            }
        }

        on<EntityEvent.Unload> {
            tracks.remove(entity.id)
            paths.remove(entity.id)
        }

        on<EntityEvent.Resync> { clear() }
        on<LevelEvent.Load> { clear() }

        on<TickEvent.End> {
            val now = ServerTick.now
            paths.entries.removeIf { (_, path) -> now > path.startTick + path.centres.size + 5 }

            if (cannonLines && cannonCurves == null && Boss.inBoss()) cannonCurves = Cannons.buildCurves()
        }

        on<LevelEvent.Load> { cannonCurves = null }

        on<RenderExtractEvent> {
            if (cannonLines && Cannons.waveNear()) cannonCurves?.forEach { drawLine(it, cannonColor, depth) }

            val now = ServerTick.now + ServerTick.partial()
            val level = mc.level
            for ((id, path) in paths) {
                if (if (path.sheep) !sheep else !cows) continue
                // Dead animals stay in the world for their death animation; stop drawing as soon as they die.
                if (level?.getEntity(id)?.isAlive == false) continue
                val color = if (path.sheep) Highlight.sheepColor else Highlight.cowColor
                drawLine(path.curve, color, depth)
                path.landing?.let {
                    drawStyledBox(AABB(it.x - 0.2, it.y, it.z - 0.2, it.x + 0.2, it.y, it.z + 0.2), color, renderStyle, depth)
                }
                if (showAim) aimPoint(path, now)?.let {
                    val halfWidth = path.width / 2
                    val halfHeight = path.height / 2
                    val box = AABB(it.x - halfWidth, it.y - halfHeight, it.z - halfWidth, it.x + halfWidth, it.y + halfHeight, it.z + halfWidth)
                    drawStyledBox(box, aimColor, BoxStyle.OUTLINE, false)
                }
            }
            // Chickens flap about, so just mark the ground straight below where they're drawn.
            if (chicken) {
                val partialTick = mc.deltaTracker.getGameTimeDeltaPartialTick(true).toDouble()
                for (bird in Mobs.animalsOf(Chicken::class.java)) {
                    val x = Mth.lerp(partialTick, bird.xo, bird.x)
                    val z = Mth.lerp(partialTick, bird.zo, bird.z)
                    val y = Flight.groundY(x, bird.y, z)
                    drawStyledBox(AABB(x - 0.2, y, z - 0.2, x + 0.2, y, z + 0.2), Highlight.chickenColor, renderStyle, depth)
                }
            }
        }
    }

    private fun moved(id: Int, track: Track, position: Vec3, onGround: Boolean) {
        track.codec.setBase(position)
        track.baseTick = ServerTick.now
        if (!onGround) return
        track.launchVelocity = null
        if (track.pendingTick < ServerTick.now) track.pendingVelocity = null
        paths.remove(id)
    }

    private fun clear() {
        tracks.clear()
        paths.clear()
    }

    /** Runs the flight forward against the world's blocks until it lands. Game thread only. */
    private fun buildPath(id: Int, track: Track, startTick: Long, start: Vec3, startVelocity: Vec3) {
        // A newer push may have come in while this one waited for the game thread.
        if (track.launchTick != startTick || tracks[id] !== track) return
        val level = mc.level ?: return
        val entity = level.getEntity(id) ?: return
        val (feet, landed) = Flight.fly(start, startVelocity, entity.getDimensions(entity.pose)) { move, box ->
            Entity.collideBoundingBox(entity, move, box, level, emptyList())
        }
        val half = entity.bbHeight / 2.0
        val centres = feet.map { it.add(0.0, half, 0.0) }
        paths[id] = Path(track.sheep, startTick, centres, Flight.smooth(centres), if (landed) feet.last() else null, entity.bbWidth.toDouble(), entity.bbHeight.toDouble())
    }

    /**
     * The point on [path] where an arrow released now meets the animal. The shot reaches the server one round
     * trip from now and then flies for a while; the animal has to be at that spot on the same server tick.
     */
    private fun aimPoint(path: Path, now: Double): Vec3? {
        val player = mc.player ?: return null
        val eye = player.eyePosition.subtract(0.0, 0.1, 0.0) // arrows start just under the eyes
        val release = now + pingMs() / 50.0 + extraDelay
        var previous: Vec3? = null
        var previousSlack = 0.0
        for ((k, target) in path.centres.withIndex()) {
            val flight = Flight.arrowTicks(eye.distanceTo(target)) ?: return null
            // Negative while the animal would already be past this point when the arrow gets there.
            val slack = path.startTick + k - (release + flight)
            if (slack >= 0) {
                val prev = previous ?: return null
                val point = prev.lerp(target, -previousSlack / (slack - previousSlack))
                if (!compensateDrop) return point
                val ticks = Flight.arrowTicks(eye.distanceTo(point)) ?: return point
                return point.add(0.0, Flight.arrowDrop(ticks), 0.0)
            }
            previous = target
            previousSlack = slack
        }
        return null
    }

    private fun cannonLine(): String? {
        val ticksLeft = Cannons.ticksUntilSecondWave() ?: return null
        if (ticksLeft > cannonSecondsBefore * 20) return null
        return "§e$cannonText ${(ticksLeft / 20.0).toFixed(cannonDecimals)}s"
    }

    private fun pingMs(): Long = if (pingOverride > 0) pingOverride.toLong() else Ping.ms
}
