package vn.fighttech.kit.ads

import android.content.Context
import android.util.Log

/**
 * J-K8 / J-R2: Unity Ads tự khởi động qua App Startup (`AdsSdkInitializer`) ở **mọi** lần mở app,
 * kể cả bản build tắt quảng cáo và người dùng Pro — trái với "người dùng Pro không chạy code SDK quảng cáo".
 *
 * Build tắt quảng cáo (cờ Gradle `adsEnabled`/`vidminAdsEnabled` = false, mặc định của 7 app kit + Vidmin)
 * gỡ initializer đó khỏi manifest (`libs/ads/startup/unity-startup-off.xml`, nối ở build.gradle.kts gốc).
 * Khi quảng cáo vẫn được bật (cờ debug "Developer → Ads"), [ensure] chạy đúng initializer đó ngay trước
 * `UnityAds.initialize` — `AppInitializer` tự bỏ qua nếu nó đã chạy lúc mở app (build bật quảng cáo).
 *
 * ⚑ Chưa gỡ cho build **bật** quảng cáo (RecGo/PlayRec): initializer đăng ký theo dõi Activity hiện tại
 * từ lúc process khởi động; chạy trễ chưa kiểm được `ad_init ok` trên máy thật → thử bằng
 * `-PunityLazyStartup=true` rồi mới bật mặc định.
 */
object UnityStartup {

    private const val TAG = "UnityStartup"
    private const val INITIALIZER = "com.unity3d.services.core.configuration.AdsSdkInitializer"

    fun ensure(context: Context) {
        runCatching {
            @Suppress("UNCHECKED_CAST")
            val cls = Class.forName(INITIALIZER) as Class<out androidx.startup.Initializer<Any>>
            androidx.startup.AppInitializer.getInstance(context.applicationContext).initializeComponent<Any>(cls)
        }.onFailure { Log.w(TAG, "unity startup initializer unavailable", it) }
    }
}
