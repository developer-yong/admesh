package io.admesh.sdk.adapters

import android.content.Context
import io.admesh.sdk.AdFormat
import io.admesh.sdk.AdNetwork
import io.admesh.sdk.AdSource
import io.admesh.sdk.PrivacyConfig
import io.admesh.sdk.adapter.AdapterInitCallback
import io.admesh.sdk.adapter.AdapterLoadCallback
import io.admesh.sdk.adapter.BidResult
import io.admesh.sdk.internal.CallbackProxy
import io.admesh.sdk.internal.Reflect

class SigmobAdapter : ReflectiveNetworkAdapter() {
    override val network: AdNetwork = AdNetwork.SIGMOB
    override val probeClasses: Array<String> = arrayOf(
        "com.sigmob.windad.WindAds",
        "com.sigmob.windad.rewardVideo.WindRewardVideoAd",
    )

    override fun supports(format: AdFormat): Boolean =
        format == AdFormat.REWARDED || format == AdFormat.INTERSTITIAL || format == AdFormat.SPLASH

    override fun initialize(
        context: Context,
        appId: String,
        privacy: PrivacyConfig,
        debug: Boolean,
        callback: AdapterInitCallback,
    ) {
        if (!isSdkPresent()) {
            missingSdk(callback)
            return
        }
        val ads = Reflect.callStatic("com.sigmob.windad.WindAds", "sharedAds")
        val options = Reflect.newInstance("com.sigmob.windad.WindAdOptions", appId, "")
        Reflect.call(ads, "startWithOptions", context, options)
        Reflect.call(ads, "setDebugEnable", debug)
        callback.onInitSuccess()
    }

    override fun load(
        context: Context,
        format: AdFormat,
        source: AdSource,
        bid: BidResult?,
        callback: AdapterLoadCallback,
    ) {
        val ecpm = bid?.sourceEcpm ?: source.ecpm
        val requestClass = when (format) {
            AdFormat.REWARDED -> "com.sigmob.windad.rewardVideo.WindRewardAdRequest"
            AdFormat.INTERSTITIAL -> "com.sigmob.windad.interstitial.WindInterstitialAdRequest"
            AdFormat.SPLASH -> "com.sigmob.windad.splash.WindSplashAdRequest"
            else -> {
                fail(callback, "Sigmob does not support $format")
                return
            }
        }
        val request = Reflect.newInstance(requestClass, source.adUnitId, null, null)
        when (format) {
            AdFormat.REWARDED -> {
                val ad = Reflect.newInstance("com.sigmob.windad.rewardVideo.WindRewardVideoAd", request)
                val listener = CallbackProxy.create("com.sigmob.windad.rewardVideo.WindRewardVideoAdListener") { method, args ->
                    when (method) {
                        "onRewardAdLoadSuccess" -> if (ad != null) {
                            callback.onLoaded(
                                VendorRewardedAd(network, source.adUnitId, ecpm, ad, { activity, showCallback ->
                                    Reflect.call(ad, "show", activity, null)
                                    showCallback.onShown()
                                }),
                            )
                        }
                        "onRewardAdLoadError", "onRewardAdPlayError" ->
                            callback.onFailed(args?.firstOrNull()?.toString() ?: "sigmob reward error")
                    }
                    null
                }
                Reflect.call(ad, "setWindRewardVideoAdListener", listener)
                Reflect.call(ad, "loadAd")
            }
            AdFormat.INTERSTITIAL -> {
                val ad = Reflect.newInstance("com.sigmob.windad.interstitial.WindInterstitialAd", request)
                val listener = CallbackProxy.create("com.sigmob.windad.interstitial.WindInterstitialAdListener") { method, args ->
                    when (method) {
                        "onInterstitialAdLoadSuccess" -> if (ad != null) {
                            callback.onLoaded(
                                VendorFullscreenAd(network, source.adUnitId, ecpm, ad, { activity, showCallback ->
                                    Reflect.call(ad, "show", activity, null)
                                    showCallback.onShown()
                                }),
                            )
                        }
                        "onInterstitialAdLoadError" ->
                            callback.onFailed(args?.firstOrNull()?.toString() ?: "sigmob interstitial error")
                    }
                    null
                }
                Reflect.call(ad, "setWindInterstitialAdListener", listener)
                Reflect.call(ad, "loadAd")
            }
            AdFormat.SPLASH -> {
                callback.onLoaded(
                    VendorSplashAd(
                        network = network,
                        adUnitId = source.adUnitId,
                        ecpm = ecpm,
                        splashView = null,
                        showInvoker = { container, showCallback ->
                            val ad = Reflect.newInstance("com.sigmob.windad.splash.WindSplashAD", request, null)
                            Reflect.call(ad, "loadAndShow", container)
                            showCallback.onShown()
                        },
                    ),
                )
            }
            else -> fail(callback, "unsupported")
        }
    }
}
