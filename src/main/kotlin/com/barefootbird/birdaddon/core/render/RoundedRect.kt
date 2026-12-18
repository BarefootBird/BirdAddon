// Adapted from Odin (https://github.com/odtheking/Odin), BSD 3-Clause License.
package com.barefootbird.birdaddon.core.render

import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.VertexConsumer
import com.mojang.renderpearl.api.GpuFormat
import com.mojang.renderpearl.api.pipeline.RenderPipeline
import com.mojang.renderpearl.api.vertex.VertexFormat
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.navigation.ScreenRectangle
import net.minecraft.client.gui.render.TextureSetup
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.client.renderer.state.gui.GuiElementRenderState
import net.minecraft.resources.Identifier
import org.joml.Matrix3x2f
import org.joml.Matrix3x2fc
import org.joml.Vector2f
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Corner radii, clockwise from the top left. */
data class Corners(val topLeft: Float, val topRight: Float, val bottomRight: Float, val bottomLeft: Float) {
    constructor(radius: Float) : this(radius, radius, radius, radius)

    companion object {
        val NONE = Corners(0f)
        fun top(radius: Float) = Corners(radius, radius, 0f, 0f)
        fun bottom(radius: Float) = Corners(0f, 0f, radius, radius)
    }
}

fun GuiGraphicsExtractor.roundedRect(x0: Int, y0: Int, x1: Int, y1: Int, color: Int, corners: Corners = Corners.NONE) =
    RoundedRectRenderer.submit(this, x0.toFloat(), y0.toFloat(), x1.toFloat(), y1.toFloat(), color, color, color, color, corners, 0f)

fun GuiGraphicsExtractor.roundedRect(x0: Int, y0: Int, x1: Int, y1: Int, color: Int, radius: Float) =
    roundedRect(x0, y0, x1, y1, color, Corners(radius))

/** A rounded rectangle with only the part inside the clip rectangle drawn. */
fun GuiGraphicsExtractor.roundedRectClipped(
    x0: Int, y0: Int, x1: Int, y1: Int,
    clipX0: Int, clipY0: Int, clipX1: Int, clipY1: Int,
    color: Int, corners: Corners = Corners.NONE,
) = RoundedRectRenderer.submit(
    this, x0.toFloat(), y0.toFloat(), x1.toFloat(), y1.toFloat(), color, color, color, color, corners, 0f,
    clip = ScreenRectangle(clipX0, clipY0, clipX1 - clipX0, clipY1 - clipY0),
)

fun GuiGraphicsExtractor.roundedShadow(x0: Int, y0: Int, x1: Int, y1: Int, color: Int, blur: Float, corners: Corners = Corners.NONE) {
    if (blur > 0f) RoundedRectRenderer.submitShadow(this, x0.toFloat(), y0.toFloat(), x1.toFloat(), y1.toFloat(), color, corners, blur)
}

fun GuiGraphicsExtractor.roundedOutline(x0: Int, y0: Int, x1: Int, y1: Int, color: Int, width: Float, corners: Corners = Corners.NONE) {
    if (width > 0f) RoundedRectRenderer.submit(this, x0.toFloat(), y0.toFloat(), x1.toFloat(), y1.toFloat(), color, color, color, color, corners, width)
}

fun GuiGraphicsExtractor.roundedOutline(x0: Int, y0: Int, x1: Int, y1: Int, color: Int, width: Float, radius: Float) =
    roundedOutline(x0, y0, x1, y1, color, width, Corners(radius))

fun GuiGraphicsExtractor.roundedRectOutlined(
    x0: Int, y0: Int, x1: Int, y1: Int, fill: Int, outline: Int, width: Float = 1f, corners: Corners = Corners.NONE,
) {
    if (width <= 0f) return roundedRect(x0, y0, x1, y1, fill, corners)
    RoundedRectRenderer.submit(this, x0.toFloat(), y0.toFloat(), x1.toFloat(), y1.toFloat(), fill, fill, fill, fill, corners, -width)
    roundedOutline(x0, y0, x1, y1, outline, width, corners)
}

fun GuiGraphicsExtractor.roundedRectOutlined(x0: Int, y0: Int, x1: Int, y1: Int, fill: Int, outline: Int, width: Float, radius: Float) =
    roundedRectOutlined(x0, y0, x1, y1, fill, outline, width, Corners(radius))

