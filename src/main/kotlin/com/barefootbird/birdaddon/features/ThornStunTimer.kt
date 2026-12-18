package com.barefootbird.birdaddon.features

import com.barefootbird.birdaddon.state.Arena
import com.barefootbird.birdaddon.state.Boss
import com.barefootbird.birdaddon.state.Mobs
import com.barefootbird.birdaddon.core.mc
import com.barefootbird.birdaddon.core.settings.BooleanSetting
import com.barefootbird.birdaddon.core.settings.NumberSetting
import com.barefootbird.birdaddon.core.settings.StringSetting
import com.barefootbird.birdaddon.core.events.LevelEvent
import com.barefootbird.birdaddon.core.events.RenderExtractEvent
import com.barefootbird.birdaddon.core.events.TickEvent
import com.barefootbird.birdaddon.core.events.on
import com.barefootbird.birdaddon.core.events.onReceive
import com.barefootbird.birdaddon.core.Module
import com.barefootbird.birdaddon.core.render.drawText
import com.barefootbird.birdaddon.state.DungeonClass
import com.barefootbird.birdaddon.state.Dungeon
import com.barefootbird.birdaddon.core.toFixed
import net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket
import net.minecraft.world.entity.monster.Ghast
import net.minecraft.world.phys.Vec3
import kotlin.math.atan2

object ThornStunTimer: Module(
    name = "Stun",
    description = "Shows information relevant to the stun",
) {
    private val hud by TextHUD(name, "Displays how long thorn is stunned for", false, example = { parseTemplate(notStunnedText) }) {
        timerText()
    }

    private val onlyShowOnHealer by BooleanSetting("Only show on healer", true, "Only shows stun related features when you're on healer")

    private val decimals by NumberSetting("Decimals", 2, 1..2, 1, "How many decimals to show")

    private val stunnedText by StringSetting(
        "Stunned Text",
        $$"§5Stunned for $timer",
        desc = "HUD format for when thorn is stunned",
        placeholder = $$"§5Stunned for $timer"
    )

    private val notStunnedText by StringSetting(
        "Not Stunned Text",
        "§5Stunned for §cN/A",
        desc = "HUD format for when thorn isn't stunned",
        placeholder = "§5Stunned for §cN/A"
    )

    private val stunHelper by BooleanSetting("Stun Helper", true, "Shows when to stun")

    private fun parseTemplate(template: String): String {
        return template.replace($$"$timer", "${(timer / 20.0).toFixed(decimals)}s")
    }
    private fun timerText(): String {
        if (!Boss.inBoss()) return ""
        if (onlyShowOnHealer && Dungeon.currentClass != DungeonClass.HEALER) return ""

        if (timer >= 0) {
            return parseTemplate(stunnedText)
        }
        return parseTemplate(notStunnedText)
    }
    private var timer = 230
    private var firstTimer = 230
    @Volatile private var secondTimer = -1
    private var secondTimerStarted = false

    private val firstStunPos = Vec3(1.5, 86.0, 28.5)
    private val secondStunPos = Vec3(25.5, 85.0, 20.5)

    private val secondTimerVariable by NumberSetting("second stun offset", 5, 0..10, 1, "lower values make stun further away, higher values make it closer")

    init {
        onReceive<ClientboundHurtAnimationPacket> {
            if (!Boss.inBoss()) return@onReceive
            val entity = mc.level!!.getEntity(this.id)
            if (entity is Ghast) {
                timer = 82
            }
        }

        on<RenderExtractEvent> {
            if (!stunHelper || !Boss.inBoss()) return@on
            if (onlyShowOnHealer && Dungeon.currentClass != DungeonClass.HEALER) return@on

            if (firstTimer != -1) drawText("§5${(firstTimer / 20.0).toFixed(decimals)}s", firstStunPos, 2f, false)
            if (secondTimer != -1) drawText("§5${(secondTimer / 20.0).toFixed(decimals)}s", secondStunPos, 2f, false)
        }

        on<TickEvent.Server> {
            if (!Boss.inBoss()) return@on
            if (timer > -1) {
                timer--
            }
            if (firstTimer > -1) {
                firstTimer--
            }
            if (secondTimer > -1) {
                secondTimer--
            }
        }

        // Thorn's position is applied on the game thread, so watch it there.
        on<TickEvent.End> {
            if (!Boss.inBoss() || secondTimerStarted || secondTimer > -1) return@on
            val thorn = Mobs.thorn ?: return@on
            val angle = atan2(thorn.x - Arena.MIDDLE.x, thorn.z - Arena.MIDDLE.z)
            /*
            thorn starts with angle of 0, moves towards negative angles before first stun.
            the timer is based on when thorn moves past 0 in to the positive direction
            */
            if (angle > 0) {
                secondTimer = 28 + secondTimerVariable
                secondTimerStarted = true
            }
        }

        on<LevelEvent.Load> {
            timer = 230
            firstTimer = 230
            secondTimer = -1
            secondTimerStarted = false
        }
    }
}
