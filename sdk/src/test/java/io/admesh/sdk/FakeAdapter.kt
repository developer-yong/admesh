package io.admesh.sdk

import android.content.Context
import io.admesh.sdk.adapter.AdNetworkAdapter
import io.admesh.sdk.adapter.AdapterBidCallback
import io.admesh.sdk.adapter.AdapterInitCallback
import io.admesh.sdk.adapter.AdapterLoadCallback
import io.admesh.sdk.adapter.BidResult
import io.admesh.sdk.adapter.LoadedAd

internal class FakeAdapter(
    override val network: AdNetwork,
    private val sdkPresent: Boolean = true,
    private val initSucceeds: Boolean = true,
    private val loadResult: LoadResult = LoadResult.Fill,
    private val bidEcpm: Double? = null,
    private val hangBid: Boolean = false,
    private val hangLoad: Boolean = false,
) : AdNetworkAdapter {
    var loadCount = 0
        private set
    var cancelBidCount = 0
        private set
    var lastBidCallback: AdapterBidCallback? = null
        private set

    override fun isSdkPresent(): Boolean = sdkPresent

    override fun initialize(
        context: Context,
        appId: String,
        privacy: PrivacyConfig,
        debug: Boolean,
        callback: AdapterInitCallback,
    ) {
        if (initSucceeds) callback.onInitSuccess() else callback.onInitFailed("init failed")
    }

    override fun supports(format: AdFormat): Boolean = true

    override fun bid(
        context: Context,
        format: AdFormat,
        source: AdSource,
        callback: AdapterBidCallback,
    ) {
        lastBidCallback = callback
        if (hangBid) return
        val ecpm = bidEcpm ?: source.ecpm
        callback.onBid(BidResult(ecpm))
    }

    override fun cancelBid(source: AdSource) {
        cancelBidCount += 1
    }

    override fun load(
        context: Context,
        format: AdFormat,
        source: AdSource,
        bid: BidResult?,
        callback: AdapterLoadCallback,
    ) {
        loadCount += 1
        if (hangLoad) return
        when (loadResult) {
            LoadResult.Fill -> callback.onLoaded(FakeLoadedAd(network, source.adUnitId, bid?.sourceEcpm ?: source.ecpm))
            LoadResult.Fail -> callback.onFailed("no fill")
        }
    }

    enum class LoadResult { Fill, Fail }
}

internal class FakeLoadedAd(
    override val network: AdNetwork,
    override val adUnitId: String,
    override val ecpm: Double,
) : LoadedAd {
    var destroyed = false
        private set

    override fun destroy() {
        destroyed = true
    }
}
