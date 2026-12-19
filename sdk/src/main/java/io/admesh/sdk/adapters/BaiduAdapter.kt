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

class BaiduAdapter : ReflectiveNetworkAdapter() {
    override val network: AdNetwork = AdNetwork.BAIDU
    override val probeClasses: Array<String> = arrayOf(
        "com.baidu.mobads.sdk.api.BDAdConfig",
        "com.baidu.mobads.AdView",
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
        val builder = Reflect.newInstance("com.baidu.mobads.sdk.api.BDAdConfig\$Builder", context)
            ?: Reflect.newInstance("com.baidu.mobads.sdk.api.BDAdConfig.Builder", context)
        Reflect.call(builder, "setAppName", context.packageName)
        Reflect.call(builder, "setAppsid", appId)
        Reflect.call(builder, "setDebug", debug)
        val config = Reflect.call(builder, "build")
        Reflect.call(config, "init")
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
            AdFormat.REWARDED -> loadReward(context, source, ecpm, callback)
            AdFormat.INTERSTITIAL -> loadInterstitial(context, source, ecpm, callback)
            AdFormat.BANNER -> fail(callback, "Baidu banner requires a view container; use splash/native/rewarded/interstitial")
            AdFormat.SPLASH -> loadSplash(context, source, ecpm, callback)
            AdFormat.NATIVE -> loadNative(context, source, ecpm, callback)
        }
    }

    override fun supports(format: AdFormat): Boolean = format != AdFormat.BANNER

    private fun loadReward(context: Context, source: AdSource, ecpm: Double, callback: AdapterLoadCallback) {
        var vendorAd: Any? = null
        val listener = CallbackProxy.create("com.baidu.mobads.sdk.api.RewardVideoAd\$RewardVideoAdListener") { method, args ->
            when (method) {
                "onAdLoaded", "onVideoDownloadSuccess" -> {
                    val ad = vendorAd
                    if (ad != null && method == "onAdLoaded") {
                        callback.onLoaded(
                            VendorRewardedAd(network, source.adUnitId, ecpm, ad, { activity, showCallback ->
                                Reflect.call(ad, "show", activity)
                                showCallback.onShown()
                            }),
                        )
                    }
                }
                "onAdFailed" -> callback.onFailed(args?.firstOrNull()?.toString() ?: "baidu reward failed")
            }
            null
        } ?: CallbackProxy.create("com.baidu.mobads.sdk.api.RewardVideoAd.RewardVideoAdListener") { method, args ->
            when (method) {
                "onAdLoaded" -> vendorAd?.let {
                    callback.onLoaded(
                        VendorRewardedAd(network, source.adUnitId, ecpm, it, { activity, showCallback ->
                            Reflect.call(it, "show", activity)
                            showCallback.onShown()
                        }),
                    )
                }
                "onAdFailed" -> callback.onFailed(args?.firstOrNull()?.toString() ?: "baidu reward failed")
            }
            null
        }
        vendorAd = Reflect.newInstance("com.baidu.mobads.sdk.api.RewardVideoAd", context, source.adUnitId, listener)
        if (vendorAd == null) {
            fail(callback, "Baidu RewardVideoAd create failed")
            return
        }
        Reflect.call(vendorAd, "load")
    }

    private fun loadInterstitial(context: Context, source: AdSource, ecpm: Double, callback: AdapterLoadCallback) {
        var vendorAd: Any? = null
        val listener = CallbackProxy.createAny(
            listOf(
                "com.baidu.mobads.sdk.api.InterstitialAd\$InterstitialAdListener",
                "com.baidu.mobads.sdk.api.InterstitialAd.InterstitialAdListener",
            ),
        ) { method, args ->
            when (method) {
                "onAdReady", "onAdLoaded" -> vendorAd?.let {
                    callback.onLoaded(
                        VendorFullscreenAd(network, source.adUnitId, ecpm, it, { activity, showCallback ->
                            Reflect.call(it, "show", activity)
                            showCallback.onShown()
                        }),
                    )
                }
                "onAdFailed" -> callback.onFailed(args?.firstOrNull()?.toString() ?: "baidu interstitial failed")
            }
            null
        }
        vendorAd = Reflect.newInstance("com.baidu.mobads.sdk.api.InterstitialAd", context, source.adUnitId)
        Reflect.call(vendorAd, "setListener", listener)
        if (vendorAd == null) {
            fail(callback, "Baidu InterstitialAd create failed")
            return
        }
        Reflect.call(vendorAd, "loadAd")
    }

    private fun loadSplash(context: Context, source: AdSource, ecpm: Double, callback: AdapterLoadCallback) {
        val listener = CallbackProxy.createAny(
            listOf(
                "com.baidu.mobads.sdk.api.SplashAd\$SplashAdListener",
                "com.baidu.mobads.sdk.api.SplashAd.SplashAdListener",
            ),
        ) { method, args ->
            when (method) {
                "onADLoaded" -> {
                    callback.onLoaded(
                        VendorSplashAd(
                            network = network,
                            adUnitId = source.adUnitId,
                            ecpm = ecpm,
                            splashView = null,
                            showInvoker = { container, showCallback ->
                                showCallback.onShown()
                            },
                        ),
                    )
                }
                "onAdFailed" -> callback.onFailed(args?.firstOrNull()?.toString() ?: "baidu splash failed")
            }
            null
        }
        val splash = Reflect.newInstance("com.baidu.mobads.sdk.api.SplashAd", context, source.adUnitId, listener)
        if (splash == null) {
            fail(callback, "Baidu SplashAd create failed")
            return
        }
        Reflect.call(splash, "load")
    }

    private fun loadNative(context: Context, source: AdSource, ecpm: Double, callback: AdapterLoadCallback) {
        val listener = CallbackProxy.createAny(
            listOf(
                "com.baidu.mobads.sdk.api.BaiduNativeManager\$FeedAdListener",
                "com.baidu.mobads.sdk.api.BaiduNativeManager.FeedAdListener",
            ),
        ) { method, args ->
            when (method) {
                "onNativeFail", "onNoAd" -> callback.onFailed(args?.firstOrNull()?.toString() ?: "baidu native failed")
                "onNativeLoad" -> {
                    val ad = (args?.firstOrNull() as? List<*>)?.firstOrNull()
                    if (ad == null) {
                        callback.onFailed("baidu native empty")
                    } else {
                        callback.onLoaded(
                            VendorNativeAd(
                                network = network,
                                adUnitId = source.adUnitId,
                                ecpm = ecpm,
                                data = NativeAdData(
                                    headline = Reflect.call(ad, "getTitle")?.toString().orEmpty(),
                                    body = Reflect.call(ad, "getDesc")?.toString().orEmpty(),
                                    callToAction = Reflect.call(ad, "getActButtonString")?.toString() ?: "查看详情",
                                    advertiser = Reflect.call(ad, "getBrandName")?.toString(),
                                ),
                                vendorAd = ad,
                            ),
                        )
                    }
                }
            }
            null
        }
        val manager = Reflect.newInstance("com.baidu.mobads.sdk.api.BaiduNativeManager", context, source.adUnitId)
        if (manager == null) {
            fail(callback, "BaiduNativeManager create failed")
            return
        }
        Reflect.call(manager, "loadFeedAd", null, listener)
    }
}
