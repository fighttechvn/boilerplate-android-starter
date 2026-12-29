package vn.fighttech.kit.ads

import android.content.Context
import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/**
 * Remote ad switches from your own server (`GET <endpoint>?package=<applicationId>`, answering
 * `{"flags": {"ads_enabled": true, …}}`; the keys are in [parse]): flip AdMob / Unity / all ads for one app
 * without shipping a build. With no [endpoint] set nothing is fetched and every app runs on the defaults.
 *
 *  - [ads]   off = no ad SDK is initialised at all;
 *  - [admob] on = AdMob first, off = Unity only;
 *  - [unity] on = Unity may fill (the fallback when AdMob has no fill, or the only
 *    network when [admob] is off);
 *  - [unityFirst] only reorders the two: on = Unity is asked first and AdMob picks up
 *    the no-fill. It never turns a network on, so [admob] / [unity] still decide who
 *    may serve at all.
 *
 * The defaults below are what an app does when the endpoint has never answered, and match
 * the server's own defaults: AdMob first, Unity as the fallback. The last good answer is cached, so an outage replays that answer
 * rather than the defaults. A fetch never throws and never blocks the UI thread.
 */
data class AdFlags(
    val ads: Boolean = true,
    val admob: Boolean = true,
    val unity: Boolean = true,
    val unityFirst: Boolean = false,
    /**
     * M-K1: quảng cáo thưởng ("xem 1 quảng cáo để dùng 1 lần"). null = server không nói gì → theo cờ build
     * (`rewardedEnabled`, mặc định TẮT); true/false = server bật/tắt bất kể build. Xem [AdNetworkPolicy.rewardedOn].
     */
    val rewarded: Boolean? = null,
    /** `interstitial_enabled`: off = không tải, không hiện interstitial (banner / rewarded vẫn chạy). */
    val interstitial: Boolean = true,
    /** `banner_enabled`: off = không dựng, không request banner nào. */
    val banner: Boolean = true,
    /** `admob_banner_enabled`: banner được hỏi AdMob trước (cần cả [admob]); off = chỉ Unity. */
    val admobBanner: Boolean = true,
    /** `app_open_enabled`: off = no AdMob app-open ad when the app comes back to the foreground. */
    val appOpen: Boolean = true,
) {
    companion object {
        private const val TAG = "AdFlags"
        /** Where the flags are read from. Set it once in Application.onCreate, before any ad call; "" = no server. */
        @Volatile
        var endpoint: String = ""
        private const val PREFS = "ad_flags"
        private const val KEY_JSON = "json"
        private const val TIMEOUT_MS = 3_000

        /** Built-in answer for "never heard from the server". */
        val DEFAULT = AdFlags()

        /** What this process already resolved; see [resolve]. */
        @Volatile
        private var memo: AdFlags? = null

        /** Lần trả lời gần nhất trong process này (null = chưa resolve) — cho UI đọc đồng bộ. */
        fun current(): AdFlags? = memo

        /**
         * Resolves the flags off the main thread — fresh from the server, else the cached
         * answer, else [DEFAULT] — then calls [onResult] (on that worker thread, once).
         *
         * The answer is remembered for the life of the process, so the launch sequence can
         * ask twice — once to decide whether to ask for consent at all ([AdsConsentGate]),
         * once to pick the networks ([AdsController]) — on one round trip. A memoised answer
         * is handed back on the calling thread, which is why [onResult] must not block.
         */
        fun resolve(context: Context, onResult: (AdFlags) -> Unit) {
            memo?.let { onResult(it); return }
            val app = context.applicationContext
            thread(name = "ad-flags", isDaemon = true) {
                val fetched = (if (endpoint.isEmpty()) null else runCatching { fetch(app) }
                    .onFailure { Log.w(TAG, "flags fetch failed: ${it.message}") }
                    .getOrNull())
                    ?: cached(app)
                    ?: DEFAULT
                val flags = qaOverride(app, fetched)
                // QA phones get test ads / Unity test mode; must run before either SDK starts (blocking IPC, so here).
                runCatching { QaDevices.check(app) }
                memo = flags
                Log.i(TAG, "ad flags: $flags")
                onResult(flags)
            }
        }

        private fun fetch(context: Context): AdFlags {
            val url = URL("$endpoint?package=${context.packageName}")
            val conn = url.openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = TIMEOUT_MS
                conn.readTimeout = TIMEOUT_MS
                conn.setRequestProperty("Accept", "application/json")
                check(conn.responseCode == 200) { "http ${conn.responseCode}" }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val flags = parse(body) ?: error("bad body")
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putString(KEY_JSON, body).apply()
                return flags
            } finally {
                conn.disconnect()
            }
        }

        /**
         * Debuggable builds only: `adb shell setprop debug.kit.ads admob` turns AdMob (and
         * app-open) on whatever the server says, so a QA phone can see Google's test ads before the
         * production flag is flipped. Release builds never read the property.
         */
        private fun qaOverride(context: Context, flags: AdFlags): AdFlags {
            if (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE == 0) return flags
            val prop = runCatching {
                Runtime.getRuntime().exec(arrayOf("getprop", "debug.kit.ads")).inputStream.bufferedReader().use { it.readText().trim() }
            }.getOrDefault("")
            if (prop != "admob") return flags
            Log.w(TAG, "QA override debug.kit.ads=admob: AdMob + app-open on")
            return flags.copy(ads = true, admob = true, appOpen = true)
        }

        private fun cached(context: Context): AdFlags? =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_JSON, null)?.let(::parse)

        /** A flag missing from the answer keeps its built-in default. */
        internal fun parse(body: String): AdFlags? = runCatching {
            val f = JSONObject(body).getJSONObject("flags")
            AdFlags(
                ads = f.optBoolean("ads_enabled", DEFAULT.ads),
                admob = f.optBoolean("admob_enabled", DEFAULT.admob),
                unity = f.optBoolean("unity_enabled", DEFAULT.unity),
                unityFirst = f.optBoolean("unity_first", DEFAULT.unityFirst),
                // Chỉ nhận đúng kiểu boolean — sai kiểu/thiếu = không ghi đè cờ build.
                rewarded = f.opt("rewarded_enabled") as? Boolean,
                interstitial = f.optBoolean("interstitial_enabled", DEFAULT.interstitial),
                banner = f.optBoolean("banner_enabled", DEFAULT.banner),
                admobBanner = f.optBoolean("admob_banner_enabled", DEFAULT.admobBanner),
                appOpen = f.optBoolean("app_open_enabled", DEFAULT.appOpen),
            )
        }.getOrNull()
    }
}
