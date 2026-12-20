package com.barefootbird.birdaddon.core.gui

import net.minecraft.network.chat.Style
import net.minecraft.util.FormattedCharSequence
import com.barefootbird.birdaddon.BirdAddon
import com.barefootbird.birdaddon.compat.CompatScreen
import com.barefootbird.birdaddon.compat.extractAt
import com.barefootbird.birdaddon.core.Category
import com.barefootbird.birdaddon.core.Color
import com.barefootbird.birdaddon.core.Module
import com.barefootbird.birdaddon.core.ModuleManager
import com.barefootbird.birdaddon.core.config.ModConfig
import com.barefootbird.birdaddon.core.gui.Theme.enableScissorOutward
import com.barefootbird.birdaddon.core.gui.Theme.outlinedBox
import com.barefootbird.birdaddon.core.gui.Theme.slider
import com.barefootbird.birdaddon.core.gui.Theme.switch
import com.barefootbird.birdaddon.core.gui.Theme.textCentered
import com.barefootbird.birdaddon.core.gui.Theme.textMiddle
import com.barefootbird.birdaddon.core.hud.HudSetting
import com.barefootbird.birdaddon.core.render.Corners
import com.barefootbird.birdaddon.core.render.circle
import com.barefootbird.birdaddon.core.render.roundedGradient
import com.barefootbird.birdaddon.core.render.roundedOutline
import com.barefootbird.birdaddon.core.render.roundedRect
import com.barefootbird.birdaddon.core.render.roundedRectOutlined
import com.barefootbird.birdaddon.core.render.roundedShadow
import com.barefootbird.birdaddon.core.settings.*
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component

/**
 * BirdAddon's settings screen, laid out like Odin's click GUI: one draggable panel per [Category], listing its
 * modules. Left click a module to toggle it, right click to show its settings. Drag a header to move its panel,
 * right click it to collapse. Clicking a panel brings it to the front. Typing filters modules by name, and hides
 * panels with none left.
 *
 * Everything is drawn at [Theme.GUI_SCALE] regardless of the video setting, so all coordinates below
 * are in that scaled space ("UI coordinates").
 */
class ConfigScreen : CompatScreen(Component.literal("BirdAddon")) {

    /** One row of the panel: a module header, or one of its settings. */
    private class Entry(val module: Module, val setting: Setting<*>?, val y: Int, val height: Int, val clipTop: Int, val clipBottom: Int) {
        fun contains(uy: Double) = uy >= y && uy < y + height && uy >= clipTop && uy < clipBottom
    }

    /** A panel: one category's modules, where it is on screen and how far it's scrolled. */
    private inner class Panel(val category: Category) {
        val state: PanelState get() = panelStates.getValue(category)
        val anim = Anim(200f, state.extended)
        var entries = emptyList<Entry>()
        var scroll = 0
        var contentTop = 0
        var contentBottom = 0
        val x get() = state.x
        val right get() = state.x + Theme.ROW_WIDTH

        fun contains(ux: Double, uy: Double) = ux >= x && ux < right && uy >= state.y && uy < contentBottom + Theme.CAP
    }

    /** What to show next to the row under the mouse. */
    private class Tooltip(val key: Any, val text: String, val right: Int, val y: Int)

    /** In drawing order: the last one is on top. */
    private val panels = Category.entries.map { Panel(it) }.toMutableList()
    /** The panels drawn this frame: all of them, unless the search leaves some empty. */
    private var shown = emptyList<Panel>()

    private val expanded = mutableSetOf<Module>()
    private val expandedColors = mutableSetOf<ColorSetting>()
    private var openSelector: SelectorSetting<*>? = null

    private val toggleAnims = HashMap<Any, Anim>()
    private val hoverAnims = HashMap<Any, Anim>()
    private val expandAnims = HashMap<Module, Anim>()

    /** Called with the mouse position (UI coordinates) while something is being dragged. */
    private var dragging: ((Double, Double) -> Unit)? = null
    private var draggedSlider: Any? = null

    private var editBox: EditBox? = null
    private var editing: Setting<*>? = null
    private lateinit var search: EditBox

    private var tooltipKey: Any? = null
    private var tooltipSince = 0L

    private val scale get() = Theme.GUI_SCALE / minecraft.window.guiScale
    private val uiWidth get() = (width / scale).toInt()
    private val uiHeight get() = (height / scale).toInt()

    override fun init() {
        val previous = if (::search.isInitialized) search.value else ""
        search = EditBox(font, 0, 0, SEARCH_WIDTH - 8, 9, Component.literal("Search")).apply {
            setBordered(false)
            setCentered(true)
            setTextShadow(false)
            setTextColor(Theme.WHITE)
            setMaxLength(18)
            setValue(previous)
            setFocused(true)
        }
    }

