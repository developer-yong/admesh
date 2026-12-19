package io.admesh.sdk.adapters.pangle

import android.app.Activity
import android.content.Context
import android.view.View
import android.view.ViewGroup
import com.bytedance.sdk.openadsdk.api.PAGConstant
import com.bytedance.sdk.openadsdk.api.banner.PAGBannerAd
import com.bytedance.sdk.openadsdk.api.banner.PAGBannerAdInteractionListener
import com.bytedance.sdk.openadsdk.api.banner.PAGBannerAdLoadListener
import com.bytedance.sdk.openadsdk.api.banner.PAGBannerRequest
import com.bytedance.sdk.openadsdk.api.banner.PAGBannerSize
import com.bytedance.sdk.openadsdk.api.bidding.PAGBiddingRequest
import com.bytedance.sdk.openadsdk.api.init.BiddingTokenCallback
import com.bytedance.sdk.openadsdk.api.init.PAGConfig
import com.bytedance.sdk.openadsdk.api.init.PAGSdk
import com.bytedance.sdk.openadsdk.api.interstitial.PAGInterstitialAd
import com.bytedance.sdk.openadsdk.api.interstitial.PAGInterstitialAdInteractionListener
import com.bytedance.sdk.openadsdk.api.interstitial.PAGInterstitialAdLoadListener
import com.bytedance.sdk.openadsdk.api.interstitial.PAGInterstitialRequest
import com.bytedance.sdk.openadsdk.api.nativeAd.PAGNativeAd
import com.bytedance.sdk.openadsdk.api.nativeAd.PAGNativeAdInteractionListener
import com.bytedance.sdk.openadsdk.api.nativeAd.PAGNativeAdLoadListener
import com.bytedance.sdk.openadsdk.api.nativeAd.PAGNativeRequest
import com.bytedance.sdk.openadsdk.api.open.PAGAppOpenAd
import com.bytedance.sdk.openadsdk.api.open.PAGAppOpenAdInteractionListener
import com.bytedance.sdk.openadsdk.api.open.PAGAppOpenAdLoadListener
import com.bytedance.sdk.openadsdk.api.open.PAGAppOpenRequest
import com.bytedance.sdk.openadsdk.api.reward.PAGRewardItem
import com.bytedance.sdk.openadsdk.api.reward.PAGRewardedAd
import com.bytedance.sdk.openadsdk.api.reward.PAGRewardedAdInteractionListener
import com.bytedance.sdk.openadsdk.api.reward.PAGRewardedAdLoadListener
import com.bytedance.sdk.openadsdk.api.reward.PAGRewardedRequest
import io.admesh.sdk.AdFormat
import io.admesh.sdk.AdNetwork
import io.admesh.sdk.AdSource
import io.admesh.sdk.NativeAdData
import io.admesh.sdk.PrivacyConfig
import io.admesh.sdk.RewardItem
import io.admesh.sdk.adapter.AdapterBidCallback
import io.admesh.sdk.adapter.AdapterInitCallback
import io.admesh.sdk.adapter.AdapterLoadCallback
import io.admesh.sdk.adapter.AdapterRegistry
import io.admesh.sdk.adapter.AdNetworkAdapter
import io.admesh.sdk.adapter.BannerLoadedAd
import io.admesh.sdk.adapter.BidResult
import io.admesh.sdk.adapter.FullscreenLoadedAd
import io.admesh.sdk.adapter.NativeLoadedAd
import io.admesh.sdk.adapter.RewardShowCallback
import io.admesh.sdk.adapter.RewardedLoadedAd
import io.admesh.sdk.adapter.ShowCallback
import io.admesh.sdk.adapter.SplashLoadedAd
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

class PangleAdapter : AdNetworkAdapter {
    override val network: AdNetwork = AdNetwork.PANGLE
    private val cancelledBids = ConcurrentHashMap.newKeySet<String>()

    override fun isSdkPresent(): Boolean = true

