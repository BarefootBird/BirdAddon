package com.barefootbird.birdaddon.features.impl.m4

import com.barefootbird.birdaddon.utils.Category
import com.odtheking.odin.features.Module
import com.odtheking.odin.utils.toFixed
import com.barefootbird.birdaddon.utils.state.Timers
import com.barefootbird.birdaddon.utils.state.BossLifecycle
import kotlinx.coroutines.DelicateCoroutinesApi

@OptIn(DelicateCoroutinesApi::class)
object Timer: Module(
    name = "Timer",
    key = null,
    description = "Shows how long the boss has gone on for",
    category = Category.M4
) {
    private val hud by TextHUD(name, "Displays the time on the hud", true, example = { "§c48.2" }) {
        if (BossLifecycle.inBoss()) "§c${(Timers.timer / 20f).toFixed()}s" else null
    }
}
