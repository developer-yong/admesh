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
import io.admesh.sdk.internal.Reflect

/**
 * AdMob adapter. Google Mobile Ads callbacks are abstract classes, so this
 * adapter is loaded only when play-services-ads is on the classpath and uses
 * reflection to stay optional for apps that do not ship AdMob.
 */
class AdMobAdapter : ReflectiveNetworkAdapter() {
    override val network: AdNetwork = AdNetwork.ADMOB
    override val probeClasses: Array<String> = arrayOf(
        "com.google.android.gms.ads.MobileAds",
        "com.google.android.gms.ads.AdRequest",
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
        Reflect.callStatic("com.google.android.gms.ads.MobileAds", "initialize", context)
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
        val request = buildRequest()
        if (request == null) {
            fail(callback, "AdRequest build failed")
            return
        }
        when (format) {
            AdFormat.REWARDED -> loadStaticAd(
                className = "com.google.android.gms.ads.rewarded.RewardedAd",
                context = context,
                source = source,
                request = request,
                callbackClass = "com.google.android.gms.ads.rewarded.RewardedAdLoadCallback",
                callback = callback,
            ) { ad ->
                VendorRewardedAd(network, source.adUnitId, ecpm, ad, { activity, showCallback ->
                    Reflect.call(ad, "show", activity, null)
                    showCallback.onShown()
                    showCallback.onRewarded(defaultReward())
                })
            }
            AdFormat.INTERSTITIAL -> loadStaticAd(
                className = "com.google.android.gms.ads.interstitial.InterstitialAd",
                context = context,
                source = source,
                request = request,
                callbackClass = "com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback",
                callback = callback,
            ) { ad ->
                VendorFullscreenAd(network, source.adUnitId, ecpm, ad, { activity, showCallback ->
                    Reflect.call(ad, "show", activity)
                    showCallback.onShown()
                })
            }
            AdFormat.SPLASH -> loadStaticAd(
                className = "com.google.android.gms.ads.appopen.AppOpenAd",
                context = context,
                source = source,
                request = request,
                callbackClass = "com.google.android.gms.ads.appopen.AppOpenAd\$AppOpenAdLoadCallback",
                callback = callback,
                extraOrientation = true,
            ) { ad ->
                VendorSplashAd(
                    network = network,
                    adUnitId = source.adUnitId,
                    ecpm = ecpm,
                    splashView = null,
                    showInvoker = { container, showCallback ->
                        val activity = container.context.asActivity()
                        if (activity == null) {
                            showCallback.onShowFailed("AdMob splash needs an Activity context")
                        } else {
                            Reflect.call(ad, "show", activity)
                            showCallback.onShown()
                        }
                    },
                )
            }
            AdFormat.BANNER -> loadBanner(context, source, request, ecpm, callback)
            AdFormat.NATIVE -> loadNative(context, source, request, ecpm, callback)
        }
    }

    private fun buildRequest(): Any? {
        val builder = Reflect.newInstance("com.google.android.gms.ads.AdRequest\$Builder")
            ?: Reflect.newInstance("com.google.android.gms.ads.AdRequest.Builder")
        return Reflect.call(builder, "build")
    }

    private fun loadStaticAd(
        className: String,
        context: Context,
        source: AdSource,
        request: Any,
        callbackClass: String,
        callback: AdapterLoadCallback,
        extraOrientation: Boolean = false,
        wrap: (Any) -> io.admesh.sdk.adapter.LoadedAd,
    ) {
        val loadCallback = instantiateAdMobCallback(callbackClass, callback, wrap)
        if (loadCallback == null) {
            fail(callback, "AdMob callback bridge unavailable; add play-services-ads and keep AdMesh AdMob bridge")
            return
        }
        val clazz = Reflect.classOrNull(className)
        if (clazz == null) {
            fail(callback, "$className missing")
            return
        }
        try {
            if (extraOrientation) {
                val method = clazz.methods.firstOrNull { it.name == "load" && it.parameterTypes.size >= 5 }
                method?.invoke(null, context, source.adUnitId, request, 1, loadCallback)
                    ?: clazz.methods.first { it.name == "load" && it.parameterTypes.size == 4 }
                        .invoke(null, context, source.adUnitId, request, loadCallback)
            } else {
                val method = clazz.methods.first { it.name == "load" && it.parameterTypes.size == 4 }
                method.invoke(null, context, source.adUnitId, request, loadCallback)
            }
        } catch (t: Throwable) {
            fail(callback, t.message ?: "AdMob load invoke failed")
        }
    }

