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

class AppLovinAdapter : ReflectiveNetworkAdapter() {
    override val network: AdNetwork = AdNetwork.APPLOVIN
    override val probeClasses: Array<String> = arrayOf(
        "com.applovin.sdk.AppLovinSdk",
        "com.applovin.mediation.ads.MaxRewardedAd",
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
        val sdk = Reflect.callStatic("com.applovin.sdk.AppLovinSdk", "getInstance", context)
        Reflect.call(sdk, "setMediationProvider", "max")
        val listener = CallbackProxy.create("com.applovin.sdk.AppLovinSdk\$SdkInitializationListener") { _, _ ->
            callback.onInitSuccess()
            null
        } ?: CallbackProxy.create("com.applovin.sdk.AppLovinSdk.SdkInitializationListener") { _, _ ->
            callback.onInitSuccess()
            null
        }
        if (listener != null) {
            Reflect.call(sdk, "initializeSdk", listener)
        } else {
            Reflect.call(sdk, "initializeSdk")
            callback.onInitSuccess()
        }
        Reflect.callStatic("com.applovin.sdk.AppLovinPrivacySettings", "setHasUserConsent", privacy.gdprConsent, context)
        Reflect.callStatic("com.applovin.sdk.AppLovinPrivacySettings", "setDoNotSell", privacy.ccpaOptOut, context)
    }

    override fun load(
        context: Context,
        format: AdFormat,
        source: AdSource,
        bid: BidResult?,
        callback: AdapterLoadCallback,
    ) {
        val activity = context.asActivity()
        val ecpm = bid?.sourceEcpm ?: source.ecpm
        when (format) {
            AdFormat.REWARDED -> {
                val ad = Reflect.callStatic("com.applovin.mediation.ads.MaxRewardedAd", "getInstance", source.adUnitId, activity ?: context)
                bindMax(ad, source, ecpm, callback, rewarded = true)
            }
            AdFormat.INTERSTITIAL -> {
                val ad = Reflect.newInstance("com.applovin.mediation.ads.MaxInterstitialAd", source.adUnitId, activity ?: context)
                bindMax(ad, source, ecpm, callback, rewarded = false)
            }
            AdFormat.BANNER -> {
                val view = Reflect.newInstance("com.applovin.mediation.ads.MaxAdView", source.adUnitId, activity ?: context)
                if (view is android.view.View) {
                    Reflect.call(view, "loadAd")
                    callback.onLoaded(VendorBannerAd(network, source.adUnitId, ecpm, view) {
                        Reflect.call(view, "destroy")
                    })
                } else {
                    fail(callback, "MaxAdView create failed")
                }
            }
            AdFormat.SPLASH, AdFormat.NATIVE -> fail(callback, "AppLovin adapter currently maps splash/native through interstitial or a custom integration")
        }
    }

    override fun supports(format: AdFormat): Boolean =
        format == AdFormat.REWARDED || format == AdFormat.INTERSTITIAL || format == AdFormat.BANNER

    private fun bindMax(
        ad: Any?,
        source: AdSource,
        ecpm: Double,
        callback: AdapterLoadCallback,
        rewarded: Boolean,
    ) {
        if (ad == null) {
            fail(callback, "AppLovin ad instance missing")
            return
        }
        val listener = CallbackProxy.createAny(
            listOf("com.applovin.mediation.MaxAdListener", "com.applovin.mediation.MaxRewardedAdListener"),
        ) { method, args ->
            when (method) {
                "onAdLoaded" -> {
                    if (rewarded) {
                        callback.onLoaded(
                            VendorRewardedAd(network, source.adUnitId, ecpm, ad, { activity, showCallback ->
                                Reflect.call(ad, "showAd", activity)
                                showCallback.onShown()
                            }),
                        )
                    } else {
                        callback.onLoaded(
                            VendorFullscreenAd(network, source.adUnitId, ecpm, ad, { activity, showCallback ->
                                Reflect.call(ad, "showAd", activity)
                                showCallback.onShown()
                            }),
                        )
                    }
                }
                "onAdLoadFailed" -> callback.onFailed(args?.lastOrNull()?.toString() ?: "applovin load failed")
            }
            null
        }
        Reflect.call(ad, "setListener", listener)
        Reflect.call(ad, "loadAd")
    }
}
