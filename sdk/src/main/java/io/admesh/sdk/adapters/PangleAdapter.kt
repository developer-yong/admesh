package io.admesh.sdk.adapters

import android.app.Activity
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
import io.admesh.sdk.adapter.RewardShowCallback
import io.admesh.sdk.adapter.ShowCallback
import io.admesh.sdk.internal.CallbackProxy
import io.admesh.sdk.internal.Reflect

class PangleAdapter : ReflectiveNetworkAdapter() {
    override val network: AdNetwork = AdNetwork.PANGLE
    override val probeClasses: Array<String> = arrayOf(
        "com.bytedance.sdk.openadsdk.TTAdSdk",
        "com.bytedance.sdk.openadsdk.api.PangleAd",
    )

    private var appContext: Context? = null
    private var inited = false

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
        appContext = context.applicationContext
        val builderClass = Reflect.firstClass(
            "com.bytedance.sdk.openadsdk.TTAdConfig\$Builder",
            "com.bytedance.sdk.openadsdk.TTAdConfig.Builder",
        )
        val builder = builderClass?.getDeclaredConstructor()?.newInstance()
        Reflect.call(builder, "appId", appId)
        Reflect.call(builder, "debug", debug)
        Reflect.call(builder, "useTextureView", true)
        val config = Reflect.call(builder, "build")
        val initOk = Reflect.callStatic("com.bytedance.sdk.openadsdk.TTAdSdk", "init", context, config)
        val startCallback = CallbackProxy.create("com.bytedance.sdk.openadsdk.TTAdSdk\$InitCallback") { method, _ ->
            if (method == "success") {
                inited = true
                callback.onInitSuccess()
            } else if (method == "fail") {
                callback.onInitFailed("Pangle start failed")
            }
            null
        } ?: CallbackProxy.create("com.bytedance.sdk.openadsdk.TTAdSdk.InitCallback") { method, _ ->
            if (method == "success") {
                inited = true
                callback.onInitSuccess()
            } else if (method == "fail") {
                callback.onInitFailed("Pangle start failed")
            }
            null
        }
        if (startCallback != null) {
            Reflect.callStatic("com.bytedance.sdk.openadsdk.TTAdSdk", "start", startCallback)
        } else if (initOk != null || Reflect.callStatic("com.bytedance.sdk.openadsdk.TTAdSdk", "isInitSuccess") == true) {
            inited = true
            callback.onInitSuccess()
        } else {
            inited = true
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
        val manager = Reflect.callStatic("com.bytedance.sdk.openadsdk.TTAdSdk", "getAdManager")
        val adNative = Reflect.call(manager, "createAdNative", context)
        if (adNative == null) {
            fail(callback, "TTAdNative unavailable")
            return
        }
        val slot = buildSlot(format, source)
        if (slot == null) {
            fail(callback, "AdSlot build failed")
            return
        }
        val ecpm = bid?.sourceEcpm ?: source.ecpm
        when (format) {
            AdFormat.REWARDED -> loadReward(adNative, slot, source, ecpm, callback)
            AdFormat.INTERSTITIAL -> loadFullScreen(adNative, slot, source, ecpm, callback)
            AdFormat.BANNER -> loadBanner(adNative, slot, source, ecpm, callback)
            AdFormat.SPLASH -> loadSplash(adNative, slot, source, ecpm, callback)
            AdFormat.NATIVE -> loadNative(adNative, slot, source, ecpm, callback)
        }
    }

    private fun buildSlot(format: AdFormat, source: AdSource): Any? {
        val builderClass = Reflect.firstClass(
            "com.bytedance.sdk.openadsdk.AdSlot\$Builder",
            "com.bytedance.sdk.openadsdk.AdSlot.Builder",
        ) ?: return null
        val builder = builderClass.getDeclaredConstructor().newInstance()
        Reflect.call(builder, "setCodeId", source.adUnitId)
        Reflect.call(builder, "setSupportDeepLink", true)
        Reflect.call(builder, "setAdCount", 1)
        if (format == AdFormat.BANNER) {
            Reflect.call(builder, "setExpressViewAcceptedSize", 320f, 50f)
        }
        if (format == AdFormat.SPLASH) {
            Reflect.call(builder, "setExpressViewAcceptedSize", 1080f, 1920f)
        }
        return Reflect.call(builder, "build")
    }

