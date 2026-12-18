package com.barefootbird.birdaddon.features

import com.barefootbird.birdaddon.state.Boss
import com.barefootbird.birdaddon.core.Module
import com.barefootbird.birdaddon.core.toFixed

object Timer: Module(
    name = "Timer",
    description = "Shows how long the boss has gone on for",
) {
    private val hud by TextHUD(name, "Displays the time on the hud", true, example = { "§c48.2" }) {
        if (Boss.inBoss()) "§c${(Boss.ticks / 20f).toFixed()}s" else null
    }
}
