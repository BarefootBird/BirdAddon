package com.barefootbird.birdaddon.core.gui

import com.barefootbird.birdaddon.compat.CompatScreen
import com.barefootbird.birdaddon.core.ModuleManager
import com.barefootbird.birdaddon.core.hud.HudElement
import com.barefootbird.birdaddon.core.hud.HudSetting
import com.barefootbird.birdaddon.core.render.roundedOutline
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import kotlin.math.sign

/**
 * Lets the player drag and resize HUD elements. Elements snap to screen edges and to each other;
 * hold Shift to place freely.
 */
class HudEditorScreen(private val parent: Screen?) : CompatScreen(Component.literal("BirdAddon HUD Editor")) {

    private var dragging: HudSetting? = null
    private var grabX = 0
    private var grabY = 0
    private var guides: Pair<Int?, Int?>? = null
    private var mouseX = 0.0
    private var mouseY = 0.0

    private val visible get() = ModuleManager.huds.filter { it.isEnabled }

    override fun isPauseScreen() = false

    override fun extractBackdrop(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, a: Float) {
        graphics.fill(0, 0, width, height, 0x40000000)
    }

    override fun extract(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, a: Float) {
        super.extract(graphics, mouseX, mouseY, a)
        val huds = visible
        val hovered = dragging ?: hoveredAt(mouseX.toDouble(), mouseY.toDouble())

        for (setting in huds) {
            setting.drawExample(graphics)
            val hud = setting.hud
            graphics.roundedOutline(hud.x - 1, hud.y - 1, hud.x + hud.scaledWidth + 1, hud.y + hud.scaledHeight + 1, Theme.WHITE, if (setting === hovered) 1.5f else 1f, 3f)
        }

        guides?.let { (lineX, lineY) ->
            lineX?.coerceAtMost(width - 1)?.let { graphics.fill(it, 0, it + 1, height, GUIDE_COLOR) }
            lineY?.coerceAtMost(height - 1)?.let { graphics.fill(0, it, width, it + 1, GUIDE_COLOR) }
        }

        if (hovered != null) drawLabel(graphics, hovered)

        if (huds.isEmpty()) graphics.centeredText(font, "No HUD elements are enabled", width / 2, height / 2 - 4, Theme.GRAY)
        graphics.centeredText(
            font, "Drag to move · Scroll or +/- to resize · Arrows to nudge · Shift: no snapping · R: reset · Esc: done",
            width / 2, height - 12, Theme.GRAY
        )
    }

    private fun drawLabel(graphics: GuiGraphicsExtractor, setting: HudSetting) {
        val hud = setting.hud
        val lines = font.split(Component.literal(setting.description), LABEL_WIDTH)
        val roomRight = hud.x + hud.scaledWidth + LABEL_GAP + LABEL_WIDTH <= width
        val x = if (roomRight) hud.x + hud.scaledWidth + LABEL_GAP else (hud.x - LABEL_GAP - LABEL_WIDTH).coerceAtLeast(0)
        graphics.text(font, setting.name, x, hud.y, Theme.WHITE, true)
        lines.forEachIndexed { i, line -> graphics.text(font, line, x, hud.y + (i + 1) * (font.lineHeight + 1), Theme.GRAY, true) }
    }

    /** The topmost visible element under the mouse. Elements drawn later are on top. */
    private fun hoveredAt(x: Double, y: Double): HudSetting? = visible.lastOrNull { it.hud.contains(x, y) }

    override fun mouseMoved(x: Double, y: Double) {
        mouseX = x
        mouseY = y
    }

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        val setting = hoveredAt(event.x(), event.y()) ?: return super.mouseClicked(event, doubleClick)
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return true
        dragging = setting
        grabX = event.x().toInt() - setting.hud.x
        grabY = event.y().toInt() - setting.hud.y
        return true
    }

    override fun mouseDragged(event: MouseButtonEvent, dx: Double, dy: Double): Boolean {
        val hud = dragging?.hud ?: return super.mouseDragged(event, dx, dy)
        hud.x = event.x().toInt() - grabX
        hud.y = event.y().toInt() - grabY
        guides = if (event.hasShiftDown()) null else hud.snap(visible.map { it.hud })
        return true
    }

    override fun mouseReleased(event: MouseButtonEvent): Boolean {
        dragging = null
        guides = null
        return super.mouseReleased(event)
    }

    override fun mouseScrolled(x: Double, y: Double, scrollX: Double, scrollY: Double): Boolean {
        val hud = hoveredAt(x, y)?.hud ?: return false
        resize(hud, scrollY.sign.toFloat() * SCALE_STEP)
        return true
    }

    override fun keyPressed(event: KeyEvent): Boolean {
        val hud = hoveredAt(mouseX, mouseY)?.hud ?: return super.keyPressed(event)
        when (event.key()) {
            InputConstants.KEY_EQUALS, InputConstants.KEY_ADD -> resize(hud, SCALE_STEP)
            InputConstants.KEY_MINUS -> resize(hud, -SCALE_STEP)
            InputConstants.KEY_RIGHT -> hud.x += NUDGE
            InputConstants.KEY_LEFT -> hud.x -= NUDGE
            InputConstants.KEY_UP -> hud.y -= NUDGE
            InputConstants.KEY_DOWN -> hud.y += NUDGE
            InputConstants.KEY_R -> hud.reset()
            else -> return super.keyPressed(event)
        }
        return true
    }

    private fun resize(hud: HudElement, amount: Float) {
        hud.scale = (hud.scale + amount).coerceIn(HudElement.MIN_SCALE, HudElement.MAX_SCALE)
    }

    override fun onClose() {
        ModuleManager.save()
        minecraft.gui.setScreen(parent)
    }

    private companion object {
        const val SCALE_STEP = 0.1f
        const val NUDGE = 1
        const val LABEL_GAP = 8
        const val LABEL_WIDTH = 150
        const val GUIDE_COLOR = 0xFF55FFFF.toInt()
    }
}
