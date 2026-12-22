package com.barefootbird.birdaddon.features

import com.barefootbird.birdaddon.core.Colors
import com.barefootbird.birdaddon.core.LegacyModule
import com.barefootbird.birdaddon.core.Module
import com.barefootbird.birdaddon.core.events.RenderExtractEvent
import com.barefootbird.birdaddon.core.events.on
import com.barefootbird.birdaddon.core.render.drawLine
import com.barefootbird.birdaddon.core.settings.BooleanSetting
import com.barefootbird.birdaddon.core.settings.NumberSetting
import com.barefootbird.birdaddon.core.settings.StringSetting
import com.barefootbird.birdaddon.core.settings.withDependency
import com.barefootbird.birdaddon.core.toFixed
import com.barefootbird.birdaddon.state.BearTracker
import com.barefootbird.birdaddon.state.Boss
import com.barefootbird.birdaddon.state.ParticleTrails

object BearTimer : Module(
    name = "Bear Timer",
    description = "Shows the bear's kill count, and the countdown while it spawns",
    legacy = listOf(LegacyModule("Spirit Bear", toggle = "Spirit Bear", renames = mapOf("Spirit Bear" to "Bear Timer"))),
) {
    private val hud by TextHUD(name, "Displays the current state of the spirit bear.", false, example = { parseTemplate(killPhaseText, 1, "§c1.55s", 0, 30) }) {
        timerText()
    }
    val particleTimer by BooleanSetting("Particle Bear Timer", true, "Times the spawn and finds the bear spot from the bear's particle trail. Falls back to a 3.5s countdown until the trail has been seen")
    val particleRender by BooleanSetting("Render Particle Prediction", false, "Draws the straight part of the trail, filling in as the bear gets closer to spawning").withDependency { particleTimer }
    val interpolation by BooleanSetting("Smooth Line", false, "Makes the progress of the line smooth").withDependency { particleRender }

    private val killPhaseText by StringSetting(
        "Kill Phase Text",
        $$"§6Bear $bear: §a$kills/$cap",
        desc = $$"HUD format for when bears are being killed",
        placeholder = $$"§6Bear $bear: §a$kills/$cap"
    )

    private val spawningText by StringSetting(
        "Spawning Text",
        $$"§6Bear $bear: §c$timer",
        desc = $$"HUD format for when bear is about to spawn",
        placeholder = $$"§6Bear $bear: §c$timer"
    )

    private val spawnedText by StringSetting(
        "Spawned Text",
        $$"§6Bear $bear: §4!",
        desc = $$"HUD format for when bear has spawned",
        placeholder = $$"§6Bear $bear: §4!"
    )

    private val showTicks by BooleanSetting("Show Timer in Ticks", false, desc = "Changes the timer to be in ticks instead of seconds")

    private val decimals by NumberSetting("Decimals", 2, 1..2, 1, "How many decimals to show")

    private fun timerText(): String {
        if (!Boss.inBoss()) return ""

        val text = when {
            BearTracker.spawning() -> spawningText
            BearTracker.spawned() -> spawnedText
            else -> killPhaseText
        }

        val bear = BearTracker.killTimes.size + 1
        val kills = BearTracker.kills
        val cap = BearTracker.maxKills

        val timerValue = when {
            BearTracker.spawning() -> {
                val ticksLeft = BearTracker.bearTimer.toDouble()
                if (showTicks) {
                    ticksLeft.toFixed(0).padStart(2, '0')
                } else {
                    "${(ticksLeft / 20.0).toFixed(decimals)}s"
                }
            }
            else -> "n/a"
        }

        return parseTemplate(text, bear, timerValue, kills, cap)
    }

    private fun parseTemplate(template: String, bear: Int, timer: String, kills: Int, cap: Int): String {
        return template
            .replace($$"$bear", bear.toString())
            .replace($$"$timer", timer)
            .replace($$"$kills", kills.toString().padStart(2, '0'))
            .replace($$"$cap", cap.toString())
    }

    private var displayedProgress = 0.0
    private var lastFrameNanos = 0L

    init {
        on<RenderExtractEvent> {
            if (!particleRender || !particleTimer || !Boss.inBoss() || !BearTracker.spawning()) return@on

            val lock = ParticleTrails.lock ?: return@on
            val total = lock.spawnTick - lock.startTick
            if (total <= 0) return@on
            // A lock found from the curve starts at the curve's end, a few ticks ahead, so the line waits there.
            val targetProgress = ((Boss.ticks - lock.startTick).toDouble() / total).coerceIn(0.0, 1.0)

            val now = System.nanoTime()
            val dt = if (lastFrameNanos == 0L) 0.0
            else ((now - lastFrameNanos) / 1_000_000_000.0).coerceAtMost(0.1)
            lastFrameNanos = now

            val progress = if (interpolation) {
                val alpha = 1 - kotlin.math.exp(-12 * dt)
                displayedProgress += (targetProgress - displayedProgress) * alpha
                displayedProgress
            } else {
                displayedProgress = targetProgress
                targetProgress
            }

            val start = lock.start
            val end = lock.end
            val split = start.add(end.subtract(start).scale(progress))

            drawLine(listOf(start, split), Colors.MINECRAFT_LIGHT_PURPLE, false, 10f)
            drawLine(listOf(split, end), Colors.MINECRAFT_GRAY, false, 10f)
        }
    }
}
