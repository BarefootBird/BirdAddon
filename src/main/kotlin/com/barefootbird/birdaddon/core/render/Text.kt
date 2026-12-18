package com.barefootbird.birdaddon.core.render

import com.barefootbird.birdaddon.core.Color
import com.barefootbird.birdaddon.core.Colors
import com.barefootbird.birdaddon.core.mc
import net.minecraft.client.gui.GuiGraphicsExtractor

fun GuiGraphicsExtractor.text(text: String, x: Int, y: Int, color: Color = Colors.WHITE, shadow: Boolean = true) {
    text(mc.font, text, x, y, color.rgba, shadow)
}

/** Draws [text] and returns its width and height. */
fun GuiGraphicsExtractor.textDim(text: String, x: Int, y: Int, color: Color = Colors.WHITE, shadow: Boolean = true): Pair<Int, Int> {
    text(text, x, y, color, shadow)
    return mc.font.width(text) to mc.font.lineHeight
}
