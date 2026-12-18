package com.barefootbird.birdaddon.state

import com.barefootbird.birdaddon.core.events.LevelEvent
import com.barefootbird.birdaddon.core.events.TickEvent
import com.barefootbird.birdaddon.core.events.on
import com.barefootbird.birdaddon.core.events.onReceive
import com.barefootbird.birdaddon.core.mc
import net.minecraft.core.BlockPos
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket
import net.minecraft.world.item.DyeColor
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks

/**
 * Detects the M4 practice islands (catgirlm4's and M4Miku's) by a 5x5 block pattern each owner built.
 *
 * Both patterns are in chunk (0, 0), so the check runs when that chunk arrives on a private island and
 * when a block inside a pattern changes, plus once a second while a private island isn't recognised.
 * It runs on the game thread.
 */
object Islands {

    @Volatile var onCgm4 = false
        private set
    @Volatile var onM4Miku = false
        private set
    @Volatile var onPrivateIs = false
        private set

    /** Set from the network thread when the patterns may have changed; checked on the next client tick. */
    @Volatile private var checkPending = false
    private var ticksSinceCheck = 0

    private class Pattern(val corner: BlockPos, rows: List<String>) {
        /** Expected blocks, the distinctive glass first so most islands fail on the first lookup. */
        val cells: List<Pair<BlockPos, Block>> = rows.flatMapIndexed { row, line ->
            line.mapIndexedNotNull { col, symbol ->
                val block = blockMap[symbol] ?: return@mapIndexedNotNull null
                BlockPos(corner.x - col, corner.y, corner.z - row) to block
            }
        }.sortedByDescending { it.second == GLASS }

        fun contains(pos: BlockPos) =
            pos.y == corner.y && pos.x in corner.x - 4..corner.x && pos.z in corner.z - 4..corner.z

        /**
         * The glass must be there, and nearly all the other blocks. Owners sometimes change a few blocks (a hoe
         * turns coarse dirt into dirt), so an exact match would stop recognising the island.
         */
        fun matches(): Boolean {
            val level = mc.level ?: return false
            var wrong = 0
            for ((pos, block) in cells) {
                if (level.getBlockState(pos).block == block) continue
                if (block == GLASS || ++wrong > MAX_WRONG_BLOCKS) return false
            }
            return true
        }
    }

    private val GLASS: Block = Blocks.STAINED_GLASS.pick(DyeColor.BROWN)
    private const val MAX_WRONG_BLOCKS = 5

    private val blockMap = mapOf(
        '#' to Blocks.COARSE_DIRT,
        '@' to Blocks.DIRT,
        '.' to GLASS,
    )

    private val miku = Pattern(BlockPos(7, 68, 7), listOf(
        "##@##",
        "##@@#",
        "#@.#@",
        "@@###",
        "@@###"
    ))

    private val cgm4 = Pattern(BlockPos(9, 109, 9), listOf(
        "##@@#",
        "%#@@#",
        "#%.#@",
        "@@@@@",
        "@@##@"
    ))

    private fun inPatterns(pos: BlockPos) = miku.contains(pos) || cgm4.contains(pos)

    /** What the detection currently sees, for /debugbird islands. */
    fun debugReport(): List<String> {
        val level = mc.level
        val lines = mutableListOf(
            "onPrivateIs=$onPrivateIs onM4Miku=$onM4Miku onCgm4=$onCgm4 checkPending=$checkPending",
            "chunk (0,0) loaded=${level?.chunkSource?.getChunkNow(0, 0) != null}",
        )
        for ((name, pattern) in listOf("miku" to miku, "cgm4" to cgm4)) {
            val wrong = pattern.cells.filter { (pos, block) -> level?.getBlockState(pos)?.block != block }
            lines += "$name: ${pattern.cells.size - wrong.size}/${pattern.cells.size} blocks match (recognised=${pattern.matches()})"
            wrong.take(4).forEach { (pos, block) ->
                lines += "  ${pos.x},${pos.y},${pos.z}: expected ${block.descriptionId}, found ${level?.getBlockState(pos)?.block?.descriptionId}"
            }
        }
        val tab = mc.connection?.listedOnlinePlayers.orEmpty().mapNotNull { it.tabListDisplayName?.string }
            .filter { it.contains("Area") || it.contains("Island") }
        lines += "tab lines with Area/Island: ${tab.ifEmpty { listOf("none") }}"
        return lines
    }

    init {
        on<LevelEvent.Load> {
            onCgm4 = false
            onM4Miku = false
            onPrivateIs = false
            checkPending = false
            ticksSinceCheck = 0
        }

        on<TickEvent.End> {
            if (!onPrivateIs) return@on
            // Safety net: on a private island that isn't recognised, look again once a second. With the glass
            // checked first, that's 2 block reads.
            if (!onCgm4 && !onM4Miku && ++ticksSinceCheck >= 20) checkPending = true
            if (!checkPending) return@on
            // The chunk packet is applied on the game thread, possibly after this tick, so wait until it is.
            // (ClientLevel.hasChunk always returns true; getChunkNow is null until the chunk really arrives.)
            if (mc.level?.chunkSource?.getChunkNow(0, 0) == null) return@on
            checkPending = false
            ticksSinceCheck = 0
            onM4Miku = miku.matches()
            onCgm4 = cgm4.matches()
        }

        onReceive<ClientboundPlayerInfoUpdatePacket> {
            if (onPrivateIs) return@onReceive
            // Most tab list updates only change ping; the area line only changes with these.
            val actions = actions()
            if (ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME !in actions &&
                ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER !in actions) return@onReceive
            if (entries().any { it.displayName?.string?.contains("Private Island") == true }) {
                onPrivateIs = true
                checkPending = true
            }
        }

        onReceive<ClientboundLevelChunkWithLightPacket> {
            if (onPrivateIs && x() == 0 && z() == 0) checkPending = true
        }

        onReceive<ClientboundBlockUpdatePacket> {
            if (onPrivateIs && inPatterns(pos)) checkPending = true
        }

        onReceive<ClientboundSectionBlocksUpdatePacket> {
            if (!onPrivateIs || checkPending) return@onReceive
            runUpdates { pos, _ -> if (inPatterns(pos)) checkPending = true }
        }
    }
}
