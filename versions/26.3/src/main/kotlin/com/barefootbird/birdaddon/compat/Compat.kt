// Minecraft 26.3 versions of the APIs that differ between supported Minecraft versions.
// Every file in versions/<mc>/src must declare the same names, so the shared code in src/ compiles against each.
package com.barefootbird.birdaddon.compat

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier

/** The context Fabric passes to [net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents.COLLECT_SUBMITS]. */
typealias LevelSubmitContext = LevelRenderContext

fun attachHudElementBefore(before: Identifier, id: Identifier, draw: (GuiGraphicsExtractor) -> Unit) {
    HudElementRegistry.attachElementBefore(before, id) { graphics, _ -> draw(graphics) }
}

/**
 * A screen that draws through [extract] and [extractBackdrop], which take the mouse position and partial tick
 * on every Minecraft version.
 */
abstract class CompatScreen(title: Component) : Screen(title) {
    open fun extract(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, a: Float) =
        super.extractRenderState(graphics, mouseX, mouseY, a)

    open fun extractBackdrop(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, a: Float) =
        super.extractBackground(graphics, mouseX, mouseY, a)

    final override fun extractRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, a: Float) =
        extract(graphics, mouseX, mouseY, a)

    final override fun extractBackground(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, a: Float) =
        extractBackdrop(graphics, mouseX, mouseY, a)
}

/** Draws a widget as if the mouse were at [mouseX], [mouseY]. */
fun AbstractWidget.extractAt(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, a: Float) =
    extractRenderState(graphics, mouseX, mouseY, a)
