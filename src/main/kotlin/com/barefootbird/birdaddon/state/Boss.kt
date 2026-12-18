package com.barefootbird.birdaddon.state

import com.barefootbird.birdaddon.core.Debug
import com.barefootbird.birdaddon.core.M4Gate
import com.barefootbird.birdaddon.core.events.LevelEvent
import com.barefootbird.birdaddon.core.events.M4Event
import com.barefootbird.birdaddon.core.events.ServerTick
import com.barefootbird.birdaddon.core.events.on
import com.barefootbird.birdaddon.core.events.onReceive
import com.barefootbird.birdaddon.core.mc
import com.barefootbird.birdaddon.core.noControlCodes
import com.barefootbird.birdaddon.mixin.LivingEntityAccessor
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket
import net.minecraft.world.entity.EntityTypes

/**
 * Where the F4/M4 boss fight is up to, timed in server ticks from "Welcome Adventurers!".
 *
 * Threads: the boss state here and in [BearTracker] changes only on the network thread, where packets arrive in
 * the same order as the server's ticks, so every time is exact. The game thread reads it through volatile fields
 * and immutable lists. Features hear about changes through [M4Event]s, which are posted on the game thread after
 * the state has changed.
 *
 * The final bow hit leaves Thorn on 1 health, and the server only ends the fight at its next check, every
 * 10 server ticks. So "Defeated" arrives 0-9 ticks after the hit that really won the run.
 *
 * Always subscribed, since "Welcome Adventurers!" is what opens [M4Gate] if it arrives before you're in the
 * boss room yourself. Outside floor 4 every listener returns on its first check.
 */
object Boss {

    @Volatile private var welcomeTick = -1L
    @Volatile private var endTick = -1L
    /** Thorn is the only ghast in the boss room. */
    @Volatile private var thornId = -1
    private val healthId by lazy { LivingEntityAccessor.`birdaddon$getHealthId`().id() }

    /** Ticks since Welcome when the final bow hit set Thorn's health to 1, or -1 before that. */
    @Volatile var finalHitAt = -1
        private set

    /** Whether "Welcome Adventurers!" has been seen in this world. */
    val started: Boolean get() = welcomeTick >= 0
    /** Whether "Defeated Thorn" has been seen. */
    val ended: Boolean get() = endTick >= 0
    val running: Boolean get() = started && !ended

    /** Server ticks since "Welcome Adventurers!", stopping when the boss is defeated. 0 before it starts. */
    val ticks: Int
        get() {
            val start = welcomeTick
            if (start < 0) return 0
            val end = endTick
            return ((if (end >= 0) end else ServerTick.now) - start).toInt()
        }

    /** In the F4/M4 boss room, or pretending to be with boss checks off. */
    fun inBoss(): Boolean = Debug.disableBossChecks || (Dungeon.inBoss && Dungeon.isFloor(4))

    private fun onFloor4() = Dungeon.isFloor(4) || Debug.disableBossChecks

    /** Tells features, on the game thread, once the state already shows [event]. */
    internal fun post(event: M4Event) = mc.execute { event.postAndCatch() }

    init {
        onReceive<ClientboundSystemChatPacket> {
            if (overlay() || !onFloor4()) return@onReceive
            val message = BossMessage.of(content().string.noControlCodes) ?: return@onReceive
            if (message == BossMessage.WELCOME) {
                if (!started) start()
                return@onReceive
            }
            if (!running) return@onReceive
            when (message) {
                BossMessage.BEAR_SPAWNED -> if (inBoss()) BearTracker.appeared(ticks)
                BossMessage.BOW_DROPPED -> if (inBoss()) BearTracker.killed(ticks)
                BossMessage.DEFEATED -> {
                    endTick = ServerTick.now
                    post(M4Event.End(ticks))
                }
                else -> {}
            }
        }

        onReceive<ClientboundSetSubtitleTextPacket> {
            if (!running || !inBoss()) return@onReceive
            if (BossMessage.isBowPickup(text.string.noControlCodes)) post(M4Event.BowPickup(ticks))
        }

        onReceive<ClientboundAddEntityPacket> {
            if (!onFloor4()) return@onReceive
            if (type == EntityTypes.GHAST) thornId = id
        }

        onReceive<ClientboundSetEntityDataPacket> {
            if (!running || finalHitAt >= 0 || id() != thornId) return@onReceive
            if (packedItems().any { item -> item.id() == healthId && item.value() == 1f }) finalHitAt = ticks
        }

        on<LevelEvent.Load> {
            reset()
            thornId = -1
        }
    }

    private fun start() {
        reset()
        BearTracker.reset()
        welcomeTick = ServerTick.now
        // Open straight away rather than on the next client tick, so nothing in the boss misses a tick.
        M4Gate.open = true
    }

    private fun reset() {
        welcomeTick = -1
        endTick = -1
        finalHitAt = -1
    }
}

/** The chat lines that move the boss fight along, already stripped of colour codes. */
internal enum class BossMessage {
    WELCOME, BEAR_SPAWNED, BOW_DROPPED, DEFEATED;

    companion object {
        private val welcomeRegex = Regex("^\\[BOSS] Thorn: Welcome Adventurers! I am Thorn, the Spirit! And host of the Vegan Trials!$")
        private val bowPickupRegex = Regex("^.* picked up the Spirit Bow!$")

        fun of(text: String): BossMessage? = when {
            welcomeRegex.matches(text) -> WELCOME
            text == "A Spirit Bear has appeared!" -> BEAR_SPAWNED
            text == "The Spirit Bow has dropped!" -> BOW_DROPPED
            text.trimStart().startsWith("☠ Defeated Thorn") -> DEFEATED
            else -> null
        }

        /** A title subtitle saying someone picked up the bow. */
        fun isBowPickup(subtitle: String) = bowPickupRegex.matches(subtitle)
    }
}
