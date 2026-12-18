package com.barefootbird.birdaddon.core

import com.barefootbird.birdaddon.BirdAddon
import com.barefootbird.birdaddon.core.config.ModConfig
import com.barefootbird.birdaddon.core.gui.HudEditorScreen
import com.barefootbird.birdaddon.core.hud.HudSetting
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements
import net.minecraft.resources.Identifier

/** Holds all modules, saves and loads their settings, and draws their HUD elements. */
object ModuleManager {
    val modules = mutableListOf<Module>()
    val huds = mutableListOf<HudSetting>()

    private val configFile get() = ModConfig.file("config.json")
    private val gson = GsonBuilder().setPrettyPrinting().create()

    fun register(vararg modules: Module) {
        for (module in modules) {
            this.modules.add(module)
            module.settings.values.filterIsInstanceTo(huds)
        }
        load()

        HudElementRegistry.attachElementBefore(VanillaHudElements.SLEEP, Identifier.fromNamespaceAndPath("birdaddon", "hud")) { graphics, _ ->
            if (!M4Gate.open || mc.level == null || mc.player == null || mc.gui.screen() is HudEditorScreen) return@attachElementBefore
            for (hud in huds) if (hud.isEnabled) hud.draw(graphics)
        }
        ClientLifecycleEvents.CLIENT_STOPPING.register { save() }
    }

    /**
     * Reads config.json: an array of `{ "name", "enabled", "settings": { name: value } }`.
     * This is the same layout Odin used, so the old BirdAddon.json can be read as-is.
     */
    fun load() {
        val file = configFile
        if (!file.isFile) return
        val array = try {
            JsonParser.parseString(file.readText()).takeIf { it.isJsonArray }?.asJsonArray ?: return
        } catch (e: Exception) {
            return BirdAddon.logger.error("Failed to read $file", e)
        }

        val byName = modules.associateBy { it.name.lowercase() }
        for (element in array) {
            try {
                val obj = element.asJsonObject
                val module = byName[obj.get("name").asString.lowercase()] ?: continue
                obj.getAsJsonObject("settings")?.entrySet()?.forEach { (key, value) ->
                    val setting = module.settings[key] ?: return@forEach
                    runCatching { setting.read(value) }
                        .onFailure { BirdAddon.logger.error("Failed to load setting '$key' of ${module.name}", it) }
                }
                val enabled = obj.get("enabled")?.asBoolean ?: false
                if (enabled != module.enabled) module.toggle()
            } catch (e: Exception) {
                BirdAddon.logger.error("Failed to load a module from $file", e)
            }
        }
    }

    fun save() {
        val json = JsonArray()
        for (module in modules) {
            json.add(JsonObject().apply {
                addProperty("name", module.name)
                addProperty("enabled", module.enabled)
                add("settings", JsonObject().apply {
                    for ((name, setting) in module.settings) setting.write()?.let { add(name, it) }
                })
            })
        }
        ModConfig.writeAtomically(configFile, gson.toJson(json))
    }
}
