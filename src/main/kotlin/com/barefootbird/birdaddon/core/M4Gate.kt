package com.barefootbird.birdaddon.core

/**
 * Whether BirdAddon's features should run at all. Kept open only on floor 4 (F4/M4) and the M4 practice
 * islands, so the mod costs next to nothing anywhere else.
 *
 * While closed, the event bus only calls listeners that are needed to notice entering floor 4 (see
 * [com.barefootbird.birdaddon.core.events.EventBus.subscribe]), and the mixins return straight away.
 */
object M4Gate {
    @JvmField
    @Volatile
    var open = false
}
