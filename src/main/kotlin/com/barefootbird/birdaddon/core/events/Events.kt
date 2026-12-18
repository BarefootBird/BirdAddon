package com.barefootbird.birdaddon.core.events

import net.minecraft.world.entity.Entity
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import net.minecraft.network.protocol.Packet
import net.minecraft.world.level.block.state.BlockState

interface TickEvent : Event {
    /** End of every client level tick. */
    class End(val level: ClientLevel) : TickEvent

    /** Once per server tick, driven by the server's ping packets. Posted on the netty thread. */
    object Server : TickEvent
}

interface LevelEvent : Event {
    object Load : LevelEvent
    object Unload : LevelEvent
}

/** [message] has its formatting codes removed. Cancelling hides the message. */
open class MessageEvent(val message: String, val component: Component) : CancellableEvent() {
    class Chat(message: String, component: Component) : MessageEvent(message, component)
    class Overlay(message: String, component: Component) : MessageEvent(message, component)
}

/** Posted on the netty thread for most packets. Cancelling drops the packet. */
abstract class PacketEvent(val packet: Packet<*>) : CancellableEvent() {
    class Receive(packet: Packet<*>) : PacketEvent(packet)
    class Send(packet: Packet<*>) : PacketEvent(packet)
}

/** An entity added to or removed from the client world. Posted on the game thread. */
interface EntityEvent : Event {
    class Load(val entity: Entity) : EntityEvent
    class Unload(val entity: Entity) : EntityEvent

    /**
     * [com.barefootbird.birdaddon.core.M4Gate] just opened, so Load and Unload may have been missed while it was
     * closed. Forget tracked entities: a [Load] follows for every entity in the world.
     */
    object Resync : EntityEvent
}

class BlockUpdateEvent(val pos: BlockPos, val old: BlockState, val updated: BlockState) : Event

class RenderExtractEvent(val context: LevelRenderContext) : Event
