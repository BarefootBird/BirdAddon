package com.barefootbird.birdaddon.state

/**
 * How far a run has got through its bears, as one value so readers always see a consistent picture.
 * Times are server ticks since "Welcome Adventurers!". Each change returns a new value, plus what happened
 * if anything did.
 */
data class BearProgress(
    val spawnStartTimes: List<Int> = emptyList(),
    val spawnTimes: List<Int> = emptyList(),
    val killTimes: List<Int> = emptyList(),
    /** Spirits killed towards the next bear. */
    val kills: Int = 0,
) {
    enum class Change { SPAWN_START, SPAWN, KILL }

    val spawning: Boolean get() = spawnStartTimes.size > spawnTimes.size
    val spawned: Boolean get() = spawnTimes.size > killTimes.size
    /** Kills count towards the next bear only while none is spawning or alive. */
    val counting: Boolean get() = !spawning && !spawned

    /** A spirit died. Starts the bear spawning once [maxKills] is reached. */
    fun mobDied(tick: Int, maxKills: Int): Pair<BearProgress, Change?> {
        if (!counting) return this to null
        val next = copy(kills = kills + 1)
        return if (next.kills >= maxKills) next.startSpawn(tick) else next to null
    }

    /**
     * The lamp at [index] in the ring lit up, so at least `index + 1` kills have happened, even if some death
     * packets were missed. The last lamp means the bear has started spawning.
     */
    fun lampLit(index: Int, last: Boolean, tick: Int, maxKills: Int): Pair<BearProgress, Change?> {
        val next = if (counting && kills < maxKills && index + 1 > kills) copy(kills = index + 1) else this
        return if (last) next.startSpawn(tick) else next to null
    }

    /** "A Spirit Bear has appeared!" */
    fun appeared(tick: Int): Pair<BearProgress, Change?> = copy(spawnTimes = spawnTimes + tick) to Change.SPAWN

    /** "The Spirit Bow has dropped!" Ignored unless a bear is alive. */
    fun killed(tick: Int): Pair<BearProgress, Change?> {
        if (!spawned) return this to null
        return copy(killTimes = killTimes + tick, kills = 0) to Change.KILL
    }

    private fun startSpawn(tick: Int): Pair<BearProgress, Change?> {
        if (!counting) return this to null
        return copy(spawnStartTimes = spawnStartTimes + tick) to Change.SPAWN_START
    }
}
