// Adapted from Odin (https://github.com/odtheking/Odin), BSD 3-Clause License.
// Minecraft 26.3 version. The drawing code that uses these types is shared, in src/main/kotlin/.../core/render/WorldRender.kt.
package com.barefootbird.birdaddon.core.render

import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.renderpearl.api.pipeline.BlendFunction
import com.mojang.renderpearl.api.pipeline.ColorTargetState
import com.mojang.renderpearl.api.pipeline.CompareOp
import com.mojang.renderpearl.api.pipeline.DepthStencilState
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology
import com.mojang.renderpearl.api.pipeline.RenderPipeline
import net.fabricmc.fabric.api.client.rendering.v1.FeatureRendererRegistry
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.client.renderer.feature.FeatureRendererType
import net.minecraft.client.renderer.oit.OitPipelineSet
import net.minecraft.client.renderer.rendertype.LayeringTransform
import net.minecraft.client.renderer.rendertype.RenderSetup
import net.minecraft.client.renderer.rendertype.RenderType
import java.util.Optional

/** Render pipelines and types for world rendering: lines and quads, with and without depth testing. */
object WorldRender {
    private val NO_DEPTH_TEST = Optional.empty<DepthStencilState>()
    private val DEPTH_WRITE = DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true)
    private val TRANSLUCENT = ColorTargetState(BlendFunction.TRANSLUCENT)

    internal val NO_DEPTH: FeatureRendererType<NoDepthSubmit> = FeatureRendererType.create("birdaddon_no_depth")

    private fun register(name: String, builder: RenderPipeline.Builder): RenderPipeline =
        RenderPipelines.register(builder.withLocation("birdaddon/$name").build())

    private val PIPELINE_LINES_TRANSLUCENT_DEPTH = register("lines_translucent_depth",
        RenderPipeline.builder(RenderPipelines.LINES_SNIPPET).withDepthStencilState(DEPTH_WRITE).withColorTargetState(TRANSLUCENT))
    private val PIPELINE_LINES_ESP = register("lines_esp",
        RenderPipeline.builder(RenderPipelines.LINES_SNIPPET).withDepthStencilState(NO_DEPTH_TEST).withColorTargetState(ColorTargetState.DEFAULT))
    private val PIPELINE_LINES_TRANSLUCENT_ESP = register("lines_translucent_esp",
        RenderPipeline.builder(RenderPipelines.LINES_SNIPPET).withDepthStencilState(NO_DEPTH_TEST).withColorTargetState(TRANSLUCENT))
    private val PIPELINE_QUADS_OPAQUE = register("quads_opaque",
        RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET).withDepthStencilState(DEPTH_WRITE).withCull(false))
    private val PIPELINE_QUADS_ESP = register("quads_esp",
        RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET).withDepthStencilState(NO_DEPTH_TEST).withCull(false))
    private val PIPELINE_QUADS_TRANSLUCENT = register("quads_translucent",
        RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET).withDepthStencilState(DEPTH_WRITE).withColorTargetState(TRANSLUCENT)
            .withCull(false).withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR).withPrimitiveTopology(PrimitiveTopology.QUADS))
    private val PIPELINE_QUADS_TRANSLUCENT_ESP = register("quads_translucent_esp",
        RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET).withDepthStencilState(NO_DEPTH_TEST).withColorTargetState(TRANSLUCENT).withCull(false))

    private val OIT_LINES_ESP: OitPipelineSet = RenderPipelines.register(
        OitPipelineSet.builder("birdaddon_lines_esp", RenderPipeline.builder(RenderPipelines.OIT_LINES_SNIPPET)).withoutDepthTest().build()
    )
    private val OIT_QUADS_ESP: OitPipelineSet = RenderPipelines.register(
        OitPipelineSet.builder("birdaddon_quads_esp", RenderPipeline.builder(RenderPipelines.OIT_DEBUG_FILLED_SNIPPET)).withoutDepthTest().build()
    )

    val LINES_ESP: RenderType = RenderType.create("birdaddon-lines-esp",
        RenderSetup.builder(PIPELINE_LINES_ESP).setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING).createRenderSetup())
    val LINES_TRANSLUCENT_DEPTH: RenderType = RenderType.create("birdaddon-lines-translucent-depth",
        RenderSetup.builder(PIPELINE_LINES_TRANSLUCENT_DEPTH).setOitPipelines(RenderPipelines.OIT_LINES_TRANSLUCENT)
            .setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING).createRenderSetup())
    val LINES_TRANSLUCENT_ESP: RenderType = RenderType.create("birdaddon-lines-translucent-esp",
        RenderSetup.builder(PIPELINE_LINES_TRANSLUCENT_ESP).setOitPipelines(OIT_LINES_ESP).createRenderSetup())
    val QUADS_OPAQUE: RenderType = RenderType.create("birdaddon-quads-opaque",
        RenderSetup.builder(PIPELINE_QUADS_OPAQUE).setOitPipelines(RenderPipelines.OIT_DEBUG_FILLED_BOX)
            .setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING).sortOnUpload().createRenderSetup())
    val QUADS_TRANSLUCENT: RenderType = RenderType.create("birdaddon-quads-translucent",
        RenderSetup.builder(PIPELINE_QUADS_TRANSLUCENT).setOitPipelines(RenderPipelines.OIT_DEBUG_FILLED_BOX)
            .setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING).sortOnUpload().createRenderSetup())
    val QUADS_ESP: RenderType = RenderType.create("birdaddon-quads-esp",
        RenderSetup.builder(PIPELINE_QUADS_ESP).setOitPipelines(OIT_QUADS_ESP).sortOnUpload().createRenderSetup())
    val QUADS_TRANSLUCENT_ESP: RenderType = RenderType.create("birdaddon-quads-translucent-esp",
        RenderSetup.builder(PIPELINE_QUADS_TRANSLUCENT_ESP).setOitPipelines(OIT_QUADS_ESP).sortOnUpload().createRenderSetup())

    /** Registers the pipelines and the see-through renderer. Call during mod initialization. */
    fun init() {
        FeatureRendererRegistry.register(NO_DEPTH) { NoDepthFeatureRenderer() }
    }
}
