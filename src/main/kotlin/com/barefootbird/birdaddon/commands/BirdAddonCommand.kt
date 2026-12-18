package com.barefootbird.birdaddon.commands

import com.barefootbird.birdaddon.core.gui.ConfigScreen
import com.github.stivais.commodore.Commodore
import com.barefootbird.birdaddon.core.schedule
import com.barefootbird.birdaddon.core.mc

val mainCommand = Commodore("birdaddon", "bird") {
    runs {
        schedule(0) { mc.gui.setScreen(ConfigScreen()) }
    }
}