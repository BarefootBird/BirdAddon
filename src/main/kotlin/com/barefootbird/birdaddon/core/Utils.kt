package com.barefootbird.birdaddon.core

import com.barefootbird.birdaddon.BirdAddon
import net.minecraft.world.entity.Entity
import net.minecraft.world.phys.AABB
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor

/** Removes Minecraft formatting codes (§x). */
val String?.noControlCodes: String
    get() {
        val s = this ?: return ""
        if (s.indexOf('§') == -1) return s
        val out = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            if (s[i] == '§') i += 2 else out.append(s[i++])
        }
        return out.toString()
    }

private val POW10 = LongArray(10) { var p = 1L; repeat(it) { p *= 10 }; p }

/** Formats a number with exactly [decimals] decimal places, rounding half up. */
fun Number.toFixed(decimals: Int = 2): String {
    if ((this is Float || this is Double) && decimals in 0..9) {
        val value = toDouble()
        val scaled = value * POW10[decimals]
        if (java.lang.Double.doubleToRawLongBits(value) >= 0L && scaled < 1e9) {
            val floor = floor(scaled)
            val frac = scaled - floor
            if (abs(frac - 0.5) > 1e-6) {
                val n = (if (frac > 0.5) floor + 1 else floor).toLong()
                if (decimals == 0) return n.toString()
                val fraction = (n % POW10[decimals]).toString()
                return buildString(12) {
                    append(n / POW10[decimals]).append('.')
                    repeat(decimals - fraction.length) { append('0') }
                    append(fraction)
                }
            }
        }
    }
    return "%.${decimals}f".format(Locale.US, this)
}

fun setClipboardContent(string: String) {
    try {
        mc.keyboardHandler.clipboard = string.ifEmpty { " " }
    } catch (e: Exception) {
        BirdAddon.logger.error("Failed to set clipboard content", e)
    }
}

/** The entity's bounding box at its interpolated render position. */
val Entity.renderBoundingBox: AABB
    get() {
        val t = mc.deltaTracker.getGameTimeDeltaPartialTick(true)
        return boundingBox.move((x - xo) * (t - 1), (y - yo) * (t - 1), (z - zo) * (t - 1))
    }

fun logError(throwable: Throwable, context: Any) {
    val message = "Caught an ${throwable::class.simpleName ?: "error"} at ${context::class.simpleName}"
    BirdAddon.logger.error(message, throwable)
    modMessage("§c$message. Check the log for details.")
}
