package com.barefootbird.birdaddon.state

import com.barefootbird.birdaddon.core.events.LevelEvent
import com.barefootbird.birdaddon.core.events.M4Event
import com.barefootbird.birdaddon.core.events.TickEvent
import com.barefootbird.birdaddon.core.events.on
import com.barefootbird.birdaddon.core.events.onReceive
import com.barefootbird.birdaddon.core.mc
import com.barefootbird.birdaddon.features.SpiritBear
import net.minecraft.core.BlockPos
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket
import net.minecraft.world.entity.Entity
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.phys.Vec3
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * The bears: kills towards the next one, when each started spawning, appeared and died, and the countdown while
 * one spawns. Changed only on the network thread, like [Boss]; see there for how the game thread reads it.
 */
object BearTracker {
    /** Replaced whole on every change, so one read gives a consistent picture. */
    @Volatile var progress = BearProgress()
        private set

    /** Ticks since Welcome for each bear, in order. */
    val spawnStartTimes: List<Int> get() = progress.spawnStartTimes
    val spawnTimes: List<Int> get() = progress.spawnTimes
    val killTimes: List<Int> get() = progress.killTimes
    /** Spirits killed towards the next bear. */
    val kills: Int get() = progress.kills
    val maxKills: Int get() = if (Dungeon.floor?.isMM == true) 30 else 25

    /** Spirits killed while a bear was spawning or alive, which count for nothing, by type. */
    @Volatile var overkill: Map<Class<out Entity>, Int> = emptyOverkill()
        private set

    /** Ticks until the spawning bear appears, or -1 when none is spawning. */
    @Volatile var bearTimer = -1
        private set

    /** Where the next bear will appear. Kept up to date on the game thread. */
    @Volatile var spawnSpot = Vec3(5.5, 69.85, 5.5)
        private set

    private const val SPAWN_TICKS = 70
    private const val DEATH_EVENT: Byte = 3

    private val lamps get() = if (Dungeon.floor?.isMM == true) Arena.M4_LAMPS else Arena.F4_LAMPS
    private val lastLamp = BlockPos(7, 77, 34)

    fun spawning(): Boolean = progress.spawning
    fun spawned(): Boolean = progress.spawned

    private fun emptyOverkill(): Map<Class<out Entity>, Int> = Mobs.animalTypes.associateWith { 0 }

    /** "A Spirit Bear has appeared!" */
    internal fun appeared(tick: Int) = apply(progress.appeared(tick))

    /** "The Spirit Bow has dropped!" */
    internal fun killed(tick: Int) = apply(progress.killed(tick))

    private fun apply(result: Pair<BearProgress, BearProgress.Change?>) {
        val (next, change) = result
        progress = next
        when (change) {
            BearProgress.Change.SPAWN_START -> {
                bearTimer = SPAWN_TICKS
                Boss.post(M4Event.BearSpawnStart(next.spawnStartTimes.last()))
            }
            BearProgress.Change.SPAWN -> Boss.post(M4Event.BearSpawn(next.spawnTimes.last()))
            BearProgress.Change.KILL -> {
                bearTimer = -1
                Boss.post(M4Event.BearKill(next.killTimes.last()))
            }
            null -> {}
        }
    }

    /** A lamp turned to sea lantern. */
    private fun lampLit(pos: BlockPos, state: BlockState) {
        if (!state.`is`(Blocks.SEA_LANTERN)) return
        val index = lamps.indexOf(pos)
        if (index < 0) return
        apply(progress.lampLit(index, pos == lastLamp, Boss.ticks, maxKills))
    }

    init {
        onReceive<ClientboundEntityEventPacket> {
            if (eventId != DEATH_EVENT || !Boss.inBoss()) return@onReceive
            val level = mc.level ?: return@onReceive
            val entity = getEntity(level) ?: return@onReceive
            val type = Mobs.animalTypes.firstOrNull { it.isInstance(entity) } ?: return@onReceive
            if (progress.counting) apply(progress.mobDied(Boss.ticks, maxKills))
            else overkill = overkill + (type to overkill.getValue(type) + 1)
        }

        onReceive<ClientboundBlockUpdatePacket> {
            if (Boss.inBoss()) lampLit(pos, blockState)
        }

        onReceive<ClientboundSectionBlocksUpdatePacket> {
            if (Boss.inBoss()) runUpdates { pos, state -> lampLit(pos, state) }
        }

        on<TickEvent.Server> {
            if (!Boss.running || !spawning()) return@on
            if (SpiritBear.experimental && ParticleTrails.predictionsRemaining > 0) {
                bearTimer = ParticleTrails.predictionsRemaining - 1
            } else {
                bearTimer--
            }
            if (!ParticleTrails.particleAddedThisTick && ParticleTrails.predictionsRemaining > -1) {
                ParticleTrails.predictionsRemaining--
            }
            ParticleTrails.particleAddedThisTick = false
        }

        // Follows Thorn's position, which is applied on the game thread.
        on<TickEvent.End> { updateSpawnSpot() }

        on<LevelEvent.Load> { reset() }
    }

    internal fun reset() {
        progress = BearProgress()
        overkill = emptyOverkill()
        bearTimer = -1
    }

    private fun updateSpawnSpot() {
        if (spawning()) return
        if (ParticleTrails.spawnPrediction.y != 0.0 && SpiritBear.experimental) {
            spawnSpot = ParticleTrails.spawnPrediction
            return
        }
        val thorn = Mobs.thorn ?: return
        // Bears spawn about 0.7 from the middle, on the side Thorn was on when the spawn started, at y 69.85.
        val angle = atan2(thorn.z - Arena.MIDDLE.z, thorn.x - Arena.MIDDLE.x)
        val r = 0.7
        spawnSpot = Vec3(Arena.MIDDLE.x + r * cos(angle), 69.85, Arena.MIDDLE.z + r * sin(angle))
    }
}
