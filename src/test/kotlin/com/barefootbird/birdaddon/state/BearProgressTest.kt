package com.barefootbird.birdaddon.state

import com.barefootbird.birdaddon.state.BearProgress.Change
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BearProgressTest {
    private val f4Kills = 25

    /** Kills spirits one per tick from [from] until the bear starts spawning. */
    private fun killUntilSpawn(start: BearProgress, from: Int, maxKills: Int = f4Kills): Pair<BearProgress, Int> {
        var progress = start
        var tick = from
        while (true) {
            val (next, change) = progress.mobDied(tick, maxKills)
            progress = next
            if (change == Change.SPAWN_START) return progress to tick
            tick++
        }
    }

    @Test
    fun `bear starts spawning on the last kill`() {
        var progress = BearProgress()
        repeat(f4Kills - 1) { i ->
            val (next, change) = progress.mobDied(100 + i, f4Kills)
            assertNull(change)
            progress = next
        }
        assertEquals(f4Kills - 1, progress.kills)

        val (next, change) = progress.mobDied(200, f4Kills)
        assertEquals(Change.SPAWN_START, change)
        assertEquals(listOf(200), next.spawnStartTimes)
        assertTrue(next.spawning)
        assertFalse(next.counting)
    }

    @Test
    fun `kills while spawning or alive count for nothing`() {
        val (spawning, _) = killUntilSpawn(BearProgress(), 0)
        val (afterSpawning, change) = spawning.mobDied(500, f4Kills)
        assertNull(change)
        assertSame(spawning, afterSpawning)

        val (alive, _) = spawning.appeared(600)
        val (afterAlive, change2) = alive.mobDied(610, f4Kills)
        assertNull(change2)
        assertSame(alive, afterAlive)
    }

    @Test
    fun `lamps make up for missed death packets`() {
        val start = BearProgress(kills = 3)
        val (next, change) = start.lampLit(index = 9, last = false, tick = 50, maxKills = f4Kills)
        assertNull(change)
        assertEquals(10, next.kills)

        // An earlier lamp never lowers the count.
        val (same, _) = next.lampLit(index = 4, last = false, tick = 51, maxKills = f4Kills)
        assertEquals(10, same.kills)
    }

    @Test
    fun `the last lamp starts the spawn even if kills were missed`() {
        val (next, change) = BearProgress(kills = 20).lampLit(index = 24, last = true, tick = 300, maxKills = f4Kills)
        assertEquals(Change.SPAWN_START, change)
        assertEquals(listOf(300), next.spawnStartTimes)
    }

    @Test
    fun `the last lamp after the last kill does not start a second spawn`() {
        val (spawning, tick) = killUntilSpawn(BearProgress(), 0)
        val (next, change) = spawning.lampLit(index = 24, last = true, tick = tick + 1, maxKills = f4Kills)
        assertNull(change)
        assertEquals(listOf(tick), next.spawnStartTimes)
    }

    @Test
    fun `bow drop only counts while a bear is alive`() {
        val (spawning, _) = killUntilSpawn(BearProgress(), 0)
        val (stillSpawning, change) = spawning.killed(100)
        assertNull(change)
        assertSame(spawning, stillSpawning)

        val (alive, spawnChange) = spawning.appeared(110)
        assertEquals(Change.SPAWN, spawnChange)
        val (dead, killChange) = alive.killed(150)
        assertEquals(Change.KILL, killChange)
        assertEquals(listOf(150), dead.killTimes)
        assertEquals(0, dead.kills)
        assertTrue(dead.counting)
    }

    @Test
    fun `a whole M4 run keeps the times in order`() {
        val m4Kills = 30
        var progress = BearProgress()
        var tick = 0
        repeat(4) { bear ->
            val (spawning, startTick) = killUntilSpawn(progress, tick, m4Kills)
            progress = spawning.appeared(startTick + 70).first
            progress = progress.killed(startTick + 100).first
            tick = startTick + 101
            assertEquals(bear + 1, progress.killTimes.size)
        }
        assertEquals(4, progress.spawnStartTimes.size)
        assertEquals(4, progress.spawnTimes.size)
        assertEquals(progress.spawnStartTimes.map { it + 70 }, progress.spawnTimes)
        assertEquals(progress.spawnStartTimes.map { it + 100 }, progress.killTimes)
        // Each bear needed the full 30 kills, one per tick, after the last one died.
        assertEquals(listOf(29, 159, 289, 419), progress.spawnStartTimes)
    }
}
