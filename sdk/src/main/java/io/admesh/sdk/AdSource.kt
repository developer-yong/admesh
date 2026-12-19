package io.admesh.sdk

/**
 * One line item in a placement.
 *
 * @param network target ad network
 * @param adUnitId vendor ad unit / slot id
 * @param ecpm estimated or floor eCPM used to order waterfall and compare bids
 * @param bidding true if this source participates in client bidding
 * @param timeoutMs per-source load timeout
 * @param extras vendor-specific extras such as appId, gameId, placementId
 */
data class AdSource(
    val network: AdNetwork,
    val adUnitId: String,
    val ecpm: Double = 0.0,
    val bidding: Boolean = false,
    val timeoutMs: Long = 8_000L,
    val extras: Map<String, String> = emptyMap(),
)
