package com.barefootbird.birdaddon.commands

import com.barefootbird.birdaddon.BirdAddon
import com.github.stivais.commodore.Commodore
import com.barefootbird.birdaddon.core.schedule
import com.barefootbird.birdaddon.core.mc

val mainCommand = Commodore("birdaddon") {
    runs {
        schedule(0) { mc.gui.setScreen(BirdAddon.clickGUI) }
    }
}