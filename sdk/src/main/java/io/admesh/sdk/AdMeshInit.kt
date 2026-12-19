package io.admesh.sdk

data class AdMeshInitResult(
    val readyNetworks: List<AdNetwork>,
    val failedNetworks: Map<AdNetwork, String>,
)

fun interface AdMeshInitCallback {
    fun onInitialized(result: AdMeshInitResult)
}

enum class NetworkInitState {
    PENDING,
    READY,
    FAILED,
    MISSING,
}
