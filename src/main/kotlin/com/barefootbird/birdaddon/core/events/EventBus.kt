package com.barefootbird.birdaddon.core.events

import net.minecraft.network.protocol.Packet

/**
 * Event bus where listeners are registered per subscriber class (via [on], [onReceive], [onSend])
 * and only invoked while an instance of that class is subscribed with [subscribe].
 */
object EventBus {
    private class Listener(val subscriber: Class<*>, val priority: Int, val ignoreCancelled: Boolean, val handler: (Event) -> Unit)

    private val listeners = HashMap<Class<out Event>, List<Listener>>()
    private val activeClasses = HashSet<Class<*>>()

    // Copy-on-write snapshot so posting (possibly from the netty thread) never sees a half-built list.
    @Volatile
    private var invokers: Map<Class<out Event>, Array<Listener>> = emptyMap()

    @Synchronized
    fun subscribe(subscriber: Any) {
        if (activeClasses.add(subscriber.javaClass)) rebuild()
    }

    @Synchronized
    fun unsubscribe(subscriber: Any) {
        if (activeClasses.remove(subscriber.javaClass)) rebuild()
    }

    @JvmStatic
    fun post(event: Event) {
        val active = invokers[event.javaClass] ?: return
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
