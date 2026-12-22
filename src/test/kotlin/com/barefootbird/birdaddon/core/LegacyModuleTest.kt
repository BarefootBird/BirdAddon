package com.barefootbird.birdaddon.core

import com.barefootbird.birdaddon.core.settings.BooleanSetting
import com.google.gson.JsonArray
import com.google.gson.JsonParser
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LegacyModuleTest {
    // A module split in two, like Waypoints into Bear Waypoint and Bow Waypoint.
    private class Bear : Module("Bear", "", legacy = listOf(LegacyModule("Old", toggle = "Bear On", renames = mapOf("Bear wp only on Mage" to "Only On Mage")))) {
        val onlyOnMage by BooleanSetting("Only On Mage", true, "")
        val depth by BooleanSetting("Depth", true, "")
    }

    private class Bow : Module("Bow", "", legacy = listOf(LegacyModule("Old", toggle = "Bow On"))) {
        val depth by BooleanSetting("Depth", true, "")
    }

    private val bear = Bear()
    private val bow = Bow()

    private fun load(json: String) {
        ModuleManager.modules.clear()
        ModuleManager.modules.addAll(listOf(bear, bow))
        ModuleManager.load(JsonParser.parseString(json) as JsonArray)
    }

    @AfterEach
    fun cleanUp() {
        ModuleManager.modules.clear()
    }

    @Test
    fun `takes over the old module's settings and on-off switches`() {
        load("""[{"name": "Old", "enabled": true, "settings": {"Bear On": true, "Bow On": false, "Bear wp only on Mage": false, "Depth": false}}]""")
        assertTrue(bear.enabled)
        assertFalse(bow.enabled)
        assertFalse(bear.onlyOnMage)
        assertFalse(bear.depth)
        assertFalse(bow.depth)
    }

    @Test
    fun `stays off if the old module was off`() {
        load("""[{"name": "Old", "enabled": false, "settings": {"Bear On": true}}]""")
        assertFalse(bear.enabled)
    }

    @Test
    fun `a missing switch counts as on`() {
        load("""[{"name": "Old", "enabled": true, "settings": {}}]""")
        assertTrue(bear.enabled)
        assertTrue(bow.enabled)
    }

    @Test
    fun `its own saved entry wins over the old one`() {
        load("""[{"name": "Old", "enabled": true, "settings": {"Depth": false}}, {"name": "Bear", "enabled": false, "settings": {"Depth": true}}]""")
        assertFalse(bear.enabled)
        assertTrue(bear.depth)
        assertEquals(false, bow.depth)
    }

    @Test
    fun `a HUD element can be the old switch`() {
        load("""[{"name": "Old", "enabled": true, "settings": {"Bear On": {"relX": 0.5, "enabled": false}, "Bow On": {"relX": 0.5, "enabled": true}}}]""")
        assertFalse(bear.enabled)
        assertTrue(bow.enabled)
    }
}
