package com.barefootbird.birdaddon.features

import com.barefootbird.birdaddon.features.CustomWaypoints.Waypoint
import com.google.gson.JsonParseException
import net.minecraft.core.BlockPos
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class WaypointJsonTest {
    private val waypoints = listOf(
        Waypoint(BlockPos(7, 68, -4), "MAGE", "1s", "2s"),
        Waypoint(BlockPos(-21, 70, 16), "Healer", "bossstart", "b2kill"),
    )

    @Test
    fun `round trip`() {
        assertEquals(waypoints, WaypointJson.read(WaypointJson.write(waypoints)))
    }

    @Test
    fun `writes the same format as before`() {
        val json = WaypointJson.write(waypoints.take(1))
        assertTrue(json.contains("\"pos\""))
        assertTrue(json.contains("\"x\": 7"))
        assertTrue(json.contains("\"clazz\": \"MAGE\""))
    }

    @Test
    fun `reads files saved by the mod on 26 x`() {
        val json = """[{"pos": {"x": 7, "y": 68, "z": -4}, "clazz": "MAGE", "start": "1s", "end": "2s"}]"""
        assertEquals(waypoints.take(1), WaypointJson.read(json))
    }

    @Test
    fun `reads files saved on obfuscated versions`() {
        val json = """[{"pos": {"field_11175": 7, "field_11174": 68, "field_11173": -4}, "clazz": "MAGE", "start": "1s", "end": "2s"}]"""
        assertEquals(waypoints.take(1), WaypointJson.read(json))
    }

    @Test
    fun `missing coordinates fail instead of becoming zero`() {
        val json = """[{"pos": {"a": 7, "b": 68, "c": -4}, "clazz": "MAGE", "start": "1s", "end": "2s"}]"""
        assertThrows<JsonParseException> { WaypointJson.read(json) }
    }

    @Test
    fun `missing fields and broken files fail`() {
        assertThrows<JsonParseException> { WaypointJson.read("""[{"pos": {"x": 1, "y": 2, "z": 3}, "clazz": "MAGE"}]""") }
        assertThrows<JsonParseException> { WaypointJson.read("""[{"pos": {"x": 1, "y": 2""") }
        assertThrows<JsonParseException> { WaypointJson.read("""{"x": 1}""") }
        assertThrows<JsonParseException> { WaypointJson.read("null") }
    }

    @Test
    fun `an empty file is no waypoints`() {
        assertEquals(emptyList<Waypoint>(), WaypointJson.read(""))
        assertEquals(emptyList<Waypoint>(), WaypointJson.read("[]"))
    }
}
