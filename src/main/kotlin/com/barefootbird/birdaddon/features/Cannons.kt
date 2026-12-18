package com.barefootbird.birdaddon.features

import com.barefootbird.birdaddon.core.events.ServerTick
import com.barefootbird.birdaddon.core.mc
import com.barefootbird.birdaddon.state.BearTracker
import com.barefootbird.birdaddon.state.Boss
import com.barefootbird.birdaddon.state.Dungeon
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityDimensions
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import net.minecraft.world.phys.shapes.CollisionContext

/** M4's eight cannons, which fire cows and sheep into the arena in three waves. Used by [Trajectories]. */
internal object Cannons {
    /**
     * Each cannon's typical shot: the animal's position at the cannon's mouth and its velocity for the next move.
     * Every cannon always fires the same way; the speed varies a little, so real landings spread about 1.2 blocks
     * around these. Taken from recorded M4 runs.
     */
    private val shots = listOf(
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

    /**
     * The waves, in server ticks after "Welcome Adventurers!": when the first animal is fired, and when the
     * last one usually has been. The same in every recorded run.
     */
    private val WAVES = listOf(240 to 280, 1035 to 1200, 1431 to 1475)
    private const val LEAD = 60
    /** Past a wave's usual end, keep the lines while animals are still being fired, up to this much longer. */
    private const val OVERRUN = 40
    /** When the second wave's first animal is fired. */
    private const val SECOND_WAVE_TICK = 1035

    /** The server tick a cow or sheep was last thrown. */
    @Volatile var lastLaunch = -1L

    /** Smoothed lines through each cannon's shot, ready to draw. Null until the arena around the cannons is loaded. Game thread only. */
    fun buildCurves(): List<List<Vec3>>? {
        val level = mc.level ?: return null
        if (level.chunkSource.getChunkNow(0, 0) == null) return null
        val context = CollisionContext.empty()
        return flights { move, box -> Entity.collideBoundingBox(context, move, box, level, emptyList()) }
            .map { (feet, _) -> Flight.smooth(feet.map { it.add(0.0, COW_SIZE.height() / 2.0, 0.0) }) }
    }

    /** Each cannon's flight, feet positions per tick and whether it landed, against [collide]. */
    fun flights(collide: (Vec3, AABB) -> Vec3): List<Pair<List<Vec3>, Boolean>> =
        shots.map { (start, velocity) -> Flight.fly(start, velocity, COW_SIZE, collide) }

    private fun inM4() = Boss.inBoss() && Dungeon.floor?.isMM == true && Boss.started

    /** From 3 seconds before a wave until it stops firing. Not once the sixth bear starts spawning. */
    fun waveNear(): Boolean {
        if (!inM4() || BearTracker.spawnStartTimes.size >= 6) return false
        val t = Boss.ticks
        val firing = ServerTick.now - lastLaunch < 10
        return WAVES.any { (start, end) -> t >= start - LEAD && (t < end || (firing && t < end + OVERRUN)) }
    }

    /** Ticks until the second wave fires, or null outside M4 or once it has. */
    fun ticksUntilSecondWave(): Int? {
        if (!inM4()) return null
        return (SECOND_WAVE_TICK - Boss.ticks).takeIf { it > 0 }
    }
}
