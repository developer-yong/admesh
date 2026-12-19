package io.admesh.sdk.adapters.admob

import android.content.Context
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.appopen.AppOpenAd
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import io.admesh.sdk.AdFormat
import io.admesh.sdk.AdNetwork
import io.admesh.sdk.AdSource
import io.admesh.sdk.NativeAdData
import io.admesh.sdk.PrivacyConfig
import io.admesh.sdk.RewardItem
import io.admesh.sdk.adapter.AdapterInitCallback
import io.admesh.sdk.adapter.AdapterLoadCallback
import io.admesh.sdk.adapter.AdapterRegistry
import io.admesh.sdk.adapter.AdNetworkAdapter
import io.admesh.sdk.adapter.BannerLoadedAd
import io.admesh.sdk.adapter.BidResult
import io.admesh.sdk.adapter.FullscreenLoadedAd
import io.admesh.sdk.adapter.NativeLoadedAd
import io.admesh.sdk.adapter.RewardShowCallback
import io.admesh.sdk.adapter.RewardedLoadedAd
import io.admesh.sdk.adapter.ShowCallback
import io.admesh.sdk.adapter.SplashLoadedAd

class AdMobAdapter : AdNetworkAdapter {
    override val network: AdNetwork = AdNetwork.ADMOB

    override fun isSdkPresent(): Boolean = true

    override fun initialize(
        context: Context,
        appId: String,
        privacy: PrivacyConfig,
        debug: Boolean,
        callback: AdapterInitCallback,
    ) {
        MobileAds.initialize(context) {
            callback.onInitSuccess()
        }
    }

    override fun supports(format: AdFormat): Boolean = true

    override fun load(
        context: Context,
        format: AdFormat,
        source: AdSource,
        bid: BidResult?,
        callback: AdapterLoadCallback,
    ) {
        val ecpm = bid?.sourceEcpm ?: source.ecpm
        val request = AdRequest.Builder().build()
        when (format) {
            AdFormat.REWARDED -> RewardedAd.load(
                context,
                source.adUnitId,
                request,
                object : RewardedAdLoadCallback() {
                    override fun onAdLoaded(ad: RewardedAd) {
                        callback.onLoaded(AdMobRewardedAd(source.adUnitId, ecpm, ad))
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        callback.onFailed(error.message)
                    }
                },
            )
            AdFormat.INTERSTITIAL -> InterstitialAd.load(
                context,
                source.adUnitId,
                request,
                object : InterstitialAdLoadCallback() {
                    override fun onAdLoaded(ad: InterstitialAd) {
                        callback.onLoaded(AdMobInterstitialAd(source.adUnitId, ecpm, ad))
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        callback.onFailed(error.message)
                    }
                },
            )
            AdFormat.SPLASH -> AppOpenAd.load(
                context,
                source.adUnitId,
                request,
                object : AppOpenAd.AppOpenAdLoadCallback() {
                    override fun onAdLoaded(ad: AppOpenAd) {
                        callback.onLoaded(AdMobSplashAd(source.adUnitId, ecpm, ad))
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        callback.onFailed(error.message)
                    }
                },
            )
            AdFormat.BANNER -> {
                val adView = AdView(context)
                adView.adUnitId = source.adUnitId
                adView.setAdSize(AdSize.BANNER)
                adView.adListener = object : AdListener() {
                    override fun onAdLoaded() {
                        callback.onLoaded(AdMobBannerAd(source.adUnitId, ecpm, adView))
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        callback.onFailed(error.message)
                    }
                }
                adView.loadAd(request)
            }
            AdFormat.NATIVE -> {
                AdLoader.Builder(context, source.adUnitId)
                    .forNativeAd { nativeAd ->
                        callback.onLoaded(AdMobNativeAd(source.adUnitId, ecpm, nativeAd))
                    }
                    .withAdListener(object : AdListener() {
                        override fun onAdFailedToLoad(error: LoadAdError) {
                            callback.onFailed(error.message)
                        }
                    })
                    .build()
                    .loadAd(request)
            }
        }
    }

    companion object {
        fun register(registry: AdapterRegistry) {
            registry.register(AdMobAdapter())
        }
    }
}

private fun fullscreenCallback(
    callback: ShowCallback,
    onClosedDestroy: () -> Unit = {},
) = object : FullScreenContentCallback() {
    override fun onAdShowedFullScreenContent() = callback.onShown()
    override fun onAdClicked() = callback.onClicked()
    override fun onAdDismissedFullScreenContent() {
        callback.onClosed()
        onClosedDestroy()
    }
    override fun onAdFailedToShowFullScreenContent(adError: AdError) {
        callback.onShowFailed(adError.message)
    }
}

private class AdMobRewardedAd(
    override val adUnitId: String,
    override val ecpm: Double,
    private val ad: RewardedAd,
) : RewardedLoadedAd {
    override val network: AdNetwork = AdNetwork.ADMOB

    override fun show(activity: android.app.Activity, callback: RewardShowCallback) {
        ad.fullScreenContentCallback = fullscreenCallback(callback)
        ad.show(activity) { reward ->
            callback.onRewarded(RewardItem(reward.type, reward.amount))
        }
    }

    override fun destroy() = Unit
}

private class AdMobInterstitialAd(
    override val adUnitId: String,
    override val ecpm: Double,
    private val ad: InterstitialAd,
) : FullscreenLoadedAd {
    override val network: AdNetwork = AdNetwork.ADMOB

    override fun show(activity: android.app.Activity, callback: ShowCallback) {
        ad.fullScreenContentCallback = fullscreenCallback(callback)
        ad.show(activity)
    }

    override fun destroy() = Unit
}

private class AdMobSplashAd(
    override val adUnitId: String,
    override val ecpm: Double,
    private val ad: AppOpenAd,
) : SplashLoadedAd {
    override val network: AdNetwork = AdNetwork.ADMOB

    override fun show(container: android.view.ViewGroup, callback: ShowCallback) {
        val activity = container.context as? android.app.Activity
        if (activity == null) {
            callback.onShowFailed("AdMob splash requires an Activity context")
            return
        }
        ad.fullScreenContentCallback = fullscreenCallback(callback)
        ad.show(activity)
    }

    override fun destroy() = Unit
}

private class AdMobBannerAd(
    override val adUnitId: String,
    override val ecpm: Double,
    private val adView: AdView,
) : BannerLoadedAd {
    override val network: AdNetwork = AdNetwork.ADMOB

    override fun attach(container: android.view.ViewGroup, callback: ShowCallback) {
        (adView.parent as? android.view.ViewGroup)?.removeView(adView)
        container.addView(adView)
        adView.adListener = object : AdListener() {
            override fun onAdClicked() = callback.onClicked()
            override fun onAdClosed() = callback.onClosed()
        }
        callback.onShown()
    }

    override fun destroy() {
        adView.destroy()
        (adView.parent as? android.view.ViewGroup)?.removeView(adView)
    }
}

private class AdMobNativeAd(
    override val adUnitId: String,
    override val ecpm: Double,
    private val nativeAd: NativeAd,
) : NativeLoadedAd {
    override val network: AdNetwork = AdNetwork.ADMOB
    override val data: NativeAdData = NativeAdData(
        headline = nativeAd.headline.orEmpty(),
        body = nativeAd.body.orEmpty(),
        callToAction = nativeAd.callToAction ?: "Learn more",
        advertiser = nativeAd.advertiser,
    )

    override fun bind(container: android.view.View, callback: ShowCallback) {
        container.setOnClickListener { callback.onClicked() }
        callback.onShown()
    }

    override fun destroy() {
        nativeAd.destroy()
    }
}
