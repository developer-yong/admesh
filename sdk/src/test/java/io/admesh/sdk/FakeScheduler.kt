package io.admesh.sdk

import io.admesh.sdk.internal.TaskScheduler

internal class FakeScheduler : TaskScheduler {
    private var now = 0L
    private val delayed = mutableListOf<Task>()

    override fun post(block: () -> Unit) {
        block()
    }

    override fun postDelayed(delayMs: Long, block: () -> Unit): Any {
        val task = Task(now + delayMs, block)
        delayed += task
        return task
    }

    override fun cancel(token: Any?) {
        (token as? Task)?.cancelled = true
    }

    fun advance(ms: Long) {
        now += ms
        val due = delayed.filter { !it.cancelled && it.runAt <= now }.sortedBy { it.runAt }
        delayed.removeAll(due.toSet())
        due.forEach { it.block() }
    }

    private class Task(
        val runAt: Long,
        val block: () -> Unit,
        var cancelled: Boolean = false,
    )
}
