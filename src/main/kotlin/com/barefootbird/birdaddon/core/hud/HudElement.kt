package com.barefootbird.birdaddon.core.hud

import com.barefootbird.birdaddon.core.Module
import com.barefootbird.birdaddon.core.mc
import com.barefootbird.birdaddon.core.settings.Setting
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import net.minecraft.client.gui.GuiGraphicsExtractor
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Position, scale and on/off state of a HUD element.
 *
 * The position is stored relative to the free space on screen (0 = left/top edge, 1 = right/bottom edge),
 * so elements stay in place when the window or GUI scale changes.
 */
class HudElement(relX: Float, relY: Float, var scale: Float, var enabled: Boolean = true) {
    private val defaultX = relX
    private val defaultY = relY
    private val defaultScale = scale

    var relX: Float = relX.unit()
        set(value) { field = value.unit() }
    var relY: Float = relY.unit()
        set(value) { field = value.unit() }

    /** Unscaled size, measured from the last time the example was drawn. */
    var width = 0
        private set
    var height = 0
        private set

    val scaledWidth: Int get() = (width * scale).toInt()
    val scaledHeight: Int get() = (height * scale).toInt()

    private val freeWidth get() = (mc.window.guiScaledWidth - scaledWidth).coerceAtLeast(0)
    private val freeHeight get() = (mc.window.guiScaledHeight - scaledHeight).coerceAtLeast(0)

    // Older configs saved absolute x/y. Converted to relative once the element's size is known.
    private var legacy: Pair<Int, Int>? = null

    var x: Int
        get() = legacy?.first?.coerceIn(0, freeWidth) ?: (relX * freeWidth).roundToInt()
        set(value) { relX = value.toFloat() / freeWidth }

    var y: Int
        get() = legacy?.second?.coerceIn(0, freeHeight) ?: (relY * freeHeight).roundToInt()
        set(value) { relY = value.toFloat() / freeHeight }

    fun measure(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        this.width = width
        this.height = height
        legacy?.let { (lx, ly) ->
            legacy = null
            x = lx
            y = ly
        }
    }

    fun contains(mouseX: Double, mouseY: Double): Boolean =
        mouseX >= x && mouseX < x + scaledWidth && mouseY >= y && mouseY < y + scaledHeight

    /**
     * Snaps the element's edges and center to the screen's and other elements' edges and centers when close.
     * Returns the x and y guide lines it snapped to, if any.
     */
    fun snap(others: List<HudElement>): Pair<Int?, Int?> {
        val huds = others.filter { it !== this }
        val lineX = snapAxis(x, scaledWidth, lines(0, mc.window.guiScaledWidth) + huds.flatMap { lines(it.x, it.scaledWidth) }) { x = it }
        val lineY = snapAxis(y, scaledHeight, lines(0, mc.window.guiScaledHeight) + huds.flatMap { lines(it.y, it.scaledHeight) }) { y = it }
        return lineX to lineY
    }

    private inline fun snapAxis(pos: Int, size: Int, targets: List<Int>, set: (Int) -> Unit): Int? {
        val (line, offset) = targets.flatMap { line -> lines(0, size).map { line to it } }
            .minByOrNull { (line, offset) -> abs(pos + offset - line) }
            ?.takeIf { (line, offset) -> abs(pos + offset - line) <= SNAP_RANGE } ?: return null
        set(line - offset)
        return line
    }

    private fun lines(start: Int, size: Int) = listOf(start, start + size / 2, start + size)

    fun reset() {
        legacy = null
        relX = defaultX
        relY = defaultY
        scale = defaultScale
    }

    fun write(): JsonObject = JsonObject().apply {
        val pending = legacy
        if (pending != null) {
            addProperty("x", pending.first)
            addProperty("y", pending.second)
        } else {
            addProperty("relX", relX)
            addProperty("relY", relY)
        }
        addProperty("width", width)
        addProperty("height", height)
        addProperty("scale", scale)
        addProperty("enabled", enabled)
    }

    fun read(element: JsonElement, toggleable: Boolean) {
        if (element !is JsonObject) return
        if (element.has("relX")) {
            legacy = null
            relX = element.get("relX").asFloat
            relY = element.get("relY")?.asFloat ?: relY
        } else if (element.has("x")) {
            legacy = element.get("x").asInt to (element.get("y")?.asInt ?: 0)
        }
        width = element.get("width")?.asInt ?: width
        height = element.get("height")?.asInt ?: height
        scale = element.get("scale")?.asFloat ?: scale
        enabled = !toggleable || (element.get("enabled")?.asBoolean ?: enabled)
    }

    companion object {
        const val MIN_SCALE = 0.5f
        const val MAX_SCALE = 5f
        const val DEFAULT_POS = 0.01f
        const val SNAP_RANGE = 4

        private fun Float.unit(): Float = if (isNaN()) 0f else coerceIn(0f, 1f)
    }
}

/** A HUD element belonging to a [Module]. Created with [Module.HUD] or [Module.TextHUD]. */
class HudSetting(
    name: String,
    hud: HudElement,
    /** Whether the element has its own on/off switch, separate from the module's. */
    val toggleable: Boolean,
    desc: String,
    val module: Module,
    private val example: GuiGraphicsExtractor.() -> Pair<Int, Int>,
    private val render: GuiGraphicsExtractor.() -> Unit,
) : Setting<HudElement>(name, desc) {
    override val default: HudElement = hud
    override var value: HudElement = hud

    val hud: HudElement get() = value
    val isEnabled: Boolean get() = module.enabled && hud.enabled

    fun draw(graphics: GuiGraphicsExtractor) = graphics.drawAtHud(hud) { render() }

    fun drawExample(graphics: GuiGraphicsExtractor) {
        val (width, height) = graphics.drawAtHud(hud) { example() }
        hud.measure(width, height)
    }

    override fun write(): JsonElement = hud.write()
    override fun read(element: JsonElement) = hud.read(element, toggleable)
}

inline fun <T> GuiGraphicsExtractor.drawAtHud(hud: HudElement, content: GuiGraphicsExtractor.() -> T): T {
    pose().pushMatrix()
    pose().translate(hud.x.toFloat(), hud.y.toFloat())
    pose().scale(hud.scale)
    return content().also { pose().popMatrix() }
}
