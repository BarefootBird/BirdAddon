package com.barefootbird.birdaddon.core.events

import com.barefootbird.birdaddon.core.logError

interface Event {
    /** Posts this event to the [EventBus]. Returns true if the event was cancelled. */
    fun postAndCatch(): Boolean {
        runCatching { EventBus.post(this) }.onFailure { logError(it, this) }
        return false
    }
}

abstract class CancellableEvent : Event {
    var isCancelled = false
        private set

    fun cancel() {
        isCancelled = true
    }

    override fun postAndCatch(): Boolean {
        runCatching { EventBus.post(this) }.onFailure { logError(it, this) }
        return isCancelled
    }
}