    private fun loadReward(
        adNative: Any,
        slot: Any,
        source: AdSource,
        ecpm: Double,
        callback: AdapterLoadCallback,
    ) {
        val listener = CallbackProxy.createAny(
            listOf(
                "com.bytedance.sdk.openadsdk.TTAdNative\$RewardVideoAdListener",
                "com.bytedance.sdk.openadsdk.TTAdNative.RewardVideoAdListener",
            ),
        ) { method, args ->
            when (method) {
                "onError" -> callback.onFailed(args?.getOrNull(1)?.toString() ?: "pangle reward error")
                "onRewardVideoAdLoad", "onRewardVideoCached" -> {
                    val ad = args?.firstOrNull { it != null && it !is Int && it !is String }
                    if (ad != null && method == "onRewardVideoAdLoad") {
                        callback.onLoaded(wrapReward(ad, source, ecpm))
                    }
                }
            }
            null
        }
        if (listener == null) {
            fail(callback, "Reward listener proxy failed")
            return
        }
        Reflect.call(adNative, "loadRewardVideoAd", slot, listener)
    }

    private fun wrapReward(ad: Any, source: AdSource, ecpm: Double) = VendorRewardedAd(
        network = network,
        adUnitId = source.adUnitId,
        ecpm = ecpm,
        vendorAd = ad,
        showInvoker = { activity, showCallback ->
            val interaction = CallbackProxy.createAny(
                listOf(
                    "com.bytedance.sdk.openadsdk.TTRewardVideoAd\$RewardAdInteractionListener",
                    "com.bytedance.sdk.openadsdk.TTRewardVideoAd.RewardAdInteractionListener",
                ),
            ) { method, _ ->
                when (method) {
                    "onAdShow" -> showCallback.onShown()
                    "onAdVideoBarClick", "onAdClicked" -> showCallback.onClicked()
                    "onAdClose" -> showCallback.onClosed()
                    "onRewardArrived", "onRewardVerify", "onRewardVerifyV2" -> showCallback.onRewarded(defaultReward())
                    "onVideoError" -> showCallback.onShowFailed("pangle reward show error")
                }
                null
            }
            Reflect.call(ad, "setRewardAdInteractionListener", interaction)
            Reflect.call(ad, "showRewardVideoAd", activity)
        },
    )

    private fun loadFullScreen(
        adNative: Any,
        slot: Any,
        source: AdSource,
        ecpm: Double,
        callback: AdapterLoadCallback,
    ) {
        val listener = CallbackProxy.createAny(
            listOf(
                "com.bytedance.sdk.openadsdk.TTAdNative\$FullScreenVideoAdListener",
                "com.bytedance.sdk.openadsdk.TTAdNative.FullScreenVideoAdListener",
            ),
        ) { method, args ->
            when (method) {
                "onError" -> callback.onFailed(args?.getOrNull(1)?.toString() ?: "pangle interstitial error")
                "onFullScreenVideoAdLoad" -> {
                    val ad = args?.firstOrNull()
                    if (ad != null) callback.onLoaded(wrapFullScreen(ad, source, ecpm))
                }
            }
            null
        }
        if (listener == null) {
            fail(callback, "FullScreen listener proxy failed")
            return
        }
        Reflect.call(adNative, "loadFullScreenVideoAd", slot, listener)
    }

    private fun wrapFullScreen(ad: Any, source: AdSource, ecpm: Double) = VendorFullscreenAd(
        network = network,
        adUnitId = source.adUnitId,
        ecpm = ecpm,
        vendorAd = ad,
        showInvoker = { activity: Activity, showCallback: ShowCallback ->
            val interaction = CallbackProxy.createAny(
                listOf(
                    "com.bytedance.sdk.openadsdk.TTFullScreenVideoAd\$FullScreenVideoAdInteractionListener",
                    "com.bytedance.sdk.openadsdk.TTFullScreenVideoAd.FullScreenVideoAdInteractionListener",
                ),
            ) { method, _ ->
                when (method) {
                    "onAdShow" -> showCallback.onShown()
                    "onAdVideoBarClick" -> showCallback.onClicked()
                    "onAdClose" -> showCallback.onClosed()
                    "onVideoError" -> showCallback.onShowFailed("pangle interstitial show error")
                }
                null
            }
            Reflect.call(ad, "setFullScreenVideoAdInteractionListener", interaction)
            Reflect.call(ad, "showFullScreenVideoAd", activity)
        },
    )

