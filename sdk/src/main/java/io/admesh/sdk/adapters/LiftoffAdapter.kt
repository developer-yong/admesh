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

class LiftoffAdapter : ReflectiveNetworkAdapter() {
    override val network: AdNetwork = AdNetwork.LIFTOFF
    override val probeClasses: Array<String> = arrayOf(
        "com.vungle.ads.VungleAds",
        "com.vungle.warren.Vungle",
    )

    override fun supports(format: AdFormat): Boolean =
        format == AdFormat.REWARDED || format == AdFormat.INTERSTITIAL || format == AdFormat.BANNER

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
        val initCallback = CallbackProxy.create("com.vungle.ads.InitializationListener") { method, args ->
            if (method == "onSuccess") callback.onInitSuccess()
            if (method == "onError") callback.onInitFailed(args?.firstOrNull()?.toString() ?: "vungle init failed")
            null
        }
        Reflect.callStatic("com.vungle.ads.VungleAds", "init", context, appId, initCallback)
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
                val ad = Reflect.newInstance("com.vungle.ads.RewardedAd", context, source.adUnitId)
                bindVungle(ad, source, ecpm, callback, rewarded = true)
            }
            AdFormat.INTERSTITIAL -> {
                val ad = Reflect.newInstance("com.vungle.ads.InterstitialAd", context, source.adUnitId)
                bindVungle(ad, source, ecpm, callback, rewarded = false)
            }
            AdFormat.BANNER -> {
                val size = Reflect.getStaticField("com.vungle.ads.BannerAdSize", "BANNER")
                val view = Reflect.newInstance("com.vungle.ads.BannerAd", context, source.adUnitId, size)
                if (view is android.view.View) {
                    Reflect.call(view, "load")
                    callback.onLoaded(VendorBannerAd(network, source.adUnitId, ecpm, view) {
                        Reflect.call(view, "finishAd")
                    })
                } else {
                    fail(callback, "Vungle BannerAd create failed")
                }
            }
            else -> fail(callback, "unsupported")
        }
    }

    private fun bindVungle(
        ad: Any?,
        source: AdSource,
        ecpm: Double,
        callback: AdapterLoadCallback,
        rewarded: Boolean,
    ) {
        if (ad == null) {
            fail(callback, "Vungle ad create failed")
            return
        }
        val listener = CallbackProxy.createAny(
            listOf("com.vungle.ads.RewardedAdListener", "com.vungle.ads.InterstitialAdListener", "com.vungle.ads.BaseAdListener"),
        ) { method, args ->
            when (method) {
                "onAdLoaded" -> {
                    if (rewarded) {
                        callback.onLoaded(
                            VendorRewardedAd(network, source.adUnitId, ecpm, ad, { activity, showCallback ->
                                Reflect.call(ad, "play", activity)
                                showCallback.onShown()
                            }),
                        )
                    } else {
                        callback.onLoaded(
                            VendorFullscreenAd(network, source.adUnitId, ecpm, ad, { activity, showCallback ->
                                Reflect.call(ad, "play", activity)
                                showCallback.onShown()
                            }),
                        )
                    }
                }
                "onAdFailedToLoad" -> callback.onFailed(args?.lastOrNull()?.toString() ?: "vungle load failed")
            }
            null
        }
        Reflect.call(ad, "setAdListener", listener) // may be property assignment on newer SDKs
        Reflect.call(ad, "load")
    }
}
