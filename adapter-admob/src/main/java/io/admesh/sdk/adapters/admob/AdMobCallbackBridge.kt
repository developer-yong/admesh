package io.admesh.sdk.adapters.admob

import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.appopen.AppOpenAd
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import io.admesh.sdk.adapter.AdapterLoadCallback
import io.admesh.sdk.adapter.LoadedAd

object AdMobCallbackBridge {
    @JvmStatic
    fun create(
        className: String,
        callback: AdapterLoadCallback,
        wrap: ((Any) -> LoadedAd)?,
    ): Any? {
        return when {
            className.contains("RewardedAdLoadCallback") -> object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    callback.onLoaded(wrap?.invoke(ad) ?: return callback.onFailed("AdMob reward wrap missing"))
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    callback.onFailed(error.message)
                }
            }
            className.contains("InterstitialAdLoadCallback") -> object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    callback.onLoaded(wrap?.invoke(ad) ?: return callback.onFailed("AdMob interstitial wrap missing"))
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    callback.onFailed(error.message)
                }
            }
            className.contains("AppOpenAdLoadCallback") -> object : AppOpenAd.AppOpenAdLoadCallback() {
                override fun onAdLoaded(ad: AppOpenAd) {
                    callback.onLoaded(wrap?.invoke(ad) ?: return callback.onFailed("AdMob splash wrap missing"))
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    callback.onFailed(error.message)
                }
            }
            className.contains("AdListener") -> object : AdListener() {
                override fun onAdLoaded() {
                    val ad = wrap?.invoke(Unit)
                    if (ad != null) callback.onLoaded(ad) else callback.onFailed("AdMob banner wrap missing")
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    callback.onFailed(error.message)
                }
            }
            else -> null
        }
    }
}