    override fun initialize(
        context: Context,
        appId: String,
        privacy: PrivacyConfig,
        debug: Boolean,
        callback: AdapterInitCallback,
    ) {
        val config = PAGConfig.Builder()
            .appId(appId)
            .debugLog(debug)
            .setPAConsent(
                if (privacy.personalizedAds && !privacy.limitAdTracking) {
                    PAGConstant.PAGPAConsentType.PAG_PA_CONSENT_TYPE_CONSENT
                } else {
                    PAGConstant.PAGPAConsentType.PAG_PA_CONSENT_TYPE_NO_CONSENT
                },
            )
            .build()
        PAGSdk.init(context, config, object : PAGSdk.PAGInitCallback {
            override fun success() {
                callback.onInitSuccess()
            }

            override fun fail(code: Int, msg: String?) {
                callback.onInitFailed(msg ?: "Pangle init failed: $code")
            }
        })
    }

    override fun supports(format: AdFormat): Boolean = true

    override fun bid(
        context: Context,
        format: AdFormat,
        source: AdSource,
        callback: AdapterBidCallback,
    ) {
        if (!PAGSdk.isInitSuccess()) {
            callback.onBidFailed("Pangle SDK is not initialized")
            return
        }
        cancelledBids.remove(source.adUnitId)
        val finished = AtomicBoolean(false)
        val request = PAGBiddingRequest().apply { slotId = source.adUnitId }
        PAGSdk.getBiddingToken(context, request, BiddingTokenCallback { token ->
            if (!finished.compareAndSet(false, true)) return@BiddingTokenCallback
            if (cancelledBids.contains(source.adUnitId)) return@BiddingTokenCallback
            if (token.isNullOrBlank()) {
                callback.onBid(BidResult(source.ecpm))
            } else {
                callback.onBid(BidResult(source.ecpm, token))
            }
        })
    }

    override fun cancelBid(source: AdSource) {
        cancelledBids.add(source.adUnitId)
    }

    override fun load(
        context: Context,
        format: AdFormat,
        source: AdSource,
        bid: BidResult?,
        callback: AdapterLoadCallback,
    ) {
        if (!PAGSdk.isInitSuccess()) {
            callback.onFailed("Pangle SDK is not initialized")
            return
        }
        val ecpm = bid?.sourceEcpm ?: source.ecpm
        when (format) {
            AdFormat.REWARDED -> PAGRewardedAd.loadAd(
                source.adUnitId,
                PAGRewardedRequest(),
                object : PAGRewardedAdLoadListener {
                    override fun onError(code: Int, message: String?) {
                        callback.onFailed(message ?: "pangle reward error $code")
                    }

                    override fun onAdLoaded(ad: PAGRewardedAd) {
                        callback.onLoaded(PangleRewardedAd(source.adUnitId, ecpm, ad))
                    }
                },
            )
            AdFormat.INTERSTITIAL -> PAGInterstitialAd.loadAd(
                source.adUnitId,
                PAGInterstitialRequest(),
                object : PAGInterstitialAdLoadListener {
                    override fun onError(code: Int, message: String?) {
                        callback.onFailed(message ?: "pangle interstitial error $code")
                    }

                    override fun onAdLoaded(ad: PAGInterstitialAd) {
                        callback.onLoaded(PangleInterstitialAd(source.adUnitId, ecpm, ad))
                    }
                },
            )
            AdFormat.SPLASH -> PAGAppOpenAd.loadAd(
                source.adUnitId,
                PAGAppOpenRequest(),
                object : PAGAppOpenAdLoadListener {
                    override fun onError(code: Int, message: String?) {
                        callback.onFailed(message ?: "pangle splash error $code")
                    }

                    override fun onAdLoaded(ad: PAGAppOpenAd) {
                        callback.onLoaded(PangleSplashAd(source.adUnitId, ecpm, ad))
                    }
                },
            )
            AdFormat.BANNER -> PAGBannerAd.loadAd(
                source.adUnitId,
                PAGBannerRequest(PAGBannerSize.BANNER_W_320_H_50),
                object : PAGBannerAdLoadListener {
                    override fun onError(code: Int, message: String?) {
                        callback.onFailed(message ?: "pangle banner error $code")
                    }

                    override fun onAdLoaded(ad: PAGBannerAd) {
                        callback.onLoaded(PangleBannerAd(source.adUnitId, ecpm, ad))
                    }
                },
            )
            AdFormat.NATIVE -> PAGNativeAd.loadAd(
                source.adUnitId,
                PAGNativeRequest(),
                object : PAGNativeAdLoadListener {
                    override fun onError(code: Int, message: String?) {
                        callback.onFailed(message ?: "pangle native error $code")
                    }

                    override fun onAdLoaded(ad: PAGNativeAd) {
                        callback.onLoaded(PangleNativeAd(source.adUnitId, ecpm, ad))
                    }
                },
            )
        }
    }