    override fun isPauseScreen() = false

    override fun removed() {
        closeEditBox()
        ModuleManager.save()
        saveState()
    }

    // ---- Layout ----

    private fun heightOf(setting: Setting<*>): Int = when (setting) {
        is NumberSetting<*> -> 29
        is StringSetting -> 39
        is ColorSetting -> if (setting in expandedColors) Theme.ROW_HEIGHT + COLOR_PICKER_HEIGHT else Theme.ROW_HEIGHT
        is SelectorSetting<*> -> if (setting === openSelector) Theme.ROW_HEIGHT + 1 + setting.options.size * OPTION_HEIGHT + 4 else Theme.ROW_HEIGHT
        else -> Theme.ROW_HEIGHT
    }

    private fun visibleModules(category: Category): List<Module> {
        val filter = search.value
        return ModuleManager.modules
            .filter { it.category == category && it.name.contains(filter, ignoreCase = true) }
            .sortedByDescending { font.width(it.name) }
    }

    private fun layout(panel: Panel): List<Entry> {
        val contentTop = panel.state.y + Theme.ROW_HEIGHT
        panel.contentTop = contentTop
        val maxBottom = uiHeight - Theme.CAP - 4
        val list = mutableListOf<Entry>()

        // Lay everything out from the top first, so the scroll range is known.
        val modules = visibleModules(panel.category)
        val blocks = modules.map { module ->
            val settings = module.settings.values.filter { it.isVisible }
            val full = settings.sumOf { heightOf(it) }
            val shown = (full * expandAnims.getOrPut(module) { Anim(250f) }.update(module in expanded)).toInt()
            Triple(module, settings, shown)
        }
        val total = blocks.sumOf { Theme.ROW_HEIGHT + it.third }
        val available = (maxBottom - contentTop).coerceAtLeast(0)
        panel.scroll = panel.scroll.coerceIn(0, (total - available).coerceAtLeast(0))

        val shownHeight = (minOf(total, available) * panel.anim.update(panel.state.extended)).toInt()
        val contentBottom = contentTop + shownHeight
        panel.contentBottom = contentBottom

        var y = contentTop - panel.scroll
        for ((module, settings, shown) in blocks) {
            list += Entry(module, null, y, Theme.ROW_HEIGHT, contentTop, contentBottom)
            y += Theme.ROW_HEIGHT
            val blockBottom = minOf(y + shown, contentBottom)
            var sy = y
            for (setting in settings) {
                val h = heightOf(setting)
                if (sy >= y + shown) break
                list += Entry(module, setting, sy, h, maxOf(y, contentTop), blockBottom)
                sy += h
            }
            y += shown
        }
        return list
    }

    // ---- Rendering ----

    override fun extract(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, a: Float) {
        super.extract(graphics, mouseX, mouseY, a)
        val ux = mouseX / scale.toDouble()
        val uy = mouseY / scale.toDouble()

        graphics.pose().pushMatrix()
        graphics.pose().scale(scale, scale)

        for (panel in panels.sortedBy { it.category.ordinal }) place(panel)
        shown = panels.filter { search.value.isEmpty() || visibleModules(it.category).isNotEmpty() }
        for (panel in shown) panel.entries = layout(panel)
        val top = if (dragging == null) panelAt(ux, uy) else null

        var tooltip: Tooltip? = null
        var editingShown = false
        for (panel in shown) {
            val (panelTooltip, showsEditing) = drawPanel(graphics, panel, panel === top, ux, uy, a)
            if (panelTooltip != null) tooltip = panelTooltip
            if (showsEditing) editingShown = true
        }
        if (editBox != null && !editingShown) closeEditBox()

        drawSearch(graphics, ux, uy, a)
        drawHudButton(graphics, ux, uy)

        graphics.pose().popMatrix()

        // Tooltip, after a short rest on the same row
        val key = tooltip?.key
        if (key != tooltipKey) {
            tooltipKey = key
            tooltipSince = System.currentTimeMillis()
        }
        if (tooltip != null && System.currentTimeMillis() - tooltipSince >= TOOLTIP_DELAY_MS) {
            graphics.nextStratum()
            graphics.pose().pushMatrix()
            graphics.pose().scale(scale, scale)
            drawTooltip(graphics, tooltip.text, tooltip.right, tooltip.y)
            graphics.pose().popMatrix()
        }
    }

