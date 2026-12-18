package com.barefootbird.birdaddon.core.gui

import com.barefootbird.birdaddon.core.Color
import com.barefootbird.birdaddon.core.mc
import com.barefootbird.birdaddon.core.render.Corners
import com.barefootbird.birdaddon.core.render.circle
import com.barefootbird.birdaddon.core.render.roundedRect
import com.barefootbird.birdaddon.core.render.roundedRectClipped
import com.barefootbird.birdaddon.core.render.roundedRectOutlined
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.navigation.ScreenRectangle
import net.minecraft.util.ARGB
import org.joml.Vector2f
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** Sizes, colors and widgets for BirdAddon's screens, modelled on Odin's click GUI. */
internal object Theme {
    const val ROW_WIDTH = 160
    const val ROW_HEIGHT = 21
    const val PADDING = 6
    const val INNER_WIDTH = ROW_WIDTH - PADDING * 2
    const val RADIUS = 5f
    const val CAP = 5

    /** The GUI scale screens are drawn at, whatever the video setting says. */
    const val GUI_SCALE = 2f

    val background = Color(26, 26, 26).rgba
    val surface = Color(38, 38, 38).rgba
    val accentColor = Color(50, 150, 220)
    val accent = accentColor.rgba
    val accentBright = Color(accentColor.hue, 1f, 1f).rgba
    val shadow = Color(0, 0, 0, 0.4f).rgba
    const val WHITE = 0xFFFFFFFF.toInt()
    const val GRAY = 0xFFAAAAAA.toInt()
    const val DARK_GRAY = 0xFF555555.toInt()

    const val SWITCH_WIDTH = 24
    const val SWITCH_HEIGHT = 16
    private val SWITCH_CORNERS = Corners(9f)

    fun blend(from: Int, to: Int, progress: Float): Int = if (progress <= 0f) from else if (progress >= 1f) to else ARGB.srgbLerp(progress, from, to)

    fun brighter(color: Int, factor: Float): Int {
        val c = Color(color)
        return Color(c.hue, c.saturation, (c.brightness * factor).coerceAtMost(1f), c.alphaFloat).rgba
    }

    fun darker(color: Int, factor: Float): Int {
        val c = Color(color)
        return Color(c.hue, c.saturation, c.brightness * factor, c.alphaFloat).rgba
    }

    /** [color] lightened by [hover] (0..1), for hover feedback. */
    fun hoverTint(color: Int, hover: Float, factor: Float = 1.3f): Int = blend(color, brighter(color, factor), hover)

    /**
     * Like [GuiGraphicsExtractor.enableScissor], but rounds outwards. Vanilla rounds the position and size
     * down separately, which cuts up to a pixel off the right and bottom when drawing at a non-integer scale.
     */
    fun GuiGraphicsExtractor.enableScissorOutward(x0: Int, y0: Int, x1: Int, y1: Int) {
        val topLeft = pose().transformPosition(x0.toFloat(), y0.toFloat(), Vector2f())
        val bottomRight = pose().transformPosition(x1.toFloat(), y1.toFloat(), Vector2f())
        val left = floor(topLeft.x).toInt()
        val top = floor(topLeft.y).toInt()
        scissorStack.push(ScreenRectangle(left, top, ceil(bottomRight.x).toInt() - left, ceil(bottomRight.y).toInt() - top))
    }

    fun GuiGraphicsExtractor.textMiddle(value: String, x: Int, top: Int, bottom: Int, color: Int = WHITE) =
        text(mc.font, value, x, top + (bottom - top - 8) / 2, color, false)

    fun GuiGraphicsExtractor.textCentered(value: String, left: Int, top: Int, right: Int, bottom: Int, color: Int = WHITE) =
        textMiddle(value, left + (right - left - mc.font.width(value)) / 2, top, bottom, color)

    /** Surface-filled box with the accent outline, used by buttons, pills and text boxes. */
    fun GuiGraphicsExtractor.outlinedBox(x0: Int, y0: Int, x1: Int, y1: Int, hover: Float, radius: Float = RADIUS, width: Float = 1f) =
        roundedRectOutlined(x0, y0, x1, y1, hoverTint(surface, hover), accent, width, Corners(radius))

    /** On/off switch. [progress] goes from 0 (off) to 1 (on). */
    fun GuiGraphicsExtractor.switch(x: Int, y: Int, progress: Float, hover: Float) {
        roundedRectOutlined(x, y, x + SWITCH_WIDTH, y + SWITCH_HEIGHT, hoverTint(surface, hover), accent, 1.5f, SWITCH_CORNERS)
        if (progress > 0f) {
            val fillRight = x + (SWITCH_WIDTH * progress).roundToInt()
            roundedRectClipped(x, y, x + SWITCH_WIDTH, y + SWITCH_HEIGHT, x, y, fillRight, y + SWITCH_HEIGHT, hoverTint(accent, hover), SWITCH_CORNERS)
        }
        val knobX = x + SWITCH_HEIGHT / 2 + ((SWITCH_WIDTH - SWITCH_HEIGHT) * progress).roundToInt()
        circle(knobX, y + SWITCH_HEIGHT / 2, (SWITCH_HEIGHT / 2 - 4).toFloat(), WHITE)
    }

    /** Slider track with a knob. [percent] goes from 0 to 1. */
    fun GuiGraphicsExtractor.slider(x0: Int, y: Int, x1: Int, percent: Float, active: Boolean) {
        val top = y + 2
        roundedRect(x0, top, x1, top + 6, surface, 3f)
        val filled = ((x1 - x0) * percent.coerceIn(0f, 1f)).roundToInt()
        if (filled > 0) roundedRectClipped(x0, top, x1, top + 6, x0, top, x0 + filled, top + 6, accent, Corners(3f))
        circle(x0 + filled, top + 3, if (active) 5.5f else 4f, WHITE)
    }
}

/** A value that eases towards 0 or 1 over time, for hover and toggle animations. */
internal class Anim(private val durationMs: Float = 200f, initial: Boolean = false) {
    private var value = if (initial) 1f else 0f
    private var last = System.nanoTime()

    /** Steps towards [target] and returns the eased value. */
    fun update(target: Boolean): Float {
        val now = System.nanoTime()
        val step = (now - last) / 1_000_000f / durationMs
        last = now
        value = if (target) (value + step).coerceAtMost(1f) else (value - step).coerceAtLeast(0f)
        return value * value * (3 - 2 * value)
    }
}
