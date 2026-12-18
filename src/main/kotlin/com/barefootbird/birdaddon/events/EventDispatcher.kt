package com.barefootbird.birdaddon.events

import com.barefootbird.birdaddon.state.BearTracker
import com.barefootbird.birdaddon.state.BossLifecycle
import com.barefootbird.birdaddon.core.events.MessageEvent.Chat
import com.barefootbird.birdaddon.core.events.LevelEvent
import com.barefootbird.birdaddon.core.events.on
import com.barefootbird.birdaddon.core.events.onReceive
import com.barefootbird.birdaddon.core.noControlCodes
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket

object EventDispatcher {

    val bearSpawnRegex = Regex("^A Spirit Bear has appeared!$")
    val bearKillRegex = Regex("^The Spirit Bow has dropped!$")
    val bowPickupRegex = Regex("^.* picked up the Spirit Bow!$")
    val endRegex = Regex("^\\s*☠ Defeated Thorn in 0?([\\dhms ]+?)\\s*(\\(NEW RECORD!\\))?$")
    var ended = false

    fun triggerBearSpawnStart() {
        if (!BearTracker.spawning()) {
            M4Event.BearSpawnStart().postAndCatch()
        }
    }

    init {
        on<Chat> {
            if (!BossLifecycle.inBoss()) return@on

            if (bearSpawnRegex.matches(message)) {
                M4Event.BearSpawn().postAndCatch()
            }
            if (bearKillRegex.matches(message)) {
                if (BearTracker.spawned()) {
                    M4Event.BearKill().postAndCatch()
                }
            }
            if (endRegex.matches(message) && !ended) {
                ended = true
                M4Event.End().postAndCatch()
            }
        }

        onReceive<ClientboundSetSubtitleTextPacket> {
            val packet = it.packet
            if (packet is ClientboundSetSubtitleTextPacket) {
                if (packet.text.string.noControlCodes.matches(bowPickupRegex)) {
                    M4Event.BowPickup().postAndCatch()
                }
            }
        }

        on<LevelEvent.Load> {
            ended = false
        }
    }
}
