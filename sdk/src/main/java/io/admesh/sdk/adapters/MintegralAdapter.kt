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

class MintegralAdapter : ReflectiveNetworkAdapter() {
    override val network: AdNetwork = AdNetwork.MINTEGRAL
    override val probeClasses: Array<String> = arrayOf(
        "com.mbridge.msdk.out.MBridgeSDKFactory",
        "com.mbridge.msdk.out.MBRewardVideoHandler",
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
        val sdk = Reflect.callStatic("com.mbridge.msdk.out.MBridgeSDKFactory", "getMBridgeSDK")
        val appKey = ""
        val map = Reflect.call(sdk, "getMBConfigurationMap", appId, appKey) as? Map<*, *>
        Reflect.call(sdk, "init", map, context)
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
        val unitId = source.extras["unitId"] ?: source.adUnitId
        val placementId = source.extras["placementId"] ?: source.adUnitId
        when (format) {
            AdFormat.REWARDED -> {
                val handler = Reflect.newInstance("com.mbridge.msdk.out.MBRewardVideoHandler", context, placementId, unitId)
                val listener = CallbackProxy.create("com.mbridge.msdk.out.RewardVideoListener") { method, args ->
                    when (method) {
                        "onLoadSuccess", "onVideoLoadSuccess" -> if (handler != null) {
                            callback.onLoaded(
                                VendorRewardedAd(network, source.adUnitId, ecpm, handler, { _, showCallback ->
                                    Reflect.call(handler, "show")
                                    showCallback.onShown()
                                }),
                            )
                        }
                        "onVideoLoadFail" -> callback.onFailed(args?.firstOrNull()?.toString() ?: "mintegral reward failed")
                    }
                    null
                }
                Reflect.call(handler, "setRewardVideoListener", listener)
                Reflect.call(handler, "load")
            }
            AdFormat.INTERSTITIAL -> {
                val handler = Reflect.newInstance("com.mbridge.msdk.out.MBNewInterstitialHandler", context, placementId, unitId)
                val listener = CallbackProxy.create("com.mbridge.msdk.out.NewInterstitialListener") { method, args ->
                    when (method) {
                        "onResourceLoadSuccess", "onLoadCampaignSuccess" -> if (handler != null) {
                            callback.onLoaded(
                                VendorFullscreenAd(network, source.adUnitId, ecpm, handler, { _, showCallback ->
                                    Reflect.call(handler, "show")
                                    showCallback.onShown()
                                }),
                            )
                        }
                        "onResourceLoadFail" -> callback.onFailed(args?.firstOrNull()?.toString() ?: "mintegral interstitial failed")
                    }
                    null
                }
                Reflect.call(handler, "setInterstitialVideoListener", listener)
                Reflect.call(handler, "load")
            }
            AdFormat.BANNER -> {
                val view = Reflect.newInstance("com.mbridge.msdk.out.MBBannerView", context)
                if (view is android.view.View) {
                    Reflect.call(view, "init", null, placementId, unitId)
                    Reflect.call(view, "load")
                    callback.onLoaded(VendorBannerAd(network, source.adUnitId, ecpm, view) {
                        Reflect.call(view, "release")
                    })
                } else {
                    fail(callback, "Mintegral banner create failed")
                }
            }
            AdFormat.SPLASH -> {
                val handler = Reflect.newInstance("com.mbridge.msdk.out.MBSplashHandler", context, placementId, unitId)
                callback.onLoaded(
                    VendorSplashAd(
                        network = network,
                        adUnitId = source.adUnitId,
                        ecpm = ecpm,
                        splashView = null,
                        showInvoker = { container, showCallback ->
                            Reflect.call(handler, "loadAndShow", container)
                            showCallback.onShown()
                        },
                    ),
                )
            }
            AdFormat.NATIVE -> fail(callback, "Mintegral native requires a custom renderer")
        }
    }

    override fun supports(format: AdFormat): Boolean = format != AdFormat.NATIVE
}
