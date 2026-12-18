package com.barefootbird.birdaddon.state

import com.barefootbird.birdaddon.core.Debug
import com.barefootbird.birdaddon.core.M4Gate
import com.barefootbird.birdaddon.core.events.EntityEvent
import com.barefootbird.birdaddon.core.events.LevelEvent
import com.barefootbird.birdaddon.core.events.TickEvent
import com.barefootbird.birdaddon.core.events.on
import com.barefootbird.birdaddon.core.mc

/**
 * Opens [M4Gate] in the F4/M4 boss (once you're in the boss room, or once Thorn's first line arrives, whichever
 * is first), on the M4 practice islands, or when boss checks are disabled for debugging.
 */
object M4Area {
    private var wasOpen = false

    init {
        on<TickEvent.End> {
            val inBoss = Dungeon.isFloor(4) && (Dungeon.inBoss || ThornClock.started)
            M4Gate.open = inBoss || Islands.onCgm4 || Islands.onM4Miku || Debug.disableBossChecks
            // The gate can also be opened from the network thread, so look for the change here rather than above.
            if (M4Gate.open && !wasOpen) replayEntities()
            wasOpen = M4Gate.open
        }

        on<LevelEvent.Unload> { M4Gate.open = false }
    }

    /** Entity events aren't delivered while the gate is closed, so catch trackers up with what's already here. */
    private fun replayEntities() {
        val level = mc.level ?: return
        EntityEvent.Resync.postAndCatch()
        for (entity in level.entitiesForRendering()) EntityEvent.Load(entity).postAndCatch()
    }
}
