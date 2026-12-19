# 广告网络接入说明

AdMesh 核心库不打包第三方广告 SDK。请按需依赖对应 adapter 模块，并在 `AdMesh.init()` 之前显式注册。

## Mock

- 内置在 `:sdk`
- `AdMesh.init()` 会自动注册
- 支持全部五种广告样式，用于本地联调

## 穿山甲 / Pangle

模块：`:adapter-pangle`

```kotlin
PangleAdapter.register(AdMesh.registry)
```

- SDK：`com.pangle.global:pag-sdk:8.5.0.3`
- 仓库：`https://artifact.bytedance.com/repository/pangle/`
- `networkAppIds[AdNetwork.PANGLE]` 填 Pangle AppId
- `AdSource.adUnitId` 填广告位 ID
- 支持激励、插屏、开屏、横幅、原生
- bidding 会读取 `PAGSdk.getBiddingToken()`

国内穿山甲与海外 Pangle SDK 不能混用。当前模块对接海外 Pangle PAG API。国内 CSJ AAR 需要单独模块。

## Google AdMob

模块：`:adapter-admob`

```kotlin
AdMobAdapter.register(AdMesh.registry)
```

- SDK：`com.google.android.gms:play-services-ads:23.6.0`
- 在 `AndroidManifest.xml` 中配置 AdMob App ID
- 支持激励、插屏、开屏、横幅、原生

## 后续网络

优量汇、快手、百度、华为、Sigmob、AppLovin、Unity、Meta、ironSource、Liftoff、Mintegral、InMobi 将按独立模块继续接入。在对应模块完成前，请不要把这些网络写进生产广告位。

## 自定义网络

实现 `AdNetworkAdapter` 后调用：

```kotlin
AdMesh.registry.register(MyNetworkAdapter())
```

必须在 `AdMesh.init()` 之前注册。
