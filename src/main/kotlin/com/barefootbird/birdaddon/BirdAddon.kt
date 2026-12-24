package com.barefootbird.birdaddon

import com.barefootbird.birdaddon.commands.debugCommand
import com.barefootbird.birdaddon.commands.extraStatsCommand
import com.barefootbird.birdaddon.commands.mainCommand
import com.barefootbird.birdaddon.commands.waypointCommand
import com.barefootbird.birdaddon.features.BearWaypoint
import com.barefootbird.birdaddon.features.BowWaypoint
import com.barefootbird.birdaddon.features.CaveWaypoint
import com.barefootbird.birdaddon.features.LeafWaypoint
import com.barefootbird.birdaddon.features.CustomWaypoints
import com.barefootbird.birdaddon.features.DecoyWaypoint
import com.barefootbird.birdaddon.features.ExtraStats
import com.barefootbird.birdaddon.features.HideMessages
import com.barefootbird.birdaddon.features.Titles
import com.barefootbird.birdaddon.core.ModuleManager
import com.barefootbird.birdaddon.core.Scheduler
import com.barefootbird.birdaddon.core.config.ModConfig
import com.barefootbird.birdaddon.core.render.RoundedRectRenderer
import com.barefootbird.birdaddon.core.render.WorldRender
import com.barefootbird.birdaddon.core.events.EventBus
import com.barefootbird.birdaddon.core.events.EventHooks
import com.barefootbird.birdaddon.features.Highlight
import com.barefootbird.birdaddon.features.MobCounters
import com.barefootbird.birdaddon.features.OverkillDisplay
import com.barefootbird.birdaddon.features.Rabbits
import com.barefootbird.birdaddon.features.Timer
import com.barefootbird.birdaddon.features.HideCrowd
import com.barefootbird.birdaddon.features.HideArmorStands
import com.barefootbird.birdaddon.features.HideParticles
import com.barefootbird.birdaddon.features.Sounds
import com.barefootbird.birdaddon.features.BearSplits
import com.barefootbird.birdaddon.features.BearTimer
import com.barefootbird.birdaddon.features.Tac
import com.barefootbird.birdaddon.features.ThornStunTimer
import com.barefootbird.birdaddon.features.Trajectories
import com.barefootbird.birdaddon.state.BowTracker
import com.barefootbird.birdaddon.state.Boss
import com.barefootbird.birdaddon.core.Ping
import com.barefootbird.birdaddon.state.Islands
import com.barefootbird.birdaddon.state.BearTracker
import com.barefootbird.birdaddon.state.M4Area
import com.barefootbird.birdaddon.state.Dungeon
import com.barefootbird.birdaddon.state.Mobs
import com.barefootbird.birdaddon.state.DecoySpots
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
        listOf(Scheduler, Dungeon, Islands, Boss, M4Area).forEach { EventBus.subscribe(it, alwaysOn = true) }
        // Only run in the F4/M4 boss and on the practice islands
        listOf(Mobs, DecoySpots, ParticleTrails, BowTracker, BearTracker, Ping).forEach { EventBus.subscribe(it) }

        // Register modules by adding to the list
        ModuleManager.register(
            BearTimer, BearSplits, Highlight, Timer, ThornStunTimer, OverkillDisplay,
            Titles, MobCounters, Tac, HideMessages, ExtraStats, Sounds, HideParticles, HideArmorStands, HideCrowd, Trajectories,
            Rabbits,
            CustomWaypoints, BearWaypoint, BowWaypoint, DecoyWaypoint, CaveWaypoint, LeafWaypoint,
        )
    }
}
