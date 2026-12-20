// Adapted from Odin (https://github.com/odtheking/Odin), BSD 3-Clause License.
package com.barefootbird.birdaddon.core.render

import com.barefootbird.birdaddon.core.Color
import com.barefootbird.birdaddon.core.events.RenderExtractEvent
import com.barefootbird.birdaddon.core.mc
import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.blaze3d.vertex.VertexConsumer
import net.fabricmc.fabric.api.client.rendering.v1.SubmitRenderPhases
import net.minecraft.client.gui.Font
import net.minecraft.client.renderer.SubmitNodeCollector
import net.minecraft.client.renderer.feature.FeatureFrameContext
import net.minecraft.client.renderer.feature.FeatureRendererType
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer
import net.minecraft.client.renderer.feature.submit.TranslucentSubmit
import net.minecraft.client.renderer.rendertype.RenderType
import net.minecraft.client.renderer.rendertype.RenderTypes
import net.minecraft.locale.Language
import net.minecraft.network.chat.FormattedText
import net.minecraft.util.LightCoordsUtil
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3

enum class BoxStyle { FILLED, OUTLINE, FILLED_OUTLINE }

/** Draws a box around [aabb]. With [depth] false it shows through walls. */
fun RenderExtractEvent.drawStyledBox(aabb: AABB, color: Color, style: BoxStyle = BoxStyle.FILLED, depth: Boolean = true) {
    val camera = cameraPosition()
    val x0 = (aabb.minX - camera.x).toFloat()
    val y0 = (aabb.minY - camera.y).toFloat()
    val z0 = (aabb.minZ - camera.z).toFloat()
    val x1 = (aabb.maxX - camera.x).toFloat()
    val y1 = (aabb.maxY - camera.y).toFloat()
    val z1 = (aabb.maxZ - camera.z).toFloat()
    val rgba = color.rgba

    when (style) {
        BoxStyle.FILLED -> submitGeometry(quadRenderType(depth, rgba.isFullyOpaque()), depth) { pose, buffer ->
            quadBox(pose, buffer, x0, y0, z0, x1, y1, z1, rgba)
        }
        BoxStyle.OUTLINE -> submitGeometry(lineRenderType(depth, rgba.isFullyOpaque()), depth) { pose, buffer ->
            lineBox(pose, buffer, x0, y0, z0, x1, y1, z1, rgba, LINE_WIDTH)
        }
        BoxStyle.FILLED_OUTLINE -> {
            // Half-transparent fill, inflated slightly so it doesn't z-fight with the outline.
            val fill = (rgba and 0xFFFFFF) or ((rgba ushr 25) shl 24)
            val e = FILL_INFLATE
            submitGeometry(quadRenderType(depth, fill.isFullyOpaque()), depth) { pose, buffer ->
                quadBox(pose, buffer, x0 - e, y0 - e, z0 - e, x1 + e, y1 + e, z1 + e, fill)
            }
            submitGeometry(lineRenderType(depth, rgba.isFullyOpaque()), depth) { pose, buffer ->
                lineBox(pose, buffer, x0, y0, z0, x1, y1, z1, rgba, LINE_WIDTH)
            }
        }
    }
}

fun RenderExtractEvent.drawLine(points: Collection<Vec3>, color: Color, depth: Boolean, thickness: Float = LINE_WIDTH) =
    drawLine(points, color, color, depth, thickness)

/** Draws a line through [points], each segment fading from [color1] to [color2]. */
fun RenderExtractEvent.drawLine(points: Collection<Vec3>, color1: Color, color2: Color, depth: Boolean, thickness: Float = LINE_WIDTH) {
    if (points.size < 2) return
    val rgba1 = color1.rgba
    val rgba2 = color2.rgba
    val camera = cameraPosition()
    val coords = FloatArray(points.size * 3)
    var i = 0
    for (point in points) {
        coords[i++] = (point.x - camera.x).toFloat()
        coords[i++] = (point.y - camera.y).toFloat()
        coords[i++] = (point.z - camera.z).toFloat()
    }
    submitGeometry(lineRenderType(depth, rgba1.isFullyOpaque() && rgba2.isFullyOpaque()), depth) { pose, buffer ->
        for (o in 0 until coords.size - 3 step 3) {
            line(pose, buffer, coords[o], coords[o + 1], coords[o + 2], coords[o + 3], coords[o + 4], coords[o + 5], rgba1, rgba2, thickness)
        }
    }
}

/** Draws text at [pos] facing the camera. Formatting codes are supported. */
fun RenderExtractEvent.drawText(text: String, pos: Vec3, scale: Float, depth: Boolean) {
    val scaleFactor = scale * 0.025f
    val displayMode = if (depth) Font.DisplayMode.POLYGON_OFFSET else Font.DisplayMode.SEE_THROUGH
    val string = Language.getInstance().getVisualOrder(FormattedText.of(text))
    val x = -mc.font.width(text).toFloat() / 2f
    val camera = mc.gameRenderer.mainCamera()

    val poseStack = context.poseStack()
    poseStack.pushPose()
    poseStack.last().pose()
        .translate(pos.toVector3f())
        .translate(camera.position().toVector3f().negate())
        .rotate(camera.rotation())
        .scale(scaleFactor, -scaleFactor, scaleFactor)
    context.submitNodeCollector().submitText(poseStack, x, 0f, string, true, displayMode, LightCoordsUtil.FULL_BRIGHT, -1, 0, 0)
    poseStack.popPose()
}

