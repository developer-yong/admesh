package io.admesh.sdk

data class Placement(
    val id: String,
    val format: AdFormat,
    val sources: List<AdSource>,
    val bidTimeoutMs: Long = 3_000L,
    val maxShowsPerHour: Int = 0,
)
