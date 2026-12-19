package io.admesh.sdk.mock

import io.admesh.sdk.adapter.RewardShowCallback
import io.admesh.sdk.adapter.ShowCallback

internal object MockAdSession {
    var callback: ShowCallback? = null
    var rewardCallback: RewardShowCallback? = null

    fun clear() {
        callback = null
        rewardCallback = null
    }
}