    private fun loadBanner(
        adNative: Any,
        slot: Any,
        source: AdSource,
        ecpm: Double,
        callback: AdapterLoadCallback,
    ) {
        val listener = CallbackProxy.createAny(
            listOf(
                "com.bytedance.sdk.openadsdk.TTAdNative\$NativeExpressAdListener",
                "com.bytedance.sdk.openadsdk.TTAdNative.NativeExpressAdListener",
            ),
        ) { method, args ->
            when (method) {
                "onError" -> callback.onFailed(args?.getOrNull(1)?.toString() ?: "pangle banner error")
                "onNativeExpressAdLoad" -> {
                    val list = args?.firstOrNull() as? List<*>
                    val ad = list?.firstOrNull()
                    val view = Reflect.call(ad, "getExpressAdView") as? View
                    if (ad != null && view != null) {
                        Reflect.call(ad, "render")
                        callback.onLoaded(VendorBannerAd(network, source.adUnitId, ecpm, view) {
                            Reflect.call(ad, "destroy")
                        })
                    } else {
                        callback.onFailed("pangle banner empty")
                    }
                }
            }
            null
        }
        if (listener == null) {
            fail(callback, "Banner listener proxy failed")
            return
        }
        Reflect.call(adNative, "loadBannerExpressAd", slot, listener)
    }

    private fun loadSplash(
        adNative: Any,
        slot: Any,
        source: AdSource,
        ecpm: Double,
        callback: AdapterLoadCallback,
    ) {
        val listener = CallbackProxy.createAny(
            listOf(
                "com.bytedance.sdk.openadsdk.TTAdNative\$CSJSplashAdListener",
                "com.bytedance.sdk.openadsdk.TTAdNative.CSJSplashAdListener",
            ),
        ) { method, args ->
            when (method) {
                "onSplashLoadFail", "onSplashRenderFail" ->
                    callback.onFailed(args?.lastOrNull()?.toString() ?: "pangle splash error")
                "onSplashRenderSuccess", "onSplashLoadSuccess" -> {
                    val ad = args?.firstOrNull()
                    val view = Reflect.call(ad, "getSplashView") as? View
                    if (ad != null) {
                        callback.onLoaded(
                            VendorSplashAd(
                                network = network,
                                adUnitId = source.adUnitId,
                                ecpm = ecpm,
                                splashView = view,
                                showInvoker = { container, showCallback ->
                                    val splashListener = CallbackProxy.createAny(
                                        listOf(
                                            "com.bytedance.sdk.openadsdk.CSJSplashAd\$SplashAdListener",
                                            "com.bytedance.sdk.openadsdk.CSJSplashAd.SplashAdListener",
                                        ),
                                    ) { event, _ ->
                                        when (event) {
                                            "onSplashAdShow" -> showCallback.onShown()
                                            "onSplashAdClick" -> showCallback.onClicked()
                                            "onSplashAdClose" -> showCallback.onClosed()
                                        }
                                        null
                                    }
                                    Reflect.call(ad, "setSplashAdListener", splashListener)
                                    val splashView = Reflect.call(ad, "getSplashView") as? View
                                    if (splashView != null) {
                                        container.addView(splashView)
                                        showCallback.onShown()
                                    } else {
                                        showCallback.onShowFailed("pangle splash view missing")
                                    }
                                },
                                destroyInvoker = { Reflect.call(ad, "destroy") },
                            ),
                        )
                    }
                }
            }
            null
        }
        if (listener == null) {
            fail(callback, "Splash listener proxy failed")
            return
        }
        Reflect.call(adNative, "loadSplashAd", slot, listener, 3500)
    }

    private fun loadNative(
        adNative: Any,
        slot: Any,
        source: AdSource,
        ecpm: Double,
        callback: AdapterLoadCallback,
    ) {
        val listener = CallbackProxy.createAny(
            listOf(
                "com.bytedance.sdk.openadsdk.TTAdNative\$NativeAdListener",
                "com.bytedance.sdk.openadsdk.TTAdNative.NativeAdListener",
            ),
        ) { method, args ->
            when (method) {
                "onError" -> callback.onFailed(args?.getOrNull(1)?.toString() ?: "pangle native error")
                "onNativeAdLoad" -> {
                    val ad = (args?.firstOrNull() as? List<*>)?.firstOrNull()
                    if (ad == null) {
                        callback.onFailed("pangle native empty")
                    } else {
                        callback.onLoaded(
                            VendorNativeAd(
                                network = network,
                                adUnitId = source.adUnitId,
                                ecpm = ecpm,
                                data = NativeAdData(
                                    headline = Reflect.call(ad, "getTitle")?.toString().orEmpty(),
                                    body = Reflect.call(ad, "getDescription")?.toString().orEmpty(),
                                    callToAction = Reflect.call(ad, "getButtonText")?.toString() ?: "查看详情",
                                    advertiser = Reflect.call(ad, "getSource")?.toString(),
                                ),
                                vendorAd = ad,
                            ),
                        )
                    }
                }
            }
            null
        }
        if (listener == null) {
            fail(callback, "Native listener proxy failed")
            return
        }
        Reflect.call(adNative, "loadNativeAd", slot, listener)
    }
}
