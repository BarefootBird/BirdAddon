// Adapted from Odin (https://github.com/odtheking/Odin), BSD 3-Clause License.
// Minecraft 26.4.1 version. The drawing code that uses these types is shared, in src/main/kotlin/.../core/render/WorldRender.kt.
package com.barefootbird.birdaddon.core.render

import com.mojang.blaze3d.pipeline.RenderPipeline
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.renderpearl.api.pipeline.BlendFunction
import com.mojang.renderpearl.api.pipeline.ColorTargetState
import com.mojang.renderpearl.api.pipeline.CompareOp
import com.mojang.renderpearl.api.pipeline.DepthStencilState
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology
import net.fabricmc.fabric.api.client.rendering.v1.FeatureRendererRegistry
import net.minecraft.client.renderer.BindGroupLayouts
import net.minecraft.client.renderer.feature.FeatureRendererType
import net.minecraft.client.renderer.oit.OitStage
import net.minecraft.client.renderer.pipeline.RenderPipelines
import net.minecraft.client.renderer.pipeline.variant.DebugPrimitiveRenderPipelineVariant
import net.minecraft.client.renderer.pipeline.variant.LineRenderPipelineVariant
import net.minecraft.client.renderer.rendertype.LayeringTransform
import net.minecraft.client.renderer.rendertype.RenderSetup
import net.minecraft.client.renderer.rendertype.RenderType
import net.minecraft.resources.Identifier
import java.util.Optional

/**
 * Render pipelines and types for world rendering: lines and quads, with and without depth testing.
 *
 * Depth-tested translucent geometry is drawn in the improved transparency (OIT) passes when that option is on,
 * so those types fall back to vanilla's OIT line and debug quad pipelines for each OIT stage. See-through
 * geometry is always drawn in the see-through phase, which never uses OIT, so those types have no OIT pipelines.
 */
object WorldRender {
    private val NO_DEPTH_TEST = Optional.empty<DepthStencilState>()
    private val DEPTH_WRITE = Optional.of(DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true))
    private val TRANSLUCENT = ColorTargetState(BlendFunction.TRANSLUCENT)

    internal val NO_DEPTH: FeatureRendererType<NoDepthSubmit> = FeatureRendererType.create("birdaddon_no_depth")

    // The same states vanilla's line pipelines use, with our own depth and blending.
    private fun linesPipeline(name: String, depth: Optional<DepthStencilState>, color: ColorTargetState): RenderPipeline =
        RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath("birdaddon", "pipeline/$name"))
            .withVertexShader("core/rendertype_lines")
            .withFragmentShader("core/rendertype_lines")
            .withCull(false)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH)
            .withPrimitiveTopology(PrimitiveTopology.LINES)
            .withDepthStencilState(depth)
            .withColorTargetState(color)
            .build()

    // The same states vanilla's debug quad pipelines use, with our own depth.
    private fun quadsPipeline(name: String, depth: Optional<DepthStencilState>): RenderPipeline =
        RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withLocation(Identifier.fromNamespaceAndPath("birdaddon", "pipeline/$name"))
            .withVertexShader("core/position_color")
            .withFragmentShader("core/position_color")
            .withCull(false)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withDepthStencilState(depth)
            .withColorTargetState(TRANSLUCENT)
            .build()

    private fun oitLines(stage: OitStage) =
        RenderPipelines.lines(RenderPipelines.LinesParameters(LineRenderPipelineVariant.TRANSLUCENT_NO_DEPTH_WRITE, stage))

    private fun oitQuads(stage: OitStage) =
        RenderPipelines.debugPrimitive(RenderPipelines.DebugPrimitiveParameters(DebugPrimitiveRenderPipelineVariant.QUADS, stage))

    /** [pipeline] outside OIT, [oit] for each OIT stage. */
    private fun withOit(pipeline: RenderPipeline, oit: (OitStage) -> RenderPipeline) =
        RenderSetup.builder { stage -> if (stage == null) pipeline else oit(stage) }

    private val PIPELINE_LINES_TRANSLUCENT_DEPTH = linesPipeline("lines_translucent_depth", DEPTH_WRITE, TRANSLUCENT)
    private val PIPELINE_LINES_ESP = linesPipeline("lines_esp", NO_DEPTH_TEST, ColorTargetState.DEFAULT)
    private val PIPELINE_LINES_TRANSLUCENT_ESP = linesPipeline("lines_translucent_esp", NO_DEPTH_TEST, TRANSLUCENT)
    private val PIPELINE_QUADS_OPAQUE = quadsPipeline("quads_opaque", DEPTH_WRITE)
    private val PIPELINE_QUADS_TRANSLUCENT = quadsPipeline("quads_translucent", DEPTH_WRITE)
    private val PIPELINE_QUADS_ESP = quadsPipeline("quads_esp", NO_DEPTH_TEST)
    private val PIPELINE_QUADS_TRANSLUCENT_ESP = quadsPipeline("quads_translucent_esp", NO_DEPTH_TEST)

    val LINES_ESP: RenderType = RenderType.create("birdaddon-lines-esp",
        RenderSetup.nonOitBuilder(PIPELINE_LINES_ESP).setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING).createRenderSetup())
    val LINES_TRANSLUCENT_DEPTH: RenderType = RenderType.create("birdaddon-lines-translucent-depth",
        withOit(PIPELINE_LINES_TRANSLUCENT_DEPTH, ::oitLines).setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING).createRenderSetup())
    val LINES_TRANSLUCENT_ESP: RenderType = RenderType.create("birdaddon-lines-translucent-esp",
        RenderSetup.nonOitBuilder(PIPELINE_LINES_TRANSLUCENT_ESP).createRenderSetup())
    val QUADS_OPAQUE: RenderType = RenderType.create("birdaddon-quads-opaque",
        withOit(PIPELINE_QUADS_OPAQUE, ::oitQuads).setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING).sortOnUpload().createRenderSetup())
    val QUADS_TRANSLUCENT: RenderType = RenderType.create("birdaddon-quads-translucent",
        withOit(PIPELINE_QUADS_TRANSLUCENT, ::oitQuads).setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING).sortOnUpload().createRenderSetup())
    val QUADS_ESP: RenderType = RenderType.create("birdaddon-quads-esp",
        RenderSetup.nonOitBuilder(PIPELINE_QUADS_ESP).sortOnUpload().createRenderSetup())
    val QUADS_TRANSLUCENT_ESP: RenderType = RenderType.create("birdaddon-quads-translucent-esp",
        RenderSetup.nonOitBuilder(PIPELINE_QUADS_TRANSLUCENT_ESP).sortOnUpload().createRenderSetup())

    /** Registers the see-through renderer. Call during mod initialization. */
    fun init() {
        FeatureRendererRegistry.register(NO_DEPTH) { NoDepthFeatureRenderer() }
    }
}