    /** The panel on top at this point, if any. */
    private fun panelAt(ux: Double, uy: Double): Panel? = shown.lastOrNull { it.contains(ux, uy) }

    /** Draws [panel]; returns the tooltip for the row under the mouse, and whether the edit box's setting is in it. */
    private fun drawPanel(graphics: GuiGraphicsExtractor, panel: Panel, onTop: Boolean, ux: Double, uy: Double, a: Float): Pair<Tooltip?, Boolean> {
        val x = panel.x
        val right = panel.right
        val panelY = panel.state.y
        val contentTop = panel.contentTop
        val contentBottom = panel.contentBottom
        val capBottom = contentBottom + Theme.CAP
        var tooltip: Tooltip? = null

        graphics.roundedShadow(x, panelY, right, capBottom, Theme.shadow, 12f, Corners(Theme.RADIUS))

        // Header
        graphics.roundedRect(x, panelY, right, contentTop, Theme.background, Corners.top(Theme.RADIUS))
        graphics.textCentered("§l${panel.category.title}", x, panelY, right, contentTop)

        // Modules and settings
        var editingShown = false
        graphics.enableScissorOutward(x, contentTop, right, contentBottom)
        for (entry in panel.entries) {
            if (entry.y + entry.height <= entry.clipTop || entry.y >= entry.clipBottom) continue
            val hovered = onTop && ux >= x && ux < right && entry.contains(uy)
            val setting = entry.setting
            if (setting == null) {
                drawModule(graphics, entry, hovered, x)
                if (hovered) tooltip = Tooltip(entry.module, entry.module.description, right, entry.y)
                continue
            }
            graphics.enableScissorOutward(x, entry.clipTop, right, entry.clipBottom)
            graphics.fill(x, entry.y, right, entry.y + entry.height, Theme.background)
            drawSetting(graphics, setting, x, entry.y, ux, uy)
            graphics.disableScissor()
            if (hovered && setting.description.isNotEmpty()) tooltip = Tooltip(setting, setting.description, right, entry.y)
            if (setting === editing) editingShown = true
        }
        if (editingShown) editBox?.let { box ->
            graphics.enableScissorOutward(x, contentTop, right, contentBottom)
            box.extractAt(graphics, ux.toInt(), uy.toInt(), a)
            graphics.disableScissor()
        }
        graphics.disableScissor()

        // Bottom cap: accent when the last module is on and its settings are closed, like Odin.
        val last = panel.entries.lastOrNull { it.setting == null }?.module
        val accented = panel.state.extended && last?.enabled == true && last !in expanded
        graphics.roundedRect(x, contentBottom, right, capBottom, if (accented) Theme.accent else Theme.background, Corners.bottom(Theme.RADIUS))
        return tooltip to editingShown
    }

    private fun drawModule(graphics: GuiGraphicsExtractor, entry: Entry, hovered: Boolean, x: Int) {
        val module = entry.module
        val toggled = toggleAnims.getOrPut(module) { Anim(200f, module.enabled) }.update(module.enabled)
        val hover = hoverAnims.getOrPut(module) { Anim(150f) }.update(hovered)
        var color = Theme.blend(Theme.background, Theme.accent, toggled)
        if (hover > 0f) {
            val hoverColor = Theme.blend(Theme.brighter(Theme.background, 1.4f), Theme.darker(Theme.accent, 0.8f), toggled)
            color = Theme.blend(color, hoverColor, hover)
        }
        graphics.fill(x, entry.y, x + Theme.ROW_WIDTH, entry.y + entry.height, color)
        graphics.textCentered(module.name, x, entry.y, x + Theme.ROW_WIDTH, entry.y + entry.height)
    }

