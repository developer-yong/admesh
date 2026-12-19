package io.admesh.sdk.mock

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.os.CountDownTimer
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import io.admesh.sdk.RewardItem

class MockAdActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val format = intent.getStringExtra(EXTRA_FORMAT) ?: "INTERSTITIAL"
        val network = intent.getStringExtra(EXTRA_NETWORK) ?: "mock"
        val rewarded = format == "REWARDED"

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#111827"))
            setPadding(48, 48, 48, 48)
        }
        val title = TextView(this).apply {
            text = "AdMesh Mock Ad"
            setTextColor(Color.WHITE)
            textSize = 24f
            gravity = Gravity.CENTER
        }
        val subtitle = TextView(this).apply {
            text = "$network · $format"
            setTextColor(Color.parseColor("#D1D5DB"))
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(0, 16, 0, 32)
        }
        val countdown = TextView(this).apply {
            setTextColor(Color.parseColor("#93C5FD"))
            textSize = 14f
            gravity = Gravity.CENTER
        }
        val close = Button(this).apply {
            text = if (rewarded) "观看中…" else "关闭广告"
            isEnabled = !rewarded
        }
        root.addView(title)
        root.addView(subtitle)
        root.addView(countdown)
        root.addView(close)
        setContentView(root)

        MockAdSession.callback?.onShown()

        close.setOnClickListener {
            if (rewarded) {
                MockAdSession.rewardCallback?.onRewarded(RewardItem("coin", 1))
            }
            MockAdSession.callback?.onClosed()
            MockAdSession.clear()
            finish()
        }

        if (rewarded) {
            object : CountDownTimer(3_000L, 1_000L) {
                override fun onTick(millisUntilFinished: Long) {
                    countdown.text = "奖励将在 ${millisUntilFinished / 1000 + 1}s 后发放"
                }

                override fun onFinish() {
                    countdown.text = "已获得奖励，可以关闭"
                    close.isEnabled = true
                    close.text = "领取并关闭"
                }
            }.start()
        } else {
            countdown.text = "这是一条用于联调的模拟广告"
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        MockAdSession.callback?.onClosed()
        MockAdSession.clear()
        super.onBackPressed()
    }

    companion object {
        const val EXTRA_FORMAT = "format"
        const val EXTRA_NETWORK = "network"
    }
}