    private fun loadBanner(
        context: Context,
        source: AdSource,
        request: Any,
        ecpm: Double,
        callback: AdapterLoadCallback,
    ) {
        val adView = Reflect.newInstance("com.google.android.gms.ads.AdView", context)
        if (adView !is android.view.View) {
            fail(callback, "AdView create failed")
            return
        }
        Reflect.call(adView, "setAdUnitId", source.adUnitId)
        val bannerSize = Reflect.getStaticField("com.google.android.gms.ads.AdSize", "BANNER")
        Reflect.call(adView, "setAdSize", bannerSize)
        val listener = instantiateAdMobCallback(
            "com.google.android.gms.ads.AdListener",
            callback,
        ) {
            VendorBannerAd(network, source.adUnitId, ecpm, adView) {
                Reflect.call(adView, "destroy")
            }
        }
        if (listener != null) {
            Reflect.call(adView, "setAdListener", listener)
        }
        Reflect.call(adView, "loadAd", request)
        // If the listener bridge is missing, still expose the view after requesting.
        if (listener == null) {
            callback.onLoaded(VendorBannerAd(network, source.adUnitId, ecpm, adView) {
                Reflect.call(adView, "destroy")
            })
        }
    }

    private fun loadNative(
        context: Context,
        source: AdSource,
        request: Any,
        ecpm: Double,
        callback: AdapterLoadCallback,
    ) {
        val builder = Reflect.newInstance("com.google.android.gms.ads.AdLoader\$Builder", context, source.adUnitId)
            ?: Reflect.newInstance("com.google.android.gms.ads.AdLoader.Builder", context, source.adUnitId)
        if (builder == null) {
            fail(callback, "AdLoader.Builder create failed")
            return
        }
        val nativeListener = io.admesh.sdk.internal.CallbackProxy.create(
            "com.google.android.gms.ads.nativead.NativeAd\$OnNativeAdLoadedListener",
        ) { _, args ->
            val ad = args?.firstOrNull()
            if (ad == null) {
                callback.onFailed("admob native empty")
            } else {
                callback.onLoaded(
                    VendorNativeAd(
                        network = network,
                        adUnitId = source.adUnitId,
                        ecpm = ecpm,
                        data = NativeAdData(
                            headline = Reflect.call(ad, "getHeadline")?.toString().orEmpty(),
                            body = Reflect.call(ad, "getBody")?.toString().orEmpty(),
                            callToAction = Reflect.call(ad, "getCallToAction")?.toString() ?: "Learn more",
                            advertiser = Reflect.call(ad, "getAdvertiser")?.toString(),
                        ),
                        vendorAd = ad,
                    ),
                )
            }
            null
        } ?: io.admesh.sdk.internal.CallbackProxy.create(
            "com.google.android.gms.ads.nativead.NativeAd.OnNativeAdLoadedListener",
        ) { _, args ->
            val ad = args?.firstOrNull()
            if (ad != null) {
                callback.onLoaded(
                    VendorNativeAd(
                        network,
                        source.adUnitId,
                        ecpm,
                        NativeAdData(
                            headline = Reflect.call(ad, "getHeadline")?.toString().orEmpty(),
                            body = Reflect.call(ad, "getBody")?.toString().orEmpty(),
                            callToAction = Reflect.call(ad, "getCallToAction")?.toString() ?: "Learn more",
                        ),
                        ad,
                    ),
                )
            }
            null
        }
        Reflect.call(builder, "forNativeAd", nativeListener)
        val loader = Reflect.call(builder, "build")
        Reflect.call(loader, "loadAd", request)
    }

    /**
     * AdMob load callbacks are abstract classes. Apps that need a production
     * AdMob bridge can drop in [AdMobCallbackBridge] generated against the
     * real SDK. Without it, AdMesh still initializes AdMob and reports a
     * clear adapter error so waterfall can fall through to the next network.
     */
    private fun instantiateAdMobCallback(
        className: String,
        callback: AdapterLoadCallback,
        wrap: ((Any) -> io.admesh.sdk.adapter.LoadedAd)? = null,
    ): Any? {
        val bridge = Reflect.classOrNull("io.admesh.sdk.adapters.admob.AdMobCallbackBridge")
        if (bridge != null) {
            return Reflect.callStatic(
                "io.admesh.sdk.adapters.admob.AdMobCallbackBridge",
                "create",
                className,
                callback,
                wrap,
            )
        }
        return null
    }
}

internal fun Reflect.getStaticField(className: String, field: String): Any? {
    val clazz = classOrNull(className) ?: return null
    return try {
        clazz.getField(field).get(null)
    } catch (_: Throwable) {
        null
    }
}
