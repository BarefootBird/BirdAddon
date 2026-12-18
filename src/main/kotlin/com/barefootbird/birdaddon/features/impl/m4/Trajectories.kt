package com.barefootbird.birdaddon.features.impl.m4

import com.barefootbird.birdaddon.core.Color
import com.barefootbird.birdaddon.core.Colors
import com.barefootbird.birdaddon.core.hud.HudElement
import com.barefootbird.birdaddon.core.settings.StringSetting
import com.barefootbird.birdaddon.core.toFixed
import com.barefootbird.birdaddon.state.BearTracker
import com.barefootbird.birdaddon.state.BossLifecycle
import com.barefootbird.birdaddon.state.Dungeon
import com.barefootbird.birdaddon.state.ThornClock
import net.minecraft.world.entity.EntityDimensions
import net.minecraft.world.phys.shapes.CollisionContext
import com.barefootbird.birdaddon.core.Module
import com.barefootbird.birdaddon.core.events.EntityEvent
import com.barefootbird.birdaddon.core.events.LevelEvent
import com.barefootbird.birdaddon.core.events.RenderExtractEvent
import com.barefootbird.birdaddon.core.events.ServerTick
import com.barefootbird.birdaddon.core.events.TickEvent
import com.barefootbird.birdaddon.core.events.on
import com.barefootbird.birdaddon.core.events.onReceive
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
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket
import net.minecraft.network.protocol.game.VecDeltaCodec
import net.minecraft.network.protocol.ping.ClientboundPongResponsePacket
import net.minecraft.network.protocol.ping.ServerboundPingRequestPacket
import net.minecraft.util.Mth
import net.minecraft.util.Util
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.animal.chicken.Chicken
import net.minecraft.world.entity.animal.cow.Cow
import net.minecraft.world.entity.animal.sheep.Sheep
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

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

    // Living entities in the air: horizontal speed is multiplied by 0.91 each tick, vertical by 0.98 after gravity.
    private const val AIR_DRAG = 0.91
    private const val GRAVITY = 0.08
    private const val VERTICAL_DRAG = 0.98

    // Arrows leave the bow at 3 blocks per tick, then each tick move, are slowed by 0.99, and fall by 0.05.
    private const val ARROW_SPEED = 3.0
    private const val ARROW_DRAG = 0.99
    private const val ARROW_GRAVITY = 0.05

    /** Slower than this (blocks per tick, horizontally) and an animal is walking, not thrown. */
    private const val LAUNCH_SPEED = 0.5
    /** How far a velocity update can be from the predicted one before the animal counts as pushed again. */
    private const val VELOCITY_TOLERANCE = 0.02
    private const val MAX_TICKS = 100
    private const val CURVE_STEPS = 4

    private fun drag(v: Vec3) = Vec3(v.x * AIR_DRAG, (v.y - GRAVITY) * VERTICAL_DRAG, v.z * AIR_DRAG)

    /** The velocity one tick earlier, before drag and gravity. */
    private fun undrag(v: Vec3) = Vec3(v.x / AIR_DRAG, v.y / VERTICAL_DRAG + GRAVITY, v.z / AIR_DRAG)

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
            repeat((tick - launchTick).toInt().coerceIn(0, MAX_TICKS)) { v = drag(v) }
            return v
        }

        /** Where the animal was at [tick], from the last position the server sent. */
        fun positionAt(tick: Long): Vec3 {
            var pos = codec.base
            var v = velocityAt(baseTick) ?: return pos
            repeat((tick - baseTick).toInt().coerceIn(0, MAX_TICKS)) {
                pos = pos.add(v)
                v = drag(v)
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

    /**
     * Each cannon's typical shot: the animal's position at the cannon's mouth and its velocity for the next move.
     * Every cannon always fires the same way; the speed varies a little, so real landings spread about 1.2 blocks
     * around these. Taken from recorded M4 runs.
     */
    private val cannonShots = listOf(
        Vec3(32.0, 79.0, 2.0) to Vec3(-1.9215, 0.6416, 0.2537),
        Vec3(32.0, 79.0, 8.0) to Vec3(-1.9487, 0.5367, -0.1838),
        Vec3(-22.0, 79.0, 2.0) to Vec3(1.8822, 0.6874, 0.2394),
        Vec3(-22.0, 79.0, 8.0) to Vec3(1.9499, 0.6842, -0.1771),
        Vec3(2.0, 79.0, 32.0) to Vec3(0.2479, 0.6875, -1.8781),
        Vec3(8.0, 79.0, 32.0) to Vec3(-0.1705, 0.7848, -1.8072),
        Vec3(2.0, 79.0, -22.0) to Vec3(0.2482, 0.5409, 1.95),
        Vec3(8.0, 79.0, -22.0) to Vec3(-0.1757, 0.5557, 1.9337),
    )
    private val COW_SIZE = EntityDimensions.scalable(0.9f, 1.4f)

    /** The cannons' lines, worked out once per world when the arena is loaded. Game thread only. */
    private var cannonCurves: List<List<Vec3>>? = null

    /**
     * M4's cannon waves, in server ticks after "Welcome Adventurers!": when the first animal is fired, and when the
     * last one usually has been. The same in every recorded run.
     */
    private val CANNON_WAVES = listOf(240 to 280, 1035 to 1200, 1431 to 1475)
    private const val CANNON_LEAD = 60
    /** Past a wave's usual end, keep the lines while animals are still being fired, up to this much longer. */
    private const val CANNON_OVERRUN = 40

    /** The server tick a cow or sheep was last thrown. */
    @Volatile private var lastLaunch = -1L

    /** Server ticks after "Welcome Adventurers!" that the second M4 wave's first animal is fired, the same in every recorded run. */
    private const val SECOND_WAVE_TICK = 1035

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
                lastLaunch = ServerTick.now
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
            if (expected == null) lastLaunch = ServerTick.now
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
                val pos = if (track.baseTick == tick) track.codec.base else track.positionAt(tick - 1).add(undrag(v))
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

        var ticks = 0
        on<TickEvent.End> {
            if (showAim && ticks++ % 20 == 0) sendPing()

            val now = ServerTick.now
            paths.entries.removeIf { (_, path) -> now > path.startTick + path.centres.size + 5 }

            if (cannonLines && cannonCurves == null && inF4Boss()) cannonCurves = buildCannonCurves()
        }

        onReceive<ClientboundPongResponsePacket> {
            if (sentPings.remove(time())) addPingSample(Util.getMillis() - time())
        }

        on<LevelEvent.Load> { cannonCurves = null }

        on<RenderExtractEvent> {
            if (cannonLines && cannonWaveNear()) cannonCurves?.forEach { drawLine(it, cannonColor, depth) }

            val now = ServerTick.now + ServerTick.partial()
            for (path in paths.values) {
                if (if (path.sheep) !sheep else !cows) continue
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
                    val y = groundY(x, bird.y, z)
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
        val (feet, landed) = fly(start, startVelocity, entity.getDimensions(entity.pose)) { move, box ->
            Entity.collideBoundingBox(entity, move, box, level, emptyList())
        }
        val half = entity.bbHeight / 2.0
        val centres = feet.map { it.add(0.0, half, 0.0) }
        paths[id] = Path(track.sheep, startTick, centres, smooth(centres), if (landed) feet.last() else null, entity.bbWidth.toDouble(), entity.bbHeight.toDouble())
    }

    /** Feet positions for each tick of a flight, and whether it ended on the ground. */
    private fun fly(start: Vec3, startVelocity: Vec3, size: EntityDimensions, collide: (Vec3, AABB) -> Vec3): Pair<List<Vec3>, Boolean> {
        var pos = start
        var v = startVelocity
        var box = size.makeBoundingBox(pos)
        val feet = arrayListOf(pos)
        for (i in 0 until MAX_TICKS) {
            val move = collide(v, box)
            box = box.move(move)
            pos = pos.add(move)
            feet += pos
            if (v.y < 0 && move.y - v.y > 1e-7) return feet to true
            // Running into a wall stops movement along that axis.
            val next = drag(v)
            v = Vec3(if (abs(move.x - v.x) > 1e-7) 0.0 else next.x, next.y, if (abs(move.z - v.z) > 1e-7) 0.0 else next.z)
        }
        return feet to false
    }

    private fun buildCannonCurves(): List<List<Vec3>>? {
        val level = mc.level ?: return null
        if (level.chunkSource.getChunkNow(0, 0) == null) return null
        val context = CollisionContext.empty()
        return cannonShots.map { (start, velocity) ->
            val (feet, _) = fly(start, velocity, COW_SIZE) { move, box -> Entity.collideBoundingBox(context, move, box, level, emptyList()) }
            smooth(feet.map { it.add(0.0, COW_SIZE.height() / 2.0, 0.0) })
        }
    }

    /** The cannons are only in the F4/M4 arena, not on the practice islands. */
    private fun inF4Boss() = BossLifecycle.inBoss()

    /** From 3 seconds before a cannon wave until it stops firing. Not once the sixth bear starts spawning. */
    private fun cannonWaveNear(): Boolean {
        if (!BossLifecycle.inBoss() || Dungeon.floor?.isMM != true || !ThornClock.started) return false
        if (BearTracker.spawnStartTimes.size >= 6) return false
        val t = ThornClock.ticks
        val firing = ServerTick.now - lastLaunch < 10
        return CANNON_WAVES.any { (start, end) -> t >= start - CANNON_LEAD && (t < end || (firing && t < end + CANNON_OVERRUN)) }
    }

    private fun cannonLine(): String? {
        if (!BossLifecycle.inBoss() || Dungeon.floor?.isMM != true || !ThornClock.started) return null
        val ticksLeft = SECOND_WAVE_TICK - ThornClock.ticks
        if (ticksLeft <= 0 || ticksLeft > cannonSecondsBefore * 20) return null
        return "§e$cannonText ${(ticksLeft / 20.0).toFixed(cannonDecimals)}s"
    }

    /** A Catmull-Rom curve through [points], so the path reads as one smooth line. */
    private fun smooth(points: List<Vec3>): List<Vec3> {
        if (points.size < 3) return points
        val out = ArrayList<Vec3>(points.size * CURVE_STEPS)
        for (i in 0 until points.size - 1) {
            val p0 = points[max(i - 1, 0)]
            val p1 = points[i]
            val p2 = points[i + 1]
            val p3 = points[min(i + 2, points.size - 1)]
            for (s in 0 until CURVE_STEPS) {
                val t = s.toDouble() / CURVE_STEPS
                val t2 = t * t
                val t3 = t2 * t
                fun axis(a: Double, b: Double, c: Double, d: Double) =
                    0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t2 + (3 * b - a - 3 * c + d) * t3)
                out += Vec3(axis(p0.x, p1.x, p2.x, p3.x), axis(p0.y, p1.y, p2.y, p3.y), axis(p0.z, p1.z, p2.z, p3.z))
            }
        }
        out += points.last()
        return out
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
            val flight = arrowTicks(eye.distanceTo(target)) ?: return null
            // Negative while the animal would already be past this point when the arrow gets there.
            val slack = path.startTick + k - (release + flight)
            if (slack >= 0) {
                val prev = previous ?: return null
                val point = prev.lerp(target, -previousSlack / (slack - previousSlack))
                if (!compensateDrop) return point
                val ticks = arrowTicks(eye.distanceTo(point)) ?: return point
                return point.add(0.0, arrowDrop(ticks), 0.0)
            }
            previous = target
            previousSlack = slack
        }
        return null
    }

    /** Ticks for an arrow to travel [distance] blocks, or null if it slows down before getting there. */
    private fun arrowTicks(distance: Double): Double? {
        val x = 1 - distance * (1 - ARROW_DRAG) / ARROW_SPEED
        if (x <= 0) return null
        return ln(x) / ln(ARROW_DRAG)
    }

    /** How far an arrow has fallen after [ticks] ticks of flight. */
    private fun arrowDrop(ticks: Double) =
        ARROW_GRAVITY / (1 - ARROW_DRAG) * (ticks - (1 - ARROW_DRAG.pow(ticks)) / (1 - ARROW_DRAG))

    /** The top of the first block at or below the given point that something could land on. */
    private fun groundY(blockX: Double, fromY: Double, blockZ: Double): Double {
        val level = mc.level ?: return 69.0
        val x = Mth.floor(blockX)
        val z = Mth.floor(blockZ)
        val top = Mth.floor(fromY)
        for (y in top downTo top - 40) {
            val pos = BlockPos(x, y, z)
            val shape = level.getBlockState(pos).getCollisionShape(level, pos)
            if (!shape.isEmpty) return y + shape.max(Direction.Axis.Y)
        }
        return 69.0
    }

    // Round trip time, measured with the same ping packets the debug screen's ping chart uses.
    // Hypixel doesn't put real latency in the tab list.

    private val sentPings: MutableSet<Long> = ConcurrentHashMap.newKeySet()
    private val pingSamples = ArrayDeque<Long>()
    @Volatile private var measuredPing = 0L

    private fun sendPing() {
        val connection = mc.connection ?: return
        if (sentPings.size > 10) sentPings.clear()
        val time = Util.getMillis()
        sentPings += time
        connection.send(ServerboundPingRequestPacket(time))
    }

    /** Keeps the median of the last few samples, so one slow reply doesn't throw the aim point off. */
    private fun addPingSample(ms: Long) {
        pingSamples.addLast(ms)
        if (pingSamples.size > 5) pingSamples.removeFirst()
        measuredPing = pingSamples.sorted()[pingSamples.size / 2]
    }

    private fun pingMs(): Long = if (pingOverride > 0) pingOverride.toLong() else measuredPing
}
