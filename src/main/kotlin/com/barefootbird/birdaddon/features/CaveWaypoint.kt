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

object CaveWaypoint : Module(
    name = "Cave Waypoint",
    description = "Where to right click for cave from the decoy spot, for bears 4 and 5",
    category = Category.WAYPOINTS,
    legacy = listOf(
        LegacyModule("Decoy", toggle = "Show cave spot", renames = mapOf("Only Show On Bers" to "Only On Bers")),
    ),
) {
    private val onlyOnBers by BooleanSetting("Only On Bers", true, desc = "Only shows the waypoint when you're playing berserk")
    private val renderStyle by SelectorSetting("Render Style", BoxStyle.OUTLINE, desc = "Style of the box.")
    private val depth by BooleanSetting("Depth", true, desc = "Hides the waypoint behind blocks")

    init {
        on<RenderExtractEvent> {
            if (!Boss.inBoss()) return@on
            if (onlyOnBers && Dungeon.currentClass != DungeonClass.BERSERK) return@on
            // While bears 4 and 5 spawn and are alive.
            if (BearTracker.spawnStartTimes.size !in 4..5) return@on
            val spot = DecoySpots.caveSpot ?: return@on
            drawStyledBox(AABB(spot.x, spot.y, spot.z, spot.x + 1, spot.y, spot.z + 1), Colors.MINECRAFT_RED, renderStyle, depth)
        }
    }
}
