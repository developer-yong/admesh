# AdMesh

AdMesh 是一个 Android 聚合广告 SDK。应用只对接一套 API，由 SDK 按瀑布流和客户端竞价调度广告网络。

当前版本提供：

- 统一初始化、隐私开关和广告位配置
- 开屏、横幅、插屏、激励视频、原生五种样式
- 瀑布流 + bidding 混合调度、超时、失败降级、频次控制
- 内置 Mock 网络，不依赖任何厂商 SDK 即可跑通示例
- 独立 adapter 模块：宿主按需接入，编译期直接调用官方 API

## 工程结构

```
sdk/              聚合核心、统一 API、Mock
adapter-pangle/   穿山甲 / Pangle 正式适配器
adapter-admob/    Google AdMob 正式适配器
sample/           默认可运行的 Mock 示例
```

其他网络会按同样方式拆成独立模块。未引入的网络不会进入应用 classpath。

## 快速开始

1. 用 Android Studio 打开本仓库。
2. 运行 `sample`。
3. 点击“初始化 SDK”，等待回调后再请求激励、插屏、横幅、开屏和原生广告。

示例默认只走 Mock，用来验证聚合 API 和展示链路。

## 接入到自己的应用

先注册需要的 adapter，再初始化：

```kotlin
AdMesh.registry.register(io.admesh.sdk.mock.MockNetworkAdapter())
io.admesh.sdk.adapters.pangle.PangleAdapter.register(AdMesh.registry)
io.admesh.sdk.adapters.admob.AdMobAdapter.register(AdMesh.registry)

AdMesh.init(
    application,
    AdMeshConfig(
        appId = "your-app-id",
        debug = BuildConfig.DEBUG,
        privacy = PrivacyConfig(personalizedAds = true),
        networkAppIds = mapOf(
            AdNetwork.PANGLE to "pangle-app-id",
            AdNetwork.ADMOB to "admob-app-id",
        ),
        placements = listOf(
            Placement(
                id = "reward_main",
                format = AdFormat.REWARDED,
                sources = listOf(
                    AdSource(AdNetwork.ADMOB, "admob-reward-id", bidding = true),
                    AdSource(AdNetwork.PANGLE, "pangle-reward-id", ecpm = 18.0),
                    AdSource(AdNetwork.MOCK, "mock-reward", ecpm = 1.0),
                ),
            ),
        ),
    ),
) { result ->
    // result.readyNetworks / result.failedNetworks
}

val rewardedAd = RewardedAd("reward_main")
rewardedAd.load(object : RewardedAdListener {
    override fun onAdLoaded() {
        rewardedAd.show(activity)
    }
    override fun onAdFailed(error: AdError) = Unit
    override fun onUserRewarded(reward: RewardItem) = Unit
})
```

`AdMesh.init()` 默认会注册 Mock。厂商 adapter 需要宿主显式注册。

Gradle 依赖：

```kotlin
dependencies {
    implementation(project(":sdk"))
    implementation(project(":adapter-pangle"))
    implementation(project(":adapter-admob"))
}
```

详细广告位和测试说明见 [docs/adapters.md](docs/adapters.md)。

## 调度策略

1. 等待已注册网络初始化完成，超时后跳过未就绪网络。
2. 对 `bidding = true` 的广告源并行询价，超时后取消未完成询价。
3. 将有效 bid 与瀑布流按 eCPM 从高到低排序。
4. 逐层加载，单层超时或失败后自动请求下一层。
5. 同一广告位的并发 load 会合并为一次请求。
6. 全部失败时回调 `NO_FILL`，并带上各层失败原因。
7. 广告位可配置 `maxShowsPerHour` 做展示频控。

## 开发

```bash
./gradlew :sdk:testDebugUnitTest
./gradlew :adapter-pangle:assembleDebug :adapter-admob:assembleDebug :sample:assembleDebug
```

## License

Apache License 2.0
