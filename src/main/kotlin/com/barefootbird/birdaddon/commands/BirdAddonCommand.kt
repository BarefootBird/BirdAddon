package com.barefootbird.birdaddon.commands

import com.barefootbird.birdaddon.BirdAddon
import com.github.stivais.commodore.Commodore
import com.odtheking.odin.utils.handlers.schedule
import com.odtheking.odin.OdinMod.mc

val mainCommand = Commodore("birdaddon") {
    runs {
        schedule(0) { mc.gui.setScreen(BirdAddon.clickGUI) }
    }
}