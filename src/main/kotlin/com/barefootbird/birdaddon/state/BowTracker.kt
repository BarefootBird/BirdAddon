package com.barefootbird.birdaddon.state

import com.barefootbird.birdaddon.events.M4Event
import com.barefootbird.birdaddon.core.mc
import com.barefootbird.birdaddon.core.events.LevelEvent
import com.barefootbird.birdaddon.core.events.onReceive
import com.barefootbird.birdaddon.core.events.onSend
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket
import net.minecraft.network.protocol.game.ServerboundUseItemPacket
import com.barefootbird.birdaddon.mixin.LivingEntityAccessor
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket
import net.minecraft.world.entity.player.Player
import com.barefootbird.birdaddon.core.events.on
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

    private val flagsId by lazy { LivingEntityAccessor.`birdaddon$getLivingFlagsId`().id() }
    private const val USING_ITEM = 1

    private fun holdsSpiritBow(player: Player) = player.getItemInHand(InteractionHand.MAIN_HAND).displayName.string == "[Spirit Bow]"

    init {
        on<M4Event.BowPickup> {
            state = state.copy(pickup = Timers.timer)
        }

        // Another player starting or stopping to use an item changes their entity flags, timed on the server
        // tick it happened. The server doesn't send our own flags back, so we're handled by the sends below.
        onReceive<ClientboundSetEntityDataPacket> {
            if (!BossLifecycle.inBoss()) return@onReceive
            val flags = packedItems().firstOrNull { it.id() == flagsId }?.value() as? Byte ?: return@onReceive
            val using = (flags.toInt() and USING_ITEM) != 0
            val tick = Timers.timer
            val entityId = id()
            // Check what they're holding on the game thread.
            mc.execute {
                val player = mc.level?.getEntity(entityId) as? Player ?: return@execute
                if (using && !drawn && holdsSpiritBow(player)) {
                    drawn = true
                    state = state.copy(draw = tick)
                } else if (!using && drawn && holdsSpiritBow(player)) {
                    drawn = false
                    state = state.copy(release = tick)
                }
            }
        }

        // Our own draw: starting to use the bow, and letting go.
        onSend<ServerboundUseItemPacket> {
            if (!BossLifecycle.inBoss() || drawn) return@onSend
            val player = mc.player ?: return@onSend
            if (holdsSpiritBow(player)) {
                drawn = true
                state = state.copy(draw = Timers.timer)
            }
        }

        onSend<ServerboundPlayerActionPacket> {
            if (!drawn || action != ServerboundPlayerActionPacket.Action.RELEASE_USE_ITEM) return@onSend
            drawn = false
            state = state.copy(release = Timers.timer)
        }

        on<LevelEvent.Load> {
            state = state.copy(pickup = null, draw = null, release = null)
            drawn = false
        }
    }
}
