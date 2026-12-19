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

class KuaishouAdapter : ReflectiveNetworkAdapter() {
    override val network: AdNetwork = AdNetwork.KUAISHOU
    override val probeClasses: Array<String> = arrayOf(
        "com.kwad.sdk.api.KsAdSDK",
        "com.kwad.sdk.api.KsLoadManager",
    )

    override fun supports(format: AdFormat): Boolean = format != AdFormat.BANNER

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
        val builderClass = Reflect.firstClass("com.kwad.sdk.api.SdkConfig\$Builder", "com.kwad.sdk.api.SdkConfig.Builder")
        val builder = builderClass?.getDeclaredConstructor()?.newInstance()
        Reflect.call(builder, "appId", appId)
        Reflect.call(builder, "showNotification", true)
        Reflect.call(builder, "debug", debug)
        val config = Reflect.call(builder, "build")
        val ok = Reflect.callStatic("com.kwad.sdk.api.KsAdSDK", "init", context, config)
        if (ok == false) callback.onInitFailed("Kuaishou init failed") else callback.onInitSuccess()
    }

    override fun load(
        context: Context,
        format: AdFormat,
        source: AdSource,
        bid: BidResult?,
        callback: AdapterLoadCallback,
    ) {
        val manager = Reflect.callStatic("com.kwad.sdk.api.KsAdSDK", "getLoadManager")
        if (manager == null) {
            fail(callback, "KsLoadManager unavailable")
            return
        }
        val sceneBuilderClass = Reflect.firstClass(
            "com.kwad.sdk.api.KsScene\$Builder",
            "com.kwad.sdk.api.KsScene.Builder",
        )
        val sceneBuilder = try {
            sceneBuilderClass?.getConstructor(Long::class.javaPrimitiveType)?.newInstance(source.adUnitId.toLong())
        } catch (_: Throwable) {
            sceneBuilderClass?.getDeclaredConstructor()?.newInstance()?.also {
                Reflect.call(it, "setPosId", source.adUnitId.toLongOrNull() ?: 0L)
            }
        }
        val scene = Reflect.call(sceneBuilder, "build")
        if (scene == null) {
            fail(callback, "KsScene build failed")
            return
        }
        val ecpm = bid?.sourceEcpm ?: source.ecpm
        when (format) {
            AdFormat.REWARDED -> loadReward(manager, scene, source, ecpm, callback)
            AdFormat.INTERSTITIAL -> loadInterstitial(manager, scene, source, ecpm, callback)
            AdFormat.SPLASH -> loadSplash(manager, scene, source, ecpm, callback)
            AdFormat.NATIVE -> loadNative(manager, scene, source, ecpm, callback)
            AdFormat.BANNER -> fail(callback, "Kuaishou banner is not supported")
        }
    }

    private fun loadReward(manager: Any, scene: Any, source: AdSource, ecpm: Double, callback: AdapterLoadCallback) {
        val listener = CallbackProxy.create("com.kwad.sdk.api.KsLoadManager\$RewardVideoAdListener") { method, args ->
            handleListLoad(method, args, callback) { ad ->
                VendorRewardedAd(network, source.adUnitId, ecpm, ad, { activity, showCallback ->
                    val interaction = CallbackProxy.create("com.kwad.sdk.api.KsRewardVideoAd\$RewardAdInteractionListener") { event, _ ->
                        when (event) {
                            "onAdShow" -> showCallback.onShown()
                            "onAdClicked" -> showCallback.onClicked()
                            "onPageDismiss" -> showCallback.onClosed()
                            "onRewardVerify" -> showCallback.onRewarded(defaultReward())
                            "onVideoPlayError" -> showCallback.onShowFailed("kuaishou reward error")
                        }
                        null
                    }
                    Reflect.call(ad, "showRewardVideoAd", activity, null)
                    Reflect.call(ad, "setRewardAdInteractionListener", interaction)
                })
            }
        } ?: CallbackProxy.create("com.kwad.sdk.api.KsLoadManager.RewardVideoAdListener") { method, args ->
            handleListLoad(method, args, callback) { ad ->
                VendorRewardedAd(network, source.adUnitId, ecpm, ad, { activity, showCallback ->
                    Reflect.call(ad, "showRewardVideoAd", activity, null)
                    showCallback.onShown()
                })
            }
        }
        if (listener == null) {
            fail(callback, "Kuaishou reward listener missing")
            return
        }
        Reflect.call(manager, "loadRewardVideoAd", scene, listener)
    }

    private fun loadInterstitial(manager: Any, scene: Any, source: AdSource, ecpm: Double, callback: AdapterLoadCallback) {
        val listener = CallbackProxy.createAny(
            listOf(
                "com.kwad.sdk.api.KsLoadManager\$InterstitialAdListener",
                "com.kwad.sdk.api.KsLoadManager.InterstitialAdListener",
            ),
        ) { method, args ->
            handleListLoad(method, args, callback) { ad ->
                VendorFullscreenAd(network, source.adUnitId, ecpm, ad, { activity, showCallback ->
                    Reflect.call(ad, "showInterstitialAd", activity, null)
                    showCallback.onShown()
                })
            }
        }
        if (listener == null) {
            fail(callback, "Kuaishou interstitial listener missing")
            return
        }
        Reflect.call(manager, "loadInterstitialAd", scene, listener)
    }

    private fun loadSplash(manager: Any, scene: Any, source: AdSource, ecpm: Double, callback: AdapterLoadCallback) {
        val listener = CallbackProxy.createAny(
            listOf(
                "com.kwad.sdk.api.KsLoadManager\$SplashScreenAdListener",
                "com.kwad.sdk.api.KsLoadManager.SplashScreenAdListener",
            ),
        ) { method, args ->
            when (method) {
                "onError" -> callback.onFailed(args?.lastOrNull()?.toString() ?: "kuaishou splash error")
                "onSplashScreenAdLoad" -> {
                    val ad = args?.firstOrNull()
                    if (ad == null) {
                        callback.onFailed("kuaishou splash empty")
                    } else {
                        callback.onLoaded(
                            VendorSplashAd(
                                network = network,
                                adUnitId = source.adUnitId,
                                ecpm = ecpm,
                                splashView = null,
                                showInvoker = { container, showCallback ->
                                    val view = Reflect.call(ad, "getView", container.context, null) as? android.view.View
                                    if (view != null) {
                                        container.addView(view)
                                        showCallback.onShown()
                                    } else {
                                        showCallback.onShowFailed("kuaishou splash view missing")
                                    }
                                },
                            ),
                        )
                    }
                }
            }
        }
        if (listener == null) {
            fail(callback, "Kuaishou splash listener missing")
            return
        }
        Reflect.call(manager, "loadSplashScreenAd", scene, listener)
    }

    private fun loadNative(manager: Any, scene: Any, source: AdSource, ecpm: Double, callback: AdapterLoadCallback) {
        val listener = CallbackProxy.createAny(
            listOf(
                "com.kwad.sdk.api.KsLoadManager\$NativeAdListener",
                "com.kwad.sdk.api.KsLoadManager.NativeAdListener",
            ),
        ) { method, args ->
            handleListLoad(method, args, callback) { ad ->
                VendorNativeAd(
                    network = network,
                    adUnitId = source.adUnitId,
                    ecpm = ecpm,
                    data = io.admesh.sdk.NativeAdData(
                        headline = Reflect.call(ad, "getAppName")?.toString()
                            ?: Reflect.call(ad, "getProductName")?.toString().orEmpty(),
                        body = Reflect.call(ad, "getAdDescription")?.toString().orEmpty(),
                        callToAction = Reflect.call(ad, "getActionDescription")?.toString() ?: "查看详情",
                    ),
                    vendorAd = ad,
                )
            }
        }
        if (listener == null) {
            fail(callback, "Kuaishou native listener missing")
            return
        }
        Reflect.call(manager, "loadNativeAd", scene, listener)
    }

    private fun handleListLoad(
        method: String,
        args: Array<out Any?>?,
        callback: AdapterLoadCallback,
        wrap: (Any) -> io.admesh.sdk.adapter.LoadedAd,
    ) {
        when (method) {
            "onError" -> callback.onFailed(args?.lastOrNull()?.toString() ?: "kuaishou error")
            "onRewardVideoAdLoad", "onInterstitialAdLoad", "onNativeAdLoad", "onRequestResult" -> {
                val ad = (args?.firstOrNull() as? List<*>)?.firstOrNull() ?: args?.firstOrNull()
                if (ad != null && ad !is Int) callback.onLoaded(wrap(ad))
            }
        }
    }
}
