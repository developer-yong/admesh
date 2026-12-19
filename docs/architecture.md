# 架构说明

```
App
 └─ RewardedAd / InterstitialAd / BannerAd / SplashAd / NativeAd
     └─ MediationEngine
         ├─ bidding
         ├─ waterfall
         └─ AdapterRegistry
             ├─ MockNetworkAdapter
             ├─ PangleAdapter / GdtAdapter / KuaishouAdapter / ...
             └─ AdMobAdapter + adapter-admob bridge
```

公开 API 只暴露广告样式对象和配置模型。每个厂商差异收敛在 Adapter 内：初始化、询价、加载、展示、销毁。

`MediationEngine` 负责：

- 过滤当前设备上不存在的 SDK
- 并行 bidding
- 按 eCPM 排序
- 单层超时与失败降级
- 频次控制

Mock 适配器用于本地联调和自动化验证，不产生真实广告请求。
