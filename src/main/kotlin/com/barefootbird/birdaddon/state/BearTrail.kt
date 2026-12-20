package com.barefootbird.birdaddon.state

import net.minecraft.world.phys.Vec3
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToLong

/**
 * The dust trail a spawning bear leaves, and what a few of its particles say about when and where the bear appears.
 *
 * The trail starts 1.72 above Thorn, one particle per server tick. It curves down towards the middle for
 * [ARC_STEPS] steps, then heads straight for [Arena.MIDDLE] in steps of exactly [STEP], stopping before a step
 * would land closer than [END_DISTANCE]. The bear appears on the last particle.
 *
 * Any point known to be on the straight part, and the tick it was at, gives everything else (see [lockStraight]).
 * There are two ways to find one: two particles a whole number of steps apart on a line to the middle
 * ([isStraightStep]), or one or two particles from the curve, which can be followed to its end ([findArc]).
 */
object BearTrail {
    data class Particle(val pos: Vec3, val tick: Int)

    /**
     * The straight part of a trail: [start] at [startTick], running to the last particle [end]. The bear appears on
     * [spawnTick]. Ticks are [Boss.ticks].
     */
    data class Lock(val start: Vec3, val startTick: Int, val end: Vec3, val spawnTick: Int) {
        /** Where the bear's feet will be: under the last particle, snapped to a 1/32 grid. */
        val spawnSpot: Vec3 get() = Vec3(floor(end.x * 32) / 32, SPAWN_Y, floor(end.z * 32) / 32)
    }

    const val STEP = 0.5
    const val SPAWN_Y = 69.85

    /**
     * Over 45 F4 bears the closest last particle was 0.929 from the middle, and the furthest step that never came
     * was 0.909, so the cut-off is between the two.
     */
    const val END_DISTANCE = 0.92

    private val target = Arena.MIDDLE

    /** [pos] is on the straight part at [tick]. Null if it's already past the end. */
    fun lockStraight(pos: Vec3, tick: Int): Lock? {
        val toTarget = target.subtract(pos)
        val distance = toTarget.length()
        val steps = floor((distance - END_DISTANCE) / STEP).toInt()
        if (steps < 0) return null
        val end = pos.add(toTarget.scale(STEP * steps / distance))
        return Lock(pos, tick, end, tick + steps)
    }

    /**
     * Whether [b] is a whole number of steps on from [a], heading straight for the middle. The curve's steps never
     * point at the middle, so this only matches the straight part.
     */
    fun isStraightStep(a: Particle, b: Particle): Boolean {
        val step = b.pos.subtract(a.pos)
        val length = step.length()
        val steps = (length / STEP).roundToLong()
        if (steps < 1 || abs(length - STEP * steps) > 0.005) return false
        val toTarget = target.subtract(a.pos)
        if (step.dot(toTarget) <= 0) return false
        return step.cross(toTarget).lengthSqr() <= 1e-8 * step.lengthSqr()
    }

    // The curve depends only on how far its first particle is from the middle, horizontally (L0). Particle n sits
    // IN[n] + IN_PER_BLOCK[n] * L0 closer to the middle than the first, and UP[n] + UP_PER_BLOCK[n] * L0 above it, to within
    // 0.006 (fitted on 13 F4 trails with L0 between 22.3 and 25.1).
    const val ARC_STEPS = 19
    private val IN = doubleArrayOf(
        0.000000, 0.273757, 0.532014, 0.775854, 1.006357, 1.224582, 1.431535, 1.628205, 1.815527, 1.994380,
        2.165602, 2.329986, 2.488300, 2.641263, 2.789569, 2.933889, 3.074882, 3.213204, 3.349491, 3.484407,
    )
    private val IN_PER_BLOCK = doubleArrayOf(
        0.000000, 0.005678, 0.011679, 0.017971, 0.024522, 0.031303, 0.038289, 0.045454, 0.052776, 0.060236,
        0.067815, 0.075499, 0.083272, 0.091122, 0.099036, 0.107006, 0.115020, 0.123070, 0.131148, 0.139243,
    )
    private val UP = doubleArrayOf(
        0.000000, 0.471248, 0.881809, 1.233368, 1.527150, 1.764462, 1.946234, 2.073367, 2.146525, 2.166353,
        2.133416, 2.048086, 1.910774, 1.721838, 1.481526, 1.190103, 0.847764, 0.454733, 0.011122, -0.482792,
    )
    private val UP_PER_BLOCK = doubleArrayOf(
        0.000000, 0.008031, 0.016057, 0.024049, 0.031992, 0.039867, 0.047666, 0.055382, 0.063015, 0.070562,
        0.078024, 0.085407, 0.092715, 0.099953, 0.107128, 0.114248, 0.121323, 0.128358, 0.135367, 0.142355,
    )

