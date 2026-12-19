-keep class io.admesh.sdk.** { *; }
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Optional vendor SDKs discovered at runtime
-dontwarn com.bytedance.sdk.openadsdk.**
-dontwarn com.qq.e.**
-dontwarn com.kwad.**
-dontwarn com.baidu.mobads.**
-dontwarn com.huawei.hms.ads.**
-dontwarn com.sigmob.**
-dontwarn com.google.android.gms.ads.**
-dontwarn com.applovin.**
-dontwarn com.unity3d.ads.**
-dontwarn com.facebook.ads.**
-dontwarn com.ironsource.**
-dontwarn com.vungle.**
-dontwarn com.mbridge.**
-dontwarn com.inmobi.**
