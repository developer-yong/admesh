# 广告网络接入说明

AdMesh 不打包第三方广告 SDK。请在应用模块中按需加入官方依赖，并保证版本与当前适配器探测的类名兼容。厂商大版本升级后，如果包名或回调接口变化，需要同步更新对应 Adapter。

## 国内

### 穿山甲 / Pangle

- 探测类：`com.bytedance.sdk.openadsdk.TTAdSdk`
- Maven：`https://artifact.bytedance.com/repository/pangle/`
- `networkAppIds[AdNetwork.PANGLE]` 填穿山甲 AppId
- `AdSource.adUnitId` 填代码位 ID

### 优量汇

- 探测类：`com.qq.e.comm.managers.GDTAdSdk`
- `networkAppIds[AdNetwork.GDT]` 填媒体 ID
- `AdSource.adUnitId` 填广告位 ID

### 快手联盟

- 探测类：`com.kwad.sdk.api.KsAdSDK`
- `AdSource.adUnitId` 填数字 posId
- 当前适配器不映射横幅

### 百度联盟

- 探测类：`com.baidu.mobads.sdk.api.BDAdConfig`
- `networkAppIds[AdNetwork.BAIDU]` 填 appsid
- 当前适配器不映射横幅

### 华为广告

- 探测类：`com.huawei.hms.ads.HwAds`
- 依赖 HMS Ads SDK
- 测试阶段可使用华为官方测试广告位

### Sigmob

- 探测类：`com.sigmob.windad.WindAds`
- 支持激励、插屏、开屏

## 海外

### Google AdMob

AdMob 的加载回调是抽象类，不能只靠动态代理。请同时依赖：

```kotlin
implementation(project(":adapter-admob"))
implementation("com.google.android.gms:play-services-ads:23.6.0")
```

并在 `AndroidManifest.xml` 中配置 AdMob App ID。

### AppLovin

- 探测类：`com.applovin.sdk.AppLovinSdk`
- 当前映射激励、插屏、横幅

### Unity Ads

- 探测类：`com.unity3d.ads.UnityAds`
- `networkAppIds[AdNetwork.UNITY]` 填 Game ID
- `AdSource.adUnitId` 填 Placement ID

### Meta Audience Network

- 探测类：`com.facebook.ads.AudienceNetworkAds`

### ironSource

- 探测类：`com.ironsource.mediationsdk.IronSource`
- `networkAppIds[AdNetwork.IRONSOURCE]` 填 App Key

### Liftoff / Vungle

- 探测类：`com.vungle.ads.VungleAds`

### Mintegral

- 探测类：`com.mbridge.msdk.out.MBridgeSDKFactory`
- 可用 `AdSource.extras["placementId"]` 与 `extras["unitId"]`

### InMobi

- 探测类：`com.inmobi.sdk.InMobiSdk`
- `AdSource.adUnitId` 必须是数字 Placement ID

## 自定义网络

实现 `AdNetworkAdapter` 后调用：

```kotlin
AdapterRegistry.register(MyNetworkAdapter())
```

建议在 `AdMesh.init()` 之前注册。