    /** How far up the step from particle n to n + 1 goes. The ranges don't overlap, so one step says which n it is. */
    private val RISE_PER_STEP = listOf(
        0.638284..0.685012, 0.577508..0.624221, 0.517739..0.564361, 0.458901..0.505385, 0.400910..0.447204,
        0.343705..0.389785, 0.287210..0.333060, 0.231385..0.276992, 0.176156..0.221526, 0.121499..0.166625,
        0.067353..0.112266, 0.013711..0.058402, -0.039481..0.005019, -0.092238..-0.047921, -0.144576..-0.100411,
        -0.196525..-0.152482, -0.248069..-0.204148, -0.299247..-0.255395, -0.350028..-0.306230,
    )

    /** The height of the first particle, which often never arrives. */
    private val FIRST_Y = 85.69..85.76
    /** Every particle on the curve before its last step. */
    private val ARC_Y = 85.6..90.5

    /**
     * Looks for the curve in [recent] particles and [latest]: the first particle and the one after it, or any two
     * in a row. [spawnStart] is the tick the bear started spawning; curves that didn't start near it are other dust.
     */
    fun findArc(recent: List<Particle>, latest: Particle, spawnStart: Int): Lock? {
        for (p in recent) {
            val ticks = latest.tick - p.tick
            if (p.pos.y in FIRST_Y && ticks in 1..3 && isArcStep(p, latest, 0.38..0.44, 0.62..0.70, 0.999)) {
                followArc(p, 0, spawnStart)?.let { return it }
            }
            if (ticks != 1 || p.pos.y !in ARC_Y) continue
            if (!isArcStep(p, latest, 0.30..0.43, -0.40..0.69, 0.9995)) continue
            val n = RISE_PER_STEP.indexOfFirst { latest.pos.y - p.pos.y in it }
            if (n >= 0) followArc(p, n, spawnStart)?.let { return it }
        }
        return null
    }

    /** Whether [b] could be the step after [a] on the curve: this far across and up, and pointing at the middle. */
    private fun isArcStep(
        a: Particle,
        b: Particle,
        across: ClosedFloatingPointRange<Double>,
        up: ClosedFloatingPointRange<Double>,
        minCos: Double,
    ): Boolean {
        if (b.pos.y - a.pos.y !in up) return false
        val dx = b.pos.x - a.pos.x
        val dz = b.pos.z - a.pos.z
        val step = hypot(dx, dz)
        if (step !in across) return false
        val inX = target.x - a.pos.x
        val inZ = target.z - a.pos.z
        return (dx * inX + dz * inZ) / (step * hypot(inX, inZ)) > minCos
    }

    /** [p] is particle [n] of the curve: follow it to the curve's end, where the straight part begins. */
    private fun followArc(p: Particle, n: Int, spawnStart: Int): Lock? {
        val firstTick = p.tick - n
        if (firstTick < spawnStart - 2 || firstTick > spawnStart + 4) return null
        val inX = target.x - p.pos.x
        val inZ = target.z - p.pos.z
        val fromMiddle = hypot(inX, inZ)
        val l0 = (fromMiddle + IN[n]) / (1 - IN_PER_BLOCK[n])
        val across = IN[ARC_STEPS] - IN[n] + (IN_PER_BLOCK[ARC_STEPS] - IN_PER_BLOCK[n]) * l0
        val up = UP[ARC_STEPS] - UP[n] + (UP_PER_BLOCK[ARC_STEPS] - UP_PER_BLOCK[n]) * l0
        val end = Vec3(p.pos.x + inX / fromMiddle * across, p.pos.y + up, p.pos.z + inZ / fromMiddle * across)
        return lockStraight(end, firstTick + ARC_STEPS)
    }
}