/** A rounded rectangle with a gradient; colors are given clockwise from the top left. */
fun GuiGraphicsExtractor.roundedGradient(
    x0: Int, y0: Int, x1: Int, y1: Int, topLeft: Int, topRight: Int, bottomRight: Int, bottomLeft: Int, corners: Corners = Corners.NONE,
) = RoundedRectRenderer.submit(this, x0.toFloat(), y0.toFloat(), x1.toFloat(), y1.toFloat(), topLeft, topRight, bottomRight, bottomLeft, corners, 0f)

fun GuiGraphicsExtractor.circle(centerX: Int, centerY: Int, radius: Float, color: Int) = RoundedRectRenderer.submit(
    this, centerX - radius, centerY - radius, centerX + radius, centerY + radius, color, color, color, color, Corners(radius), 0f,
)

/** Draws anti-aliased rounded rectangles, outlines and shadows in GUIs with a signed-distance shader. */
object RoundedRectRenderer {
    private const val AA_PADDING = 2f
    private const val HALF_EXTENT_SCALE = 8f
    private const val RADIUS_SCALE = 4f
    private const val MAX_RADIUS = 255f / RADIUS_SCALE
    private const val ALPHA_MASK = 0xFF shl 24

    private val FORMAT: VertexFormat = VertexFormat.builder(0)
        .addAttribute(DefaultVertexFormat.POSITION_SEMANTIC_NAME, GpuFormat.RGB32_FLOAT)
        .addAttribute(DefaultVertexFormat.COLOR_SEMANTIC_NAME, GpuFormat.RGBA8_UNORM)
        .addAttribute(DefaultVertexFormat.UV0_SEMANTIC_NAME, GpuFormat.RG32_FLOAT)
        .addAttribute(DefaultVertexFormat.UV1_SEMANTIC_NAME, GpuFormat.RG16_SINT)
        .addAttribute(DefaultVertexFormat.UV2_SEMANTIC_NAME, GpuFormat.RG16_SINT)
        .addAttribute(DefaultVertexFormat.LINE_WIDTH_SEMANTIC_NAME, GpuFormat.R32_FLOAT)
        .build()

    private val PIPELINE_ROUND_RECT = pipeline("round_rect")
    private val PIPELINE_ROUND_RECT_SHADOW = pipeline("round_rect_shadow")

