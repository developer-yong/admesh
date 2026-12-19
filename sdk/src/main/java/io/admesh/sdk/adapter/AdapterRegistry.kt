package io.admesh.sdk.adapter

import io.admesh.sdk.AdNetwork
import io.admesh.sdk.mock.MockNetworkAdapter

class AdapterRegistry {
    private val adapters = linkedMapOf<AdNetwork, AdNetworkAdapter>()

    @Synchronized
    fun register(adapter: AdNetworkAdapter) {
        adapters[adapter.network] = adapter
    }

    @Synchronized
    fun unregister(network: AdNetwork) {
        adapters.remove(network)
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
        if (get(AdNetwork.MOCK) == null) {
            register(MockNetworkAdapter())
        }
    }

    @Synchronized
    fun clear() {
        adapters.clear()
    }
}
