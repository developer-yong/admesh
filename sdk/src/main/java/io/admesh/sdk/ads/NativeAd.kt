package io.admesh.sdk.ads

import android.view.View
import io.admesh.sdk.AdError
import io.admesh.sdk.AdFormat
import io.admesh.sdk.AdMesh
import io.admesh.sdk.NativeAdData
import io.admesh.sdk.adapter.NativeLoadedAd
import io.admesh.sdk.adapter.ShowCallback
import io.admesh.sdk.internal.MainThread
import io.admesh.sdk.mediation.errorOrNull

class NativeAd(private val placementId: String) {
    private var loaded: NativeLoadedAd? = null
    private var listener: NativeAdListener? = null

    val isReady: Boolean
        get() = loaded != null

    val data: NativeAdData?
        get() = loaded?.data

    val networkName: String?
        get() = loaded?.network?.displayName

    fun load(listener: NativeAdListener) {
        this.listener = listener
        if (!AdMesh.isInitialized) {
            listener.onAdFailed(AdError.notInitialized())
            return
        }
        destroy()
        AdMesh.engine.load(placementId, AdFormat.NATIVE) { result ->
            val ad = result.getOrNull() as? NativeLoadedAd
            if (ad != null) {
                loaded = ad
                listener.onAdLoaded()
            } else {
                listener.onAdFailed(result.errorOrNull() ?: AdError.noFill("unexpected ad type"))
            }
        }
    }

    fun bind(container: View) {
        val ad = loaded
        val current = listener
        if (ad == null) {
            current?.onAdShowFailed(AdError.notReady())
            return
        }
        ad.bind(container, object : ShowCallback {
            override fun onShown() {
                AdMesh.placement(placementId)?.let { AdMesh.engine.recordShow(it) }
                MainThread.post { current?.onAdShown() }
            }

            override fun onClicked() {
                MainThread.post { current?.onAdClicked() }
            }

            override fun onClosed() {
                MainThread.post { current?.onAdClosed() }
            }

            override fun onShowFailed(message: String) {
                MainThread.post { current?.onAdShowFailed(AdError(AdError.SHOW_FAILED, message, ad.network)) }
            }
        })
    }

    fun destroy() {
        loaded?.destroy()
        loaded = null
    }
}
