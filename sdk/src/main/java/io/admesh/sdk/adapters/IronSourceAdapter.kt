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

class IronSourceAdapter : ReflectiveNetworkAdapter() {
    override val network: AdNetwork = AdNetwork.IRONSOURCE
    override val probeClasses: Array<String> = arrayOf(
        "com.ironsource.mediationsdk.IronSource",
        "com.unity3d.mediation.LevelPlay",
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
        val activity = context.asActivity()
        if (activity != null) {
            Reflect.callStatic("com.ironsource.mediationsdk.IronSource", "init", activity, appId)
        } else {
            Reflect.callStatic("com.ironsource.mediationsdk.IronSource", "init", context, appId)
        }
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
                val listener = CallbackProxy.create("com.ironsource.mediationsdk.sdk.RewardedVideoListener") { method, _ ->
                    if (method == "onRewardedVideoAvailabilityChanged") {
                        callback.onLoaded(
                            VendorRewardedAd(network, source.adUnitId, ecpm, source.adUnitId, { activity, showCallback ->
                                Reflect.callStatic("com.ironsource.mediationsdk.IronSource", "showRewardedVideo", source.adUnitId)
                                showCallback.onShown()
                            }),
                        )
                    }
                    null
                }
                Reflect.callStatic("com.ironsource.mediationsdk.IronSource", "setRewardedVideoListener", listener)
                callback.onLoaded(
                    VendorRewardedAd(network, source.adUnitId, ecpm, source.adUnitId, { _: Activity, showCallback ->
                        Reflect.callStatic("com.ironsource.mediationsdk.IronSource", "showRewardedVideo", source.adUnitId)
                        showCallback.onShown()
                    }),
                )
            }
            AdFormat.INTERSTITIAL -> {
                Reflect.callStatic("com.ironsource.mediationsdk.IronSource", "loadInterstitial")
                callback.onLoaded(
                    VendorFullscreenAd(network, source.adUnitId, ecpm, source.adUnitId, { _, showCallback ->
                        Reflect.callStatic("com.ironsource.mediationsdk.IronSource", "showInterstitial", source.adUnitId)
                        showCallback.onShown()
                    }),
                )
            }
            AdFormat.BANNER -> fail(callback, "ironSource banner needs a dedicated LevelPlay banner view")
            else -> fail(callback, "unsupported")
        }
    }
}
