# AdMesh

AdMesh 是一个 Android 聚合广告 SDK。应用只对接一套 API，由 SDK 按瀑布流和客户端竞价调度国内外主流广告网络。

当前版本提供：

- 统一初始化、隐私开关和广告位配置
- 开屏、横幅、插屏、激励视频、原生五种样式
- 瀑布流 + bidding 混合调度、超时、失败降级、频次控制
- 内置 Mock 网络，不依赖任何厂商 SDK 即可跑通示例
- 国内外主流网络适配器：按需接入对应厂商 SDK 后自动生效

## 支持的广告网络

| 网络 | 区域 | 接入方式 |
| --- | --- | --- |
| 穿山甲 / Pangle | 国内 + 海外 | 引入穿山甲 SDK |
| 优量汇 | 国内 | 引入优量汇 SDK |
| 快手联盟 | 国内 | 引入快手 SDK |
| 百度联盟 | 国内 | 引入百度 SDK |
| 华为广告 | 国内 + 海外 | 引入 HMS Ads |
| Sigmob | 国内 | 引入 Sigmob SDK |
| Google AdMob | 海外 | 引入 `adapter-admob` 与 play-services-ads |
| AppLovin | 海外 | 引入 AppLovin SDK |
| Unity Ads | 海外 | 引入 Unity Ads SDK |
| Meta Audience Network | 海外 | 引入 Meta SDK |
| ironSource | 海外 | 引入 ironSource SDK |
| Liftoff / Vungle | 海外 | 引入 Vungle SDK |
| Mintegral | 国内 + 海外 | 引入 Mintegral SDK |
| InMobi | 海外 | 引入 InMobi SDK |
| Mock | 本地联调 | SDK 内置 |

厂商 SDK 属于各广告平台，本仓库不分发这些二进制包。AdMesh 在运行时探测 classpath：SDK 存在就初始化并请求，不存在就跳过该层，继续请求下一层。

## 工程结构

```
sdk/             聚合核心、统一 API、Mock 与反射适配器
adapter-admob/   AdMob 回调桥，解决 Google 抽象回调类无法动态代理的问题
sample/          可直接运行的示例 App
```

## 快速开始

1. 用 Android Studio 打开本仓库。
2. 运行 `sample`。
3. 点击“初始化 SDK”，再分别请求激励、插屏、横幅、开屏和原生广告。

示例默认把 Mock 放在瀑布流底层。未接入厂商 SDK 时，请求会跳过穿山甲、优量汇、AdMob，最终由 Mock 填充，便于先验证业务代码。

## 接入到自己的应用

```kotlin
AdMesh.init(
    application,
    AdMeshConfig(
        appId = "your-app-id",
        debug = BuildConfig.DEBUG,
        privacy = PrivacyConfig(
            personalizedAds = true,
            gdprApplies = false,
            gdprConsent = true,
        ),
        networkAppIds = mapOf(
            AdNetwork.PANGLE to "pangle-app-id",
            AdNetwork.GDT to "gdt-app-id",
            AdNetwork.ADMOB to "admob-app-id",
        ),
        placements = listOf(
            Placement(
                id = "reward_main",
                format = AdFormat.REWARDED,
                sources = listOf(
                    AdSource(AdNetwork.ADMOB, "admob-reward-id", bidding = true),
                    AdSource(AdNetwork.PANGLE, "pangle-reward-id", ecpm = 18.0),
                    AdSource(AdNetwork.GDT, "gdt-reward-id", ecpm = 16.0),
                    AdSource(AdNetwork.KUAISHOU, "ks-reward-id", ecpm = 12.0),
                ),
            ),
        ),
    ),
)

val rewardedAd = RewardedAd("reward_main")
rewardedAd.load(object : RewardedAdListener {
    override fun onAdLoaded() {
        rewardedAd.show(activity)
    }
    override fun onAdFailed(error: AdError) = Unit
    override fun onUserRewarded(reward: RewardItem) = Unit
})
```

Gradle 依赖：

```kotlin
dependencies {
    implementation(project(":sdk"))
    // 需要 AdMob 时再加
    implementation(project(":adapter-admob"))
    implementation("com.google.android.gms:play-services-ads:23.6.0")
}
```

其他网络请按各平台文档把官方 SDK 加进应用模块。详细广告位 extras、仓库地址和注意事项见 [docs/adapters.md](docs/adapters.md)。

## 调度策略

1. 对 `bidding = true` 的广告源并行询价，超时后丢弃未返回的 bid。
2. 将有效 bid 与瀑布流按 eCPM 从高到低排序。
3. 逐层加载，单层超时或失败后自动请求下一层。
4. 全部失败时回调 `NO_FILL`。
5. 广告位可配置 `maxShowsPerHour` 做展示频控。

## 隐私

初始化前请完成用户同意采集。`PrivacyConfig` 会尽量转发给支持对应接口的厂商 SDK。正式上线前仍需按各平台和当地法规单独配置。

## 开发

```bash
./gradlew :sdk:testDebugUnitTest
./gradlew :sample:assembleDebug
```

## License

Apache License 2.0
