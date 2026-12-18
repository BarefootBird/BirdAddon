package com.barefootbird.birdaddon.core.events

/**
 * Moments in the F4/M4 boss. Posted on the game thread once the boss state already shows them.
 * [tick] is when it happened, in server ticks since "Welcome Adventurers!".
 */
sealed class M4Event(val tick: Int) : Event {
    class BearSpawnStart(tick: Int) : M4Event(tick)
    class BearSpawn(tick: Int) : M4Event(tick)
    class BearKill(tick: Int) : M4Event(tick)
    class BowPickup(tick: Int) : M4Event(tick)
    class End(tick: Int) : M4Event(tick)
}
