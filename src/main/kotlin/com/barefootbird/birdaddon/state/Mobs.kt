package com.barefootbird.birdaddon.state

import com.barefootbird.birdaddon.features.impl.m4.Highlight
import com.barefootbird.birdaddon.core.Debug
import com.barefootbird.birdaddon.core.events.EntityEvent
import com.barefootbird.birdaddon.core.events.onReceive
import com.barefootbird.birdaddon.core.events.LevelEvent
import com.barefootbird.birdaddon.core.events.on
import com.barefootbird.birdaddon.core.Colors
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.ambient.Bat
import net.minecraft.world.entity.animal.chicken.Chicken
import net.minecraft.world.entity.animal.cow.Cow
import net.minecraft.world.entity.animal.rabbit.Rabbit
import net.minecraft.world.entity.animal.sheep.Sheep
import net.minecraft.world.entity.animal.wolf.Wolf
import net.minecraft.world.entity.decoration.ArmorStand
import net.minecraft.world.entity.monster.Ghast
import net.minecraft.world.entity.player.Player
import net.minecraft.world.phys.AABB
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket
import java.util.concurrent.ConcurrentHashMap

object Mobs {

    val animalTypes = listOf(
        Cow::class.java, Sheep::class.java, Chicken::class.java,
        Bat::class.java, Wolf::class.java, Rabbit::class.java
    )

    fun mobColorFor(entity: Class<out Entity>) = when (entity) {
        Cow::class.java -> Highlight.cowColor
        Sheep::class.java -> Highlight.sheepColor
        Chicken::class.java -> Highlight.chickenColor
        Bat::class.java -> Highlight.batColor
        Wolf::class.java -> Highlight.wolfColor
        Rabbit::class.java -> Highlight.rabbitColor
        else -> Colors.WHITE
    }

    fun mobNameFor(entity: Class<out Entity>, short: Boolean = false): String {
        return if (short) {
            when (entity) {
                Bat::class.java -> "B"
                Chicken::class.java -> "Ch"
                Cow::class.java -> "C"
                Sheep::class.java -> "S"
                Rabbit::class.java -> "R"
                Wolf::class.java -> "W"
                else -> "N/A"
            }
        } else {
            when (entity) {
                Bat::class.java -> "Bats"
                Chicken::class.java -> "Chickens"
                Cow::class.java -> "Cows"
                Sheep::class.java -> "Sheep"
                Rabbit::class.java -> "Rabbits"
                Wolf::class.java -> "Wolves"
                else -> "N/A"
            }
        }
    }

    private val searchBox = AABB(-36.0, 68.0, -36.0, 47.0, 110.0, 47.0) // m4 arena size

    // Everything below is changed on the game thread, under `lock`, as entities are added and removed.
    // Reads can come from other threads too, so they take the lock and get immutable snapshots.
    private val lock = Any()
    private val tracked = HashMap<Class<out Entity>, LinkedHashSet<Entity>>()
    private val armorStands = LinkedHashSet<ArmorStand>()
    private var thornEntity: Ghast? = null
    private var bearEntity: Player? = null

    /** Ids of tracked entities, so their data updates (death, name, invisibility) can mark the snapshots stale. */
    private val trackedIds: MutableSet<Int> = ConcurrentHashMap.newKeySet()
    @Volatile private var dirty = true

    private var animalsView: Map<Class<out Entity>, Set<Entity>> = emptyMap()
    private var bowsView: Set<ArmorStand> = emptySet()

    /** Alive animals of this type in the arena. Invisible bats aren't counted. */
    fun animalsOf(type: Class<out Entity>): Set<Entity> = synchronized(lock) { refresh(); animalsView[type].orEmpty() }

    val bows: Set<ArmorStand> get() = synchronized(lock) { refresh(); bowsView }
    val thorn: Ghast? get() = thornEntity?.takeIf { it.isAlive }
    val bear: Player? get() = bearEntity?.takeIf { it.isAlive }

    /** Rebuilds the snapshots if anything changed. Called with `lock` held. */
    private fun refresh() {
        if (!dirty) return
        dirty = false
        animalsView = tracked.mapValues { (type, entities) ->
            entities.filter { it.isAlive && !(type == Bat::class.java && it.isInvisible) }.toSet()
        }
        bowsView = armorStands.filter { it.isAlive && it.name.string == "Spirit Bow" }.toSet()
    }

    private fun add(entity: Entity) {
        if (!entity.boundingBox.intersects(searchBox)) return
        synchronized(lock) {
            when (entity) {
                is ArmorStand -> armorStands.add(entity)
                is Ghast -> thornEntity = entity
                is Player -> if (entity.gameProfile.name == "Spirit Bear") bearEntity = entity else return
                else -> {
                    val type = animalTypes.firstOrNull { it.isInstance(entity) } ?: return
                    tracked.getOrPut(type) { LinkedHashSet() }.add(entity)
                }
            }
            trackedIds.add(entity.id)
            dirty = true
        }
    }

    private fun remove(entity: Entity) {
        if (!trackedIds.remove(entity.id)) return
        synchronized(lock) {
            tracked.values.forEach { it.remove(entity) }
            armorStands.remove(entity)
            if (thornEntity === entity) thornEntity = null
            if (bearEntity === entity) bearEntity = null
            dirty = true
        }
    }

    private fun clear() = synchronized(lock) {
        tracked.clear()
        armorStands.clear()
        thornEntity = null
        bearEntity = null
        trackedIds.clear()
        dirty = true
    }

    init {
        on<LevelEvent.Load> { clear() }
        on<EntityEvent.Resync> { clear() }

        on<EntityEvent.Load> {
            // The gate is also open on the practice islands; only track the real arena.
            if (Dungeon.isFloor(4) || Debug.disableBossChecks) add(entity)
        }

        on<EntityEvent.Unload> { remove(entity) }

        // Deaths, names and invisibility arrive as entity data after the entity is added.
        onReceive<ClientboundSetEntityDataPacket> {
            if (id() in trackedIds) dirty = true
        }
    }
}
