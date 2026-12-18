package com.barefootbird.birdaddon.core

import net.minecraft.network.chat.TextColor
import net.minecraft.util.CommonColors
import java.awt.Color.HSBtoRGB
import java.awt.Color.RGBtoHSB

/**
 * An ARGB color. Colors made from hue/saturation/brightness remember those values, so a hue isn't lost
 * when saturation or brightness drops to zero (which matters for the color picker).
 */
class Color private constructor(@JvmField val rgba: Int, @Volatile private var hsb: FloatArray?) {

    constructor(hue: Float, saturation: Float, brightness: Float, alpha: Float = 1f) :
        this((HSBtoRGB(hue, saturation, brightness) and 0xFFFFFF) or alphaBits(alpha), floatArrayOf(hue, saturation, brightness))

    constructor(r: Int, g: Int, b: Int, alpha: Float = 1f) :
        this(alphaBits(alpha) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF), null)

    constructor(rgba: Int) : this(rgba, null)

    /** From "RRGGBBAA". */
    constructor(hex: String) : this(hex.substring(0, 8).toLong(16).toInt().let { (it ushr 8) or (it shl 24) }, null)

    private fun hsb(): FloatArray = hsb ?: RGBtoHSB(red, green, blue, null).also { hsb = it }

    val hue: Float get() = hsb()[0]
    val saturation: Float get() = hsb()[1]
    val brightness: Float get() = hsb()[2]

    val red: Int get() = rgba shr 16 and 0xFF
    val green: Int get() = rgba shr 8 and 0xFF
    val blue: Int get() = rgba and 0xFF
    val alpha: Int get() = rgba ushr 24
    val alphaFloat: Float get() = alpha / 255f

    /** "RRGGBBAA", or "RRGGBB" without alpha. */
    @OptIn(ExperimentalStdlibApi::class)
    fun hex(includeAlpha: Boolean = true): String =
        if (includeAlpha) ((rgba shl 8) or alpha).toHexString(HexFormat.UpperCase)
        else rgba.toHexString(HexFormat.UpperCase).substring(2)

    override fun toString(): String = "Color(red=$red, green=$green, blue=$blue, alpha=$alpha)"
    override fun hashCode(): Int = rgba
    override fun equals(other: Any?): Boolean = other is Color && other.rgba == rgba

    private companion object {
        fun alphaBits(alpha: Float): Int = (alpha.coerceIn(0f, 1f) * 255f).toInt() shl 24
    }
}

object Colors {
    @JvmField val MINECRAFT_DARK_BLUE = textColor(TextColor.DARK_BLUE)
    @JvmField val MINECRAFT_DARK_GREEN = textColor(TextColor.DARK_GREEN)
    @JvmField val MINECRAFT_DARK_AQUA = textColor(TextColor.DARK_AQUA)
    @JvmField val MINECRAFT_DARK_RED = textColor(TextColor.DARK_RED)
    @JvmField val MINECRAFT_DARK_PURPLE = textColor(TextColor.DARK_PURPLE)
    @JvmField val MINECRAFT_GOLD = textColor(TextColor.GOLD)
    @JvmField val MINECRAFT_GRAY = textColor(TextColor.GRAY)
    @JvmField val MINECRAFT_DARK_GRAY = textColor(TextColor.DARK_GRAY)
    @JvmField val MINECRAFT_BLUE = textColor(TextColor.BLUE)
    @JvmField val MINECRAFT_GREEN = textColor(TextColor.GREEN)
    @JvmField val MINECRAFT_AQUA = textColor(TextColor.AQUA)
    @JvmField val MINECRAFT_RED = textColor(TextColor.RED)
    @JvmField val MINECRAFT_LIGHT_PURPLE = textColor(TextColor.LIGHT_PURPLE)
    @JvmField val MINECRAFT_YELLOW = textColor(TextColor.YELLOW)
    @JvmField val WHITE = Color(CommonColors.WHITE)
    @JvmField val BLACK = Color(CommonColors.BLACK)

    private fun textColor(color: TextColor) = Color(color.value or (0xFF shl 24))
}
