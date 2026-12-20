package com.barefootbird.birdaddon.state

import com.barefootbird.birdaddon.core.Debug
import com.barefootbird.birdaddon.core.Vec2
import com.barefootbird.birdaddon.core.events.EntityEvent
import com.barefootbird.birdaddon.core.events.LevelEvent
import com.barefootbird.birdaddon.core.events.on
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.monster.skeleton.Skeleton
import net.minecraft.world.entity.monster.skeleton.WitherSkeleton
import net.minecraft.world.entity.monster.zombie.Zombie
import net.minecraft.world.entity.player.Player
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3

/**
 * The crowd NPCs in the stands that decoys go on, and the best decoy spot taken by one of them, with the spot to
 * right click for cave from there. Runs on the game thread, from entity loads.
 */
object DecoySpots {
    /** The crowd NPCs in the stands. */
    val npcs: MutableSet<Entity> = mutableSetOf()

    /** Where the NPC on the best spot stands, or null until one is found. */
    var bestSpot: Vec3? = null
        private set

    /** Where to right click for cave, if the best spot has one. */
    var caveSpot: Vec3? = null
        private set

    // x and z of the spots, best first.
    private val spots = listOf(
        Vec2(26, 29), Vec2(29, 26), Vec2(31, 28), Vec2(27, 32), // front 4
        Vec2(21, 31), Vec2(32, 21), Vec2(19, 33), Vec2(33, 19), // side 4
        Vec2(30, 32), Vec2(33, 30), Vec2(27, 35), // mid left 3
        Vec2(32, 34), Vec2(35, 31), Vec2(29, 36), // back left 3
        Vec2(34, 24), Vec2(35, 27), Vec2(37, 27), // right 3
        Vec2(27, 38), Vec2(24, 37), Vec2(21, 36), Vec2(24, 40), // some extra left ones just in case
    )

    private val caves = mapOf(
        Vec2(26, 29) to Vec3(28.0, 75.5, 28.0),
        Vec2(29, 26) to Vec3(28.0, 75.5, 28.0),
        Vec2(31, 28) to Vec3(29.0, 75.5, 29.0),
        Vec2(27, 32) to Vec3(29.0, 75.5, 29.0),
        Vec2(21, 31) to Vec3(20.0, 76.5, 30.0),
        Vec2(32, 21) to Vec3(29.0, 76.5, 22.0),
    )

    /** Index in [spots] of [bestSpot]; only better spots are checked after it. */
    private var bestIndex = spots.size

    private val stands = AABB(-36.0, 77.0, -36.0, 47.0, 83.0, 47.0)

    private val npcNames = setOf("Lost Adventurer", "Crypt Souleater", "Crypt Dreadlord", "Diamond Guy") // Diamond Guy = Angry Archaeologist

    private fun isNpc(entity: Entity) = when (entity) {
        is Zombie, is Skeleton, is WitherSkeleton -> true
        is Player -> entity.gameProfile.name in npcNames
        else -> false
    }

    private fun add(entity: Entity) {
        npcs.add(entity)
        for (index in 0 until bestIndex) {
            val spot = spots[index]
            if (spot.x + 0.5 == entity.x && spot.z + 0.5 == entity.z) {
                bestIndex = index
                bestSpot = entity.position()
                caveSpot = caves[spot]
                return
            }
        }
    }

    private fun reset() {
        npcs.clear()
        bestIndex = spots.size
        bestSpot = null
        caveSpot = null
    }

    init {
        on<EntityEvent.Load> {
            if (!Dungeon.isFloor(4) && !Debug.disableBossChecks) return@on
            if (isNpc(entity) && entity.boundingBox.intersects(stands)) add(entity)
        }

        on<EntityEvent.Unload> { npcs.remove(entity) }

        on<EntityEvent.Resync> { npcs.clear() }

        on<LevelEvent.Load> { reset() }
    }
}
