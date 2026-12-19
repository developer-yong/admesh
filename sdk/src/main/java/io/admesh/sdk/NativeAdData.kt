package io.admesh.sdk

import android.view.View

data class NativeAdData(
    val headline: String,
    val body: String,
    val callToAction: String,
    val advertiser: String? = null,
    val mediaView: View? = null,
    val iconView: View? = null,
)
