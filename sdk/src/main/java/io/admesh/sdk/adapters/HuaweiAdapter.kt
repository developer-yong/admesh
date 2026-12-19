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

class HuaweiAdapter : ReflectiveNetworkAdapter() {
    override val network: AdNetwork = AdNetwork.HUAWEI
    override val probeClasses: Array<String> = arrayOf(
        "com.huawei.hms.ads.HwAds",
        "com.huawei.hms.ads.reward.RewardAd",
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
        Reflect.callStatic("com.huawei.hms.ads.HwAds", "init", context)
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
            AdFormat.BANNER -> loadBanner(context, source, ecpm, callback)
            AdFormat.SPLASH -> loadSplash(context, source, ecpm, callback)
            AdFormat.NATIVE -> loadNative(context, source, ecpm, callback)
        }
    }

    private fun adParam(): Any? {
        val builder = Reflect.newInstance("com.huawei.hms.ads.AdParam\$Builder")
            ?: Reflect.newInstance("com.huawei.hms.ads.AdParam.Builder")
        return Reflect.call(builder, "build")
    }

    private fun loadReward(context: Context, source: AdSource, ecpm: Double, callback: AdapterLoadCallback) {
        val ad = Reflect.newInstance("com.huawei.hms.ads.reward.RewardAd", context, source.adUnitId)
        if (ad == null) {
            fail(callback, "Huawei RewardAd create failed")
            return
        }
        val listener = CallbackProxy.create("com.huawei.hms.ads.reward.RewardAdLoadListener") { method, args ->
            when (method) {
                "onRewardedLoaded" -> callback.onLoaded(
                    VendorRewardedAd(network, source.adUnitId, ecpm, ad, { activity, showCallback ->
                        val status = CallbackProxy.create("com.huawei.hms.ads.reward.RewardAdStatusListener") { event, _ ->
                            when (event) {
                                "onRewardAdOpened" -> showCallback.onShown()
                                "onRewardAdClosed" -> showCallback.onClosed()
                                "onRewardAdFailedToShow" -> showCallback.onShowFailed("huawei reward show failed")
                                "onRewarded" -> showCallback.onRewarded(defaultReward())
                            }
                            null
                        }
                        Reflect.call(ad, "show", activity, status)
                    }),
                )
                "onRewardAdFailedToLoad" -> callback.onFailed("huawei reward failed: ${args?.firstOrNull()}")
            }
            null
        }
        Reflect.call(ad, "loadAd", adParam(), listener)
    }

    private fun loadInterstitial(context: Context, source: AdSource, ecpm: Double, callback: AdapterLoadCallback) {
        val ad = Reflect.newInstance("com.huawei.hms.ads.InterstitialAd", context)
        if (ad == null) {
            fail(callback, "Huawei InterstitialAd create failed")
            return
        }
        Reflect.call(ad, "setAdId", source.adUnitId)
        val listener = objectPlaceholderListener { method, args ->
            when (method) {
                "onAdLoaded" -> callback.onLoaded(
                    VendorFullscreenAd(network, source.adUnitId, ecpm, ad, { _, showCallback ->
                        Reflect.call(ad, "show")
                        showCallback.onShown()
                    }),
                )
                "onAdFailed" -> callback.onFailed("huawei interstitial failed: ${args?.firstOrNull()}")
            }
        }
        Reflect.call(ad, "setAdListener", listener)
        Reflect.call(ad, "loadAd", adParam())
    }

    private fun loadBanner(context: Context, source: AdSource, ecpm: Double, callback: AdapterLoadCallback) {
        val view = Reflect.newInstance("com.huawei.hms.ads.banner.BannerView", context)
        if (view !is android.view.View) {
            fail(callback, "Huawei BannerView create failed")
            return
        }
        Reflect.call(view, "setAdId", source.adUnitId)
        val size = Reflect.getStatic("com.huawei.hms.ads.BannerAdSize", "BANNER_SIZE_360_57")
            ?: Reflect.callStatic("com.huawei.hms.ads.BannerAdSize", "BANNER_SIZE_360_57")
        Reflect.call(view, "setBannerAdSize", size)
        val listener = objectPlaceholderListener { method, args ->
            when (method) {
                "onAdLoaded" -> callback.onLoaded(VendorBannerAd(network, source.adUnitId, ecpm, view) {
                    Reflect.call(view, "destroy")
                })
                "onAdFailed" -> callback.onFailed("huawei banner failed: ${args?.firstOrNull()}")
            }
        }
        Reflect.call(view, "setAdListener", listener)
        Reflect.call(view, "loadAd", adParam())
    }

    private fun loadSplash(context: Context, source: AdSource, ecpm: Double, callback: AdapterLoadCallback) {
        callback.onLoaded(
            VendorSplashAd(
                network = network,
                adUnitId = source.adUnitId,
                ecpm = ecpm,
                splashView = null,
                showInvoker = { container, showCallback ->
                    val splashView = Reflect.newInstance(
                        "com.huawei.hms.ads.splash.SplashView",
                        container.context,
                    ) as? android.view.View
                    if (splashView == null) {
                        showCallback.onShowFailed("huawei splash view missing")
                        return@VendorSplashAd
                    }
                    Reflect.call(splashView, "setAdId", source.adUnitId)
                    container.addView(splashView)
                    Reflect.call(splashView, "load", source.adUnitId, 1, adParam(), null)
                    showCallback.onShown()
                },
            ),
        )
    }

    private fun loadNative(context: Context, source: AdSource, ecpm: Double, callback: AdapterLoadCallback) {
        val builder = Reflect.newInstance("com.huawei.hms.ads.nativead.NativeAdLoader\$Builder", context, source.adUnitId)
            ?: Reflect.newInstance("com.huawei.hms.ads.nativead.NativeAdLoader.Builder", context, source.adUnitId)
        val loaded = CallbackProxy.create("com.huawei.hms.ads.nativead.NativeAd\$NativeAdLoadedListener") { _, args ->
            val ad = args?.firstOrNull()
            if (ad == null) {
                callback.onFailed("huawei native empty")
            } else {
                callback.onLoaded(
                    VendorNativeAd(
                        network = network,
                        adUnitId = source.adUnitId,
                        ecpm = ecpm,
                        data = NativeAdData(
                            headline = Reflect.call(ad, "getTitle")?.toString().orEmpty(),
                            body = Reflect.call(ad, "getDescription")?.toString().orEmpty(),
                            callToAction = Reflect.call(ad, "getCallToAction")?.toString() ?: "查看详情",
                            advertiser = Reflect.call(ad, "getAdSource")?.toString(),
                        ),
                        vendorAd = ad,
                    ),
                )
            }
            null
        } ?: CallbackProxy.create("com.huawei.hms.ads.nativead.NativeAd.NativeAdLoadedListener") { _, args ->
            val ad = args?.firstOrNull()
            if (ad != null) {
                callback.onLoaded(
                    VendorNativeAd(
                        network,
                        source.adUnitId,
                        ecpm,
                        NativeAdData(
                            headline = Reflect.call(ad, "getTitle")?.toString().orEmpty(),
                            body = Reflect.call(ad, "getDescription")?.toString().orEmpty(),
                            callToAction = "查看详情",
                        ),
                        ad,
                    ),
                )
            }
            null
        }
        Reflect.call(builder, "setNativeAdLoadedListener", loaded)
        val loader = Reflect.call(builder, "build")
        if (loader == null) {
            fail(callback, "Huawei NativeAdLoader create failed")
            return
        }
        Reflect.call(loader, "loadAd", adParam())
    }

    private fun objectPlaceholderListener(handler: (String, Array<out Any?>?) -> Unit): Any? {
        val clazz = Reflect.classOrNull("com.huawei.hms.ads.AdListener") ?: return null
        return try {
            java.lang.reflect.Proxy.newProxyInstance(
                clazz.classLoader,
                arrayOf(clazz),
            ) { _, method, args ->
                handler(method.name, args)
                null
            }
        } catch (_: Throwable) {
            // AdListener is a class in some HMS versions; best-effort subclassing is skipped.
            null
        }
    }
}

private fun Reflect.getStatic(className: String, field: String): Any? {
    val clazz = classOrNull(className) ?: return null
    return try {
        clazz.getField(field).get(null)
    } catch (_: Throwable) {
        null
    }
}
