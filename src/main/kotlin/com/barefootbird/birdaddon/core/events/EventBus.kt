package com.barefootbird.birdaddon.core.events

import com.barefootbird.birdaddon.core.M4Gate
import net.minecraft.network.protocol.Packet

/**
 * Event bus where listeners are registered per subscriber class (via [on], [onReceive], [onSend])
 * and only invoked while an instance of that class is subscribed with [subscribe].
 *
 * While [M4Gate] is closed, only listeners of subscribers marked `alwaysOn` run, plus [LevelEvent]s, which
 * reach every subscriber so state is still reset when leaving a world.
 */
object EventBus {
    private class Listener(val subscriber: Class<*>, val priority: Int, val ignoreCancelled: Boolean, val handler: (Event) -> Unit)

    private val listeners = HashMap<Class<out Event>, List<Listener>>()
    private val activeClasses = HashSet<Class<*>>()
    private val alwaysOnClasses = HashSet<Class<*>>()
    private val ungatedEvents: Set<Class<out Event>> = setOf(LevelEvent.Load::class.java, LevelEvent.Unload::class.java)

    // Copy-on-write snapshot so posting (possibly from the netty thread) never sees a half-built list.
    @Volatile
    private var invokers: Map<Class<out Event>, Array<Listener>> = emptyMap()
    /** The listeners that still run while [M4Gate] is closed. */
    @Volatile
    private var gatedInvokers: Map<Class<out Event>, Array<Listener>> = emptyMap()

    /**
     * Starts calling [subscriber]'s listeners. Unless [alwaysOn], they only run while [M4Gate] is open.
     * Use [alwaysOn] only for what's needed to detect floor 4, and keep those listeners cheap.
     */
    @Synchronized
    fun subscribe(subscriber: Any, alwaysOn: Boolean = false) {
        val changed = activeClasses.add(subscriber.javaClass) or (alwaysOn && alwaysOnClasses.add(subscriber.javaClass))
        if (changed) rebuild()
    }

    @Synchronized
    fun unsubscribe(subscriber: Any) {
        if (activeClasses.remove(subscriber.javaClass)) {
            alwaysOnClasses.remove(subscriber.javaClass)
            rebuild()
        }
    }

    /** Whether posting an event of this class would call anything, so callers can skip building it. */
    @JvmStatic
    fun hasListeners(eventClass: Class<out Event>): Boolean =
        (if (M4Gate.open) invokers else gatedInvokers).containsKey(eventClass)

    @JvmStatic
    fun post(event: Event) {
        val active = (if (M4Gate.open) invokers else gatedInvokers)[event.javaClass] ?: return
        for (listener in active) {
            if (listener.ignoreCancelled && event is CancellableEvent && event.isCancelled) continue
            listener.handler(event)
        }
    }

    @Synchronized
    fun <T : Event> registerListener(subscriber: Class<*>, eventClass: Class<T>, priority: Int, ignoreCancelled: Boolean, handler: (T) -> Unit) {
        @Suppress("UNCHECKED_CAST")
        val listener = Listener(subscriber, priority, ignoreCancelled, handler as (Event) -> Unit)
        listeners[eventClass] = (listeners[eventClass].orEmpty() + listener).sortedByDescending { it.priority }
        rebuild()
    }

    private fun rebuild() {
        invokers = listeners.mapValues { (_, list) -> list.filter { it.subscriber in activeClasses }.toTypedArray() }
            .filterValues { it.isNotEmpty() }
        gatedInvokers = invokers.mapValues { (eventClass, list) ->
            if (eventClass in ungatedEvents) list else list.filter { it.subscriber in alwaysOnClasses }.toTypedArray()
        }.filterValues { it.isNotEmpty() }
    }
}

inline fun <reified T : Event> Any.on(
    priority: Int = 0,
    ignoreCancelled: Boolean = false,
    noinline handler: T.() -> Unit
) = EventBus.registerListener(this.javaClass, T::class.java, priority, ignoreCancelled) { it.handler() }

inline fun <reified P : Packet<*>> Any.onReceive(
    priority: Int = 0,
    ignoreCancelled: Boolean = false,
    noinline handler: P.(PacketEvent.Receive) -> Unit
) = EventBus.registerListener(this.javaClass, PacketEvent.Receive::class.java, priority, ignoreCancelled) {
    (it.packet as? P)?.handler(it)
}

inline fun <reified P : Packet<*>> Any.onSend(
    priority: Int = 0,
    ignoreCancelled: Boolean = false,
    noinline handler: P.(PacketEvent.Send) -> Unit
) = EventBus.registerListener(this.javaClass, PacketEvent.Send::class.java, priority, ignoreCancelled) {
    (it.packet as? P)?.handler(it)
}
