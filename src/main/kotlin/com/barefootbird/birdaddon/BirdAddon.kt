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
import com.barefootbird.birdaddon.core.ModuleManager
import com.barefootbird.birdaddon.core.Scheduler
import com.barefootbird.birdaddon.core.config.ModConfig
import com.barefootbird.birdaddon.core.render.RoundedRectRenderer
import com.barefootbird.birdaddon.core.render.WorldRender
import com.barefootbird.birdaddon.core.events.EventBus
import com.barefootbird.birdaddon.core.events.EventHooks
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
import com.barefootbird.birdaddon.state.Islands
import com.barefootbird.birdaddon.state.BearTracker
import com.barefootbird.birdaddon.state.BossLifecycle
import com.barefootbird.birdaddon.state.M4Area
import com.barefootbird.birdaddon.state.ThornClock
import com.barefootbird.birdaddon.state.Dungeon
import com.barefootbird.birdaddon.state.Mobs
import com.barefootbird.birdaddon.state.Timers
import com.barefootbird.birdaddon.state.KillTracker
import com.barefootbird.birdaddon.state.ParticleTrails
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback
import org.apache.logging.log4j.LogManager

object BirdAddon : ClientModInitializer {
    val logger = LogManager.getLogger(BirdAddon::class.java.name)

    override fun onInitializeClient() {
        logger.info("BirdAddon initialized")

        // Before any module loads, so they find their files in config/birdaddon/
        ModConfig.migrateLegacyFiles()
        RoundedRectRenderer.init()
        WorldRender.init()

        // Register commands by adding to the array
        ClientCommandRegistrationCallback.EVENT.register { dispatcher, _ ->
            arrayOf(waypointCommand, extraStatsCommand, debugCommand, mainCommand).forEach { commodore -> commodore.register(dispatcher) }
        }

        EventHooks.init()

        // Register objects to event bus by adding to the list
        // Always on: needed to notice entering floor 4 (or for commands), so keep these cheap
        listOf(Scheduler, Dungeon, Islands, ThornClock, M4Area).forEach { EventBus.subscribe(it, alwaysOn = true) }
        // Only run in the F4/M4 boss and on the practice islands
        listOf(Timers, Mobs, EventDispatcher, ParticleTrails, BowTracker, KillTracker, BearTracker,
            BossLifecycle).forEach { EventBus.subscribe(it) }

        // Register modules by adding to the list
        ModuleManager.register(
            SpiritBear, Highlight, Waypoints, Timer, ThornStunTimer, OverkillDisplay,
            Titles, MobCounters, Decoy, Tac, HideMessages, ExtraStats, Sounds, RenderOptimizer, Trajectories,
            Rabbits
        )
    }
}