    private fun drawSetting(graphics: GuiGraphicsExtractor, setting: Setting<*>, x: Int, y: Int, ux: Double, uy: Double) {
        val right = x + Theme.ROW_WIDTH - Theme.PADDING
        val rowBottom = y + Theme.ROW_HEIGHT
        fun over(x0: Int, y0: Int, x1: Int, y1: Int) = ux >= x0 && ux < x1 && uy >= y0 && uy < y1
        fun hover(x0: Int, y0: Int, x1: Int, y1: Int) = if (dragging == null && over(x0, y0, x1, y1)) 1f else 0f

        when (setting) {
            is BooleanSetting -> {
                graphics.textMiddle(setting.name, x + Theme.PADDING, y, rowBottom)
                drawSwitch(graphics, setting, setting.value, right - Theme.SWITCH_WIDTH, y, ux, uy)
            }
            is NumberSetting<*> -> {
                graphics.textMiddle(setting.name, x + Theme.PADDING, y, y + 18)
                graphics.textMiddle(setting.display, right - font.width(setting.display), y, y + 18)
                graphics.slider(x + Theme.PADDING, y + 18, right, setting.percent, draggedSlider === setting || over(x, y + 16, right, y + 29))
            }
            is SelectorSetting<*> -> {
                graphics.textMiddle(setting.name, x + Theme.PADDING, y, rowBottom)
                val label = setting.value.label
                val pillX = right - font.width(label) - Theme.PADDING * 2
                val pillY = y + (Theme.ROW_HEIGHT - 17) / 2
                graphics.outlinedBox(pillX, pillY, right, pillY + 17, hover(pillX, pillY, right, pillY + 17) * 0.6f)
                graphics.textMiddle(label, pillX + Theme.PADDING, pillY, pillY + 17)
                if (setting === openSelector) drawOptions(graphics, setting, x, rowBottom + 1, ux, uy)
            }
            is StringSetting -> {
                graphics.textMiddle(setting.name, x + Theme.PADDING, y, y + 17)
                val bx = x + Theme.PADDING
                graphics.outlinedBox(bx, y + 17, right, y + 37, 0f)
                if (setting === editing) {
                    editBox?.setX(bx + 4)
                    editBox?.setY(y + 23)
                } else if (setting.value.isEmpty()) {
                    graphics.textMiddle(setting.placeholder, bx + 4, y + 17, y + 37, Theme.GRAY)
                } else {
                    // Shown as typed, so colour codes read as text rather than colouring it, like in the edit box.
                    graphics.text(font, literalClipped(setting.value, right - bx - 8), bx + 4, y + 23, Theme.WHITE, false)
                }
            }
            is ColorSetting -> drawColor(graphics, setting, x, y, right, ux, uy)
            is ActionSetting -> {
                val bx = x + 3
                graphics.outlinedBox(bx, y + 2, x + Theme.ROW_WIDTH - 3, y + 19, hover(bx, y + 2, x + Theme.ROW_WIDTH - 3, y + 19))
                graphics.textCentered(setting.name, bx, y + 2, x + Theme.ROW_WIDTH - 3, y + 19)
            }
            is HudSetting -> {
                graphics.textMiddle(setting.name, x + Theme.PADDING, y, rowBottom)
                val pillWidth = font.width(MOVE_LABEL) + Theme.PADDING * 2
                val pillX = right - pillWidth
                val pillY = y + (Theme.ROW_HEIGHT - 17) / 2
                graphics.outlinedBox(pillX, pillY, right, pillY + 17, hover(pillX, pillY, right, pillY + 17) * 0.6f)
                graphics.textMiddle(MOVE_LABEL, pillX + Theme.PADDING, pillY, pillY + 17)
                if (setting.toggleable) drawSwitch(graphics, setting, setting.hud.enabled, pillX - Theme.PADDING - Theme.SWITCH_WIDTH, y, ux, uy)
            }
            else -> graphics.textMiddle(setting.name, x + Theme.PADDING, y, rowBottom, Theme.GRAY)
        }
    }

    private fun drawSwitch(graphics: GuiGraphicsExtractor, key: Any, on: Boolean, sx: Int, rowY: Int, ux: Double, uy: Double) {
        val sy = rowY + (Theme.ROW_HEIGHT - Theme.SWITCH_HEIGHT) / 2
        val hovered = dragging == null && ux >= sx && ux < sx + Theme.SWITCH_WIDTH && uy >= sy && uy < sy + Theme.SWITCH_HEIGHT
        val progress = toggleAnims.getOrPut(key) { Anim(200f, on) }.update(on)
        val hover = hoverAnims.getOrPut(key) { Anim(150f) }.update(hovered)
        graphics.switch(sx, sy, progress, hover)
    }

    private fun drawOptions(graphics: GuiGraphicsExtractor, setting: SelectorSetting<*>, x: Int, top: Int, ux: Double, uy: Double) {
        val lx = x + 4
        val lr = x + Theme.ROW_WIDTH - 4
        graphics.roundedRect(lx, top, lr, top + setting.options.size * OPTION_HEIGHT, Theme.surface, Theme.RADIUS)
        setting.options.forEachIndexed { i, option ->
            val oy = top + i * OPTION_HEIGHT
            if (i != setting.options.lastIndex) graphics.fill(lx + 10, oy + OPTION_HEIGHT, lr - 10, oy + OPTION_HEIGHT + 1, Theme.DARK_GRAY)
            if (ux >= lx && ux < lr && uy >= oy && uy < oy + OPTION_HEIGHT) {
                graphics.roundedOutline(lx, oy, lr, oy + OPTION_HEIGHT + 1, Theme.accent, 1.5f, Theme.RADIUS)
            }
            graphics.textCentered(option.label, lx, oy, lr, oy + OPTION_HEIGHT, if (option == setting.value) Theme.accentBright else Theme.WHITE)
        }
    }

