// Minecraft 26.4.1 versions of the APIs that differ between supported Minecraft versions.
// Every file in versions/<mc>/src must declare the same names, so the shared code in src/ compiles against each.
package com.barefootbird.birdaddon.compat

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier

/** The context Fabric passes to [net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents.COLLECT_SUBMITS]. */
typealias LevelSubmitContext = net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext

fun attachHudElementBefore(before: Identifier, id: Identifier, draw: (GuiGraphicsExtractor) -> Unit) {
    HudElementRegistry.attachElementBefore(before, id) { graphics -> draw(graphics) }
}

/**
 * A screen that draws through [extract] and [extractBackdrop], which take the mouse position and partial tick
 * on every Minecraft version. Since 26.4 Minecraft only passes the graphics, which carry the mouse position.
 */
abstract class CompatScreen(title: Component) : Screen(title) {
    open fun extract(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, a: Float) =
        super.extractRenderState(graphics)

    open fun extractBackdrop(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, a: Float) =
        super.extractBackground(graphics)

    final override fun extractRenderState(graphics: GuiGraphicsExtractor) =
        extract(graphics, graphics.mouseX(), graphics.mouseY(), partialTick())

    final override fun extractBackground(graphics: GuiGraphicsExtractor) =
        extractBackdrop(graphics, graphics.mouseX(), graphics.mouseY(), partialTick())

    private fun partialTick() = Minecraft.getInstance().deltaTracker.getGameTimeDeltaPartialTick(false)
}

/**
 * Draws a widget. Since 26.4 widgets read the mouse position from [graphics] themselves, so [mouseX] and [mouseY]
 * are unused: hover effects use the unscaled mouse position.
 */
@Suppress("UNUSED_PARAMETER")
fun AbstractWidget.extractAt(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, a: Float) =
    extractRenderState(graphics)
