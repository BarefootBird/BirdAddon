package com.barefootbird.birdaddon.features

import net.minecraft.world.entity.EntityDimensions
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs

class FlightTest {
    private val cow = EntityDimensions.scalable(0.9f, 1.4f)
    private val open: (Vec3, AABB) -> Vec3 = { move, _ -> move }

    /** A flat floor at [y]: moves stop when the box's bottom would go below it. */
    private fun floor(y: Double): (Vec3, AABB) -> Vec3 = { move, box ->
        if (box.minY + move.y < y) Vec3(move.x, y - box.minY, move.z) else move
    }

    private fun assertClose(expected: Vec3, actual: Vec3, tolerance: Double = 1e-9) =
        assertTrue(expected.distanceTo(actual) < tolerance, "expected $expected, got $actual")

    @Test
    fun `undrag reverses drag`() {
        val v = Vec3(1.7, 0.6, -0.3)
        assertClose(v, Flight.undrag(Flight.drag(v)))
        assertClose(v, Flight.drag(Flight.undrag(v)))
    }

    @Test
    fun `each tick moves by the velocity then applies drag`() {
        val start = Vec3(0.0, 100.0, 0.0)
        val v = Vec3(1.5, 0.5, 0.2)
        val (feet, landed) = Flight.fly(start, v, cow, open)
        assertFalse(landed)
        assertClose(start, feet[0])
        assertClose(start.add(v), feet[1])
        assertClose(start.add(v).add(Flight.drag(v)), feet[2])
        assertEquals(Flight.MAX_TICKS + 1, feet.size)
    }

    @Test
    fun `lands on the floor`() {
        val (feet, landed) = Flight.fly(Vec3(0.0, 79.0, 0.0), Vec3(1.8, 0.6, 0.0), cow, floor(69.0))
        assertTrue(landed)
        assertEquals(69.0, feet.last().y, 1e-9)
        assertTrue(feet.dropLast(1).all { it.y > 69.0 })
    }

    @Test
    fun `a wall stops sideways movement`() {
        // A wall at x = 3 for the box's max x.
        val wall: (Vec3, AABB) -> Vec3 = { move, box ->
            val x = if (box.maxX + move.x > 3.0) 3.0 - box.maxX else move.x
            floor(69.0)(Vec3(x, move.y, move.z), box)
        }
        val (feet, landed) = Flight.fly(Vec3(0.0, 75.0, 0.0), Vec3(1.0, 0.0, 0.5), cow, wall)
        assertTrue(landed)
        // Entity sizes are floats, so allow for their rounding.
        assertTrue(feet.all { it.x + 0.45 <= 3.0 + 1e-6 })
        // It keeps moving along z after hitting the wall.
        assertTrue(feet.last().z > feet[3].z)
    }

    @Test
    fun `smoothed curve passes through every point`() {
        val points = listOf(Vec3(0.0, 0.0, 0.0), Vec3(1.0, 2.0, 0.0), Vec3(2.0, 3.0, 1.0), Vec3(3.0, 2.5, 1.0), Vec3(4.0, 0.0, 2.0))
        val curve = Flight.smooth(points)
        assertEquals((points.size - 1) * 4 + 1, curve.size)
        points.forEachIndexed { i, p -> assertClose(p, curve[i * 4]) }
    }

    @Test
    fun `smoothing leaves short paths alone`() {
        val points = listOf(Vec3(0.0, 0.0, 0.0), Vec3(1.0, 1.0, 1.0))
        assertEquals(points, Flight.smooth(points))
    }

    /** An arrow fired flat, stepped the way the game does: move, slow by 0.99, fall by 0.05. */
    private fun arrowAfter(ticks: Int): Pair<Double, Double> {
        var distance = 0.0
        var drop = 0.0
        var speed = 3.0
        var fall = 0.0
        repeat(ticks) {
            distance += speed
            drop += fall
            speed *= 0.99
            fall = fall * 0.99 + 0.05
        }
        return distance to drop
    }

    @Test
    fun `arrow flight time and drop match stepping it`() {
        for (ticks in listOf(1, 5, 10, 20, 40)) {
            val (distance, drop) = arrowAfter(ticks)
            val worked = Flight.arrowTicks(distance) ?: error("no flight time over $distance blocks")
            assertEquals(ticks.toDouble(), worked, 1e-9, "flight time over $distance blocks")
            assertTrue(abs(Flight.arrowDrop(ticks.toDouble()) - drop) < 1e-9, "drop after $ticks ticks")
        }
    }

    @Test
    fun `arrows never reach past 300 blocks`() {
        assertNull(Flight.arrowTicks(300.0))
        assertNotNull(Flight.arrowTicks(299.0))
    }
}
