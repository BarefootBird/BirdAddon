package com.barefootbird.birdaddon.features.impl.m4

import com.barefootbird.birdaddon.events.M4Event
import com.barefootbird.birdaddon.state.BowTracker
import com.barefootbird.birdaddon.state.ThornClock
import com.barefootbird.birdaddon.state.Timers
import com.barefootbird.birdaddon.core.modMessage
import com.barefootbird.birdaddon.state.BearTracker
import com.barefootbird.birdaddon.core.settings.BooleanSetting
import com.barefootbird.birdaddon.core.settings.withDependency
import com.barefootbird.birdaddon.core.events.on
import com.barefootbird.birdaddon.core.Module
import com.barefootbird.birdaddon.core.toFixed
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.ClickEvent
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.HoverEvent
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds

@OptIn(DelicateCoroutinesApi::class)
object ExtraStats: Module(
    name = "Extra Stats",
    description = "Shows stats from your run",
) {
    private val extraStats by BooleanSetting("Extra Stats Menu", true, desc = "Shows the extra stats menu at the end of the run")

    private val printRunTime by BooleanSetting("Print Run Time", true, desc = "Prints run time in ticks to chat")
    private val printTrueTime by BooleanSetting(
        "Print \"True\" Time", true,
        desc = "Prints the time of the final bow hit as the run time, instead of when the boss ended at the next half-second check",
    ).withDependency { printRunTime }
    private val printLastBearBreakdown by BooleanSetting("Print Last Bear Breakdown", true, desc = "Prints the last bear time in chat")

    data class M4RunSnapshot(
        val runId: UUID,
        val bearSpawnStartTimes: List<Int>,
        val bearSpawnTimes: List<Int>,
        val bearKillTimes: List<Int>,
        val bowReleased: Int?,
        val bowDrawn: Int?,
        val timer: Int,
        /** The final bow hit, on the same tick count as [timer], or null if it wasn't seen. */
        val finalHit: Int?,
    )

    val completedRuns = mutableMapOf<UUID, M4RunSnapshot>()

    // shows stats for a specified bear
    fun showBearStats(runId: String, bearId: Int) {
        val run = completedRuns[UUID.fromString(runId)] ?: return
        val id = bearId - 1 // change from 1 indexed to 0 indexed
        modMessage("Bear $bearId Stats:")
        modMessage("Spawn Start: ${run.bearSpawnStartTimes[id] / 20.0}s")
        modMessage("Bear spawned: ${run.bearSpawnTimes[id] / 20.0}s")
        modMessage("Bear Killed: ${run.bearKillTimes[id] / 20.0}s (took ${(run.bearKillTimes[id] - run.bearSpawnTimes[id]) / 20.0}s)")

        if (bearId == run.bearKillTimes.size) { // last bear

            if (run.bowReleased != null && run.bowDrawn != null) {
                modMessage("Last bow shot ${(run.bowDrawn - run.bearKillTimes[id]) / 20.0}s after bear died (held down for ${(run.bowReleased - run.bowDrawn) / 20.0}s)")
            }

            if (run.bowReleased != null) {
                modMessage(
                    "Thorn Died ${
                        ((run.timer - run.bearKillTimes[id]) / 20.0).toFixed(2)
                    }s after last bear kill, ${
                        ((run.timer - run.bearSpawnTimes[id]) / 20.0).toFixed(2)
                    }s after last bear spawn, ${
                        ((run.timer - run.bowReleased) / 20.0).toFixed(2)
                    }s after bow release"
                )
            }
        }
    }


    // The menu that's sent after the run
    fun sendBearStatsMenu(runId: UUID) {

        val message = Component.literal("Click to view stats: ")
            .withStyle(ChatFormatting.YELLOW)

        for (i in 1..BearTracker.killTimes.size) {
            val bearText = Component.literal("Bear $i")
                .withStyle {
                    it.withColor(ChatFormatting.GOLD)
                        .withClickEvent(
                            ClickEvent.RunCommand("/bearstats $runId $i")
                        )
                        .withHoverEvent(
                            HoverEvent.ShowText(
                                Component.literal("Click to view Bear $i stats")
                                    .withStyle(ChatFormatting.GRAY)
                            )
                        )
                        .withUnderlined(true)
                }

            message.append(bearText)

            if (i < BearTracker.killTimes.size) {
                message.append(
                    Component.literal(" | ")
                        .withStyle(ChatFormatting.DARK_GRAY)
                )
            }
        }

        modMessage(message)
    }

    init {
        on<M4Event.End> {
            val runId = UUID.randomUUID()
            // Timers.timer starts a little after ThornClock's count, then both count the same server ticks.
            // Shift the final hit onto Timers.timer so it lines up with the bear and bow times.
            val startOffset = ThornClock.ticks - Timers.timer
            val finalHit = ThornClock.finalHitAt.takeIf { it >= 0 }?.minus(startOffset)
            val snapshot = M4RunSnapshot(
                runId = runId,
                bearSpawnStartTimes = BearTracker.spawnStartTimes.toList(),
                bearSpawnTimes = BearTracker.spawnTimes.toList(),
                bearKillTimes = BearTracker.killTimes.toList(),
                bowReleased = BowTracker.snapshot.release,
                bowDrawn = BowTracker.snapshot.draw,
                timer = Timers.timer,
                finalHit = finalHit,
            )

            completedRuns[runId] = snapshot
            GlobalScope.launch {
                delay(1000.milliseconds)
                val lastBear = BearTracker.killTimes.size - 1
                val killTime = BearTracker.killTimes[lastBear]
                val spawnTime = BearTracker.spawnTimes[lastBear]
                if (extraStats) {
                    sendBearStatsMenu(runId)
                }
                if (printRunTime) {
                    val runTime = if (printTrueTime && finalHit != null) finalHit else Timers.timer
                    modMessage("Thorn Defeated in ${(runTime / 20.0).toFixed(2)}s")
                }
                if (printLastBearBreakdown) {
                    val pickup = BowTracker.snapshot.pickup
                    val draw = BowTracker.snapshot.draw
                    val release = BowTracker.snapshot.release
                    if (pickup != null && draw != null && release != null)
                    modMessage("Spawn ${
                        spawnTime / 20.0
                    }s → Kill +${
                            (killTime - spawnTime) / 20.0
                    }s → Pickup +${
                        (pickup - killTime) / 20.0
                    }s → Hold +${
                        (draw - pickup) / 20.0
                    }s → Release +${
                        (release - draw) / 20.0
                    }s${
                        if (finalHit == null) " → End +${(Timers.timer - release) / 20.0}"
                        else " → Hit +${(finalHit - release) / 20.0}s → End +${(Timers.timer - finalHit) / 20.0}"
                    }s (${
                        (Timers.timer - spawnTime) / 20.0
                    }s after spawn)")
                }
            }
        }
    }
}