    private fun pipeline(name: String): RenderPipeline = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.GUI_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath("birdaddon", "pipeline/$name"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("birdaddon", "core/$name"))
            .withVertexShader(Identifier.fromNamespaceAndPath("birdaddon", "core/round_rect"))
            .withVertexBinding(0, FORMAT)
            .build()
    )

    /** Registers the pipelines. Call during mod initialization. */
    fun init() = Unit

    fun submit(
        context: GuiGraphicsExtractor,
        x0: Float, y0: Float, x1: Float, y1: Float,
        topLeftColor: Int, topRightColor: Int, bottomRightColor: Int, bottomLeftColor: Int,
        corners: Corners, outlineWidth: Float,
        clip: ScreenRectangle? = null,
    ) = emit(
        context, x0, y0, x1, y1, topLeftColor, topRightColor, bottomRightColor, bottomLeftColor,
        corners, outlineWidth, AA_PADDING, PIPELINE_ROUND_RECT, clip,
    )

    fun submitShadow(context: GuiGraphicsExtractor, x0: Float, y0: Float, x1: Float, y1: Float, color: Int, corners: Corners, blur: Float) = emit(
        context, x0, y0, x1, y1, color, color, color, color, corners, blur, AA_PADDING + blur, PIPELINE_ROUND_RECT_SHADOW, null,
    )

    private fun emit(
        context: GuiGraphicsExtractor,
        x0: Float, y0: Float, x1: Float, y1: Float,
        topLeftColor: Int, topRightColor: Int, bottomRightColor: Int, bottomLeftColor: Int,
        corners: Corners, edgeWidth: Float, padding: Float,
        pipeline: RenderPipeline, clip: ScreenRectangle?,
    ) {
        if ((topLeftColor or topRightColor or bottomRightColor or bottomLeftColor) and ALPHA_MASK == 0) return

        val left = min(x0, x1)
        val top = min(y0, y1)
        val right = max(x0, x1)
        val bottom = max(y0, y1)
        val halfWidth = (right - left) * 0.5f
        val halfHeight = (bottom - top) * 0.5f
        if (halfWidth <= 0f || halfHeight <= 0f) return

        val pose = snapshotPose(context.pose())
        val scissor = context.scissorStack.peek()

        val quadX0 = max(floor(left - padding).toInt(), clip?.left() ?: Int.MIN_VALUE)
        val quadY0 = max(floor(top - padding).toInt(), clip?.top() ?: Int.MIN_VALUE)
        val quadX1 = min(ceil(right + padding).toInt(), clip?.right() ?: Int.MAX_VALUE)
        val quadY1 = min(ceil(bottom + padding).toInt(), clip?.bottom() ?: Int.MAX_VALUE)
        if (quadX0 >= quadX1 || quadY0 >= quadY1) return

        val quad = ScreenRectangle(quadX0, quadY0, quadX1 - quadX0, quadY1 - quadY0).transformOutward(pose)
        val bounds = if (scissor != null) scissor.intersection(quad) else quad

        context.guiRenderState.addGuiElement(
            Element(
                pose,
                quadX0.toFloat(), quadY0.toFloat(), quadX1.toFloat(), quadY1.toFloat(),
                (left + right) * 0.5f, (top + bottom) * 0.5f,
                topLeftColor, topRightColor, bottomRightColor, bottomLeftColor,
                fixedPoint(halfWidth), fixedPoint(halfHeight),
                packRadius(corners.topLeft) or (packRadius(corners.topRight) shl 8),
                packRadius(corners.bottomRight) or (packRadius(corners.bottomLeft) shl 8),
                edgeWidth, pipeline, scissor, bounds,
            )
        )
    }

    private var cachedPose: Matrix3x2f? = null
    private val corner = Vector2f()

    /** The screen-space bounding box of this rectangle after [pose], rounded outwards. */
    private fun ScreenRectangle.transformOutward(pose: Matrix3x2fc): ScreenRectangle {
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for ((px, py) in arrayOf(left() to top(), right() to top(), right() to bottom(), left() to bottom())) {
            pose.transformPosition(px.toFloat(), py.toFloat(), corner)
            minX = min(minX, corner.x); maxX = max(maxX, corner.x)
            minY = min(minY, corner.y); maxY = max(maxY, corner.y)
        }
        val x0 = floor(minX).toInt()
        val y0 = floor(minY).toInt()
        return ScreenRectangle(x0, y0, ceil(maxX).toInt() - x0, ceil(maxY).toInt() - y0)
    }

    private fun snapshotPose(current: Matrix3x2fc): Matrix3x2f {
        val cached = cachedPose
        if (cached != null && cached.equals(current, 0f)) return cached
        return Matrix3x2f(current).also { cachedPose = it }
    }

    private fun fixedPoint(value: Float): Int =
        (value * HALF_EXTENT_SCALE).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())

    private fun packRadius(radius: Float): Int = (radius.coerceIn(0f, MAX_RADIUS) * RADIUS_SCALE).roundToInt().coerceIn(0, 255)

    private class Element(
        private val pose: Matrix3x2fc,
        private val x0: Float, private val y0: Float, private val x1: Float, private val y1: Float,
        private val centerX: Float, private val centerY: Float,
        private val topLeftColor: Int, private val topRightColor: Int,
        private val bottomRightColor: Int, private val bottomLeftColor: Int,
        private val packedHalfWidth: Int, private val packedHalfHeight: Int,
        private val packedRadiiTop: Int, private val packedRadiiBottom: Int,
        private val edgeWidth: Float,
        private val pipeline: RenderPipeline,
        private val scissorArea: ScreenRectangle?,
        private val bounds: ScreenRectangle?,
    ) : GuiElementRenderState {
        override fun pipeline() = pipeline
        override fun textureSetup(): TextureSetup = TextureSetup.noTexture()
        override fun scissorArea() = scissorArea
        override fun bounds() = bounds

        override fun buildVertices(consumer: VertexConsumer) {
            vertex(consumer, x0, y0, topLeftColor)
            vertex(consumer, x0, y1, bottomLeftColor)
            vertex(consumer, x1, y1, bottomRightColor)
            vertex(consumer, x1, y0, topRightColor)
        }

        private fun vertex(consumer: VertexConsumer, x: Float, y: Float, color: Int) {
            consumer.addVertexWith2DPose(pose, x, y)
                .setColor(color)
                .setUv(x - centerX, y - centerY)
                .setUv1(packedHalfWidth, packedHalfHeight)
                .setUv2(packedRadiiTop, packedRadiiBottom)
                .setLineWidth(edgeWidth)
        }
    }
}
