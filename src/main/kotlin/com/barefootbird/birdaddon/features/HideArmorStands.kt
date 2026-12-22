package com.barefootbird.birdaddon.features

import com.barefootbird.birdaddon.core.Category
import com.barefootbird.birdaddon.core.LegacyModule
import com.barefootbird.birdaddon.core.Module
import com.barefootbird.birdaddon.state.Boss
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.decoration.ArmorStand

object HideArmorStands : Module(
    name = "Hide Armor Stands",
    description = "Hides invisible armor stands: fairies, bow spirits, grounded chickens, dialogue, damage splashes and possibly more. Doesn't hide the bow or tribal spear",
    category = Category.CLEANUP,
    legacy = listOf(LegacyModule("Render Optimizer", toggle = "Hide Invis Armorstands")),
) {
    @JvmStatic
    fun shouldHide(entity: Entity): Boolean {
        if (!enabled || !Boss.inBoss() || Boss.ended) return false
        // Armor stands holding something are the bow and tribal spear.
        return entity is ArmorStand && entity.isInvisible && entity.mainHandItem.isEmpty
    }
}
