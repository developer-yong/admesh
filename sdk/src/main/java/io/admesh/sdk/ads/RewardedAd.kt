package io.admesh.sdk.ads

import android.app.Activity
import io.admesh.sdk.AdError
import io.admesh.sdk.AdFormat
import io.admesh.sdk.AdMesh
import io.admesh.sdk.adapter.RewardShowCallback
import io.admesh.sdk.adapter.RewardedLoadedAd
import io.admesh.sdk.internal.MainThread
import io.admesh.sdk.mediation.errorOrNull

class RewardedAd(private val placementId: String) {
    private var loaded: RewardedLoadedAd? = null
    private var listener: RewardedAdListener? = null
    private var loading = false
    private var showing = false

    val isReady: Boolean
        get() = loaded != null && !showing

    val networkName: String?
        get() = loaded?.network?.displayName

    fun load(listener: RewardedAdListener) {
        this.listener = listener
        if (!AdMesh.isInitialized) {
            listener.onAdFailed(AdError.notInitialized())
            return
        }
        if (loading) return
        loading = true
        destroyLoaded()
        AdMesh.engine.load(placementId, AdFormat.REWARDED) { result ->
            loading = false
            val ad = result.getOrNull() as? RewardedLoadedAd
            if (ad != null) {
                loaded = ad
                listener.onAdLoaded()
            } else {
                listener.onAdFailed(result.errorOrNull() ?: AdError.noFill("unexpected ad type"))
            }
        }
    }

    fun show(activity: Activity) {
        val ad = loaded
        val current = listener
        if (ad == null || current == null) {
            current?.onAdShowFailed(AdError.notReady())
            return
        }
        if (showing) {
            current.onAdShowFailed(AdError.alreadyShowing())
            return
        }
        val placement = AdMesh.placement(placementId)
        if (placement != null && !AdMesh.engine.canShow(placement)) {
            current.onAdShowFailed(AdError(AdError.FREQUENCY_CAPPED, "Placement $placementId is frequency capped"))
            return
        }
        showing = true
        ad.show(activity, object : RewardShowCallback {
            override fun onShown() {
                placement?.let { AdMesh.engine.recordShow(it) }
                MainThread.post { current.onAdShown() }
            }

            override fun onClicked() {
                MainThread.post { current.onAdClicked() }
            }

            override fun onClosed() {
                showing = false
                MainThread.post { current.onAdClosed() }
                destroy()
            }

            override fun onShowFailed(message: String) {
                showing = false
                MainThread.post { current.onAdShowFailed(AdError(AdError.SHOW_FAILED, message, ad.network)) }
            }

            override fun onRewarded(reward: io.admesh.sdk.RewardItem) {
                MainThread.post { current.onUserRewarded(reward) }
            }
        })
    }

    fun destroy() {
        destroyLoaded()
        showing = false
        loading = false
    }

    private fun destroyLoaded() {
        loaded?.destroy()
        loaded = null
    }
}
