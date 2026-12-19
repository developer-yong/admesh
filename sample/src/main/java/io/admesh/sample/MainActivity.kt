package io.admesh.sample

import android.os.Bundle
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import io.admesh.sdk.AdError
import io.admesh.sdk.AdFormat
import io.admesh.sdk.AdMesh
import io.admesh.sdk.AdMeshConfig
import io.admesh.sdk.AdMeshInitCallback
import io.admesh.sdk.AdNetwork
import io.admesh.sdk.AdSource
import io.admesh.sdk.Placement
import io.admesh.sdk.RewardItem
import io.admesh.sdk.ads.BannerAd
import io.admesh.sdk.ads.BannerAdListener
import io.admesh.sdk.ads.InterstitialAd
import io.admesh.sdk.ads.InterstitialAdListener
import io.admesh.sdk.ads.NativeAd
import io.admesh.sdk.ads.NativeAdListener
import io.admesh.sdk.ads.RewardedAd
import io.admesh.sdk.ads.RewardedAdListener
import io.admesh.sdk.ads.SplashAd
import io.admesh.sdk.ads.SplashAdListener

class MainActivity : AppCompatActivity() {
    private lateinit var statusText: TextView
    private lateinit var logText: TextView
    private lateinit var bannerContainer: FrameLayout
    private lateinit var splashContainer: FrameLayout
    private lateinit var nativeTitle: TextView
    private lateinit var nativeBody: TextView

    private var rewardedAd: RewardedAd? = null
    private var interstitialAd: InterstitialAd? = null
    private var bannerAd: BannerAd? = null
    private var splashAd: SplashAd? = null
    private var nativeAd: NativeAd? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        statusText = findViewById(R.id.statusText)
        logText = findViewById(R.id.logText)
        bannerContainer = findViewById(R.id.bannerContainer)
        splashContainer = findViewById(R.id.splashContainer)
        nativeTitle = findViewById(R.id.nativeTitle)
        nativeBody = findViewById(R.id.nativeBody)

        findViewById<Button>(R.id.btnInit).setOnClickListener { initSdk() }
        findViewById<Button>(R.id.btnReward).setOnClickListener { showRewarded() }
        findViewById<Button>(R.id.btnInterstitial).setOnClickListener { showInterstitial() }
        findViewById<Button>(R.id.btnBanner).setOnClickListener { showBanner() }
        findViewById<Button>(R.id.btnSplash).setOnClickListener { showSplash() }
        findViewById<Button>(R.id.btnNative).setOnClickListener { showNative() }
    }

    private fun initSdk() {
        statusText.text = "正在初始化…"
        AdMesh.init(
            application,
            AdMeshConfig(
                appId = "admesh-sample",
                debug = true,
                testMode = true,
                placements = listOf(
                    mockPlacement("reward_main", AdFormat.REWARDED),
                    mockPlacement("interstitial_main", AdFormat.INTERSTITIAL),
                    mockPlacement("banner_main", AdFormat.BANNER),
                    mockPlacement("splash_main", AdFormat.SPLASH),
                    mockPlacement("native_main", AdFormat.NATIVE),
                ),
            ),
            AdMeshInitCallback { result ->
                val ready = result.readyNetworks.joinToString { it.displayName }.ifBlank { "无" }
                val failed = result.failedNetworks.entries.joinToString { "${it.key.id}:${it.value}" }.ifBlank { "无" }
                statusText.text = "已初始化 AdMesh ${AdMesh.version}\n可用网络：$ready\n未就绪：$failed"
                log("SDK initialized, ready=${result.readyNetworks.map { it.id }}")
            },
        )
    }

    private fun mockPlacement(id: String, format: AdFormat): Placement {
        return Placement(
            id = id,
            format = format,
            sources = listOf(
                AdSource(AdNetwork.MOCK, "mock-$id", ecpm = 1.0),
            ),
        )
    }

    private fun showRewarded() {
        rewardedAd = RewardedAd("reward_main").also { ad ->
            ad.load(object : RewardedAdListener {
                override fun onAdLoaded() {
                    log("reward loaded from ${ad.networkName}")
                    ad.show(this@MainActivity)
                }

                override fun onAdFailed(error: AdError) = log("reward failed: $error")
                override fun onAdShowFailed(error: AdError) = log("reward show failed: $error")
                override fun onUserRewarded(reward: RewardItem) = log("reward granted: $reward")
                override fun onAdClosed() = log("reward closed")
            })
        }
    }

    private fun showInterstitial() {
        interstitialAd = InterstitialAd("interstitial_main").also { ad ->
            ad.load(object : InterstitialAdListener {
                override fun onAdLoaded() {
                    log("interstitial loaded from ${ad.networkName}")
                    ad.show(this@MainActivity)
                }

                override fun onAdFailed(error: AdError) = log("interstitial failed: $error")
                override fun onAdShowFailed(error: AdError) = log("interstitial show failed: $error")
                override fun onAdClosed() = log("interstitial closed")
            })
        }
    }

    private fun showBanner() {
        bannerAd = BannerAd("banner_main").also { ad ->
            ad.load(object : BannerAdListener {
                override fun onAdLoaded() {
                    log("banner loaded from ${ad.networkName}")
                    ad.show(bannerContainer)
                }

                override fun onAdFailed(error: AdError) = log("banner failed: $error")
                override fun onAdShowFailed(error: AdError) = log("banner show failed: $error")
            })
        }
    }

    private fun showSplash() {
        splashAd = SplashAd("splash_main").also { ad ->
            ad.load(object : SplashAdListener {
                override fun onAdLoaded() {
                    log("splash loaded from ${ad.networkName}")
                    ad.show(splashContainer)
                }

                override fun onAdFailed(error: AdError) = log("splash failed: $error")
                override fun onAdShowFailed(error: AdError) = log("splash show failed: $error")
                override fun onAdClosed() {
                    splashContainer.removeAllViews()
                    log("splash closed")
                }
            })
        }
    }

    private fun showNative() {
        nativeAd = NativeAd("native_main").also { ad ->
            ad.load(object : NativeAdListener {
                override fun onAdLoaded() {
                    val data = ad.data
                    nativeTitle.text = data?.headline
                    nativeBody.text = data?.body
                    ad.bind(nativeTitle)
                    log("native loaded from ${ad.networkName}")
                }

                override fun onAdFailed(error: AdError) = log("native failed: $error")
                override fun onAdShowFailed(error: AdError) = log("native show failed: $error")
            })
        }
    }

    private fun log(message: String) {
        logText.append(message + "\n")
    }
}
