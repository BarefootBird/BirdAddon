package com.barefootbird.birdaddon.core.events

import com.barefootbird.birdaddon.core.noControlCodes
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents

/** Turns Fabric API callbacks into bus events. Packet, server tick and block events come from mixins. */
object EventHooks {
    fun init() {
        ClientPlayConnectionEvents.JOIN.register { _, _, _ -> LevelEvent.Load.postAndCatch() }
        ClientPlayConnectionEvents.DISCONNECT.register { _, _ -> LevelEvent.Unload.postAndCatch() }

        ClientEntityEvents.ENTITY_LOAD.register { entity, _ ->
            if (EventBus.hasListeners(EntityEvent.Load::class.java)) EntityEvent.Load(entity).postAndCatch()
        }
        ClientEntityEvents.ENTITY_UNLOAD.register { entity, _ ->
            if (EventBus.hasListeners(EntityEvent.Unload::class.java)) EntityEvent.Unload(entity).postAndCatch()
        }

        ClientTickEvents.END_LEVEL_TICK.register { level -> TickEvent.End(level).postAndCatch() }

        LevelRenderEvents.COLLECT_SUBMITS.register { context ->
            if (EventBus.hasListeners(RenderExtractEvent::class.java)) RenderExtractEvent(context).postAndCatch()
        }

        ClientReceiveMessageEvents.ALLOW_GAME.register { message, overlay ->
            val eventClass = if (overlay) MessageEvent.Overlay::class.java else MessageEvent.Chat::class.java
            if (!EventBus.hasListeners(eventClass)) return@register true
            val text = message.string.noControlCodes
            if (overlay) !MessageEvent.Overlay(text, message).postAndCatch()
            else !MessageEvent.Chat(text, message).postAndCatch()
        }
    }
}

object ServerTick {
    @Volatile
    var now = 0L
        private set

    /** [System.nanoTime] when [now] last went up. */
    @Volatile
    var lastTickNanos = 0L
        private set

    /** How far through the current server tick we probably are, from 0 to 1. */
    fun partial(): Double = ((System.nanoTime() - lastTickNanos) / 50_000_000.0).coerceIn(0.0, 1.0)

    @JvmStatic
    fun tick() {
        lastTickNanos = System.nanoTime()
        now++
        TickEvent.Server.postAndCatch()
    }
}
