package com.barefootbird.birdaddon.state

import com.barefootbird.birdaddon.core.mc
import com.barefootbird.birdaddon.core.events.TickEvent
import com.barefootbird.birdaddon.core.events.LevelEvent
import com.barefootbird.birdaddon.core.events.on
import com.barefootbird.birdaddon.core.events.onReceive
import net.minecraft.core.BlockPos
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.item.DyeColor


object Islands {

    var onCgm4 = false
    var onM4Miku = false
    var onPrivateIs = false

    private val mikupattern = listOf(
        "##@##",
        "##@@#",
        "#@.#@",
        "@@###",
        "@@###"
    )

    private val cgm4pattern = listOf(
        "##@@#",
        "%#@@#",
        "#%.#@",
        "@@@@@",
        "@@##@"
    )

    val blockMap = mapOf(
        '#' to Blocks.COARSE_DIRT,
        '@' to Blocks.DIRT,
        '.' to Blocks.STAINED_GLASS.pick(DyeColor.BROWN),
    )

    fun checkPattern(startPos: BlockPos, pattern: List<String>): Boolean {
        for (row in pattern.indices) {
            for (col in pattern[row].indices) {

                val symbol = pattern[row][col]

                val expectedBlock = blockMap[symbol] ?: continue

                val pos = BlockPos(
                    startPos.x - col,
                    startPos.y,
                    startPos.z - row
                )

                val actualBlock = mc.level?.getBlockState(pos)?.block

                if (actualBlock != expectedBlock) {
                    return false
                }
            }
        }
        return true
    }

    init {
        on<LevelEvent.Load> {
            onCgm4 = false
            onM4Miku = false
            onPrivateIs = false
        }

        on<TickEvent.Server> {
            if (!onPrivateIs) return@on
            if (onCgm4 || onM4Miku) return@on
            if (checkPattern(BlockPos(7, 68, 7), mikupattern)) onM4Miku = true
            if (checkPattern(BlockPos(9, 109, 9), cgm4pattern)) onCgm4 = true
        }

        onReceive<ClientboundPlayerInfoUpdatePacket> { event ->
            val packet = event.packet
            if (packet is ClientboundPlayerInfoUpdatePacket) {
                for (entry in packet.entries()) {
                    if (entry.displayName?.string?.contains("Private Island") == true) {
                        onPrivateIs = true
                    }
                }
            }
        }
    }
}
