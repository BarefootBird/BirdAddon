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
import com.barefootbird.birdaddon.compat.attachHudElementBefore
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

        attachHudElementBefore(VanillaHudElements.SLEEP, Identifier.fromNamespaceAndPath("birdaddon", "hud")) { graphics ->
            if (!M4Gate.open || mc.level == null || mc.player == null || mc.gui.screen() is HudEditorScreen) return@attachHudElementBefore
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
        load(array)
    }

    /** Applies saved modules, as read from config.json, to the registered modules. */
    internal fun load(array: JsonArray) {
        val saved = HashMap<String, JsonObject>()
        for (element in array) {
            val obj = element.takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val name = runCatching { obj.get("name").asString }.getOrNull() ?: continue
            saved[name.lowercase()] = obj
        }

        for (module in modules) {
            try {
                val own = saved[module.name.lowercase()]
                if (own != null) {
                    apply(module, own, emptyMap(), toggleOn = true)
                    continue
                }
                // Not saved under its own name yet: take over from the modules it replaced, if any were saved.
                for (legacy in module.legacy) {
                    val old = saved[legacy.name.lowercase()] ?: continue
                    val toggleOn = legacy.toggle == null || runCatching {
                        // A switch, or a HUD element with its own "enabled".
                        val value = old.getAsJsonObject("settings")?.get(legacy.toggle)
                        if (value is JsonObject) value.get("enabled")?.asBoolean else value?.asBoolean
                    }.getOrNull() != false
                    apply(module, old, legacy.renames, toggleOn)
                    break
                }
            } catch (e: Exception) {
                BirdAddon.logger.error("Failed to load ${module.name} from config.json", e)
            }
        }
    }

    private fun apply(module: Module, obj: JsonObject, renames: Map<String, String>, toggleOn: Boolean) {
        obj.getAsJsonObject("settings")?.entrySet()?.forEach { (key, value) ->
            val setting = module.settings[renames[key] ?: key] ?: return@forEach
            runCatching { setting.read(value) }
                .onFailure { BirdAddon.logger.error("Failed to load setting '$key' of ${module.name}", it) }
        }
        val enabled = (obj.get("enabled")?.asBoolean ?: false) && toggleOn
        if (enabled != module.enabled) module.toggle()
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
