package com.barefootbird.birdaddon.core

import com.barefootbird.birdaddon.core.events.LevelEvent
import com.barefootbird.birdaddon.core.events.TickEvent
import com.barefootbird.birdaddon.core.events.on
import com.barefootbird.birdaddon.core.events.onReceive
import net.minecraft.network.protocol.ping.ClientboundPongResponsePacket
import net.minecraft.network.protocol.ping.ServerboundPingRequestPacket
import net.minecraft.util.Util
import java.util.concurrent.ConcurrentHashMap

/**
 * Round trip time to the server, measured with the same ping packets the debug screen's ping chart uses.
 * Hypixel doesn't put real latency in the tab list.
 *
 * Only measures while something has asked for [ms] in the last few seconds, once a second.
 */
object Ping {
    private const val KEEP_MEASURING_NANOS = 5_000_000_000L

    /** The median of the last few round trips in milliseconds, or 0 before the first reply. */
    val ms: Long
        get() {
            lastAsked = System.nanoTime()
            return measured
        }

    @Volatile private var measured = 0L
    @Volatile private var lastAsked = Long.MIN_VALUE / 2
    private val sent: MutableSet<Long> = ConcurrentHashMap.newKeySet()
    /** Network thread only. */
    private val samples = ArrayDeque<Long>()
    private var ticks = 0

    init {
        on<TickEvent.End> {
            if (ticks++ % 20 != 0 || System.nanoTime() - lastAsked > KEEP_MEASURING_NANOS) return@on
            val connection = mc.connection ?: return@on
            if (sent.size > 10) sent.clear()
            val time = Util.getMillis()
            sent += time
            connection.send(ServerboundPingRequestPacket(time))
        }

        onReceive<ClientboundPongResponsePacket> {
            if (!sent.remove(time())) return@onReceive
            samples.addLast(Util.getMillis() - time())
            if (samples.size > 5) samples.removeFirst()
            // The median, so one slow reply doesn't throw anything off.
            measured = samples.sorted()[samples.size / 2]
        }

        on<LevelEvent.Load> { sent.clear() }
    }
}
