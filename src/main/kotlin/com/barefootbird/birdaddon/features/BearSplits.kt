package com.barefootbird.birdaddon.features

import com.barefootbird.birdaddon.core.Colors
import com.barefootbird.birdaddon.core.LegacyModule
import com.barefootbird.birdaddon.core.Module
import com.barefootbird.birdaddon.core.config.ModConfig
import com.barefootbird.birdaddon.core.events.LevelEvent
import com.barefootbird.birdaddon.core.events.M4Event
import com.barefootbird.birdaddon.core.events.on
import com.barefootbird.birdaddon.core.modMessage
import com.barefootbird.birdaddon.core.render.textDim
import com.barefootbird.birdaddon.core.settings.NumberSetting
import com.barefootbird.birdaddon.core.settings.StringSetting
import com.barefootbird.birdaddon.core.toFixed
import com.barefootbird.birdaddon.state.BearTracker
import com.barefootbird.birdaddon.state.Boss
import com.barefootbird.birdaddon.state.Dungeon
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import net.minecraft.client.gui.GuiGraphicsExtractor

object BearSplits : Module(
    name = "Bear Splits",
    description = "Shows the split times of each bear, and sends your personal best for each bear's spawn in chat",
    legacy = listOf(LegacyModule("Spirit Bear", toggle = "Spirit Bear Splits", renames = mapOf("Spirit Bear Splits" to "Bear Splits"))),
) {
    private val splitsHud by HUD(name, "Displays the split times of each bear.", false, example = { drawLines(exampleSplitLines()) }) {
        drawLines(splitLines())
    }

    private val splitText by StringSetting(
        "Split Text",
        $$"§6Bear $bear: §b$spawn Kill: $kill",
        96,
        desc = $$"HUD format for each bear split. Options: $bear, $spawnStart, $spawn, $death, $kill, $total",
        placeholder = $$"§6Bear $bear: §b$spawn Kill: $kill"
    )

    private val splitTotalText by StringSetting(
        "Split Total Text",
        $$"§7Total: §b$total",
        96,
        desc = $$"HUD format for the total boss time at the end of the splits. Options: $bear, $spawnStart, $spawn, $death, $kill, $total",
        placeholder = $$"§7Total: §b$total"
    )

    private val decimals by NumberSetting("Decimals", 2, 1..2, 1, "How many decimals to show")

    private val personalBestsFile = ModConfig.file("personalbests.json")
    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()
    private val personalBests = mutableMapOf<String, Float>()
    private val completedSplits = mutableListOf<BearSplit>()

    private data class BearSplit(
        val bear: Int,
        val spawnStartTime: Int,
        val spawnTime: Int,
        val deathTime: Int,
        val killTime: Int
    )

    private fun GuiGraphicsExtractor.drawLines(lines: List<String>): Pair<Int, Int> {
        var width = 0
        var height = 0

        lines.forEachIndexed { index, line ->
            val (lineWidth, lineHeight) = textDim(line, 0, index * 9, Colors.WHITE)
            width = maxOf(width, lineWidth)
            height = (index * 9) + lineHeight
        }

        return width to height
    }

    private fun exampleSplitLines(): List<String> {
        return listOf(
            splitLine(1, "12.35s", "15.40s", "15.40s", formatKillTime(3), "15.40s"),
            splitTotalLine(1, "12.35s", "15.40s", "15.40s", formatKillTime(3), "15.40s")
        )
    }

    private fun splitLines(): List<String> {
        if (!Boss.inBoss()) return emptyList()

        val lines = completedSplits.sortedBy { it.bear }.map { split ->
            splitLine(
                split.bear,
                formatSeconds(split.spawnStartTime),
                formatSeconds(split.spawnTime),
                formatSeconds(split.deathTime),
                formatKillTime(split.killTime),
                formatSeconds(split.deathTime)
            )
        }.toMutableList()

        val currentBear = completedSplits.size + 1
        if (!Boss.ended && currentBear <= 4) {
            val spawnStartTime = BearTracker.spawnStartTimes.getOrNull(currentBear - 1)
            val spawnTime = BearTracker.spawnTimes.getOrNull(currentBear - 1)
            val killTime = spawnTime?.let { formatKillTime(Boss.ticks - it) } ?: formatPendingKillTime()

            lines.add(
                splitLine(
                    currentBear,
                    formatOptionalSeconds(spawnStartTime, Boss.ticks),
                    formatOptionalSeconds(spawnTime, Boss.ticks),
                    formatSeconds(Boss.ticks),
                    killTime,
                    formatSeconds(Boss.ticks)
                )
            )
        }

        val totalTicks = if (Boss.ended) {
            BearTracker.killTimes.lastOrNull() ?: Boss.ticks
        } else {
            Boss.ticks
        }
        lines.add(splitTotalLine(currentBear.coerceAtMost(4), "", "", "", "", formatSeconds(totalTicks)))

        return lines
    }

    private fun recordCompletedSplit() {
        val index = BearTracker.killTimes.lastIndex
        if (index < 0) return

        val spawnStartTime = BearTracker.spawnStartTimes.getOrNull(index) ?: 0
        val spawnTime = BearTracker.spawnTimes.getOrNull(index) ?: spawnStartTime
        val deathTime = BearTracker.killTimes[index]

        completedSplits.add(
            BearSplit(
                bear = index + 1,
                spawnStartTime = spawnStartTime,
                spawnTime = spawnTime,
                deathTime = deathTime,
                killTime = deathTime - spawnTime
            )
        )
    }

    private fun splitLine(bear: Int, spawnStart: String, spawn: String, death: String, kill: String, total: String): String {
        return parseSplitTemplate(splitText, bear, spawnStart, spawn, death, kill, total)
    }

    private fun splitTotalLine(bear: Int, spawnStart: String, spawn: String, death: String, kill: String, total: String): String {
        return parseSplitTemplate(splitTotalText, bear, spawnStart, spawn, death, kill, total)
    }

    private fun parseSplitTemplate(template: String, bear: Int, spawnStart: String, spawn: String, death: String, kill: String, total: String): String {
        return template
            .replace($$"$bear", bear.toString())
            .replace($$"$spawnStart", spawnStart)
            .replace($$"$spawn", spawn)
            .replace($$"$death", death)
            .replace($$"$total", total)
            .replace($$"+$kill", kill)
            .replace($$"$kill", kill)

    }

    private fun formatSeconds(ticks: Int): String {
        return "${(ticks / 20.0).toFixed(decimals)}s"
    }

    private fun formatOptionalSeconds(ticks: Int?, fallbackTicks: Int): String {
        return formatSeconds(ticks ?: fallbackTicks)
    }

    private fun formatKillTime(ticks: Int): String {
        val color = when {
            ticks > 7 -> "§c"
            ticks > 2 -> "§e"
            else -> "§a"
        }

        return "$color+${formatSeconds(ticks)}"
    }

    private fun formatPendingKillTime(): String {
        return "§a+0.0s"
    }

    private fun loadPersonalBests() {
        if (!personalBestsFile.exists()) return

        val type = object : TypeToken<MutableMap<String, Float>>() {}.type
        val loaded = runCatching {
            gson.fromJson<MutableMap<String, Float>>(personalBestsFile.readText(), type)
        }.getOrNull() ?: return

        personalBests.clear()
        personalBests.putAll(loaded)
    }

    private fun savePersonalBests() {
        if (!personalBestsFile.parentFile.exists()) {
            personalBestsFile.parentFile.mkdirs()
        }

        personalBestsFile.writeText(gson.toJson(personalBests))
    }

    private fun reportBearPersonalBest(bearIndex: Int, ticks: Int) {
        val floor = if (Dungeon.floor!!.isMM) "M4" else "F4"
        val key = "$floor Bear $bearIndex"
        val seconds = ticks / 20f
        val oldPb = personalBests[key] ?: 9999f

        val pbMessage = if (oldPb > seconds) {
            personalBests[key] = seconds
            savePersonalBests()
            "§7(§d§lNew PB§r§7) Old PB was §8${oldPb.toFixed(2)}s"
        } else {
            "§8(§7${oldPb.toFixed(2)}§8)s"
        }

        modMessage("§d$key §7took §b${seconds.toFixed(2)} §7$pbMessage")
    }

    init {
        loadPersonalBests()

        on<M4Event.BearSpawn> {
            val bearIndex = BearTracker.spawnStartTimes.size
            if (bearIndex < 1) return@on
            reportBearPersonalBest(bearIndex, tick)
        }

        on<M4Event.BearKill> {
            recordCompletedSplit()
        }

        on<LevelEvent.Load> {
            completedSplits.clear()
            loadPersonalBests()
        }
    }
}
