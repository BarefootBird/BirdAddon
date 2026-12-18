package com.barefootbird.birdaddon.state

import com.barefootbird.birdaddon.core.Debug
import com.barefootbird.birdaddon.core.M4Gate
import com.barefootbird.birdaddon.core.events.LevelEvent
import com.barefootbird.birdaddon.core.events.TickEvent
import com.barefootbird.birdaddon.core.events.on

/**
 * Opens [M4Gate] in the F4/M4 boss (once you're in the boss room, or once Thorn's first line arrives, whichever
 * is first), on the M4 practice islands, or when boss checks are disabled for debugging.
 */
object M4Area {
    init {
        on<TickEvent.End> {
            val inBoss = Dungeon.isFloor(4) && (Dungeon.inBoss || ThornClock.started)
            M4Gate.open = inBoss || Islands.onCgm4 || Islands.onM4Miku || Debug.disableBossChecks
        }

        on<LevelEvent.Unload> { M4Gate.open = false }
    }
}
