package io.admesh.sdk.ads

import android.app.Activity
import io.admesh.sdk.AdError
import io.admesh.sdk.AdFormat
import io.admesh.sdk.AdMesh
import io.admesh.sdk.adapter.FullscreenLoadedAd
import io.admesh.sdk.adapter.ShowCallback
import io.admesh.sdk.internal.MainThread
import io.admesh.sdk.mediation.errorOrNull

class InterstitialAd(private val placementId: String) {
    private var loaded: FullscreenLoadedAd? = null
    private var listener: InterstitialAdListener? = null

    val isReady: Boolean
        get() = loaded != null

    val networkName: String?
        get() = loaded?.network?.displayName

    fun load(listener: InterstitialAdListener) {
        this.listener = listener
        if (!AdMesh.isInitialized) {
            listener.onAdFailed(AdError.notInitialized())
            return
        }
        destroy()
        AdMesh.engine.load(placementId, AdFormat.INTERSTITIAL) { result ->
            val ad = result.getOrNull() as? FullscreenLoadedAd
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
        val placement = AdMesh.placement(placementId)
        ad.show(activity, object : ShowCallback {
            override fun onShown() {
                placement?.let { AdMesh.engine.recordShow(it) }
                MainThread.post { current.onAdShown() }
            }

            override fun onClicked() {
                MainThread.post { current.onAdClicked() }
            }

            override fun onClosed() {
                MainThread.post { current.onAdClosed() }
                destroy()
            }

            override fun onShowFailed(message: String) {
                MainThread.post { current.onAdShowFailed(AdError(AdError.SHOW_FAILED, message, ad.network)) }
            }
        })
    }

    fun destroy() {
        loaded?.destroy()
        loaded = null
    }
}
