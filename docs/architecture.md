# 架构说明

```
App
 └─ RewardedAd / InterstitialAd / BannerAd / SplashAd / NativeAd
     └─ MediationEngine
         ├─ init gate
         ├─ bidding
         ├─ waterfall
         └─ AdapterRegistry
             ├─ MockNetworkAdapter
             ├─ adapter-pangle
             └─ adapter-admob
```

公开 API 只暴露广告样式对象和配置模型。每个厂商差异收敛在独立 adapter 模块内：初始化、询价、加载、展示、销毁。

`MediationEngine` 负责：

- 等待网络初始化
- 过滤未注册或未就绪的 SDK
- 并行 bidding，超时后取消
- 按 eCPM 排序
- 单层超时与失败降级
- 同一广告位并发 load 合并
- 频次控制

Mock 适配器用于本地联调和自动化验证，不产生真实广告请求。
