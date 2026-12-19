package io.admesh.sdk.adapters

import android.app.Activity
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

class UnityAdapter : ReflectiveNetworkAdapter() {
    override val network: AdNetwork = AdNetwork.UNITY
    override val probeClasses: Array<String> = arrayOf("com.unity3d.ads.UnityAds")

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
        val listener = CallbackProxy.create("com.unity3d.ads.IUnityAdsInitializationListener") { method, args ->
            if (method == "onInitializationComplete") callback.onInitSuccess()
            if (method == "onInitializationFailed") callback.onInitFailed(args?.lastOrNull()?.toString() ?: "unity init failed")
            null
        }
        Reflect.callStatic("com.unity3d.ads.UnityAds", "initialize", context, appId, debug, listener)
    }

    override fun load(
        context: Context,
        format: AdFormat,
        source: AdSource,
        bid: BidResult?,
        callback: AdapterLoadCallback,
    ) {
        val ecpm = bid?.sourceEcpm ?: source.ecpm
        if (format == AdFormat.BANNER) {
            val activity = context.asActivity()
            if (activity == null) {
                fail(callback, "Unity banner needs Activity context")
                return
            }
            val view = Reflect.newInstance("com.unity3d.services.banners.BannerView", activity, source.adUnitId, null)
            if (view is android.view.View) {
                Reflect.call(view, "load")
                callback.onLoaded(VendorBannerAd(network, source.adUnitId, ecpm, view) {
                    Reflect.call(view, "destroy")
                })
            } else {
                fail(callback, "Unity BannerView create failed")
            }
            return
        }
        val listener = CallbackProxy.create("com.unity3d.ads.IUnityAdsLoadListener") { method, args ->
            when (method) {
                "onUnityAdsAdLoaded" -> {
                    val placement = args?.firstOrNull()?.toString() ?: source.adUnitId
                    if (format == AdFormat.REWARDED) {
                        callback.onLoaded(
                            VendorRewardedAd(network, source.adUnitId, ecpm, placement, { activity, showCallback ->
                                showUnity(activity, placement, showCallback, rewarded = true)
                            }),
                        )
                    } else {
                        callback.onLoaded(
                            VendorFullscreenAd(network, source.adUnitId, ecpm, placement, { activity, showCallback ->
                                showUnity(activity, placement, showCallback, rewarded = false)
                            }),
                        )
                    }
                }
                "onUnityAdsFailedToLoad" -> callback.onFailed(args?.lastOrNull()?.toString() ?: "unity load failed")
            }
            null
        }
        Reflect.callStatic("com.unity3d.ads.UnityAds", "load", source.adUnitId, listener)
    }

    private fun showUnity(
        activity: Activity,
        placement: String,
        showCallback: io.admesh.sdk.adapter.ShowCallback,
        rewarded: Boolean,
    ) {
        val listener = CallbackProxy.create("com.unity3d.ads.IUnityAdsShowListener") { method, args ->
            when (method) {
                "onUnityAdsShowStart" -> showCallback.onShown()
                "onUnityAdsShowClick" -> showCallback.onClicked()
                "onUnityAdsShowComplete" -> {
                    if (rewarded && showCallback is io.admesh.sdk.adapter.RewardShowCallback) {
                        showCallback.onRewarded(defaultReward())
                    }
                    showCallback.onClosed()
                }
                "onUnityAdsShowFailure" -> showCallback.onShowFailed(args?.lastOrNull()?.toString() ?: "unity show failed")
            }
            null
        }
        Reflect.callStatic("com.unity3d.ads.UnityAds", "show", activity, placement, listener)
    }
}
