package com.barefootbird.birdaddon.core

import com.barefootbird.birdaddon.core.events.EventBus
import com.mojang.blaze3d.platform.InputConstants
import com.odtheking.odin.features.Category

/**
 * Base class for BirdAddon features.
 *
 * Temporary: still extends Odin's Module so Odin's settings, config and ClickGUI keep working,
 * but subscribes to BirdAddon's [EventBus] while enabled. To be replaced by our own module and settings system.
 */
abstract class Module(
    name: String,
    key: Int? = InputConstants.UNKNOWN.value,
    description: String,
    category: Category? = null,
    toggled: Boolean = false,
) : com.odtheking.odin.features.Module(name, key, category, description, toggled) {

    override fun onEnable() {
        super.onEnable()
        EventBus.subscribe(this)
    }

    override fun onDisable() {
        super.onDisable()
        EventBus.unsubscribe(this)
    }
}
