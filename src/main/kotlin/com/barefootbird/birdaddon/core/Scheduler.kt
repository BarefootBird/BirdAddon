package com.barefootbird.birdaddon.core

import com.barefootbird.birdaddon.core.events.TickEvent
import com.barefootbird.birdaddon.core.events.on
import java.util.concurrent.CopyOnWriteArrayList

/** Runs [task] once after [ticks] client ticks (or server ticks if [serverTick]). 0 means the next tick. */
fun schedule(ticks: Int, serverTick: Boolean = false, task: () -> Unit) {
    Scheduler.add(Scheduler.Task(ticks, task), serverTick)
}

object Scheduler {
    class Task(var ticksLeft: Int, val run: () -> Unit)

    private val clientTasks = CopyOnWriteArrayList<Task>()
    private val serverTasks = CopyOnWriteArrayList<Task>()

    fun add(task: Task, serverTick: Boolean) {
        if (serverTick) serverTasks.add(task) else clientTasks.add(task)
    }

    private fun runDue(tasks: MutableList<Task>) {
        for (task in tasks) {
            if (--task.ticksLeft > 0) continue
            tasks.remove(task)
            runCatching(task.run).onFailure { logError(it, this) }
        }
    }

    init {
        on<TickEvent.End> { runDue(clientTasks) }
        on<TickEvent.Server> { runDue(serverTasks) }
    }
}
