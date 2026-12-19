package io.admesh.sdk

import android.app.Application
import android.content.Context
import io.admesh.sdk.adapter.AdapterRegistry
import io.admesh.sdk.internal.AdMeshLog
import io.admesh.sdk.internal.FrequencyCapper
import io.admesh.sdk.mediation.MediationEngine

object AdMesh {
    @Volatile
    private var initialized = false

    internal lateinit var appContext: Context
        private set

    internal lateinit var config: AdMeshConfig
        private set

    internal lateinit var engine: MediationEngine
        private set

    internal val frequencyCapper = FrequencyCapper()

    val isInitialized: Boolean
        get() = initialized

    val version: String
        get() = BuildConfig.SDK_VERSION

    @Synchronized
    fun init(context: Context, config: AdMeshConfig) {
        if (initialized) {
            AdMeshLog.w("AdMesh already initialized")
            return
        }
        this.appContext = context.applicationContext
        this.config = config
        AdMeshLog.debug = config.debug
        AdapterRegistry.installDefaults()
        engine = MediationEngine(appContext, config, AdapterRegistry, frequencyCapper)
        engine.initializeNetworks()
        initialized = true
        AdMeshLog.i("AdMesh $version initialized, networks=${AdapterRegistry.availableNetworks()}")
    }

    fun init(application: Application, config: AdMeshConfig) {
        init(application as Context, config)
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

    internal fun ensureInitialized() {
        check(initialized) { "AdMesh.init() must be called first" }
    }
}
