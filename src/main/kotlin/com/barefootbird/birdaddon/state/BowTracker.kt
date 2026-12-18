package com.barefootbird.birdaddon.state

import com.barefootbird.birdaddon.events.M4Event
import com.barefootbird.birdaddon.core.mc
import com.barefootbird.birdaddon.core.events.LevelEvent
import com.barefootbird.birdaddon.core.events.TickEvent
import com.barefootbird.birdaddon.core.events.on
import net.minecraft.client.player.AbstractClientPlayer
import net.minecraft.world.InteractionHand


object BowTracker {
    data class BowSnapshot(
        val pickup: Int? = null,
        val draw: Int? = null,
        val release: Int? = null,
    )

    private var state = BowSnapshot()

    val snapshot: BowSnapshot
        get() = state

    private var drawn = false

    private fun updateSpiritBowData () {
        val playersSnapshot: List<AbstractClientPlayer?> = mc.level?.players()?.toList() ?: return

        if (playersSnapshot.filterNotNull().any { it.getItemInHand(InteractionHand.MAIN_HAND).displayName.string == "[Spirit Bow]" && it.isUsingItem }) {
            if (!drawn) {
                state = state.copy(draw = Timers.timer)
            }
            drawn = true
        } else {
            if (drawn) {
                state = state.copy(release = Timers.timer - 1)
            }
            drawn = false
        }
    }

    init {
        on<M4Event.BowPickup> {
            state = state.copy(pickup = Timers.timer)
        }

        on<TickEvent.Server> {
            if (!BossLifecycle.inBoss()) return@on
            updateSpiritBowData()
        }

        on<LevelEvent.Load> {
            state = state.copy(pickup = null, draw = null, release = null)
        }
    }
}