package io.admesh.sdk.mediation

import android.content.Context
import io.admesh.sdk.AdError
import io.admesh.sdk.AdFormat
import io.admesh.sdk.AdMeshConfig
import io.admesh.sdk.AdMeshInitResult
import io.admesh.sdk.AdNetwork
import io.admesh.sdk.AdSource
import io.admesh.sdk.NetworkInitState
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
import io.admesh.sdk.internal.MainThreadScheduler
import io.admesh.sdk.internal.TaskScheduler
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

internal class MediationEngine(
    private val context: Context,
    private var config: AdMeshConfig,
    private val registry: AdapterRegistry,
    private val frequencyCapper: FrequencyCapper,
    private val scheduler: TaskScheduler = MainThreadScheduler,
) {
    private val initStates = mutableMapOf<AdNetwork, NetworkInitState>()
    private val initErrors = mutableMapOf<AdNetwork, String>()
    private val initWaiters = mutableListOf<(AdMeshInitResult) -> Unit>()
    private val inflightLoads = mutableMapOf<String, MutableList<(Result<LoadedAd>) -> Unit>>()
    private var initFinished = false

    fun initializeNetworks(onComplete: (AdMeshInitResult) -> Unit) {
        val used = config.placements.flatMap { it.sources }.map { it.network }.toMutableSet()
        used += AdNetwork.MOCK
        val pending = AtomicInteger(0)
        val completed = AtomicBoolean(false)

        fun finishOnce() {
            if (completed.compareAndSet(false, true)) {
                initFinished = true
                val result = currentInitResult()
                scheduler.post {
                    onComplete(result)
                    val waiters = synchronized(initWaiters) {
                        initWaiters.toList().also { initWaiters.clear() }
                    }
                    waiters.forEach { it(result) }
                }
            }
        }

        used.forEach { network ->
            val adapter = registry.get(network)
            when {
                adapter == null -> {
                    initStates[network] = NetworkInitState.MISSING
                    initErrors[network] = "adapter missing"
                }
                !adapter.isSdkPresent() -> {
                    initStates[network] = NetworkInitState.MISSING
                    initErrors[network] = "sdk missing"
                }
                else -> {
                    initStates[network] = NetworkInitState.PENDING
                    pending.incrementAndGet()
                }
            }
        }

        if (pending.get() == 0) {
            finishOnce()
            return
        }

        scheduler.postDelayed(config.initTimeoutMs) {
            used.forEach { network ->
                if (initStates[network] == NetworkInitState.PENDING) {
                    initStates[network] = NetworkInitState.FAILED
                    initErrors[network] = "init timeout"
                }
            }
            finishOnce()
        }

        used.forEach { network ->
            if (initStates[network] != NetworkInitState.PENDING) return@forEach
            val adapter = registry.get(network) ?: return@forEach
            val appId = config.networkAppIds[network] ?: config.appId
            adapter.initialize(
                context = context,
                appId = appId,
                privacy = config.privacy,
                debug = config.debug,
                callback = object : AdapterInitCallback {
                    override fun onInitSuccess() {
                        if (initStates[network] == NetworkInitState.PENDING) {
                            initStates[network] = NetworkInitState.READY
                            AdMeshLog.i("${network.displayName} initialized")
                        }
                        if (pending.decrementAndGet() <= 0) finishOnce()
                    }

                    override fun onInitFailed(message: String) {
                        if (initStates[network] == NetworkInitState.PENDING) {
                            initStates[network] = NetworkInitState.FAILED
                            initErrors[network] = message
                            AdMeshLog.w("${network.displayName} init failed: $message")
                        }
                        if (pending.decrementAndGet() <= 0) finishOnce()
                    }
                },
            )
        }
    }

    fun networkState(network: AdNetwork): NetworkInitState =
        initStates[network] ?: NetworkInitState.MISSING

    fun currentInitResult(): AdMeshInitResult {
        val ready = initStates.filterValues { it == NetworkInitState.READY }.keys.toList()
        val failed = initErrors.filterKeys { initStates[it] != NetworkInitState.READY }
        return AdMeshInitResult(ready, failed)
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
            scheduler.post { callback(Result.failure(AdMeshException(AdError.invalidPlacement(placementId)))) }
            return
        }
        if (placement.format != expected) {
            scheduler.post {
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
            scheduler.post {
                callback(Result.failure(AdMeshException(AdError(AdError.FREQUENCY_CAPPED, "Placement $placementId is frequency capped"))))
            }
            return
        }

        val waiters = synchronized(inflightLoads) {
            val existing = inflightLoads[placementId]
            if (existing != null) {
                existing.add(callback)
                null
            } else {
                mutableListOf(callback).also { inflightLoads[placementId] = it }
            }
        }
        if (waiters == null) return

        fun complete(result: Result<LoadedAd>) {
            val callbacks = synchronized(inflightLoads) {
                inflightLoads.remove(placementId).orEmpty()
            }
            scheduler.post { callbacks.forEach { it(result) } }
        }

        awaitInit {
            collectBids(placement) { bids ->
                val ordered = rankSources(placement, bids)
                loadWaterfall(placement, ordered, bids, 0, mutableListOf(), ::complete)
            }
        }
    }

    private fun awaitInit(done: () -> Unit) {
        if (initFinished) {
            done()
            return
        }
        synchronized(initWaiters) {
            if (initFinished) {
                done()
            } else {
                initWaiters.add { done() }
            }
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
        val pendingSources = bidding.toMutableSet()

        fun completeOnce() {
            if (remaining.decrementAndGet() <= 0 && finished.compareAndSet(false, true)) {
                scheduler.post { done(results.toMap()) }
            }
        }

        val timeout = scheduler.postDelayed(placement.bidTimeoutMs) {
            if (finished.compareAndSet(false, true)) {
                AdMeshLog.w("Bidding timeout for ${placement.id}")
                pendingSources.forEach { source ->
                    registry.get(source.network)?.cancelBid(source)
                }
                done(results.toMap())
            }
        }

        bidding.forEach { source ->
            val adapter = registry.get(source.network)
            if (!isSourceReady(source, placement.format) || adapter == null) {
                pendingSources.remove(source)
                completeOnce()
                return@forEach
            }
            adapter.bid(
                context = context,
                format = placement.format,
                source = source,
                callback = object : AdapterBidCallback {
                    override fun onBid(result: BidResult) {
                        if (finished.get()) return
                        synchronized(results) { results[source] = result }
                        pendingSources.remove(source)
                        completeOnce()
                    }

                    override fun onBidFailed(message: String) {
                        if (finished.get()) return
                        AdMeshLog.d("Bid failed ${source.network.id}: $message")
                        pendingSources.remove(source)
                        completeOnce()
                    }
                },
            )
        }

        scheduler.postDelayed(placement.bidTimeoutMs + 50) {
            scheduler.cancel(timeout)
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
            callback(Result.failure(AdMeshException(AdError.noFill(detail))))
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
        if (networkState(source.network) != NetworkInitState.READY) {
            errors += "${source.network.id}: ${initErrors[source.network] ?: networkState(source.network).name.lowercase()}"
            loadWaterfall(placement, ordered, bids, index + 1, errors, callback)
            return
        }
        if (!adapter.supports(placement.format)) {
            errors += "${source.network.id}: format unsupported"
            loadWaterfall(placement, ordered, bids, index + 1, errors, callback)
            return
        }

        val completed = AtomicBoolean(false)
        val timeout = scheduler.postDelayed(source.timeoutMs) {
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
                        scheduler.cancel(timeout)
                        callback(Result.success(ad))
                    } else {
                        ad.destroy()
                    }
                }

                override fun onFailed(message: String) {
                    if (completed.compareAndSet(false, true)) {
                        scheduler.cancel(timeout)
                        errors += "${source.network.id}: $message"
                        loadWaterfall(placement, ordered, bids, index + 1, errors, callback)
                    }
                }
            },
        )
    }

    private fun isSourceReady(source: AdSource, format: AdFormat): Boolean {
        val adapter = registry.get(source.network) ?: return false
        return adapter.isSdkPresent() &&
            adapter.supports(format) &&
            networkState(source.network) == NetworkInitState.READY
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
