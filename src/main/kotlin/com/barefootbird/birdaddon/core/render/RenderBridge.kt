package com.barefootbird.birdaddon.core.render

import com.barefootbird.birdaddon.core.Color
import com.barefootbird.birdaddon.core.events.RenderExtractEvent
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import com.odtheking.odin.events.RenderExtractEvent as OdinRenderExtractEvent
import com.odtheking.odin.utils.render.drawLine as odinDrawLine
import com.odtheking.odin.utils.render.drawStyledBox as odinDrawStyledBox
import com.odtheking.odin.utils.render.drawText as odinDrawText

// Temporary: forwards our RenderExtractEvent to Odin's world render helpers until we have our own.

typealias BoxStyle = com.odtheking.odin.utils.render.BoxStyle

private val RenderExtractEvent.odin get() = OdinRenderExtractEvent(context)

fun RenderExtractEvent.drawStyledBox(aabb: AABB, color: Color, style: BoxStyle = BoxStyle.FILLED, depth: Boolean = true) =
    odin.odinDrawStyledBox(aabb, color, style, depth)

fun RenderExtractEvent.drawLine(points: Collection<Vec3>, color: Color, depth: Boolean, thickness: Float = 3f) =
    odin.odinDrawLine(points, color, depth, thickness)

fun RenderExtractEvent.drawLine(points: Collection<Vec3>, color1: Color, color2: Color, depth: Boolean, thickness: Float = 3f) =
    odin.odinDrawLine(points, color1, color2, depth, thickness)

fun RenderExtractEvent.drawText(text: String, pos: Vec3, scale: Float, depth: Boolean) =
    odin.odinDrawText(text, pos, scale, depth)