    companion object {
        fun register(registry: AdapterRegistry) {
            registry.register(PangleAdapter())
        }
    }
}

private class PangleRewardedAd(
    override val adUnitId: String,
    override val ecpm: Double,
    private val ad: PAGRewardedAd,
) : RewardedLoadedAd {
    override val network: AdNetwork = AdNetwork.PANGLE

    override fun show(activity: Activity, callback: RewardShowCallback) {
        ad.setAdInteractionListener(object : PAGRewardedAdInteractionListener {
            override fun onAdShowed() = callback.onShown()
            override fun onAdClicked() = callback.onClicked()
            override fun onAdDismissed() = callback.onClosed()
            override fun onUserEarnedReward(item: PAGRewardItem) {
                callback.onRewarded(RewardItem(item.rewardName ?: "reward", item.rewardAmount))
            }
            override fun onUserEarnedRewardFail(code: Int, message: String?) {
                callback.onShowFailed(message ?: "pangle reward failed: $code")
            }
        })
        ad.show(activity)
    }

    override fun destroy() = Unit
}

private class PangleInterstitialAd(
    override val adUnitId: String,
    override val ecpm: Double,
    private val ad: PAGInterstitialAd,
) : FullscreenLoadedAd {
    override val network: AdNetwork = AdNetwork.PANGLE

    override fun show(activity: Activity, callback: ShowCallback) {
        ad.setAdInteractionListener(object : PAGInterstitialAdInteractionListener {
            override fun onAdShowed() = callback.onShown()
            override fun onAdClicked() = callback.onClicked()
            override fun onAdDismissed() = callback.onClosed()
        })
        ad.show(activity)
    }

    override fun destroy() = Unit
}

private class PangleSplashAd(
    override val adUnitId: String,
    override val ecpm: Double,
    private val ad: PAGAppOpenAd,
) : SplashLoadedAd {
    override val network: AdNetwork = AdNetwork.PANGLE

    override fun show(container: ViewGroup, callback: ShowCallback) {
        val activity = container.context as? Activity
        if (activity == null) {
            callback.onShowFailed("Pangle splash requires an Activity context")
            return
        }
        ad.setAdInteractionListener(object : PAGAppOpenAdInteractionListener {
            override fun onAdShowed() = callback.onShown()
            override fun onAdClicked() = callback.onClicked()
            override fun onAdDismissed() = callback.onClosed()
        })
        ad.show(activity)
    }

    override fun destroy() = Unit
}

private class PangleBannerAd(
    override val adUnitId: String,
    override val ecpm: Double,
    private val ad: PAGBannerAd,
) : BannerLoadedAd {
    override val network: AdNetwork = AdNetwork.PANGLE

    override fun attach(container: ViewGroup, callback: ShowCallback) {
        val view = ad.bannerView
        (view.parent as? ViewGroup)?.removeView(view)
        container.addView(view)
        ad.setAdInteractionListener(object : PAGBannerAdInteractionListener {
            override fun onAdShowed() = callback.onShown()
            override fun onAdClicked() = callback.onClicked()
            override fun onAdDismissed() = callback.onClosed()
        })
    }

    override fun destroy() {
        ad.destroy()
    }
}

private class PangleNativeAd(
    override val adUnitId: String,
    override val ecpm: Double,
    private val ad: PAGNativeAd,
) : NativeLoadedAd {
    override val network: AdNetwork = AdNetwork.PANGLE
    override val data: NativeAdData = NativeAdData(
        headline = ad.nativeAdData?.title.orEmpty(),
        body = ad.nativeAdData?.description.orEmpty(),
        callToAction = ad.nativeAdData?.buttonText ?: "Learn more",
    )

    override fun bind(container: View, callback: ShowCallback) {
        val group = container as? ViewGroup
        if (group != null) {
            ad.registerViewForInteraction(
                group,
                listOf(container),
                emptyList(),
                container,
                object : PAGNativeAdInteractionListener {
                    override fun onAdShowed() = callback.onShown()
                    override fun onAdClicked() = callback.onClicked()
                    override fun onAdDismissed() = callback.onClosed()
                },
            )
        } else {
            container.setOnClickListener { callback.onClicked() }
            callback.onShown()
        }
    }

    override fun destroy() = Unit
}
