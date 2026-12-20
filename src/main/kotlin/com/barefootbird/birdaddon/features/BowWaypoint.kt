package com.barefootbird.birdaddon.features

import com.barefootbird.birdaddon.core.Category
import com.barefootbird.birdaddon.core.Colors
import com.barefootbird.birdaddon.core.LegacyModule
import com.barefootbird.birdaddon.core.Module
import com.barefootbird.birdaddon.core.events.RenderExtractEvent
import com.barefootbird.birdaddon.core.events.on
import com.barefootbird.birdaddon.core.render.drawLine
import com.barefootbird.birdaddon.core.settings.BooleanSetting
import com.barefootbird.birdaddon.state.BearTracker
import com.barefootbird.birdaddon.state.Boss
import com.barefootbird.birdaddon.state.Dungeon
import com.barefootbird.birdaddon.state.DungeonClass
import com.barefootbird.birdaddon.state.Islands.onCgm4
import com.barefootbird.birdaddon.state.Islands.onM4Miku
import com.barefootbird.birdaddon.state.Mobs
import net.minecraft.world.phys.Vec3
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

object BowWaypoint : Module(
    name = "Bow Waypoint",
    description = "Rings where bows lie, and where the next one will drop, which follows the bear",
    category = Category.WAYPOINTS,
    legacy = listOf(
        LegacyModule(
            "Waypoints",
            toggle = "Bow Pickup Waypoint",
            renames = mapOf("Bow wp only on tank" to "Only On Tank", "depth" to "Depth"),
        ),
    ),
) {
    private val onlyOnTank by BooleanSetting("Only On Tank", true, "Only shows the waypoint when you're playing tank")
    private val depth by BooleanSetting("Depth", true, "Hides the waypoint behind blocks")
    private val showOnCgm4 by BooleanSetting("Show on cgm4", true, "Shows the waypoint on cgm4's is")
    private val showOnM4Miku by BooleanSetting("Show on m4miku", true, "Shows the waypoint on m4miku's is")

    private const val RADIUS = 1.5
    private const val POINTS = 64

    /** Where bows can drop. Each drops at the spot nearest the bear. */
    private val bowSpots = listOf(
        Vec3(5.0, 69.0, 4.0), Vec3(9.0, 69.0, 14.0), Vec3(16.0, 70.0, 7.0), Vec3(-2.0, 69.0, 0.0),
        Vec3(23.0, 69.0, 15.0), Vec3(3.0, 69.0, 21.0), Vec3(25.0, 69.0, 3.0), Vec3(24.0, 69.0, 25.0),
        Vec3(-2.0, 69.0, -6.0), Vec3(5.0, 71.0, -11.0), Vec3(12.0, 69.0, -4.0), Vec3(-1.0, 69.0, 11.0),
        Vec3(-18.0, 69.0, 6.0), Vec3(-15.0, 69.0, 24.0), Vec3(24.0, 69.0, -15.0), Vec3(-15.0, 69.0, -16.0),
        Vec3(-7.0, 69.0, 28.0), Vec3(0.0, 69.0, -15.0),
    )

    private fun nextBowSpot(): Vec3 {
        val first = bowSpots.first()
        val bear = Mobs.bear ?: return first
        if (!BearTracker.spawned()) return first
        return bowSpots.minBy { (it.x - bear.x) * (it.x - bear.x) + (it.z - bear.z) * (it.z - bear.z) }
    }

    private fun RenderExtractEvent.render() {
        val island = (onCgm4 && showOnCgm4) || (onM4Miku && showOnM4Miku)
        if (!island && !Boss.inBoss()) return
        if (onlyOnTank && !island && Dungeon.currentClass != DungeonClass.TANK) return

        val bows = Mobs.bows.map { Vec3(it.x - 0.5, ceil(it.y), it.z - 0.5) }
        // The next drop only matters while no bow is lying around, or once a bear is on its way.
        val spots = if (bows.isEmpty() || BearTracker.spawning() || BearTracker.spawned()) bows + nextBowSpot() else bows

        for (spot in spots) {
            // cgm4's island is offset from the real boss room.
            val center = if (onCgm4) spot.add(2.0, 41.0, 2.0) else spot
            val ring = (0..POINTS).map { i ->
                val angle = 2.0 * Math.PI * i / POINTS
                Vec3(center.x + RADIUS * cos(angle), center.y, center.z + RADIUS * sin(angle))
            }
            drawLine(ring, Colors.MINECRAFT_GREEN, depth)
        }
    }

    init {
        on<RenderExtractEvent> { render() }
    }
}
