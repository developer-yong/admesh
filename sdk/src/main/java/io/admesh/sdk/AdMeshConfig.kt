package io.admesh.sdk

data class AdMeshConfig(
    val appId: String,
    val debug: Boolean = false,
    val testMode: Boolean = false,
    val privacy: PrivacyConfig = PrivacyConfig(),
    val placements: List<Placement> = emptyList(),
    val networkAppIds: Map<AdNetwork, String> = emptyMap(),
    val initTimeoutMs: Long = 5_000L,
)
