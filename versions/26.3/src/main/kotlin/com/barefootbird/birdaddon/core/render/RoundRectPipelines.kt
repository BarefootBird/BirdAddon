// Adapted from Odin (https://github.com/odtheking/Odin), BSD 3-Clause License.
// Minecraft 26.3 version. RoundedRect.kt in src/ draws with these.
package com.barefootbird.birdaddon.core.render

import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.renderpearl.api.GpuFormat
import com.mojang.renderpearl.api.pipeline.RenderPipeline
import com.mojang.renderpearl.api.vertex.VertexFormat
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.resources.Identifier

/** What a GUI element returns from `pipeline()`. */
internal typealias RoundRectPipeline = RenderPipeline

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

    private fun pipeline(name: String): RenderPipeline = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.GUI_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath("birdaddon", "pipeline/$name"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("birdaddon", "core/$name"))
            .withVertexShader(Identifier.fromNamespaceAndPath("birdaddon", "core/round_rect"))
            .withVertexBinding(0, FORMAT)
            .build()
    )
}
