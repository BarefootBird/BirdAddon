// Adapted from Odin (https://github.com/odtheking/Odin), BSD 3-Clause License.
// Minecraft 26.4.1 version. RoundedRect.kt in src/ draws with these.
package com.barefootbird.birdaddon.core.render

import com.mojang.blaze3d.pipeline.RenderPipeline
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.VertexFormat
import com.mojang.renderpearl.api.GpuFormat
import com.mojang.renderpearl.api.pipeline.BlendFunction
import com.mojang.renderpearl.api.pipeline.ColorTargetState
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology
import net.minecraft.client.gui.GuiPipeline
import net.minecraft.client.renderer.BindGroupLayouts
import net.minecraft.client.renderer.pipeline.RenderPipelines
import net.minecraft.resources.Identifier

/** What a GUI element returns from `pipeline()`. */
internal typealias RoundRectPipeline = GuiPipeline

internal object RoundRectPipelines {
    private val FORMAT: VertexFormat = VertexFormat.builder(0)
        .addAttribute(DefaultVertexFormat.POSITION_SEMANTIC_NAME, GpuFormat.RGB32_FLOAT)
        .addAttribute(DefaultVertexFormat.COLOR_SEMANTIC_NAME, GpuFormat.RGBA8_UNORM)
        .addAttribute(DefaultVertexFormat.UV0_SEMANTIC_NAME, GpuFormat.RG32_FLOAT)
        .addAttribute(DefaultVertexFormat.UV1_SEMANTIC_NAME, GpuFormat.RG16_SINT)
        .addAttribute(DefaultVertexFormat.UV2_SEMANTIC_NAME, GpuFormat.RG16_SINT)
        .addAttribute(DefaultVertexFormat.LINE_WIDTH_SEMANTIC_NAME, GpuFormat.R32_FLOAT)
        .build()

    val ROUND_RECT: RoundRectPipeline = pipeline("round_rect")
    val ROUND_RECT_SHADOW: RoundRectPipeline = pipeline("round_rect_shadow")

    // The same states as vanilla's untextured GUI pipeline, with our shaders and vertex format.
    private fun pipeline(name: String): GuiPipeline {
        val pipeline = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withColorTargetState(ColorTargetState(BlendFunction.TRANSLUCENT))
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withLocation(Identifier.fromNamespaceAndPath("birdaddon", "pipeline/$name"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("birdaddon", "core/$name"))
            .withVertexShader(Identifier.fromNamespaceAndPath("birdaddon", "core/round_rect"))
            .withVertexBinding(0, FORMAT)
            .build()
        return GuiPipeline.of { pipeline }
    }
}
