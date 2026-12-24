package com.barefootbird.birdaddon.features

import com.barefootbird.birdaddon.core.Category
import com.barefootbird.birdaddon.core.Colors
import com.barefootbird.birdaddon.core.Module
import com.barefootbird.birdaddon.core.events.LevelEvent
import com.barefootbird.birdaddon.core.events.RenderExtractEvent
import com.barefootbird.birdaddon.core.events.TickEvent
import com.barefootbird.birdaddon.core.events.on
import com.barefootbird.birdaddon.core.mc
import com.barefootbird.birdaddon.core.render.BoxStyle
import com.barefootbird.birdaddon.core.render.drawStyledBox
import com.barefootbird.birdaddon.core.settings.BooleanSetting
import com.barefootbird.birdaddon.core.settings.SelectorSetting
import com.barefootbird.birdaddon.state.Boss
import com.barefootbird.birdaddon.state.Dungeon
import com.barefootbird.birdaddon.state.DungeonClass
import net.minecraft.core.BlockPos
import net.minecraft.world.phys.AABB

object LeafWaypoint : Module(
    name = "Leaf Waypoint",
    description = "Highlights the leaf to shoot the bow from, or for healer, the leaves to etherwarp to in order. Healer's go once you're standing on them",
    category = Category.WAYPOINTS,
) {
    private val renderStyle by SelectorSetting("Render Style", BoxStyle.OUTLINE, desc = "Style of the box.")
    private val depth by BooleanSetting("Depth", false, desc = "Hides the waypoint behind blocks")

    /** Where everyone but healer shoots the bow from. Stays highlighted the whole boss. */
    private val bowLeaf = BlockPos(27, 81, 18)

    /** The leaves healer etherwarps to, in order. */
    private val healerLeaves = listOf(BlockPos(-5, 83, 27), bowLeaf)

    /** How many of healer's leaves we've stood on so far this boss. */
    private var reached = 0

    private val healer get() = Dungeon.currentClass == DungeonClass.HEALER

    init {
        on<LevelEvent.Load> { reached = 0 }

        on<TickEvent.End> {
            if (!Boss.inBoss() || !healer) return@on
            val next = healerLeaves.getOrNull(reached) ?: return@on
            val player = mc.player ?: return@on
            if (player.onGround() && player.blockPosition().below() == next) reached++
        }

        on<RenderExtractEvent> {
            if (!Boss.inBoss() || Boss.ended) return@on
            val leaf = if (healer) healerLeaves.getOrNull(reached) ?: return@on else bowLeaf
            // Healer's colour from custom waypoints.
            val color = if (healer) Colors.MINECRAFT_LIGHT_PURPLE else Colors.MINECRAFT_GREEN
            drawStyledBox(AABB(leaf), color, renderStyle, depth)
        }
    }
}
