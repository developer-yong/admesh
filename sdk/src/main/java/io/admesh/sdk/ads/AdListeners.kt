package io.admesh.sdk.ads

import io.admesh.sdk.AdError
import io.admesh.sdk.RewardItem

interface LoadListener {
    fun onAdLoaded()
    fun onAdFailed(error: AdError)
}

interface ShowListener {
    fun onAdShown() {}
    fun onAdClicked() {}
    fun onAdClosed() {}
    fun onAdShowFailed(error: AdError) {}
}

interface RewardedAdListener : LoadListener, ShowListener {
    fun onUserRewarded(reward: RewardItem)
}

interface BannerAdListener : LoadListener, ShowListener

interface SplashAdListener : LoadListener, ShowListener

interface InterstitialAdListener : LoadListener, ShowListener

interface NativeAdListener : LoadListener, ShowListener
