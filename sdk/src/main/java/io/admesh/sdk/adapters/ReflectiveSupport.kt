package io.admesh.sdk.adapters

import android.app.Activity
import android.content.Context
import android.view.View
import android.view.ViewGroup
import io.admesh.sdk.AdFormat
import io.admesh.sdk.AdNetwork
import io.admesh.sdk.AdSource
import io.admesh.sdk.NativeAdData
import io.admesh.sdk.PrivacyConfig
import io.admesh.sdk.RewardItem
import io.admesh.sdk.adapter.AdapterInitCallback
import io.admesh.sdk.adapter.AdapterLoadCallback
import io.admesh.sdk.adapter.AdNetworkAdapter
import io.admesh.sdk.adapter.BannerLoadedAd
import io.admesh.sdk.adapter.BidResult
import io.admesh.sdk.adapter.FullscreenLoadedAd
import io.admesh.sdk.adapter.LoadedAd
import io.admesh.sdk.adapter.NativeLoadedAd
import io.admesh.sdk.adapter.RewardShowCallback
import io.admesh.sdk.adapter.RewardedLoadedAd
import io.admesh.sdk.adapter.ShowCallback
import io.admesh.sdk.adapter.SplashLoadedAd
import io.admesh.sdk.internal.AdMeshLog
import io.admesh.sdk.internal.Reflect

abstract class ReflectiveNetworkAdapter : AdNetworkAdapter {
    protected abstract val probeClasses: Array<String>

    override fun isSdkPresent(): Boolean = Reflect.exists(*probeClasses)

    override fun supports(format: AdFormat): Boolean = true

    protected fun missingSdk(callback: AdapterInitCallback) {
        callback.onInitFailed("${network.displayName} SDK missing")
    }

    protected fun fail(callback: AdapterLoadCallback, message: String) {
        AdMeshLog.d("${network.id} load failed: $message")
        callback.onFailed(message)
    }
}

internal class VendorFullscreenAd(
    override val network: AdNetwork,
    override val adUnitId: String,
    override val ecpm: Double,
    private val vendorAd: Any,
    private val showInvoker: (Activity, ShowCallback) -> Unit,
    private val destroyInvoker: (() -> Unit)? = null,
) : FullscreenLoadedAd {
    override fun show(activity: Activity, callback: ShowCallback) = showInvoker(activity, callback)
    override fun destroy() {
        destroyInvoker?.invoke() ?: Reflect.call(vendorAd, "destroy")
    }
}

internal class VendorRewardedAd(
    override val network: AdNetwork,
    override val adUnitId: String,
    override val ecpm: Double,
    private val vendorAd: Any,
    private val showInvoker: (Activity, RewardShowCallback) -> Unit,
    private val destroyInvoker: (() -> Unit)? = null,
) : RewardedLoadedAd {
    override fun show(activity: Activity, callback: RewardShowCallback) = showInvoker(activity, callback)
    override fun destroy() {
        destroyInvoker?.invoke() ?: Reflect.call(vendorAd, "destroy")
    }
}

internal class VendorBannerAd(
    override val network: AdNetwork,
    override val adUnitId: String,
    override val ecpm: Double,
    private val bannerView: View,
    private val destroyInvoker: (() -> Unit)? = null,
) : BannerLoadedAd {
    override fun attach(container: ViewGroup, callback: ShowCallback) {
        (bannerView.parent as? ViewGroup)?.removeView(bannerView)
        container.addView(
            bannerView,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )
        bannerView.setOnClickListener { callback.onClicked() }
        callback.onShown()
    }

    override fun destroy() {
        (bannerView.parent as? ViewGroup)?.removeView(bannerView)
        destroyInvoker?.invoke() ?: Reflect.call(bannerView, "destroy")
    }
}

internal class VendorSplashAd(
    override val network: AdNetwork,
    override val adUnitId: String,
    override val ecpm: Double,
    private val splashView: View?,
    private val showInvoker: ((ViewGroup, ShowCallback) -> Unit)? = null,
    private val destroyInvoker: (() -> Unit)? = null,
) : SplashLoadedAd {
    override fun show(container: ViewGroup, callback: ShowCallback) {
        if (showInvoker != null) {
            showInvoker.invoke(container, callback)
            return
        }
        val view = splashView
        if (view == null) {
            callback.onShowFailed("splash view missing")
            return
        }
        container.addView(
            view,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        callback.onShown()
    }

    override fun destroy() {
        splashView?.let { (it.parent as? ViewGroup)?.removeView(it) }
        destroyInvoker?.invoke()
    }
}

internal class VendorNativeAd(
    override val network: AdNetwork,
    override val adUnitId: String,
    override val ecpm: Double,
    override val data: NativeAdData,
    private val vendorAd: Any? = null,
) : NativeLoadedAd {
    override fun bind(container: View, callback: ShowCallback) {
        container.setOnClickListener { callback.onClicked() }
        callback.onShown()
    }

    override fun destroy() {
        Reflect.call(vendorAd, "destroy")
    }
}

internal fun defaultReward(): RewardItem = RewardItem("reward", 1)

internal fun sourceAppId(source: AdSource, fallback: String): String =
    source.extras["appId"] ?: fallback

internal fun Context.asActivity(): Activity? = this as? Activity

internal fun privacyFlag(privacy: PrivacyConfig): Boolean = privacy.personalizedAds && !privacy.limitAdTracking
