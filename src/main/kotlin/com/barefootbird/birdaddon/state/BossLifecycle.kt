package com.barefootbird.birdaddon.state

import com.barefootbird.birdaddon.events.M4Event
import com.barefootbird.birdaddon.core.Debug
import com.barefootbird.birdaddon.state.Timers.bearTimer
import com.barefootbird.birdaddon.state.Timers.timer
import com.barefootbird.birdaddon.core.events.LevelEvent
import com.barefootbird.birdaddon.core.events.on

object BossLifecycle {
    /** Set by [ThornClock] when "Welcome Adventurers!" arrives. */
    @Volatile
    var thornDialogueStarted = false

    val enteredRegex = Regex("^\\[BOSS] Thorn: Welcome Adventurers! I am Thorn, the Spirit! And host of the Vegan Trials!$")


    var ended = false

    fun inBoss(): Boolean {
        return Debug.disableBossChecks || (Dungeon.inBoss && Dungeon.isFloor(4))
    }
    init {
        on<M4Event.End> {
            ended = true
        }

        on<LevelEvent.Load> {
            // Reset state on world load
            bearTimer = -1
            timer = 0
            ended = false
            thornDialogueStarted = false
        }


    }
}