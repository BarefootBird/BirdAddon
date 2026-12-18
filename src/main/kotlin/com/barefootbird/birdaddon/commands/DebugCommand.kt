package com.barefootbird.birdaddon.commands

import com.barefootbird.birdaddon.core.Debug
import com.barefootbird.birdaddon.core.modMessage
import com.barefootbird.birdaddon.core.M4Gate
import com.barefootbird.birdaddon.state.Islands
import com.github.stivais.commodore.Commodore

val debugCommand = Commodore("debugbird") {

    literal("debugmessages").runs {
        Debug.debugMessages = !Debug.debugMessages
        modMessage("Debug messages set to ${Debug.debugMessages}")
    }

    literal("islands").runs {
        modMessage("M4Gate open=${M4Gate.open}")
        Islands.debugReport().forEach { modMessage(it) }
    }

    literal("disablebosschecks").runs {
        Debug.disableBossChecks = !Debug.disableBossChecks
        modMessage("Disable boss checks set to ${Debug.disableBossChecks}")
    }
}