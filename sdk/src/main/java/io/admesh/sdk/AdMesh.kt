package io.admesh.sdk

import android.app.Application
import android.content.Context
import io.admesh.sdk.adapter.AdapterRegistry
import io.admesh.sdk.internal.AdMeshLog
import io.admesh.sdk.internal.FrequencyCapper
import io.admesh.sdk.internal.MainThread
import io.admesh.sdk.mediation.MediationEngine

object AdMesh {
    @Volatile
    private var initialized = false

    @Volatile
    private var initializing = false

    internal lateinit var appContext: Context
        private set

    internal lateinit var config: AdMeshConfig
        private set

    internal lateinit var engine: MediationEngine
        private set

    val registry = AdapterRegistry()

    internal val frequencyCapper = FrequencyCapper()

    val isInitialized: Boolean
        get() = initialized

    val version: String
        get() = BuildConfig.SDK_VERSION

    @Synchronized
    fun init(
        context: Context,
        config: AdMeshConfig,
        callback: AdMeshInitCallback? = null,
    ) {
        if (initialized || initializing) {
            AdMeshLog.w("AdMesh already initialized")
            if (initialized) {
                callback?.let { cb ->
                    MainThread.post { cb.onInitialized(engine.currentInitResult()) }
                }
            }
            return
        }
        initializing = true
        this.appContext = context.applicationContext
        this.config = config
        AdMeshLog.debug = config.debug
        registry.installDefaults()
        engine = MediationEngine(appContext, config, registry, frequencyCapper)
        engine.initializeNetworks { result ->
            initialized = true
            initializing = false
            AdMeshLog.i("AdMesh $version initialized, networks=${result.readyNetworks}")
            callback?.onInitialized(result)
        }
    }

    fun init(application: Application, config: AdMeshConfig, callback: AdMeshInitCallback? = null) {
        init(application as Context, config, callback)
    }

    fun init(context: Context, config: AdMeshConfig) {
        init(context, config, null)
    }

    fun init(application: Application, config: AdMeshConfig) {
        init(application as Context, config, null)
    }

    fun updatePrivacy(privacy: PrivacyConfig) {
        ensureInitialized()
        config = config.copy(privacy = privacy)
        engine.updatePrivacy(privacy)
    }

    fun placement(id: String): Placement? = if (initialized) {
        config.placements.firstOrNull { it.id == id }
    } else {
        null
    }

    fun networkState(network: AdNetwork): NetworkInitState =
        if (initialized || initializing) engine.networkState(network) else NetworkInitState.MISSING

    internal fun ensureInitialized() {
        check(initialized) { "AdMesh.init() must be called first" }
    }
}
