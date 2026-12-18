package com.barefootbird.birdaddon.features.impl.m4

import com.barefootbird.birdaddon.core.Category
import com.odtheking.odin.clickgui.settings.impl.BooleanSetting
import com.barefootbird.birdaddon.core.events.RenderExtractEvent
import com.barefootbird.birdaddon.core.events.TickEvent
import com.barefootbird.birdaddon.core.events.LevelEvent
import com.barefootbird.birdaddon.core.events.on
import com.barefootbird.birdaddon.core.Module
import com.barefootbird.birdaddon.core.Colors
import com.barefootbird.birdaddon.core.Vec2
import com.barefootbird.birdaddon.state.BearTracker
import com.barefootbird.birdaddon.state.BossLifecycle
import com.odtheking.odin.clickgui.settings.impl.SelectorSetting
import com.barefootbird.birdaddon.core.render.BoxStyle
import com.barefootbird.birdaddon.core.render.drawStyledBox
import com.odtheking.odin.utils.skyblock.dungeon.DungeonClass
import com.odtheking.odin.utils.skyblock.dungeon.DungeonUtils
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.monster.skeleton.Skeleton
import net.minecraft.world.entity.monster.skeleton.WitherSkeleton
import net.minecraft.world.entity.monster.zombie.Zombie


import net.minecraft.world.entity.player.Player
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3


object Decoy: Module(
    name = "Decoy",
    key = null,
    description = "Thing for m4 decoys",
    category = Category.M4
) {
    private val highlightBestDecoySpot by BooleanSetting("Show best decoy spot", true, desc = "Highlights the best available decoy spot")
    private val hideDecoySpotAfterB1 by BooleanSetting("Hide decoy highlight after b1", true, desc = "Stops highlighting the decoy spot once b2 starts spawning")

    private val showCave by BooleanSetting("Show cave spot", true, desc = "Highlights where you should rcm for cave")
    private val renderStyle by SelectorSetting(
        "Render Style",
        BoxStyle.OUTLINE,
        desc = "Style of the box."
    )
    private val depth by BooleanSetting("Depth", true, desc = "depth")
    private val onlyShowOnBers by BooleanSetting("Only Show On Bers", true, desc = "Only shows the waypoints when playing bers class")

    // x + z coords of the spots in order of best to worst
    private val bestSpots = listOf(
        Vec2(26, 29), Vec2(29, 26), Vec2(31, 28), Vec2(27, 32), // front 4
        Vec2(21, 31), Vec2(32, 21), Vec2(19, 33), Vec2(33, 19), // side 4
        Vec2(30, 32), Vec2(33, 30), Vec2(27, 35), // mid left 3
        Vec2(32, 34), Vec2(35, 31), Vec2(29, 36), // back left 3
        Vec2(34, 24), Vec2(35, 27), Vec2(37, 27), // right 3
        Vec2(27, 38), Vec2(24, 37), Vec2(21, 36), Vec2(24, 40), // some extra left ones just in case
    )

    private val caveSpots = mapOf(
        Vec2(26, 29) to Vec3(28.0, 75.5, 28.0),
        Vec2(29, 26) to Vec3(28.0, 75.5, 28.0),
        Vec2(31, 28) to Vec3(29.0, 75.5, 29.0),
        Vec2(27, 32) to Vec3(29.0, 75.5, 29.0),
        Vec2(21, 31) to Vec3(20.0, 76.5, 30.0),
        Vec2(32, 21) to Vec3(29.0, 76.5, 22.0),
    )

    private var bestSpotIndex = 100
    private var bestSpot: Vec3? = null
    private var caveSpot: Vec3? = null

    private val searchBox = AABB(-36.0, 77.0, -36.0, 47.0, 83.0, 47.0)

    val npcs: MutableSet<Entity> = mutableSetOf()

    private fun addNpc(entity: Entity) {
        npcs.add(entity)

        if (highlightBestDecoySpot) {
            bestSpots.forEachIndexed { index, spot ->
                if (index >= bestSpotIndex) {
                    return
                }
                if (spot.x + 0.5 == entity.x && spot.z + 0.5 == entity.z) {
                    bestSpotIndex = index
                    bestSpot = entity.position()
                    caveSpot = caveSpots[Vec2(spot.x, spot.z)]
                }
            }
        }
    }

    init {

        on<TickEvent.Server> {
            if (!BossLifecycle.inBoss()) return@on

            runCatching {
                val allEntities = mc.level?.getEntities(null, searchBox)?.toList() ?: emptyList()
                allEntities.forEach { entity ->
                    if (entity is Zombie) addNpc(entity)
                    if (entity is Skeleton) addNpc(entity)
                    if (entity is WitherSkeleton) addNpc(entity)
                    if (entity is Player) {
                        if (entity.gameProfile.name == "Lost Adventurer") addNpc(entity)
                        if (entity.gameProfile.name == "Crypt Souleater") addNpc(entity)
                        if (entity.gameProfile.name == "Crypt Dreadlord") addNpc(entity)
                        if (entity.gameProfile.name == "Diamond Guy") addNpc(entity) // Angry Archaeologist
                    }
                }
            }
        }

        on<RenderExtractEvent> {
            if (!BossLifecycle.inBoss()) return@on
            if (onlyShowOnBers && DungeonUtils.currentDungeonPlayer.clazz != DungeonClass.BERSERK) return@on
            if (highlightBestDecoySpot && bestSpot != null && (!hideDecoySpotAfterB1 || BearTracker.spawnTimes.isEmpty())) {
                val box = AABB(bestSpot!!.x - 0.5, bestSpot!!.y, bestSpot!!.z - 0.5, bestSpot!!.x + 0.5, bestSpot!!.y, bestSpot!!.z + 0.5)
                drawStyledBox(box, Colors.MINECRAFT_RED, renderStyle, depth)
            }
            if (showCave && caveSpot != null && BearTracker.spawnStartTimes.size >= 4 && BearTracker.spawnStartTimes.size < 6) {
                val box = AABB(caveSpot!!.x, caveSpot!!.y, caveSpot!!.z, caveSpot!!.x + 1, caveSpot!!.y, caveSpot!!.z + 1)
                drawStyledBox(box, Colors.MINECRAFT_RED, renderStyle, depth)
            }
        }

        on<LevelEvent.Load> {
            bestSpotIndex = 100
            bestSpot = null // placeholder value
            npcs.clear()
        }
    }
}
