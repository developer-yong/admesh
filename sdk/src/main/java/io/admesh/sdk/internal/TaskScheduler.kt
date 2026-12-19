package io.admesh.sdk.internal

internal interface TaskScheduler {
    fun post(block: () -> Unit)
    fun postDelayed(delayMs: Long, block: () -> Unit): Any
    fun cancel(token: Any?)
}

internal object MainThreadScheduler : TaskScheduler {
    override fun post(block: () -> Unit) = MainThread.post(block)

    override fun postDelayed(delayMs: Long, block: () -> Unit): Any =
        MainThread.postDelayed(delayMs, block)

    override fun cancel(token: Any?) {
        MainThread.cancel(token as? Runnable)
    }
}
