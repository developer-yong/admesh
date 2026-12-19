package io.admesh.sdk.internal

import android.util.Log

internal object AdMeshLog {
    private const val TAG = "AdMesh"
    var debug: Boolean = false

    fun d(message: String) {
        if (debug) Log.d(TAG, message)
    }

    fun i(message: String) {
        Log.i(TAG, message)
    }

    fun w(message: String, throwable: Throwable? = null) {
        if (throwable == null) Log.w(TAG, message) else Log.w(TAG, message, throwable)
    }

    fun e(message: String, throwable: Throwable? = null) {
        if (throwable == null) Log.e(TAG, message) else Log.e(TAG, message, throwable)
    }
}
