package com.barefootbird.birdaddon

import com.barefootbird.birdaddon.commands.debugCommand
import com.barefootbird.birdaddon.commands.extraStatsCommand
import com.barefootbird.birdaddon.commands.mainCommand
import com.barefootbird.birdaddon.commands.waypointCommand
import com.barefootbird.birdaddon.events.EventDispatcher
import com.barefootbird.birdaddon.features.impl.m4.Decoy
import com.barefootbird.birdaddon.features.impl.m4.ExtraStats
import com.barefootbird.birdaddon.features.impl.m4.HideMessages
import com.barefootbird.birdaddon.features.impl.m4.Titles
import com.odtheking.odin.clickgui.ClickGUI
import com.odtheking.odin.clickgui.ui.Panel
import com.odtheking.odin.config.ModuleConfig
import com.barefootbird.birdaddon.core.Scheduler
import com.barefootbird.birdaddon.core.events.EventBus
import com.barefootbird.birdaddon.core.events.EventHooks
import com.odtheking.odin.features.ModuleManager
import com.odtheking.odin.features.impl.render.ClickGUIModule
import com.barefootbird.birdaddon.features.impl.m4.Highlight
import com.barefootbird.birdaddon.features.impl.m4.MobCounters
import com.barefootbird.birdaddon.features.impl.m4.OverkillDisplay
import com.barefootbird.birdaddon.features.impl.m4.Rabbits
import com.barefootbird.birdaddon.features.impl.m4.Timer
import com.barefootbird.birdaddon.features.impl.m4.RenderOptimizer
import com.barefootbird.birdaddon.features.impl.m4.Sounds
import com.barefootbird.birdaddon.features.impl.m4.SpiritBear
import com.barefootbird.birdaddon.features.impl.m4.Tac
import com.barefootbird.birdaddon.features.impl.m4.ThornStunTimer
import com.barefootbird.birdaddon.features.impl.m4.Trajectories
import com.barefootbird.birdaddon.features.impl.m4.Waypoints
import com.barefootbird.birdaddon.state.BowTracker
import com.barefootbird.birdaddon.core.Category
import com.barefootbird.birdaddon.state.Islands
import com.barefootbird.birdaddon.state.BearTracker
import com.barefootbird.birdaddon.state.BossLifecycle
import com.barefootbird.birdaddon.state.Mobs
import com.barefootbird.birdaddon.state.Timers
import com.barefootbird.birdaddon.state.KillTracker
import com.barefootbird.birdaddon.state.ParticleTrails
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback
import org.apache.logging.log4j.LogManager

object BirdAddon : ClientModInitializer {
    val logger = LogManager.getLogger(BirdAddon::class.java.name)

    val clickGUI: ClickGUI by lazy {
        val category = Category.M4
        val modules = ModuleManager.modulesByCategory[category].orEmpty()
        val data = ClickGUIModule.panelSetting.getOrPut(category.name) { ClickGUIModule.PanelData(category.x, category.y) }
        ClickGUI(listOf(Panel(category, modules, data)))
    }

    override fun onInitializeClient() {
        logger.info("BirdAddon initialized")

        // Register commands by adding to the array
        ClientCommandRegistrationCallback.EVENT.register { dispatcher, _ ->
            arrayOf(waypointCommand, extraStatsCommand, debugCommand, mainCommand).forEach { commodore -> commodore.register(dispatcher) }
        }

        EventHooks.init()

        // Register objects to event bus by adding to the list
        listOf(this, Scheduler, Timers, Mobs, Islands, EventDispatcher, ParticleTrails, BowTracker, KillTracker, BearTracker,
            BossLifecycle).forEach { EventBus.subscribe(it) }

        // Register modules by adding to the list
        ModuleManager.registerModules(ModuleConfig("BirdAddon.json"),
            SpiritBear, Highlight, Waypoints, Timer, ThornStunTimer, OverkillDisplay,
            Titles, MobCounters, Decoy, Tac, HideMessages, ExtraStats, Sounds, RenderOptimizer, Trajectories,
            Rabbits
        )
    }
}
