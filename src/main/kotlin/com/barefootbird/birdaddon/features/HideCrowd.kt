package com.barefootbird.birdaddon.features

import com.barefootbird.birdaddon.core.Category
import com.barefootbird.birdaddon.core.LegacyModule
import com.barefootbird.birdaddon.core.Module
import com.barefootbird.birdaddon.core.settings.SelectorSetting
import com.barefootbird.birdaddon.state.Boss
import com.barefootbird.birdaddon.state.DecoySpots
import net.minecraft.world.entity.Entity

object HideCrowd : Module(
    name = "Hide Crowd",
    description = "Hides the NPCs in the stands",
    category = Category.CLEANUP,
    legacy = listOf(LegacyModule("Render Optimizer", renames = mapOf("NPC Visibility" to "Show"))),
) {
    private val show by SelectorSetting("Show", Shown.DECOY_ONLY, desc = "Which NPCs to keep: all of them, only the one on the decoy spot, or none")

    @JvmStatic
    fun shouldHide(entity: Entity): Boolean {
        if (!enabled || !Boss.inBoss() || entity !in DecoySpots.npcs) return false
        return when (show) {
            Shown.ALL -> false
            Shown.DECOY_ONLY -> !isDecoyNpc(entity)
            Shown.NONE -> true
        }
    }

    private fun isDecoyNpc(entity: Entity): Boolean {
        val spot = DecoySpots.bestSpot ?: return false
        return entity.x == spot.x && entity.z == spot.z
    }

    enum class Shown { ALL, DECOY_ONLY, NONE }
}
