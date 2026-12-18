package com.barefootbird.birdaddon.core

import com.barefootbird.birdaddon.core.events.EventBus
import com.barefootbird.birdaddon.core.hud.HudElement
import com.barefootbird.birdaddon.core.hud.HudSetting
import com.barefootbird.birdaddon.core.render.text
import com.barefootbird.birdaddon.core.render.textDim
import com.barefootbird.birdaddon.core.settings.Setting
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor

/**
 * Base class for BirdAddon features.
 *
 * A module is subscribed to the [EventBus] only while it is enabled. Settings are declared as
 * delegated properties (`val x by BooleanSetting(...)`) and are saved by [ModuleManager].
 */
abstract class Module(
    val name: String,
    val description: String,
    toggled: Boolean = false,
) {
    /** Settings by name, in declaration order. */
    val settings: LinkedHashMap<String, Setting<*>> = linkedMapOf()

    var enabled: Boolean = toggled
        private set

    protected val mc: Minecraft get() = com.barefootbird.birdaddon.core.mc

    init {
        @Suppress("LeakingThis")
        if (toggled) EventBus.subscribe(this)
    }

    open fun onEnable() = EventBus.subscribe(this)

    open fun onDisable() = EventBus.unsubscribe(this)

    fun toggle() {
        enabled = !enabled
        if (enabled) onEnable() else onDisable()
    }

    fun <S : Setting<*>> registerSetting(setting: S): S {
        settings[setting.name] = setting
        return setting
    }

    /**
     * A movable HUD element. [example] draws a preview for the HUD editor and returns its size;
     * [render] draws the real thing. Both draw at (0, 0) and are translated and scaled for you.
     */
    @Suppress("FunctionName")
    fun HUD(
        name: String,
        desc: String,
        toggleable: Boolean = true,
        x: Float = HudElement.DEFAULT_POS,
        y: Float = HudElement.DEFAULT_POS,
        scale: Float = 1f,
        example: GuiGraphicsExtractor.() -> Pair<Int, Int>,
        render: GuiGraphicsExtractor.() -> Unit,
    ): HudSetting = HudSetting(name, HudElement(x, y, scale, !toggleable), toggleable, desc, this, example, render)

    /** A HUD element showing a single line of text. Nothing is drawn while [line] returns null. */
    @Suppress("FunctionName")
    fun TextHUD(
        name: String,
        desc: String,
        toggleable: Boolean = true,
        color: Color = Colors.WHITE,
        example: () -> String,
        line: () -> String?,
    ): HudSetting = HUD(name, desc, toggleable, example = { textDim(example(), 0, 0, color) }) {
        line()?.let { text(it, 0, 0, color) }
    }
}
