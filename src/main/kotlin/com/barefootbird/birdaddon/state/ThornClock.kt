package com.barefootbird.birdaddon.state

import com.barefootbird.birdaddon.core.Debug
import com.barefootbird.birdaddon.core.M4Gate
import com.barefootbird.birdaddon.core.events.LevelEvent
import com.barefootbird.birdaddon.core.events.ServerTick
import com.barefootbird.birdaddon.core.events.on
import com.barefootbird.birdaddon.core.events.onReceive
import com.barefootbird.birdaddon.core.noControlCodes
import com.barefootbird.birdaddon.mixin.LivingEntityAccessor
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket
import net.minecraft.world.entity.EntityTypes

/**
 * Times the M4 boss fight in server ticks from "Welcome Adventurers!", including the final bow hit.
 *
 * The final hit leaves Thorn on 1 health, and the server only ends the fight at its next check, every
 * 10 server ticks. So "Defeated" arrives 0-9 ticks after the hit that really won the run.
 *
 * Everything here is updated on the network thread, in the same order as the server tick count.
 *
 * Always subscribed, since "Welcome Adventurers!" is what opens [M4Gate] if it arrives before you're in the
 * boss room yourself. Outside floor 4 every listener returns on its first check.
 */
object ThornClock {
    @Volatile private var welcomeTick = -1L
    /** Thorn is the only ghast in the boss room. */
    @Volatile private var thornId = -1
    private val healthId by lazy { LivingEntityAccessor.`birdaddon$getHealthId`().id() }

    /** Ticks since Welcome when the final bow hit set Thorn's health to 1, or -1 before that. */
    @Volatile var finalHitAt = -1
        private set
    /** Ticks since Welcome when "Defeated" arrived, or -1 while the fight is going. */
    @Volatile var endedAt = -1
        private set

    val running: Boolean get() = welcomeTick >= 0 && endedAt < 0

    /** Whether "Welcome Adventurers!" has been seen in this world. */
    val started: Boolean get() = welcomeTick >= 0

    private fun onFloor4() = Dungeon.isFloor(4) || Debug.disableBossChecks

    /** Server ticks since "Welcome Adventurers!". */
    val ticks: Int get() = if (welcomeTick < 0) 0 else (ServerTick.now - welcomeTick).toInt()

    init {
        onReceive<ClientboundSystemChatPacket> {
            if (!onFloor4()) return@onReceive
            val packet = it.packet as? ClientboundSystemChatPacket ?: return@onReceive
            if (packet.overlay()) return@onReceive
            val text = packet.content().string.noControlCodes
            when {
                BossLifecycle.enteredRegex.matches(text) -> if (welcomeTick < 0) start()
                running && text.trimStart().startsWith("☠ Defeated Thorn") -> endedAt = ticks
            }
        }

        onReceive<ClientboundAddEntityPacket> {
            if (!onFloor4()) return@onReceive
            val packet = it.packet as? ClientboundAddEntityPacket ?: return@onReceive
            if (packet.type == EntityTypes.GHAST) thornId = packet.id
        }

        onReceive<ClientboundSetEntityDataPacket> {
            if (!running || finalHitAt >= 0) return@onReceive
            val packet = it.packet as? ClientboundSetEntityDataPacket ?: return@onReceive
            if (packet.id() != thornId) return@onReceive
            if (packet.packedItems().any { item -> item.id() == healthId && item.value() == 1f }) finalHitAt = ticks
        }

        on<LevelEvent.Load> {
            reset()
            thornId = -1
        }
    }

    private fun start() {
        reset()
        welcomeTick = ServerTick.now
        BossLifecycle.thornDialogueStarted = true
        // Open straight away rather than on the next client tick, so the boss timers don't miss a tick.
        M4Gate.open = true
    }

    private fun reset() {
        welcomeTick = -1
        endedAt = -1
        finalHitAt = -1
    }
}
