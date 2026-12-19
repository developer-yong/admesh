package io.admesh.sdk.adapters

import android.content.Context
import io.admesh.sdk.AdFormat
import io.admesh.sdk.AdNetwork
import io.admesh.sdk.AdSource
import io.admesh.sdk.NativeAdData
import io.admesh.sdk.PrivacyConfig
import io.admesh.sdk.adapter.AdapterInitCallback
import io.admesh.sdk.adapter.AdapterLoadCallback
import io.admesh.sdk.adapter.BidResult
import io.admesh.sdk.internal.CallbackProxy
import io.admesh.sdk.internal.Reflect

class MetaAdapter : ReflectiveNetworkAdapter() {
    override val network: AdNetwork = AdNetwork.META
    override val probeClasses: Array<String> = arrayOf(
        "com.facebook.ads.AudienceNetworkAds",
        "com.facebook.ads.AdSettings",
    )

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
        Reflect.callStatic("com.facebook.ads.AudienceNetworkAds", "initialize", context)
        Reflect.callStatic("com.facebook.ads.AdSettings", "setTestMode", debug)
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
        when (format) {
            AdFormat.REWARDED -> {
                val ad = Reflect.newInstance("com.facebook.ads.RewardedVideoAd", context, source.adUnitId)
                val listener = metaListener(callback) {
                    VendorRewardedAd(network, source.adUnitId, ecpm, ad!!, { _, showCallback ->
                        Reflect.call(ad, "show")
                        showCallback.onShown()
                    })
                }
                Reflect.call(ad, "loadAd", Reflect.call(Reflect.call(ad, "buildLoadAdConfig"), "withAdListener", listener)?.let {
                    Reflect.call(it, "build")
                })
            }
            AdFormat.INTERSTITIAL -> {
                val ad = Reflect.newInstance("com.facebook.ads.InterstitialAd", context, source.adUnitId)
                val listener = metaListener(callback) {
                    VendorFullscreenAd(network, source.adUnitId, ecpm, ad!!, { _, showCallback ->
                        Reflect.call(ad, "show")
                        showCallback.onShown()
                    })
                }
                val configBuilder = Reflect.call(ad, "buildLoadAdConfig")
                val config = Reflect.call(Reflect.call(configBuilder, "withAdListener", listener), "build")
                Reflect.call(ad, "loadAd", config)
            }
            AdFormat.BANNER -> {
                val size = Reflect.getStaticField("com.facebook.ads.AdSize", "BANNER_HEIGHT_50")
                val view = Reflect.newInstance("com.facebook.ads.AdView", context, source.adUnitId, size)
                if (view is android.view.View) {
                    Reflect.call(view, "loadAd")
                    callback.onLoaded(VendorBannerAd(network, source.adUnitId, ecpm, view) {
                        Reflect.call(view, "destroy")
                    })
                } else {
                    fail(callback, "Meta AdView create failed")
                }
            }
            AdFormat.NATIVE -> {
                val ad = Reflect.newInstance("com.facebook.ads.NativeAd", context, source.adUnitId)
                val listener = metaListener(callback) {
                    VendorNativeAd(
                        network,
                        source.adUnitId,
                        ecpm,
                        NativeAdData(
                            headline = Reflect.call(ad, "getAdHeadline")?.toString().orEmpty(),
                            body = Reflect.call(ad, "getAdBodyText")?.toString().orEmpty(),
                            callToAction = Reflect.call(ad, "getAdCallToAction")?.toString() ?: "Learn more",
                            advertiser = Reflect.call(ad, "getAdvertiserName")?.toString(),
                        ),
                        ad,
                    )
                }
                val config = Reflect.call(Reflect.call(Reflect.call(ad, "buildLoadAdConfig"), "withAdListener", listener), "build")
                Reflect.call(ad, "loadAd", config)
            }
            AdFormat.SPLASH -> fail(callback, "Meta splash is not mapped; use interstitial")
        }
    }

    override fun supports(format: AdFormat): Boolean = format != AdFormat.SPLASH

    private fun metaListener(
        callback: AdapterLoadCallback,
        wrap: () -> io.admesh.sdk.adapter.LoadedAd,
    ): Any? {
        return CallbackProxy.createAny(
            listOf(
                "com.facebook.ads.RewardedVideoAdListener",
                "com.facebook.ads.InterstitialAdListener",
                "com.facebook.ads.NativeAdListener",
                "com.facebook.ads.AdListener",
            ),
        ) { method, args ->
            when (method) {
                "onAdLoaded" -> callback.onLoaded(wrap())
                "onError" -> callback.onFailed(args?.lastOrNull()?.toString() ?: "meta error")
            }
            null
        }
    }
}