private const val LINE_WIDTH = 3f
private const val FILL_INFLATE = 0.00005f

private fun Int.isFullyOpaque(): Boolean = (this ushr 24) == 0xFF

private fun cameraPosition(): Vec3 = mc.gameRenderer.mainCamera().position()

private fun lineRenderType(depth: Boolean, opaque: Boolean) = when {
    depth && opaque -> RenderTypes.LINES
    depth -> WorldRender.LINES_TRANSLUCENT_DEPTH
    opaque -> WorldRender.LINES_ESP
    else -> WorldRender.LINES_TRANSLUCENT_ESP
}

private fun quadRenderType(depth: Boolean, opaque: Boolean) = when {
    depth && opaque -> WorldRender.QUADS_OPAQUE
    depth -> WorldRender.QUADS_TRANSLUCENT
    opaque -> WorldRender.QUADS_ESP
    else -> WorldRender.QUADS_TRANSLUCENT_ESP
}

/** Depth-tested geometry goes through the normal path; see-through geometry is drawn after the world. */
private fun RenderExtractEvent.submitGeometry(renderType: RenderType, depth: Boolean, renderer: SubmitNodeCollector.CustomGeometryRenderer) {
    val poseStack = context.poseStack()
    val collector = context.submitNodeCollector()
    if (depth) return collector.submitCustomGeometry(poseStack, renderType, renderer)
    collector.submitCustom(SubmitRenderPhases.SEE_THROUGH_NAME_TAGS, NoDepthSubmit(poseStack.last().copy(), renderType, renderer))
}

private fun lineBox(pose: PoseStack.Pose, buffer: VertexConsumer, x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, rgba: Int, width: Float) {
    // bottom
    line(pose, buffer, x0, y0, z0, x1, y0, z0, rgba, rgba, width)
    line(pose, buffer, x1, y0, z0, x1, y0, z1, rgba, rgba, width)
    line(pose, buffer, x1, y0, z1, x0, y0, z1, rgba, rgba, width)
    line(pose, buffer, x0, y0, z1, x0, y0, z0, rgba, rgba, width)
    // top
    line(pose, buffer, x0, y1, z0, x1, y1, z0, rgba, rgba, width)
    line(pose, buffer, x1, y1, z0, x1, y1, z1, rgba, rgba, width)
    line(pose, buffer, x1, y1, z1, x0, y1, z1, rgba, rgba, width)
    line(pose, buffer, x0, y1, z1, x0, y1, z0, rgba, rgba, width)
    // verticals
    line(pose, buffer, x0, y0, z0, x0, y1, z0, rgba, rgba, width)
    line(pose, buffer, x1, y0, z0, x1, y1, z0, rgba, rgba, width)
    line(pose, buffer, x1, y0, z1, x1, y1, z1, rgba, rgba, width)
    line(pose, buffer, x0, y0, z1, x0, y1, z1, rgba, rgba, width)
}

private fun quadBox(pose: PoseStack.Pose, buffer: VertexConsumer, x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, rgba: Int) {
    val m = pose.pose()
    fun v(x: Float, y: Float, z: Float) = buffer.addVertex(m, x, y, z).setColor(rgba)
    // -x, +x, -z, +z, -y, +y
    v(x0, y0, z0); v(x0, y0, z1); v(x0, y1, z1); v(x0, y1, z0)
    v(x1, y0, z1); v(x1, y0, z0); v(x1, y1, z0); v(x1, y1, z1)
    v(x0, y0, z0); v(x0, y1, z0); v(x1, y1, z0); v(x1, y0, z0)
    v(x1, y0, z1); v(x1, y1, z1); v(x0, y1, z1); v(x0, y0, z1)
    v(x0, y0, z0); v(x1, y0, z0); v(x1, y0, z1); v(x0, y0, z1)
    v(x0, y1, z1); v(x1, y1, z1); v(x1, y1, z0); v(x0, y1, z0)
}

private fun line(
    pose: PoseStack.Pose, buffer: VertexConsumer,
    x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float,
    rgba0: Int, rgba1: Int, width: Float,
) {
    val dx = x1 - x0
    val dy = y1 - y0
    val dz = z1 - z0
    buffer.addVertex(pose, x0, y0, z0).setColor(rgba0).setNormal(pose, dx, dy, dz).setLineWidth(width)
    buffer.addVertex(pose, x1, y1, z1).setColor(rgba1).setNormal(pose, dx, dy, dz).setLineWidth(width)
}

/** Geometry submitted to be drawn without depth testing, after the rest of the world. */
internal class NoDepthSubmit(
    val pose: PoseStack.Pose,
    val renderType: RenderType,
    val renderer: SubmitNodeCollector.CustomGeometryRenderer,
) : TranslucentSubmit {
    override fun distanceToCameraSq(): Float = Float.MAX_VALUE
    override fun featureType(): FeatureRendererType<NoDepthSubmit> = WorldRender.NO_DEPTH
}

internal class NoDepthFeatureRenderer : RenderTypeFeatureRenderer<NoDepthSubmit>() {
    override fun buildGroup(context: FeatureFrameContext, submits: List<NoDepthSubmit>) {
        for (submit in submits) submit.renderer.render(submit.pose, getVertexBuilder(submit.renderType))
    }
}
