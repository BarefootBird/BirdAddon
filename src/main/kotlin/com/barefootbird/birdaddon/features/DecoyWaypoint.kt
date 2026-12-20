package com.barefootbird.birdaddon.features

import com.barefootbird.birdaddon.core.Category
import com.barefootbird.birdaddon.core.Colors
import com.barefootbird.birdaddon.core.LegacyModule
import com.barefootbird.birdaddon.core.Module
import com.barefootbird.birdaddon.core.events.RenderExtractEvent
import com.barefootbird.birdaddon.core.events.on
import com.barefootbird.birdaddon.core.render.BoxStyle
import com.barefootbird.birdaddon.core.render.drawStyledBox
import com.barefootbird.birdaddon.core.settings.BooleanSetting
import com.barefootbird.birdaddon.core.settings.SelectorSetting
import com.barefootbird.birdaddon.state.BearTracker
import com.barefootbird.birdaddon.state.Boss
import com.barefootbird.birdaddon.state.DecoySpots
import com.barefootbird.birdaddon.state.Dungeon
import com.barefootbird.birdaddon.state.DungeonClass
import net.minecraft.world.phys.AABB

object DecoyWaypoint : Module(
    name = "Decoy Waypoint",
    description = "Highlights the best crowd spot left to put a decoy on",
    category = Category.WAYPOINTS,
    legacy = listOf(
        LegacyModule(
            "Decoy",
            toggle = "Show best decoy spot",
            renames = mapOf("Hide decoy highlight after b1" to "Hide After Bear 1", "Only Show On Bers" to "Only On Bers"),
        ),
    ),
) {
    private val hideAfterBear1 by BooleanSetting("Hide After Bear 1", true, desc = "Stops showing the spot once the first bear has spawned")
    private val onlyOnBers by BooleanSetting("Only On Bers", true, desc = "Only shows the waypoint when you're playing berserk")
    private val renderStyle by SelectorSetting("Render Style", BoxStyle.OUTLINE, desc = "Style of the box.")
    private val depth by BooleanSetting("Depth", true, desc = "Hides the waypoint behind blocks")

    init {
        on<RenderExtractEvent> {
            if (!Boss.inBoss()) return@on
            if (onlyOnBers && Dungeon.currentClass != DungeonClass.BERSERK) return@on
            if (hideAfterBear1 && BearTracker.spawnTimes.isNotEmpty()) return@on
            val spot = DecoySpots.bestSpot ?: return@on
            drawStyledBox(AABB(spot.x - 0.5, spot.y, spot.z - 0.5, spot.x + 0.5, spot.y, spot.z + 0.5), Colors.MINECRAFT_RED, renderStyle, depth)
        }
    }
}
