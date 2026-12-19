package io.admesh.sdk.adapters

import android.content.Context
import android.view.View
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

class GdtAdapter : ReflectiveNetworkAdapter() {
    override val network: AdNetwork = AdNetwork.GDT
    override val probeClasses: Array<String> = arrayOf(
        "com.qq.e.comm.managers.GDTAdSdk",
        "com.qq.e.comm.managers.GDTADManager",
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
        val inited = Reflect.callStatic("com.qq.e.comm.managers.GDTAdSdk", "init", context, appId)
            ?: Reflect.callStatic("com.qq.e.comm.managers.GDTAdSdk", "initWithoutStart", context, appId)
        Reflect.callStatic("com.qq.e.comm.managers.GDTAdSdk", "start", object : Any() {})
        if (inited == false) {
            callback.onInitFailed("GDT init returned false")
        } else {
            callback.onInitSuccess()
        }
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
            AdFormat.BANNER -> loadBanner(context, source, ecpm, callback)
            AdFormat.SPLASH -> loadSplash(context, source, ecpm, callback)
            AdFormat.NATIVE -> loadNative(context, source, ecpm, callback)
        }
    }

    private fun loadReward(context: Context, source: AdSource, ecpm: Double, callback: AdapterLoadCallback) {
        var vendorAd: Any? = null
        val listener = CallbackProxy.create("com.qq.e.ads.rewardvideo.RewardVideoADListener") { method, args ->
            when (method) {
                "onADLoad", "onVideoCached" -> {
                    val ad = vendorAd
                    if (ad != null && method == "onADLoad") {
                        callback.onLoaded(
                            VendorRewardedAd(network, source.adUnitId, ecpm, ad, { activity, showCallback ->
                                Reflect.call(ad, "showAD", activity)
                                showCallback.onShown()
                            }),
                        )
                    }
                }
                "onError" -> callback.onFailed(args?.firstOrNull()?.toString() ?: "gdt reward error")
                "onADShow" -> Unit
            }
            null
        }
        vendorAd = Reflect.newInstance(
            "com.qq.e.ads.rewardvideo.RewardVideoAD",
            context,
            source.adUnitId,
            listener,
        )
        if (vendorAd == null || listener == null) {
            fail(callback, "GDT RewardVideoAD create failed")
            return
        }
        Reflect.call(vendorAd, "loadAD")
    }

    private fun loadInterstitial(context: Context, source: AdSource, ecpm: Double, callback: AdapterLoadCallback) {
        var vendorAd: Any? = null
        val listener = CallbackProxy.create("com.qq.e.ads.interstitial2.UnifiedInterstitialADListener") { method, args ->
            when (method) {
                "onADReceive", "onRenderSuccess" -> {
                    val ad = vendorAd
                    if (ad != null && method == "onADReceive") {
                        callback.onLoaded(
                            VendorFullscreenAd(network, source.adUnitId, ecpm, ad, { activity, showCallback ->
                                Reflect.call(ad, "show", activity)
                                showCallback.onShown()
                            }),
                        )
                    }
                }
                "onNoAD" -> callback.onFailed(args?.firstOrNull()?.toString() ?: "gdt interstitial no ad")
            }
            null
        }
        vendorAd = Reflect.newInstance(
            "com.qq.e.ads.interstitial2.UnifiedInterstitialAD",
            context.asActivity() ?: context,
            source.adUnitId,
            listener,
        ) ?: Reflect.newInstance(
            "com.qq.e.ads.interstitial2.UnifiedInterstitialAD",
            context,
            source.adUnitId,
            listener,
        )
        if (vendorAd == null) {
            fail(callback, "GDT UnifiedInterstitialAD create failed")
            return
        }
        Reflect.call(vendorAd, "loadAD")
    }

    private fun loadBanner(context: Context, source: AdSource, ecpm: Double, callback: AdapterLoadCallback) {
        var banner: Any? = null
        val listener = CallbackProxy.create("com.qq.e.ads.banner2.UnifiedBannerADListener") { method, args ->
            when (method) {
                "onNoAD" -> callback.onFailed(args?.firstOrNull()?.toString() ?: "gdt banner no ad")
                "onADReceive" -> {
                    val view = banner as? View
                    if (view != null) {
                        callback.onLoaded(VendorBannerAd(network, source.adUnitId, ecpm, view) {
                            Reflect.call(banner, "destroy")
                        })
                    } else {
                        callback.onFailed("gdt banner view missing")
                    }
                }
            }
            null
        }
        banner = Reflect.newInstance(
            "com.qq.e.ads.banner2.UnifiedBannerView",
            context.asActivity() ?: context,
            source.adUnitId,
            listener,
        )
        if (banner == null) {
            fail(callback, "GDT UnifiedBannerView create failed")
            return
        }
        Reflect.call(banner, "loadAD")
    }

    private fun loadSplash(context: Context, source: AdSource, ecpm: Double, callback: AdapterLoadCallback) {
        var splash: Any? = null
        val listener = CallbackProxy.create("com.qq.e.ads.splash.SplashADListener") { method, args ->
            when (method) {
                "onADDismissed" -> Unit
                "onNoAD" -> callback.onFailed(args?.firstOrNull()?.toString() ?: "gdt splash no ad")
                "onADPresent", "onADLoaded" -> {
                    val ad = splash
                    if (ad != null && method == "onADLoaded") {
                        callback.onLoaded(
                            VendorSplashAd(
                                network = network,
                                adUnitId = source.adUnitId,
                                ecpm = ecpm,
                                splashView = null,
                                showInvoker = { container, showCallback ->
                                    Reflect.call(ad, "showAd", container)
                                    showCallback.onShown()
                                },
                            ),
                        )
                    }
                }
            }
            null
        }
        splash = Reflect.newInstance(
            "com.qq.e.ads.splash.SplashAD",
            context,
            source.adUnitId,
            listener,
        )
        if (splash == null) {
            fail(callback, "GDT SplashAD create failed")
            return
        }
        Reflect.call(splash, "fetchAdOnly")
    }

    private fun loadNative(context: Context, source: AdSource, ecpm: Double, callback: AdapterLoadCallback) {
        val listener = CallbackProxy.create("com.qq.e.ads.nativ.NativeADUnifiedListener") { method, args ->
            when (method) {
                "onNoAD" -> callback.onFailed(args?.firstOrNull()?.toString() ?: "gdt native no ad")
                "onADLoaded" -> {
                    val ad = (args?.firstOrNull() as? List<*>)?.firstOrNull()
                    if (ad == null) {
                        callback.onFailed("gdt native empty")
                    } else {
                        callback.onLoaded(
                            VendorNativeAd(
                                network = network,
                                adUnitId = source.adUnitId,
                                ecpm = ecpm,
                                data = NativeAdData(
                                    headline = Reflect.call(ad, "getTitle")?.toString().orEmpty(),
                                    body = Reflect.call(ad, "getDesc")?.toString().orEmpty(),
                                    callToAction = Reflect.call(ad, "getCTAText")?.toString() ?: "查看详情",
                                ),
                                vendorAd = ad,
                            ),
                        )
                    }
                }
            }
            null
        }
        val loader = Reflect.newInstance(
            "com.qq.e.ads.nativ.NativeUnifiedAD",
            context,
            source.adUnitId,
            listener,
        )
        if (loader == null) {
            fail(callback, "GDT NativeUnifiedAD create failed")
            return
        }
        Reflect.call(loader, "loadData", 1)
    }
}
