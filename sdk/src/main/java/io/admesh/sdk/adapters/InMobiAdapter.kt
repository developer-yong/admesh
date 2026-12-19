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

class InMobiAdapter : ReflectiveNetworkAdapter() {
    override val network: AdNetwork = AdNetwork.INMOBI
    override val probeClasses: Array<String> = arrayOf(
        "com.inmobi.sdk.InMobiSdk",
        "com.inmobi.ads.InMobiInterstitial",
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
        val listener = CallbackProxy.create("com.inmobi.sdk.SdkInitializationListener") { method, args ->
            if (method == "onInitializationComplete") {
                val error = args?.firstOrNull()
                if (error == null) callback.onInitSuccess() else callback.onInitFailed(error.toString())
            }
            null
        }
        Reflect.callStatic("com.inmobi.sdk.InMobiSdk", "init", context, appId, null, listener)
    }

    override fun load(
        context: Context,
        format: AdFormat,
        source: AdSource,
        bid: BidResult?,
        callback: AdapterLoadCallback,
    ) {
        val ecpm = bid?.sourceEcpm ?: source.ecpm
        val placement = source.adUnitId.toLongOrNull()
        if (placement == null) {
            fail(callback, "InMobi adUnitId must be a numeric placement id")
            return
        }
        when (format) {
            AdFormat.INTERSTITIAL, AdFormat.REWARDED, AdFormat.SPLASH -> {
                val listener = CallbackProxy.create("com.inmobi.ads.listeners.InterstitialAdEventListener") { method, args ->
                    when (method) {
                        "onAdLoadSucceeded" -> {
                            val ad = args?.firstOrNull()
                            if (ad != null) {
                                if (format == AdFormat.REWARDED) {
                                    callback.onLoaded(
                                        VendorRewardedAd(network, source.adUnitId, ecpm, ad, { activity, showCallback ->
                                            Reflect.call(ad, "show", activity)
                                            showCallback.onShown()
                                        }),
                                    )
                                } else if (format == AdFormat.SPLASH) {
                                    callback.onLoaded(
                                        VendorSplashAd(
                                            network,
                                            source.adUnitId,
                                            ecpm,
                                            null,
                                            showInvoker = { container, showCallback ->
                                                val activity = container.context.asActivity()
                                                if (activity != null) {
                                                    Reflect.call(ad, "show", activity)
                                                    showCallback.onShown()
                                                } else {
                                                    showCallback.onShowFailed("InMobi splash needs Activity")
                                                }
                                            },
                                        ),
                                    )
                                } else {
                                    callback.onLoaded(
                                        VendorFullscreenAd(network, source.adUnitId, ecpm, ad, { activity, showCallback ->
                                            Reflect.call(ad, "show", activity)
                                            showCallback.onShown()
                                        }),
                                    )
                                }
                            }
                        }
                        "onAdLoadFailed" -> callback.onFailed(args?.lastOrNull()?.toString() ?: "inmobi load failed")
                    }
                    null
                }
                val ad = Reflect.newInstance("com.inmobi.ads.InMobiInterstitial", context, placement, listener)
                Reflect.call(ad, "load")
            }
            AdFormat.BANNER -> {
                val listener = CallbackProxy.create("com.inmobi.ads.listeners.BannerAdEventListener") { method, args ->
                    if (method == "onAdLoadSucceeded") {
                        val view = args?.firstOrNull() as? android.view.View
                        if (view != null) {
                            callback.onLoaded(VendorBannerAd(network, source.adUnitId, ecpm, view))
                        }
                    }
                    if (method == "onAdLoadFailed") {
                        callback.onFailed(args?.lastOrNull()?.toString() ?: "inmobi banner failed")
                    }
                    null
                }
                val banner = Reflect.newInstance("com.inmobi.ads.InMobiBanner", context, placement)
                Reflect.call(banner, "setListener", listener)
                Reflect.call(banner, "load")
            }
            AdFormat.NATIVE -> {
                val listener = CallbackProxy.create("com.inmobi.ads.listeners.NativeAdEventListener") { method, args ->
                    if (method == "onAdLoadSucceeded") {
                        val ad = args?.firstOrNull()
                        if (ad != null) {
                            callback.onLoaded(
                                VendorNativeAd(
                                    network,
                                    source.adUnitId,
                                    ecpm,
                                    NativeAdData(
                                        headline = Reflect.call(ad, "getAdTitle")?.toString().orEmpty(),
                                        body = Reflect.call(ad, "getAdDescription")?.toString().orEmpty(),
                                        callToAction = Reflect.call(ad, "getAdCtaText")?.toString() ?: "Learn more",
                                    ),
                                    ad,
                                ),
                            )
                        }
                    }
                    if (method == "onAdLoadFailed") {
                        callback.onFailed(args?.lastOrNull()?.toString() ?: "inmobi native failed")
                    }
                    null
                }
                val ad = Reflect.newInstance("com.inmobi.ads.InMobiNative", context, placement, listener)
                Reflect.call(ad, "load")
            }
        }
    }
}