    private fun drawColor(graphics: GuiGraphicsExtractor, setting: ColorSetting, x: Int, y: Int, right: Int, ux: Double, uy: Double) {
        val color = setting.value
        graphics.textMiddle(setting.name, x + Theme.PADDING, y, y + Theme.ROW_HEIGHT)
        val swatchY = y + (Theme.ROW_HEIGHT - 14) / 2
        graphics.roundedRectOutlined(right - 22, swatchY, right, swatchY + 14, color.rgba, Theme.darker(color.rgba or ALPHA, 0.7f), 1.5f, Theme.RADIUS)
        if (setting !in expandedColors) return

        val l = layoutPicker(setting, x, y)
        val pure = Color(color.hue, 1f, 1f).rgba
        val corners = Corners(2f)
        graphics.roundedGradient(l.sbX0, l.top, l.sbX1, l.bottom, Theme.WHITE, pure, pure, Theme.WHITE, corners)
        graphics.roundedGradient(l.sbX0, l.top, l.sbX1, l.bottom, 0, 0, BLACK, BLACK, corners)
        graphics.circle((l.sbX0 + color.saturation * (l.sbX1 - l.sbX0)).toInt(), (l.top + (1f - color.brightness) * (l.bottom - l.top)).toInt(), 4f, Theme.WHITE)

        // Hue bar, drawn as six gradient segments
        val segment = (l.bottom - l.top) / 6f
        for (i in 0 until 6) {
            val from = Color(i / 6f, 1f, 1f).rgba
            val to = Color((i + 1) / 6f, 1f, 1f).rgba
            graphics.fillGradient(l.hueX0, (l.top + i * segment).toInt(), l.hueX0 + BAR_WIDTH, (l.top + (i + 1) * segment).toInt(), from, to)
        }
        drawMarker(graphics, l.hueX0, l.top, l.bottom, color.hue)

        if (setting.allowAlpha) {
            graphics.roundedGradient(l.alphaX0, l.top, l.alphaX0 + BAR_WIDTH, l.bottom, 0, 0, color.rgba or ALPHA, color.rgba or ALPHA, corners)
            drawMarker(graphics, l.alphaX0, l.top, l.bottom, color.alphaFloat)
        }

        val hexHovered = ux >= l.hexX0 && ux < l.hexX0 + HEX_WIDTH && uy >= l.hexY && uy < l.hexY + 16
        graphics.outlinedBox(l.hexX0, l.hexY, l.hexX0 + HEX_WIDTH, l.hexY + 16, if (hexHovered && dragging == null) 0.6f else 0f)
        if (setting === editing) {
            editBox?.setX(l.hexX0 + 4)
            editBox?.setY(l.hexY + 4)
        } else {
            graphics.textCentered(setting.hex, l.hexX0, l.hexY, l.hexX0 + HEX_WIDTH, l.hexY + 16)
        }
    }

    private fun drawMarker(graphics: GuiGraphicsExtractor, barX: Int, top: Int, bottom: Int, progress: Float) {
        val my = (top + progress * (bottom - top)).toInt()
        graphics.roundedRect(barX - 1, my - 2, barX + BAR_WIDTH + 1, my + 2, Theme.WHITE, 2f)
    }

    /** Positions of the parts of an expanded color picker. */
    private class PickerLayout(val sbX0: Int, val sbX1: Int, val hueX0: Int, val alphaX0: Int, val top: Int, val bottom: Int, val hexX0: Int, val hexY: Int)

    private fun layoutPicker(setting: ColorSetting, x: Int, y: Int): PickerLayout {
        val x0 = x + Theme.PADDING
        val bars = if (setting.allowAlpha) 2 else 1
        val sbX1 = x0 + Theme.INNER_WIDTH - (BAR_WIDTH + GAP) * bars
        val top = y + Theme.ROW_HEIGHT + GAP
        val bottom = top + PICKER_HEIGHT
        val hueX0 = sbX1 + GAP
        return PickerLayout(x0, sbX1, hueX0, hueX0 + BAR_WIDTH + GAP, top, bottom, x0, bottom + GAP)
    }

