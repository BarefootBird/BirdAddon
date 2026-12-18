package com.barefootbird.birdaddon.features

import com.barefootbird.birdaddon.core.mc
import com.barefootbird.birdaddon.state.Arena
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.util.Mth
import net.minecraft.world.entity.EntityDimensions
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** How thrown animals and Terminator arrows fly, for [Trajectories]. */
internal object Flight {
    // Living entities in the air: horizontal speed is multiplied by 0.91 each tick, vertical by 0.98 after gravity.
    private const val AIR_DRAG = 0.91
    private const val GRAVITY = 0.08
    private const val VERTICAL_DRAG = 0.98

    // Arrows leave the bow at 3 blocks per tick, then each tick move, are slowed by 0.99, and fall by 0.05.
    private const val ARROW_SPEED = 3.0
    private const val ARROW_DRAG = 0.99
    private const val ARROW_GRAVITY = 0.05

    const val MAX_TICKS = 100
    private const val CURVE_STEPS = 4

    fun drag(v: Vec3) = Vec3(v.x * AIR_DRAG, (v.y - GRAVITY) * VERTICAL_DRAG, v.z * AIR_DRAG)

    /** The velocity one tick earlier, before drag and gravity. */
    fun undrag(v: Vec3) = Vec3(v.x / AIR_DRAG, v.y / VERTICAL_DRAG + GRAVITY, v.z / AIR_DRAG)

    /**
     * Feet positions for each tick of a flight, and whether it ended on the ground. [collide] trims a move
     * against the world's blocks.
     */
    fun fly(start: Vec3, startVelocity: Vec3, size: EntityDimensions, collide: (Vec3, AABB) -> Vec3): Pair<List<Vec3>, Boolean> {
        var pos = start
        var v = startVelocity
        var box = size.makeBoundingBox(pos)
        val feet = arrayListOf(pos)
        for (i in 0 until MAX_TICKS) {
            val move = collide(v, box)
            box = box.move(move)
            pos = pos.add(move)
            feet += pos
            if (v.y < 0 && move.y - v.y > 1e-7) return feet to true
            // Running into a wall stops movement along that axis.
            val next = drag(v)
            v = Vec3(if (abs(move.x - v.x) > 1e-7) 0.0 else next.x, next.y, if (abs(move.z - v.z) > 1e-7) 0.0 else next.z)
        }
        return feet to false
    }

    /** A Catmull-Rom curve through [points], so the path reads as one smooth line. */
    fun smooth(points: List<Vec3>): List<Vec3> {
        if (points.size < 3) return points
        val out = ArrayList<Vec3>(points.size * CURVE_STEPS)
        for (i in 0 until points.size - 1) {
            val p0 = points[max(i - 1, 0)]
            val p1 = points[i]
            val p2 = points[i + 1]
            val p3 = points[min(i + 2, points.size - 1)]
            for (s in 0 until CURVE_STEPS) {
                val t = s.toDouble() / CURVE_STEPS
                val t2 = t * t
                val t3 = t2 * t
                fun axis(a: Double, b: Double, c: Double, d: Double) =
                    0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t2 + (3 * b - a - 3 * c + d) * t3)
                out += Vec3(axis(p0.x, p1.x, p2.x, p3.x), axis(p0.y, p1.y, p2.y, p3.y), axis(p0.z, p1.z, p2.z, p3.z))
            }
        }
        out += points.last()
        return out
    }

    /** Ticks for an arrow to travel [distance] blocks, or null if it slows down before getting there. */
    fun arrowTicks(distance: Double): Double? {
        val x = 1 - distance * (1 - ARROW_DRAG) / ARROW_SPEED
        if (x <= 0) return null
        return ln(x) / ln(ARROW_DRAG)
    }

    /** How far an arrow has fallen after [ticks] ticks of flight. */
    fun arrowDrop(ticks: Double) =
        ARROW_GRAVITY / (1 - ARROW_DRAG) * (ticks - (1 - ARROW_DRAG.pow(ticks)) / (1 - ARROW_DRAG))

    /** The top of the first block at or below the given point that something could land on. Game thread only. */
    fun groundY(blockX: Double, fromY: Double, blockZ: Double): Double {
        val level = mc.level ?: return Arena.FLOOR_Y
        val x = Mth.floor(blockX)
        val z = Mth.floor(blockZ)
        val top = Mth.floor(fromY)
        for (y in top downTo top - 40) {
            val pos = BlockPos(x, y, z)
            val shape = level.getBlockState(pos).getCollisionShape(level, pos)
            if (!shape.isEmpty) return y + shape.max(Direction.Axis.Y)
        }
        return Arena.FLOOR_Y
    }
}
