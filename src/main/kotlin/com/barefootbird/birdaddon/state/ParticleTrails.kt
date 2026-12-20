package com.barefootbird.birdaddon.state

import com.barefootbird.birdaddon.core.events.LevelEvent
import com.barefootbird.birdaddon.core.events.TickEvent
import com.barefootbird.birdaddon.core.events.on
import com.barefootbird.birdaddon.core.events.onReceive
import net.minecraft.core.particles.DustParticleOptions
import net.minecraft.core.particles.ParticleOptions
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket
import net.minecraft.world.phys.Vec3

/**
 * Watches the dust trail of a spawning bear and works out from it when and where the bear will appear (see
 * [BearTrail]). Particle packets and server ticks both arrive on the network thread, so everything here runs there,
 * like [BearTracker]. The game thread only reads [lock].
 */
object ParticleTrails {
    /** What the current bear's trail says, or null until enough of it has been seen. Kept until the bear dies. */
    @Volatile var lock: BearTrail.Lock? = null
        private set

    /** The bear dust's colour, the same on all three channels. */
    private const val BEAR_DUST = 0.09803922f
    /** How long particles are kept to pair up with later ones. Steps on the trail are a tick apart. */
    private const val KEEP_TICKS = 8

    private val recent = ArrayList<BearTrail.Particle>()
    /** The spawn [recent] and [lock] belong to. */
    private var spawnStart = -1
    /** Set from the game thread; the reset itself happens on the network thread. */
    @Volatile private var resetPending = false

    private fun isBearDust(particle: ParticleOptions): Boolean {
        val color = (particle as? DustParticleOptions)?.color ?: return false
        return color.x() == BEAR_DUST && color.y() == BEAR_DUST && color.z() == BEAR_DUST
    }

    private fun reset() {
        resetPending = false
        recent.clear()
        spawnStart = -1
        lock = null
    }

    private fun onBearDust(pos: Vec3) {
        val start = BearTracker.spawnStartTimes.lastOrNull() ?: return
        if (start != spawnStart) {
            reset()
            spawnStart = start
        }
        if (lock != null) return
        val particle = BearTrail.Particle(pos, Boss.ticks)
        lock = BearTrail.findArc(recent, particle, start)
            ?: recent.firstOrNull { BearTrail.isStraightStep(it, particle) }?.let { BearTrail.lockStraight(pos, particle.tick) }
        recent += particle
    }

    init {
        on<LevelEvent.Load> { resetPending = true }

        on<TickEvent.Server> {
            if (resetPending) reset()
            // Nothing to keep once the bear is dead and the next one hasn't started.
            if (!BearTracker.spawning() && !BearTracker.spawned()) {
                if (spawnStart >= 0) reset()
                return@on
            }
            val cutoff = Boss.ticks - KEEP_TICKS
            recent.removeIf { it.tick < cutoff }
        }

        onReceive<ClientboundLevelParticlesPacket> {
            if (resetPending) reset()
            if (!Boss.inBoss() || !BearTracker.spawning() || !isBearDust(particle)) return@onReceive
            onBearDust(Vec3(x, y, z))
        }
    }
}