    private fun drawSearch(graphics: GuiGraphicsExtractor, ux: Double, uy: Double, a: Float) {
        val sx = (uiWidth - SEARCH_WIDTH) / 2
        val sy = uiHeight - SEARCH_BOTTOM_MARGIN
        graphics.outlinedBox(sx, sy, sx + SEARCH_WIDTH, sy + SEARCH_HEIGHT, 0f, radius = 6f)
        if (search.value.isEmpty()) graphics.textCentered("Search...", sx, sy, sx + SEARCH_WIDTH, sy + SEARCH_HEIGHT, Theme.GRAY)
        search.setX(sx + 4)
        search.setY(sy + 6)
        search.setFocused(editBox == null)
        search.extractAt(graphics, ux.toInt(), uy.toInt(), a)
    }

    private val hudButton get() = intArrayOf((uiWidth - SEARCH_WIDTH) / 2, uiHeight - SEARCH_BOTTOM_MARGIN + SEARCH_HEIGHT + 4, SEARCH_WIDTH, 17)

    private fun drawHudButton(graphics: GuiGraphicsExtractor, ux: Double, uy: Double) {
        val (bx, by, bw, bh) = hudButton
        val hovered = dragging == null && ux >= bx && ux < bx + bw && uy >= by && uy < by + bh
        graphics.outlinedBox(bx, by, bx + bw, by + bh, if (hovered) 1f else 0f)
        graphics.textCentered("Edit HUD Layout", bx, by, bx + bw, by + bh)
    }

    private fun drawTooltip(graphics: GuiGraphicsExtractor, text: String, rowRight: Int, rowY: Int) {
        val lines = font.split(Component.literal(text), 200)
        val boxWidth = (lines.maxOfOrNull { font.width(it) } ?: 0) + 16
        val boxHeight = lines.size * font.lineHeight + 16
        val bx = (rowRight + 10).coerceIn(0, (uiWidth - boxWidth).coerceAtLeast(0))
        val by = rowY.coerceIn(0, (uiHeight - boxHeight).coerceAtLeast(0))
        graphics.roundedRectOutlined(bx, by, bx + boxWidth, by + boxHeight, Theme.surface, Theme.accentBright, 1.5f, Theme.RADIUS)
        lines.forEachIndexed { i, line -> graphics.text(font, line, bx + 8, by + 8 + i * font.lineHeight, Theme.WHITE, false) }
    }

    // ---- Input ----

    private fun MouseButtonEvent.toUi() = MouseButtonEvent(x() / scale, y() / scale, buttonInfo())

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        val ui = event.toUi()
        val ux = ui.x()
        val uy = ui.y()
        val left = event.button() == InputConstants.MOUSE_BUTTON_LEFT
        val rightClick = event.button() == InputConstants.MOUSE_BUTTON_RIGHT

        editBox?.let { box ->
            if (box.isMouseOver(ux, uy)) return box.mouseClicked(ui, doubleClick)
            closeEditBox()
        }

        val (bx, by, bw, bh) = hudButton
        if (left && ux >= bx && ux < bx + bw && uy >= by && uy < by + bh) {
            minecraft.gui.setScreen(HudEditorScreen(this))
            return true
        }

        val panel = panelAt(ux, uy) ?: return super.mouseClicked(event, doubleClick)
        panels.remove(panel)
        panels.add(panel)
        val state = panel.state
        val x = panel.x

        // Header: drag to move, right click to collapse
        if (uy >= state.y && uy < panel.contentTop) {
            if (rightClick) state.extended = !state.extended
            if (left) {
                val grabX = ux - state.x
                val grabY = uy - state.y
                dragging = { mx, my ->
                    state.x = (mx - grabX).toInt()
                    state.y = (my - grabY).toInt()
                    clamp(state)
                }
            }
            return true
        }

