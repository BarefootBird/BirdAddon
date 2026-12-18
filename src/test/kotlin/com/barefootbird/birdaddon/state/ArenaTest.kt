package com.barefootbird.birdaddon.state

import net.minecraft.core.BlockPos
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.hypot

class ArenaTest {
    @Test
    fun `one lamp per kill`() {
        assertEquals(25, Arena.F4_LAMPS.size)
        assertEquals(30, Arena.M4_LAMPS.size)
        assertEquals(Arena.F4_LAMPS.size, Arena.F4_LAMPS.toSet().size)
        assertEquals(Arena.M4_LAMPS.size, Arena.M4_LAMPS.toSet().size)
    }

    @Test
    fun `both rings end on the same lamp`() {
        assertEquals(BlockPos(7, 77, 34), Arena.F4_LAMPS.last())
        assertEquals(BlockPos(7, 77, 34), Arena.M4_LAMPS.last())
    }

    @Test
    fun `lamps sit on a ring around the middle`() {
        for (lamp in Arena.F4_LAMPS + Arena.M4_LAMPS) {
            assertEquals(77, lamp.y)
            val distance = hypot(lamp.x + 0.5 - Arena.MIDDLE.x, lamp.z + 0.5 - Arena.MIDDLE.z)
            assertTrue(distance in 27.0..31.0, "$lamp is $distance from the middle")
        }
    }
}
