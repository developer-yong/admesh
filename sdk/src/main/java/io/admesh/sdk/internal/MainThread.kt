package io.admesh.sdk.internal

import android.os.Handler
import android.os.Looper

internal object MainThread {
    private val handler = Handler(Looper.getMainLooper())

    fun post(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            handler.post(block)
        }
    }

    fun postDelayed(delayMs: Long, block: () -> Unit): Runnable {
        val runnable = Runnable(block)
        handler.postDelayed(runnable, delayMs)
        return runnable
    }

    fun cancel(runnable: Runnable?) {
        if (runnable != null) handler.removeCallbacks(runnable)
    }
}