        val entry = panel.entries.firstOrNull { it.contains(uy) } ?: return super.mouseClicked(event, doubleClick)
        val setting = entry.setting
        if (setting == null) {
            if (left) entry.module.toggle()
            if (rightClick && entry.module.settings.values.any { it.isVisible }) {
                if (!expanded.remove(entry.module)) expanded += entry.module
            }
            return true
        }
        clickSetting(setting, x, entry.y, ux, uy, left, rightClick)
        return true
    }

    private fun clickSetting(setting: Setting<*>, x: Int, y: Int, ux: Double, uy: Double, left: Boolean, rightClick: Boolean) {
        val right = x + Theme.ROW_WIDTH - Theme.PADDING
        when (setting) {
            is BooleanSetting -> if (left) setting.value = !setting.value
            is NumberSetting<*> -> if (left && uy >= y + 16) {
                val x0 = x + Theme.PADDING
                draggedSlider = setting
                dragging = { mx, _ -> setting.percent = ((mx - x0) / (right - x0)).toFloat() }
                dragging?.invoke(ux, uy)
            }
            is SelectorSetting<*> -> {
                val optionsTop = y + Theme.ROW_HEIGHT + 1
                if (setting === openSelector && uy >= optionsTop) {
                    val index = ((uy - optionsTop) / OPTION_HEIGHT).toInt()
                    if (left && index in setting.options.indices) {
                        setting.cycle(index - setting.options.indexOf(setting.value))
                        openSelector = null
                    }
                } else if (rightClick) {
                    setting.cycle()
                } else if (left) {
                    openSelector = if (openSelector === setting) null else setting
                }
            }
            is StringSetting -> if (left && uy >= y + 17) {
                openEditBox(setting, x + Theme.PADDING + 4, y + 23, right - x - Theme.PADDING - 8, setting.length, setting.value, centered = false) {
                    setting.value = it
                }
            }
            is ColorSetting -> clickColor(setting, x, y, ux, uy, left)
            is ActionSetting -> if (left) setting.value.invoke()
            is HudSetting -> if (left) {
                val moveX = right - font.width(MOVE_LABEL) - Theme.PADDING * 2
                if (ux >= moveX) minecraft.gui.setScreen(HudEditorScreen(this))
                else if (setting.toggleable && ux >= moveX - Theme.PADDING - Theme.SWITCH_WIDTH) setting.hud.enabled = !setting.hud.enabled
            }
        }
    }

    private fun clickColor(setting: ColorSetting, x: Int, y: Int, ux: Double, uy: Double, left: Boolean) {
        if (uy < y + Theme.ROW_HEIGHT) {
            if (!expandedColors.remove(setting)) expandedColors += setting
            return
        }
        if (!left) return
        val l = layoutPicker(setting, x, y)
        fun fraction(v: Double, from: Int, to: Int) = ((v - from) / (to - from)).toFloat().coerceIn(0f, 1f)
        val drag: ((Double, Double) -> Unit)? = when {
            uy >= l.hexY -> {
                if (ux >= l.hexX0 && ux < l.hexX0 + HEX_WIDTH) {
                    openEditBox(setting, l.hexX0 + 4, l.hexY + 4, HEX_WIDTH - 8, if (setting.allowAlpha) 8 else 6, setting.hex, centered = true) {
                        setting.hex = it
                    }
                }
                null
            }
            uy < l.top || uy >= l.bottom -> null
            ux >= l.sbX0 && ux < l.sbX1 -> { mx, my ->
                val c = setting.value
                setting.value = Color(c.hue, fraction(mx, l.sbX0, l.sbX1), 1f - fraction(my, l.top, l.bottom), c.alphaFloat)
            }
            ux >= l.hueX0 && ux < l.hueX0 + BAR_WIDTH -> { _, my ->
                val c = setting.value
                setting.value = Color(fraction(my, l.top, l.bottom), c.saturation, c.brightness, c.alphaFloat)
            }
            setting.allowAlpha && ux >= l.alphaX0 && ux < l.alphaX0 + BAR_WIDTH -> { _, my ->
                val c = setting.value
                setting.value = Color(c.red, c.green, c.blue, fraction(my, l.top, l.bottom))
            }
            else -> null
        }
        if (drag != null) {
            dragging = drag
            drag(ux, uy)
        }
    }

    override fun mouseDragged(event: MouseButtonEvent, dx: Double, dy: Double): Boolean {
        val drag = dragging ?: return super.mouseDragged(event, dx, dy)
        drag(event.x() / scale, event.y() / scale)
        return true
    }

    override fun mouseReleased(event: MouseButtonEvent): Boolean {
        dragging = null
        draggedSlider = null
        return super.mouseReleased(event)
    }

    override fun mouseScrolled(x: Double, y: Double, scrollX: Double, scrollY: Double): Boolean {
        val panel = panelAt(x / scale, y / scale) ?: return true
        if (panel.state.extended) panel.scroll -= (scrollY * SCROLL_STEP).toInt()
        return true
    }

    override fun keyPressed(event: KeyEvent): Boolean {
        val box = editBox
        if (box != null) {
            if (event.isEscape() || event.isConfirmation()) closeEditBox() else box.keyPressed(event)
            return true
        }
        if (event.isEscape()) return super.keyPressed(event)
        return search.keyPressed(event) || super.keyPressed(event)
    }

    override fun charTyped(event: CharacterEvent): Boolean {
        val box = editBox ?: search
        if (box === search) panels.forEach { it.scroll = 0 }
        return box.charTyped(event)
    }

    private fun openEditBox(
        setting: Setting<*>, x: Int, y: Int, w: Int, maxLength: Int, value: String, centered: Boolean, onChange: (String) -> Unit,
    ) {
        closeEditBox()
        editing = setting
        editBox = EditBox(font, x, y, w, 9, Component.literal(setting.name)).apply {
            setBordered(false)
            setCentered(centered)
            setTextShadow(false)
            setTextColor(Theme.WHITE)
            setMaxLength(maxLength)
            setValue(value)
            setResponder(onChange)
            setFocused(true)
        }
    }

    /** [text] without formatting codes applied, cut to fit in [width]. */
    private fun literalClipped(text: String, width: Int): FormattedCharSequence {
        var end = text.length
        while (end > 0 && font.width(FormattedCharSequence.forward(text.substring(0, end), Style.EMPTY)) > width) end--
        return FormattedCharSequence.forward(text.substring(0, end), Style.EMPTY)
    }

    private fun closeEditBox() {
        editBox = null
        editing = null
    }

    /**
     * Gives a panel that has never been placed a spot: the first is centred, and each one after goes to the right
     * of the one before, or to its left if there's no room. Then keeps it on screen.
     */
    private fun place(panel: Panel) {
        val state = panel.state
        if (state.x < 0) {
            val previous = Category.entries.getOrNull(panel.category.ordinal - 1)?.let { panelStates.getValue(it) }
            if (previous == null || previous.x < 0) {
                state.x = (uiWidth - Theme.ROW_WIDTH) / 2
            } else {
                val rightOf = previous.x + Theme.ROW_WIDTH + PANEL_GAP
                state.x = if (rightOf + Theme.ROW_WIDTH <= uiWidth) rightOf else previous.x - Theme.ROW_WIDTH - PANEL_GAP
                state.y = previous.y
            }
        }
        clamp(state)
    }

    private fun clamp(state: PanelState) {
        state.x = state.x.coerceIn(0, (uiWidth - Theme.ROW_WIDTH).coerceAtLeast(0))
        state.y = state.y.coerceIn(0, (uiHeight - Theme.ROW_HEIGHT).coerceAtLeast(0))
    }

    private operator fun IntArray.component4() = this[3]

    private companion object {
        const val OPTION_HEIGHT = 16
        const val GAP = 3
        const val BAR_WIDTH = 10
        const val PICKER_HEIGHT = 112
        const val HEX_WIDTH = 60
        const val COLOR_PICKER_HEIGHT = GAP + PICKER_HEIGHT + GAP + 16 + 2
        const val SEARCH_WIDTH = 120
        const val SEARCH_HEIGHT = 20
        const val SEARCH_BOTTOM_MARGIN = 45
        const val SCROLL_STEP = 16
        const val TOOLTIP_DELAY_MS = 600
        const val MOVE_LABEL = "Move"
        const val ALPHA = 0xFF shl 24
        const val BLACK = 0xFF000000.toInt()

        const val PANEL_GAP = 10

        /** Where a panel is and whether it's open, kept between opens and saved to gui.json. x is -1 until placed. */
        class PanelState(var x: Int = -1, var y: Int = 10, var extended: Boolean = true)

        val panelStates: Map<Category, PanelState> = Category.entries.associateWith { PanelState() }

        private val stateFile get() = ModConfig.file("gui.json")

        /** gui.json: `{"panels": {"GENERAL": {"x", "y", "extended"}, ...}}`. Older files had one panel's x, y, extended at the top. */
        init {
            runCatching {
                val file = stateFile
                if (file.isFile) {
                    val json = JsonParser.parseString(file.readText()).asJsonObject
                    val saved = json.getAsJsonObject("panels")
                    if (saved == null) {
                        read(panelStates.getValue(Category.GENERAL), json)
                    } else {
                        for ((category, state) in panelStates) saved.getAsJsonObject(category.name)?.let { read(state, it) }
                    }
                }
            }.onFailure { BirdAddon.logger.error("Failed to read gui.json", it) }
        }

        private fun read(state: PanelState, json: JsonObject) {
            state.x = json.get("x")?.asInt ?: state.x
            state.y = json.get("y")?.asInt ?: state.y
            state.extended = json.get("extended")?.asBoolean ?: state.extended
        }

        fun saveState() {
            val saved = JsonObject()
            for ((category, state) in panelStates) {
                saved.add(category.name, JsonObject().apply {
                    addProperty("x", state.x)
                    addProperty("y", state.y)
                    addProperty("extended", state.extended)
                })
            }
            ModConfig.writeAtomically(stateFile, JsonObject().apply { add("panels", saved) }.toString())
        }
    }
}
