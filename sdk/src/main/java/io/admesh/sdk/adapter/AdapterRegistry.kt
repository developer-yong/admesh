package io.admesh.sdk.adapter

import io.admesh.sdk.AdNetwork
import io.admesh.sdk.adapters.AdMobAdapter
import io.admesh.sdk.adapters.AppLovinAdapter
import io.admesh.sdk.adapters.BaiduAdapter
import io.admesh.sdk.adapters.GdtAdapter
import io.admesh.sdk.adapters.HuaweiAdapter
import io.admesh.sdk.adapters.InMobiAdapter
import io.admesh.sdk.adapters.IronSourceAdapter
import io.admesh.sdk.adapters.KuaishouAdapter
import io.admesh.sdk.adapters.LiftoffAdapter
import io.admesh.sdk.adapters.MetaAdapter
import io.admesh.sdk.adapters.MintegralAdapter
import io.admesh.sdk.adapters.PangleAdapter
import io.admesh.sdk.adapters.SigmobAdapter
import io.admesh.sdk.adapters.UnityAdapter
import io.admesh.sdk.mock.MockNetworkAdapter

object AdapterRegistry {
    private val adapters = linkedMapOf<AdNetwork, AdNetworkAdapter>()

    @Synchronized
    fun register(adapter: AdNetworkAdapter) {
        adapters[adapter.network] = adapter
    }

    @Synchronized
    fun get(network: AdNetwork): AdNetworkAdapter? = adapters[network]

    @Synchronized
    fun all(): List<AdNetworkAdapter> = adapters.values.toList()

    @Synchronized
    fun availableNetworks(): List<AdNetwork> =
        adapters.values.filter { it.isSdkPresent() }.map { it.network }

    @Synchronized
    fun installDefaults() {
        if (adapters.isNotEmpty()) return
        listOf(
            MockNetworkAdapter(),
            PangleAdapter(),
            GdtAdapter(),
            KuaishouAdapter(),
            BaiduAdapter(),
            HuaweiAdapter(),
            SigmobAdapter(),
            AdMobAdapter(),
            AppLovinAdapter(),
            UnityAdapter(),
            MetaAdapter(),
            IronSourceAdapter(),
            LiftoffAdapter(),
            MintegralAdapter(),
            InMobiAdapter(),
        ).forEach { register(it) }
    }
}
