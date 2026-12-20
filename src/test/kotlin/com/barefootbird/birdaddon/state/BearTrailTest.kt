package com.barefootbird.birdaddon.state

import com.barefootbird.birdaddon.state.BearTrail.Particle
import net.minecraft.world.phys.Vec3
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.cos
import kotlin.math.sin

class BearTrailTest {
    private val middle = Arena.MIDDLE

    /** A point [distance] from the middle along the direction [dir], as on the straight part of a trail. */
    private fun onLine(dir: Vec3, distance: Double) = middle.add(dir.normalize().scale(distance))

    private val dir = Vec3(3.0, 4.0, -2.0)

    @Test
    fun `straight part ends between the cut-off and one step further`() {
        val lock = BearTrail.lockStraight(onLine(dir, 10.3), 100)!!
        // 10.3 - 18 steps of 0.5 = 1.3, and one more step would be closer than 0.92.
        assertEquals(118, lock.spawnTick)
        assertEquals(1.3, lock.end.distanceTo(middle), 1e-9)
        assertEquals(BearTrail.SPAWN_Y, lock.spawnSpot.y)
    }

    @Test
    fun `nothing to lock once past the end`() {
        assertNull(BearTrail.lockStraight(onLine(dir, 0.9), 100))
    }

    @Test
    fun `any point on the straight part gives the same spawn`() {
        val early = BearTrail.lockStraight(onLine(dir, 10.3), 100)!!
        val later = BearTrail.lockStraight(onLine(dir, 7.3), 106)!!
        assertEquals(early.spawnTick, later.spawnTick)
        assertEquals(early.spawnSpot, later.spawnSpot)
    }

    @Test
    fun `straight steps are whole steps towards the middle`() {
        val a = Particle(onLine(dir, 10.3), 100)
        assertTrue(BearTrail.isStraightStep(a, Particle(onLine(dir, 9.8), 101)))
        assertTrue(BearTrail.isStraightStep(a, Particle(onLine(dir, 8.8), 103)))
        // Half a step, away from the middle, or off the line.
        assertFalse(BearTrail.isStraightStep(a, Particle(onLine(dir, 10.05), 101)))
        assertFalse(BearTrail.isStraightStep(a, Particle(onLine(dir, 10.8), 101)))
        assertFalse(BearTrail.isStraightStep(a, Particle(onLine(dir, 9.8).add(0.0, 0.05, 0.0), 101)))
    }

    // A curve made from the fit itself: first particle 24 from the middle at y 85.72, heading in at this angle.
    private val l0 = 24.0
    private val angle = 2.1
    private val firstTick = 500
    private val inAt = doubleArrayOf(0.0, 0.273757, 0.532014, 0.775854, 1.006357)
    private val inPerBlock = doubleArrayOf(0.0, 0.005678, 0.011679, 0.017971, 0.024522)
    private val upAt = doubleArrayOf(0.0, 0.471248, 0.881809, 1.233368, 1.527150)
    private val upPerBlock = doubleArrayOf(0.0, 0.008031, 0.016057, 0.024049, 0.031992)

    private fun arcParticle(n: Int): Particle {
        val fromMiddle = l0 - (inAt[n] + inPerBlock[n] * l0)
        val pos = Vec3(middle.x + fromMiddle * cos(angle), 85.72 + upAt[n] + upPerBlock[n] * l0, middle.z + fromMiddle * sin(angle))
        return Particle(pos, firstTick + n)
    }

    @Test
    fun `the curve gives the same spawn from its start or its middle`() {
        val fromStart = BearTrail.findArc(listOf(arcParticle(0)), arcParticle(1), firstTick)
        val fromMiddle = BearTrail.findArc(listOf(arcParticle(3)), arcParticle(4), firstTick)
        assertNotNull(fromStart)
        assertNotNull(fromMiddle)
        assertEquals(fromStart!!.spawnTick, fromMiddle!!.spawnTick)
        assertEquals(firstTick + BearTrail.ARC_STEPS, fromStart.startTick)
        assertEquals(0.0, fromStart.end.distanceTo(fromMiddle.end), 1e-6)
    }

    @Test
    fun `a curve that started long before the spawn is other dust`() {
        assertNull(BearTrail.findArc(listOf(arcParticle(3)), arcParticle(4), firstTick + 20))
    }
}
