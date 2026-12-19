package io.admesh.sdk.adapter

import android.content.Context
import io.admesh.sdk.AdFormat
import io.admesh.sdk.AdNetwork
import io.admesh.sdk.AdSource
import io.admesh.sdk.PrivacyConfig

interface AdapterInitCallback {
    fun onInitSuccess()
    fun onInitFailed(message: String)
}

interface AdapterLoadCallback {
    fun onLoaded(ad: LoadedAd)
    fun onFailed(message: String)
}

interface AdapterBidCallback {
    fun onBid(result: BidResult)
    fun onBidFailed(message: String)
}

interface AdNetworkAdapter {
    val network: AdNetwork

    fun isSdkPresent(): Boolean

    fun initialize(
        context: Context,
        appId: String,
        privacy: PrivacyConfig,
        debug: Boolean,
        callback: AdapterInitCallback,
    )

    fun updatePrivacy(privacy: PrivacyConfig) {}

    fun supports(format: AdFormat): Boolean

    fun bid(
        context: Context,
        format: AdFormat,
        source: AdSource,
        callback: AdapterBidCallback,
    ) {
        callback.onBid(BidResult(source.ecpm))
    }

    fun cancelBid(source: AdSource) {}

    fun load(
        context: Context,
        format: AdFormat,
        source: AdSource,
        bid: BidResult?,
        callback: AdapterLoadCallback,
    )
}
