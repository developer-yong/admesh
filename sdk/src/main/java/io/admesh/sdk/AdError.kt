package io.admesh.sdk

data class AdError(
    val code: Int,
    val message: String,
    val network: AdNetwork? = null,
    val cause: Throwable? = null,
) {
    companion object {
        const val NOT_INITIALIZED = 1000
        const val INVALID_PLACEMENT = 1001
        const val NO_FILL = 1002
        const val TIMEOUT = 1003
        const val NOT_READY = 1004
        const val SHOW_FAILED = 1005
        const val ADAPTER_MISSING = 1006
        const val SDK_MISSING = 1007
        const val INIT_FAILED = 1008
        const val FREQUENCY_CAPPED = 1009
        const val ALREADY_SHOWING = 1010
        const val INTERNAL = 1099

        fun notInitialized() = AdError(NOT_INITIALIZED, "AdMesh is not initialized")
        fun invalidPlacement(id: String) = AdError(INVALID_PLACEMENT, "Unknown placement: $id")
        fun noFill(detail: String) = AdError(NO_FILL, "No fill: $detail")
        fun timeout(network: AdNetwork?) = AdError(TIMEOUT, "Ad request timed out", network)
        fun notReady() = AdError(NOT_READY, "Ad is not ready to show")
        fun alreadyShowing() = AdError(ALREADY_SHOWING, "Ad is already showing")
        fun sdkMissing(network: AdNetwork) =
            AdError(SDK_MISSING, "${network.displayName} SDK is not on the classpath", network)
    }

    override fun toString(): String {
        val net = network?.id?.let { " [$it]" } ?: ""
        return "AdError($code$net: $message)"
    }
}
