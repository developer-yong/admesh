package io.admesh.sdk.mock

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import io.admesh.sdk.AdFormat
import io.admesh.sdk.AdNetwork
import io.admesh.sdk.AdSource
import io.admesh.sdk.NativeAdData
import io.admesh.sdk.PrivacyConfig
import io.admesh.sdk.adapter.AdapterInitCallback
import io.admesh.sdk.adapter.AdapterLoadCallback
import io.admesh.sdk.adapter.AdNetworkAdapter
import io.admesh.sdk.adapter.BannerLoadedAd
import io.admesh.sdk.adapter.FullscreenLoadedAd
import io.admesh.sdk.adapter.LoadedAd
import io.admesh.sdk.adapter.NativeLoadedAd
import io.admesh.sdk.adapter.RewardShowCallback
import io.admesh.sdk.adapter.RewardedLoadedAd
import io.admesh.sdk.adapter.ShowCallback
import io.admesh.sdk.adapter.SplashLoadedAd
import io.admesh.sdk.internal.MainThread

class MockNetworkAdapter : AdNetworkAdapter {
    override val network: AdNetwork = AdNetwork.MOCK

    override fun isSdkPresent(): Boolean = true

    override fun initialize(
        context: Context,
        appId: String,
        privacy: PrivacyConfig,
        debug: Boolean,
        callback: AdapterInitCallback,
    ) {
        callback.onInitSuccess()
    }

    override fun supports(format: AdFormat): Boolean = true

    override fun load(
        context: Context,
        format: AdFormat,
        source: AdSource,
        bid: io.admesh.sdk.adapter.BidResult?,
        callback: AdapterLoadCallback,
    ) {
        val ecpm = bid?.sourceEcpm ?: source.ecpm
        MainThread.postDelayed(250L) {
            val ad: LoadedAd = when (format) {
                AdFormat.REWARDED -> MockRewardedAd(source.adUnitId, ecpm)
                AdFormat.INTERSTITIAL -> MockFullscreenAd(source.adUnitId, ecpm, AdFormat.INTERSTITIAL)
                AdFormat.BANNER -> MockBannerAd(context, source.adUnitId, ecpm)
                AdFormat.SPLASH -> MockSplashAd(context, source.adUnitId, ecpm)
                AdFormat.NATIVE -> MockNativeAd(context, source.adUnitId, ecpm)
            }
            callback.onLoaded(ad)
        }
    }
}

private class MockRewardedAd(
    override val adUnitId: String,
    override val ecpm: Double,
) : RewardedLoadedAd {
    override val network: AdNetwork = AdNetwork.MOCK
    override fun show(activity: Activity, callback: RewardShowCallback) {
        MockAdSession.callback = callback
        MockAdSession.rewardCallback = callback
        activity.startActivity(
            Intent(activity, MockAdActivity::class.java)
                .putExtra(MockAdActivity.EXTRA_FORMAT, AdFormat.REWARDED.name)
                .putExtra(MockAdActivity.EXTRA_NETWORK, network.displayName),
        )
    }

    override fun destroy() = Unit
}

private class MockFullscreenAd(
    override val adUnitId: String,
    override val ecpm: Double,
    private val format: AdFormat,
) : FullscreenLoadedAd {
    override val network: AdNetwork = AdNetwork.MOCK
    override fun show(activity: Activity, callback: ShowCallback) {
        MockAdSession.callback = callback
        activity.startActivity(
            Intent(activity, MockAdActivity::class.java)
                .putExtra(MockAdActivity.EXTRA_FORMAT, format.name)
                .putExtra(MockAdActivity.EXTRA_NETWORK, network.displayName),
        )
    }

    override fun destroy() = Unit
}

private class MockBannerAd(
    context: Context,
    override val adUnitId: String,
    override val ecpm: Double,
) : BannerLoadedAd {
    override val network: AdNetwork = AdNetwork.MOCK
    private val view = TextView(context).apply {
        text = "AdMesh Mock Banner · $adUnitId"
        gravity = Gravity.CENTER
        setBackgroundColor(Color.parseColor("#1D4ED8"))
        setTextColor(Color.WHITE)
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            (50 * context.resources.displayMetrics.density).toInt(),
        )
        setOnClickListener { clickCallback?.onClicked() }
    }
    private var clickCallback: ShowCallback? = null

    override fun attach(container: ViewGroup, callback: ShowCallback) {
        clickCallback = callback
        container.addView(view)
        callback.onShown()
    }

    override fun destroy() {
        (view.parent as? ViewGroup)?.removeView(view)
    }
}

private class MockSplashAd(
    context: Context,
    override val adUnitId: String,
    override val ecpm: Double,
) : SplashLoadedAd {
    override val network: AdNetwork = AdNetwork.MOCK
    private var callback: ShowCallback? = null
    private val view = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setBackgroundColor(Color.parseColor("#0F172A"))
        addView(TextView(context).apply {
            text = "AdMesh Mock Splash"
            setTextColor(Color.WHITE)
            textSize = 22f
            gravity = Gravity.CENTER
        })
        addView(Button(context).apply {
            text = "跳过"
            setOnClickListener {
                callback?.onClosed()
            }
        })
        setOnClickListener { callback?.onClicked() }
    }

    override fun show(container: ViewGroup, callback: ShowCallback) {
        this.callback = callback
        container.addView(
            view,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        callback.onShown()
        MainThread.postDelayed(3_000L) { callback.onClosed() }
    }

    override fun destroy() {
        (view.parent as? ViewGroup)?.removeView(view)
    }
}

private class MockNativeAd(
    context: Context,
    override val adUnitId: String,
    override val ecpm: Double,
) : NativeLoadedAd {
    override val network: AdNetwork = AdNetwork.MOCK
    override val data: NativeAdData = NativeAdData(
        headline = "AdMesh 模拟原生广告",
        body = "这是一条用于联调聚合逻辑的原生广告，不产生真实消耗。",
        callToAction = "立即查看",
        advertiser = "AdMesh",
    )

    override fun bind(container: View, callback: ShowCallback) {
        container.setOnClickListener { callback.onClicked() }
        callback.onShown()
    }

    override fun destroy() = Unit
}
