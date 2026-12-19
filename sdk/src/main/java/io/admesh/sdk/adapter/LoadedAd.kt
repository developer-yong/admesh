package io.admesh.sdk.adapter

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import io.admesh.sdk.AdNetwork
import io.admesh.sdk.NativeAdData
import io.admesh.sdk.RewardItem

interface LoadedAd {
    val network: AdNetwork
    val adUnitId: String
    val ecpm: Double

    fun destroy()
}

interface ShowCallback {
    fun onShown()
    fun onClicked()
    fun onClosed()
    fun onShowFailed(message: String)
}

interface RewardShowCallback : ShowCallback {
    fun onRewarded(reward: RewardItem)
}

interface FullscreenLoadedAd : LoadedAd {
    fun show(activity: Activity, callback: ShowCallback)
}

interface RewardedLoadedAd : LoadedAd {
    fun show(activity: Activity, callback: RewardShowCallback)
}

interface BannerLoadedAd : LoadedAd {
    fun attach(container: ViewGroup, callback: ShowCallback)
}

interface SplashLoadedAd : LoadedAd {
    fun show(container: ViewGroup, callback: ShowCallback)
}

interface NativeLoadedAd : LoadedAd {
    val data: NativeAdData
    fun bind(container: View, callback: ShowCallback)
}

data class BidResult(
    val sourceEcpm: Double,
    val payload: Any? = null,
)
