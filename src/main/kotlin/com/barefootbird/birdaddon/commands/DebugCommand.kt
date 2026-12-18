package com.barefootbird.birdaddon.commands

import com.barefootbird.birdaddon.core.Debug
import com.barefootbird.birdaddon.core.modMessage
import com.github.stivais.commodore.Commodore

val debugCommand = Commodore("debugbird") {

    literal("debugmessages").runs {
        Debug.debugMessages = !Debug.debugMessages
        modMessage("Debug messages set to ${Debug.debugMessages}")
    }

    literal("disablebosschecks").runs {
        Debug.disableBossChecks = !Debug.disableBossChecks
        modMessage("Disable boss checks set to ${Debug.disableBossChecks}")
    }
}