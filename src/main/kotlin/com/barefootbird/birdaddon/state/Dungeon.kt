package com.barefootbird.birdaddon.state

import com.barefootbird.birdaddon.core.events.LevelEvent
import com.barefootbird.birdaddon.core.events.TickEvent
import com.barefootbird.birdaddon.core.events.on
import com.barefootbird.birdaddon.core.events.onReceive
import com.barefootbird.birdaddon.core.mc
import com.barefootbird.birdaddon.core.noControlCodes
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket
import kotlin.jvm.optionals.getOrNull

enum class Floor(val floorNumber: Int, val isMM: Boolean) {
    E(0, false),
    F1(1, false), F2(2, false), F3(3, false), F4(4, false), F5(5, false), F6(6, false), F7(7, false),
    M1(1, true), M2(2, true), M3(3, true), M4(4, true), M5(5, true), M6(6, true), M7(7, true),
}

enum class DungeonClass { ARCHER, BERSERK, HEALER, MAGE, TANK, EMPTY }

/** Tracks which dungeon floor we're on, whether we're in the boss room, and our own class. */
object Dungeon {

    /** The current floor, read from the scoreboard. Null when not in a dungeon. */
    @Volatile
    var floor: Floor? = null
        private set

    @Volatile
    var inBoss = false
        private set

    /** Our class this run, read from the tab list. [DungeonClass.EMPTY] until known. */
    @Volatile
    var currentClass = DungeonClass.EMPTY
        private set

    val inDungeons: Boolean get() = floor != null

    fun isFloor(number: Int): Boolean = floor?.floorNumber == number

    // Scoreboard line, e.g. "The Catacombs (M4)"
    private val floorRegex = Regex("The Catacombs \\((\\w+)\\)$")

    // Tab list entry, e.g. "[420] [MVP+] Name ♲ (Healer L)" or "(DEAD)"
    private val tabListRegex = Regex("^\\[\\d+] (?:\\[\\w+] )*(\\w+) .*?\\((\\w+)(?: \\w+)*\\)$")

    /** Whether the player is past the boss room entrance for the given floor. */
    private fun isInBossRoom(floor: Floor): Boolean {
        val player = mc.player ?: return false
        return when (floor.floorNumber) {
            1 -> player.x > -71 && player.z > -39
            in 2..4 -> player.x > -39 && player.z > -39
            in 5..6 -> player.x > -39 && player.z > -7
            7 -> player.x > -7 && player.z > -7
            else -> false
        }
    }

    init {
        on<LevelEvent.Load> {
            floor = null
            inBoss = false
            currentClass = DungeonClass.EMPTY
        }

        on<TickEvent.End> {
            inBoss = floor?.let(::isInBossRoom) ?: false
        }

        onReceive<ClientboundSetPlayerTeamPacket> {
            if (floor != null) return@onReceive
            val params = parameters.getOrNull() ?: return@onReceive
            // Hypixel splits the line between prefix and suffix, with a color code inside the word
            // (" §7 §cThe Catac" + "§combs §7(F4)"), so join and strip it before looking for it.
            val text = (params.playerPrefix.string + params.playerSuffix.string).noControlCodes
            if (!text.contains("Catacombs")) return@onReceive
            val name = floorRegex.find(text)?.groupValues?.get(1) ?: return@onReceive
            floor = Floor.entries.find { it.name == name }
        }

        onReceive<ClientboundPlayerInfoUpdatePacket> {
            // Keep the first class we see: once dead, the tab list shows "(DEAD)" instead.
            if (floor == null || currentClass != DungeonClass.EMPTY) return@onReceive
            val ownName = mc.player?.name?.string ?: return@onReceive
            for (entry in entries()) {
                val line = entry.displayName?.string ?: continue
                val (name, clazz) = tabListRegex.find(line)?.destructured ?: continue
                if (name != ownName) continue
                DungeonClass.entries.find { it.name.equals(clazz, ignoreCase = true) }?.let { currentClass = it }
                return@onReceive
            }
        }
    }
}
