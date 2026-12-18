package com.barefootbird.birdaddon.features

import com.barefootbird.birdaddon.state.Arena
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CannonsTest {
    private val floor: (Vec3, AABB) -> Vec3 = { move, box ->
        if (box.minY + move.y < Arena.FLOOR_Y) Vec3(move.x, Arena.FLOOR_Y - box.minY, move.z) else move
    }

    @Test
    fun `all eight cannons fire into the arena`() {
        val flights = Cannons.flights(floor)
        assertEquals(8, flights.size)
        for ((feet, landed) in flights) {
            assertTrue(landed, "a cannon's shot never landed")
            val start = feet.first()
            val landing = feet.last()
            assertTrue(Arena.BOUNDS.contains(landing), "landed outside the arena at $landing")
            // Fired inwards, towards the middle.
            assertTrue(
                landing.horizontalDistanceTo(Arena.MIDDLE) < start.horizontalDistanceTo(Arena.MIDDLE),
                "$start landed further out at $landing"
            )
        }
    }

    private fun Vec3.horizontalDistanceTo(other: Vec3) = subtract(other).horizontalDistance()
}
