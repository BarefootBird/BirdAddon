package com.barefootbird.birdaddon.features

import com.barefootbird.birdaddon.core.Category
import com.barefootbird.birdaddon.core.Color
import com.barefootbird.birdaddon.core.Colors
import com.barefootbird.birdaddon.core.LegacyModule
import com.barefootbird.birdaddon.core.Module
import com.barefootbird.birdaddon.core.events.RenderExtractEvent
import com.barefootbird.birdaddon.core.events.on
import com.barefootbird.birdaddon.core.render.BoxStyle
import com.barefootbird.birdaddon.core.render.drawStyledBox
import com.barefootbird.birdaddon.core.settings.BooleanSetting
import com.barefootbird.birdaddon.core.settings.ColorSetting
import com.barefootbird.birdaddon.core.settings.SelectorSetting
import com.barefootbird.birdaddon.core.settings.withDependency
import com.barefootbird.birdaddon.state.BearTracker
import com.barefootbird.birdaddon.state.Boss
import com.barefootbird.birdaddon.state.Dungeon
import com.barefootbird.birdaddon.state.DungeonClass
import com.barefootbird.birdaddon.state.Islands.onCgm4
import com.barefootbird.birdaddon.state.Islands.onM4Miku
import net.minecraft.world.phys.AABB

object BearWaypoint : Module(
    name = "Bear Waypoint",
    description = "Shows where the next bear will spawn",
    category = Category.WAYPOINTS,
    legacy = listOf(
        LegacyModule(
            "Waypoints",
            toggle = "Bear Spawn Waypoint",
            renames = mapOf(
                "Bear wp only on Mage" to "Only On Mage",
                "Bear wp only when spawning" to "Only When Spawning",
                "Bear wp change colors" to "Change Colors",
                "depth" to "Depth",
            ),
        ),
    ),
) {
    private val onlyOnMage by BooleanSetting("Only On Mage", true, "Only shows the waypoint when you're playing mage")
    private val onlyWhenSpawning by BooleanSetting("Only When Spawning", false, "Only shows the waypoint while a bear is spawning or alive")
    private val changeColors by BooleanSetting(
        "Change Colors",
        true,
        "Changes colors while the bear spawns: red when you're not looking at it, green when you are, orange when you're close enough to melee it"
    )
    private val defaultColor by ColorSetting("Default", Colors.MINECRAFT_BLUE, true, desc = "Color when the bear isn't spawning")
    private val lookingAtColor by ColorSetting(
        "Looking at", Colors.MINECRAFT_GREEN, true, desc = "Color when the bear is spawning and you're looking at it"
    ).withDependency { changeColors }
    private val notLookingAtColor by ColorSetting(
        "Not looking at", Colors.MINECRAFT_RED, true, desc = "Color when the bear is spawning and you're not looking at it"
    ).withDependency { changeColors }
    private val tooCloseColor by ColorSetting(
        "Too close", Colors.MINECRAFT_GOLD, true, desc = "Color when you're close enough that you'd do a vanilla melee hit"
    ).withDependency { changeColors }
    private val renderStyle by SelectorSetting("Render Style", BoxStyle.OUTLINE, desc = "Style of the box.")
    private val depth by BooleanSetting("Depth", true, "Hides the waypoint behind blocks")
    private val showOnCgm4 by BooleanSetting("Show on cgm4", true, "Shows the waypoint on cgm4's is")
    private val showOnM4Miku by BooleanSetting("Show on m4miku", true, "Shows the waypoint on m4miku's is")

    private fun lookingAt(box: AABB, range: Double): Boolean {
        val player = mc.player ?: return false
        val eye = player.eyePosition
        return box.clip(eye, eye.add(player.getViewVector(1.0f).scale(range))).isPresent
    }

    private fun RenderExtractEvent.render() {
        val island = (onCgm4 && showOnCgm4) || (onM4Miku && showOnM4Miku)
        if (!island && !Boss.inBoss()) return
        if (onlyOnMage && !island && Dungeon.currentClass != DungeonClass.MAGE) return
        val active = BearTracker.spawning() || BearTracker.spawned()
        if (onlyWhenSpawning && !active) return

        val spot = BearTracker.spawnSpot
        // cgm4's island is offset from the real boss room.
        val x = if (onCgm4) spot.x + 2 else spot.x
        val z = if (onCgm4) spot.z + 2 else spot.z
        val box = AABB(x - 0.3, spot.y, z - 0.3, x + 0.3, spot.y + 1.8, z + 0.3)

        val color: Color = when {
            !active || !changeColors -> defaultColor
            lookingAt(box, 3.0) -> tooCloseColor
            lookingAt(box, 100.0) -> lookingAtColor
            else -> notLookingAtColor
        }
        drawStyledBox(box, color, renderStyle, depth)
    }

    init {
        on<RenderExtractEvent> { render() }
    }
}
