package io.admesh.sdk.mediation

import android.content.Context
import io.admesh.sdk.AdError
import io.admesh.sdk.AdFormat
import io.admesh.sdk.AdMeshConfig
import io.admesh.sdk.AdNetwork
import io.admesh.sdk.AdSource
import io.admesh.sdk.Placement
import io.admesh.sdk.PrivacyConfig
import io.admesh.sdk.adapter.AdapterBidCallback
import io.admesh.sdk.adapter.AdapterInitCallback
import io.admesh.sdk.adapter.AdapterLoadCallback
import io.admesh.sdk.adapter.AdapterRegistry
import io.admesh.sdk.adapter.BidResult
import io.admesh.sdk.adapter.LoadedAd
import io.admesh.sdk.internal.AdMeshLog
import io.admesh.sdk.internal.FrequencyCapper
import io.admesh.sdk.internal.MainThread
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

internal class MediationEngine(
    private val context: Context,
    private var config: AdMeshConfig,
    private val registry: AdapterRegistry,
    private val frequencyCapper: FrequencyCapper,
) {
    fun initializeNetworks() {
        val used = config.placements.flatMap { it.sources }.map { it.network }.toSet()
        used.forEach { network ->
            val adapter = registry.get(network) ?: return@forEach
            if (!adapter.isSdkPresent()) {
                AdMeshLog.w("${network.displayName} SDK not found, skip init")
                return@forEach
            }
            val appId = config.networkAppIds[network] ?: config.appId
            adapter.initialize(
                context = context,
                appId = appId,
                privacy = config.privacy,
                debug = config.debug,
                callback = object : AdapterInitCallback {
                    override fun onInitSuccess() {
                        AdMeshLog.i("${network.displayName} initialized")
                    }

                    override fun onInitFailed(message: String) {
                        AdMeshLog.w("${network.displayName} init failed: $message")
                    }
                },
            )
        }
    }

    fun updatePrivacy(privacy: PrivacyConfig) {
        config = config.copy(privacy = privacy)
        registry.all().forEach { it.updatePrivacy(privacy) }
    }

    fun canShow(placement: Placement): Boolean =
        frequencyCapper.canShow(placement.id, placement.maxShowsPerHour)

    fun recordShow(placement: Placement) {
        frequencyCapper.recordShow(placement.id)
    }

    fun load(
        placementId: String,
        expected: AdFormat,
        callback: (Result<LoadedAd>) -> Unit,
    ) {
        val placement = config.placements.firstOrNull { it.id == placementId }
        if (placement == null) {
            MainThread.post { callback(Result.failure(AdMeshException(AdError.invalidPlacement(placementId)))) }
            return
        }
        if (placement.format != expected) {
            MainThread.post {
                callback(
                    Result.failure(
                        AdMeshException(
                            AdError(AdError.INVALID_PLACEMENT, "Placement $placementId is ${placement.format}, expected $expected"),
                        ),
                    ),
                )
            }
            return
        }
        if (!canShow(placement)) {
            MainThread.post {
                callback(Result.failure(AdMeshException(AdError(AdError.FREQUENCY_CAPPED, "Placement $placementId is frequency capped"))))
            }
            return
        }

        collectBids(placement) { bids ->
            val ordered = rankSources(placement, bids)
            loadWaterfall(placement, ordered, bids, 0, mutableListOf(), callback)
        }
    }

    private fun collectBids(
        placement: Placement,
        done: (Map<AdSource, BidResult>) -> Unit,
    ) {
        val bidding = placement.sources.filter { it.bidding }
        if (bidding.isEmpty()) {
            done(emptyMap())
            return
        }
        val results = mutableMapOf<AdSource, BidResult>()
        val remaining = AtomicInteger(bidding.size)
        val finished = AtomicBoolean(false)

        fun completeOnce() {
            if (remaining.decrementAndGet() <= 0 && finished.compareAndSet(false, true)) {
                MainThread.post { done(results.toMap()) }
            }
        }

        val timeout = MainThread.postDelayed(placement.bidTimeoutMs) {
            if (finished.compareAndSet(false, true)) {
                AdMeshLog.w("Bidding timeout for ${placement.id}")
                done(results.toMap())
            }
        }

        bidding.forEach { source ->
            val adapter = registry.get(source.network)
            if (adapter == null || !adapter.isSdkPresent() || !adapter.supports(placement.format)) {
                completeOnce()
                return@forEach
            }
            adapter.bid(
                context = context,
                format = placement.format,
                source = source,
                callback = object : AdapterBidCallback {
                    override fun onBid(result: BidResult) {
                        synchronized(results) { results[source] = result }
                        completeOnce()
                    }

                    override fun onBidFailed(message: String) {
                        AdMeshLog.d("Bid failed ${source.network.id}: $message")
                        completeOnce()
                    }
                },
            )
        }

        MainThread.postDelayed(placement.bidTimeoutMs + 50) {
            MainThread.cancel(timeout)
        }
    }

    private fun loadWaterfall(
        placement: Placement,
        ordered: List<AdSource>,
        bids: Map<AdSource, BidResult>,
        index: Int,
        errors: MutableList<String>,
        callback: (Result<LoadedAd>) -> Unit,
    ) {
        if (index >= ordered.size) {
            val detail = if (errors.isEmpty()) "no eligible sources" else errors.joinToString("; ")
            MainThread.post { callback(Result.failure(AdMeshException(AdError.noFill(detail)))) }
            return
        }
        val source = ordered[index]
        val adapter = registry.get(source.network)
        if (adapter == null) {
            errors += "${source.network.id}: adapter missing"
            loadWaterfall(placement, ordered, bids, index + 1, errors, callback)
            return
        }
        if (!adapter.isSdkPresent()) {
            errors += "${source.network.id}: sdk missing"
            loadWaterfall(placement, ordered, bids, index + 1, errors, callback)
            return
        }
        if (!adapter.supports(placement.format)) {
            errors += "${source.network.id}: format unsupported"
            loadWaterfall(placement, ordered, bids, index + 1, errors, callback)
            return
        }

        val completed = AtomicBoolean(false)
        val timeout = MainThread.postDelayed(source.timeoutMs) {
            if (completed.compareAndSet(false, true)) {
                errors += "${source.network.id}: timeout"
                loadWaterfall(placement, ordered, bids, index + 1, errors, callback)
            }
        }

        AdMeshLog.d("Loading ${placement.id} from ${source.network.id} / ${source.adUnitId}")
        adapter.load(
            context = context,
            format = placement.format,
            source = source,
            bid = bids[source],
            callback = object : AdapterLoadCallback {
                override fun onLoaded(ad: LoadedAd) {
                    if (completed.compareAndSet(false, true)) {
                        MainThread.cancel(timeout)
                        MainThread.post { callback(Result.success(ad)) }
                    } else {
                        ad.destroy()
                    }
                }

                override fun onFailed(message: String) {
                    if (completed.compareAndSet(false, true)) {
                        MainThread.cancel(timeout)
                        errors += "${source.network.id}: $message"
                        loadWaterfall(placement, ordered, bids, index + 1, errors, callback)
                    }
                }
            },
        )
    }

    companion object {
        fun rankSources(placement: Placement, bids: Map<AdSource, BidResult>): List<AdSource> {
            return placement.sources
                .filter { source ->
                    if (!source.bidding) true else bids.containsKey(source)
                }
                .sortedWith(
                    compareByDescending<AdSource> { source ->
                        bids[source]?.sourceEcpm ?: source.ecpm
                    }.thenBy { it.network.id },
                )
        }
    }
}

internal class AdMeshException(val error: AdError) : Exception(error.message)

internal fun Result<LoadedAd>.errorOrNull(): AdError? {
    val throwable = exceptionOrNull() ?: return null
    return (throwable as? AdMeshException)?.error
        ?: AdError(AdError.INTERNAL, throwable.message ?: "unknown error", cause = throwable)
}
