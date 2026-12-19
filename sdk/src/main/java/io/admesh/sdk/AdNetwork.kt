package io.admesh.sdk

/**
 * Supported mediation networks.
 *
 * [region] is informational: CN networks are commonly used in mainland China,
 * GLOBAL networks are commonly used overseas. Several vendors operate in both.
 */
enum class AdNetwork(
    val id: String,
    val displayName: String,
    val region: NetworkRegion,
) {
    MOCK("mock", "AdMesh Mock", NetworkRegion.BOTH),

    PANGLE("pangle", "穿山甲 / Pangle", NetworkRegion.BOTH),
    GDT("gdt", "优量汇", NetworkRegion.CN),
    KUAISHOU("kuaishou", "快手联盟", NetworkRegion.CN),
    BAIDU("baidu", "百度联盟", NetworkRegion.CN),
    HUAWEI("huawei", "华为广告", NetworkRegion.BOTH),
    SIGMOB("sigmob", "Sigmob", NetworkRegion.CN),

    ADMOB("admob", "Google AdMob", NetworkRegion.GLOBAL),
    APPLOVIN("applovin", "AppLovin", NetworkRegion.GLOBAL),
    UNITY("unity", "Unity Ads", NetworkRegion.GLOBAL),
    META("meta", "Meta Audience Network", NetworkRegion.GLOBAL),
    IRONSOURCE("ironsource", "ironSource", NetworkRegion.GLOBAL),
    LIFTOFF("liftoff", "Liftoff / Vungle", NetworkRegion.GLOBAL),
    MINTEGRAL("mintegral", "Mintegral", NetworkRegion.BOTH),
    INMOBI("inmobi", "InMobi", NetworkRegion.GLOBAL);

    companion object {
        fun fromId(id: String): AdNetwork? =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) }
    }
}

enum class NetworkRegion {
    CN,
    GLOBAL,
    BOTH,
}
