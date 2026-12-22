package com.barefootbird.birdaddon.features

import com.barefootbird.birdaddon.core.Category
import com.barefootbird.birdaddon.core.LegacyModule
import com.barefootbird.birdaddon.core.Module
import com.barefootbird.birdaddon.core.settings.BooleanSetting
import com.barefootbird.birdaddon.state.Boss
import net.minecraft.core.particles.ParticleOptions
import net.minecraft.core.particles.ParticleTypes

object HideParticles : Module(
    name = "Hide Particles",
    description = "Hides particles in boss to improve performance",
    category = Category.CLEANUP,
    legacy = listOf(
        LegacyModule(
            "Render Optimizer",
            toggle = "Hide Particles",
            renames = mapOf("Except Healer Circle" to "Keep Healer Circle", "Except Mage Beam" to "Keep Mage Beam"),
        ),
    ),
) {
    private val healerCircle by BooleanSetting("Keep Healer Circle", true, desc = "Still shows the healer circle particles")
    private val mageBeam by BooleanSetting("Keep Mage Beam", true, desc = "Still shows the mage beam particles")

    @JvmStatic
    fun shouldHide(particleOptions: ParticleOptions): Boolean {
        if (!enabled || !Boss.inBoss()) return false
        val type = particleOptions.type
        if (type == ParticleTypes.HAPPY_VILLAGER && healerCircle) return false
        if (type == ParticleTypes.FIREWORK && mageBeam) return false
        return true
    }
}
