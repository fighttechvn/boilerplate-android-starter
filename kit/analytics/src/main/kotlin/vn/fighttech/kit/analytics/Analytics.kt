package vn.fighttech.kit.analytics

import android.content.Context
import android.os.Bundle
import android.util.Log
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics

/**
 * Một cửa duy nhất cho Analytics + Crashlytics.
 *
 * Vì sao gói lại chứ không gọi thẳng SDK ở khắp nơi:
 *
 * - **Mọi event đồng thời là breadcrumb của Crashlytics.** Khi crash report rơi về,
 *   thứ cứu mạng không phải stack trace (đã bị minify) mà là 20 hành động cuối của
 *   người dùng. Ghép hai SDK ở một chỗ thì không bao giờ quên.
 * - **Chặn dữ liệu riêng tư tại nguồn.** [redact] cắt mọi thứ trông giống đường dẫn,
 *   URI, hay stream key. Data safety đã khai là không thu thập nội dung người dùng —
 *   một `liveKey` lọt vào payload là khai sai với Play, không phải lỗi nhỏ.
 * - **Ép đúng giới hạn GA4** (tên ≤ 40 ký tự, giá trị chuỗi ≤ 100). Vượt hạn mức thì
 *   Firebase im lặng vứt event, gỡ ra rất mất công.
 *
 * SDK khởi tạo lười (`FirebaseApp` do google-services provider dựng sẵn), nên gọi
 * [event] trước [init] cũng không nổ — chỉ là thiếu user property.
 */
object Analytics {

    private const val TAG = "Analytics"
    private const val MAX_NAME = 40
    private const val MAX_VALUE = 100

    @Volatile private var fa: FirebaseAnalytics? = null
    @Volatile private var crash: FirebaseCrashlytics? = null
    @Volatile private var verbose = false

    fun init(context: Context, brand: String, debug: Boolean) {
        verbose = debug
        (context.applicationContext as? android.app.Application)?.let { InAppReview.install(it) }
        // Robot (Test Lab / pre-launch): no Firebase at all, so nothing is sent from the robot's run.
        if (RobotCrashGuard.active) return
        runCatching {
            fa = FirebaseAnalytics.getInstance(context.applicationContext).apply {
                setUserProperty(Prop.BRAND, brand)
            }
            crash = FirebaseCrashlytics.getInstance().apply {
                setCustomKey(Prop.BRAND, brand)
            }
        }.onFailure { Log.w(TAG, "init failed", it) }
    }

    /**
     * For apps that log through another wrapper and never call [init] (an app with its own logging):
     * turns the SDK handles on, without touching the brand property, so [Feature] events are sent.
     */
    fun ensure(context: Context) {
        (context.applicationContext as? android.app.Application)?.let { InAppReview.install(it) }
        if (fa != null || RobotCrashGuard.active) return
        runCatching {
            fa = FirebaseAnalytics.getInstance(context.applicationContext)
            crash = FirebaseCrashlytics.getInstance()
        }.onFailure { Log.w(TAG, "ensure failed", it) }
    }

    /** User property tồn tại xuyên phiên — dùng để cắt lát báo cáo, không phải event. */
    fun setUserProperty(name: String, value: String?) {
        val v = value?.let { redact(name, it) }
        runCatching {
            fa?.setUserProperty(trim(name, MAX_NAME), v)
            crash?.setCustomKey(trim(name, MAX_NAME), v ?: "")
        }
    }

    fun setPro(pro: Boolean) = setUserProperty(Prop.IS_PRO, pro.toString())

    /**
     * Bắn một event. Param `null` bị bỏ qua để payload không lởm chởm giá trị rỗng.
     *
     * Boolean được đổi thành chuỗi "true"/"false": GA4 không có kiểu boolean, để
     * nguyên thì SDK ép thành 0/1 và báo cáo đọc như số đo, sai hoàn toàn ý nghĩa.
     */
    fun event(name: String, vararg params: Pair<String, Any?>) {
        val evt = trim(name, MAX_NAME)
        val bundle = Bundle()
        for ((rawKey, raw) in params) {
            if (raw == null) continue
            val key = trim(rawKey, MAX_NAME)
            when (raw) {
                is Boolean -> bundle.putString(key, raw.toString())
                is Int -> bundle.putLong(key, raw.toLong())
                is Long -> bundle.putLong(key, raw)
                is Float -> bundle.putDouble(key, raw.toDouble())
                is Double -> bundle.putDouble(key, raw)
                is Enum<*> -> bundle.putString(key, raw.name.lowercase())
                else -> bundle.putString(key, trim(redact(key, raw.toString()), MAX_VALUE))
            }
        }
        runCatching { fa?.logEvent(evt, bundle) }
        breadcrumb(evt + " " + bundle.keySet().joinToString(" ") { "$it=${bundle.get(it)}" })
        if (verbose) Log.d(TAG, "$evt $bundle")
    }

    /**
     * Ad revenue for one impression, as GA4's reserved `ad_impression` event (shows up in the Firebase/GA4
     * "Ad revenue" and LTV reports). Built by hand rather than through [event]: [redact] would mask
     * `ad_unit_name` / `ad_source` values, and `value` + `currency` must be a double + ISO code.
     */
    fun adImpression(
        platform: String, source: String?, format: String, unit: String, value: Double, currency: String,
        precision: String? = null,
    ) {
        val bundle = Bundle().apply {
            putString(FirebaseAnalytics.Param.AD_PLATFORM, platform)
            putString(FirebaseAnalytics.Param.AD_SOURCE, trim(source ?: "unknown", MAX_VALUE))
            putString(FirebaseAnalytics.Param.AD_FORMAT, format)
            putString(FirebaseAnalytics.Param.AD_UNIT_NAME, trim(unit, MAX_VALUE))
            putDouble(FirebaseAnalytics.Param.VALUE, value)
            putString(FirebaseAnalytics.Param.CURRENCY, currency)
            if (precision != null) putString("precision", precision)
        }
        runCatching { fa?.logEvent(FirebaseAnalytics.Event.AD_IMPRESSION, bundle) }
        breadcrumb("ad_impression $format ${source ?: "unknown"}")
        if (verbose) Log.d(TAG, "ad_impression $bundle")
    }

    /** Dòng chữ đi kèm crash report. Event tự gọi hàm này, chỉ dùng tay cho mốc lạ. */
    fun breadcrumb(message: String) {
        runCatching { crash?.log(message) }
    }

    /**
     * Ghi lại một lỗi đã bắt được (non-fatal). Dùng cho chỗ đang `runCatching{}` nuốt
     * exception: engine chết lúc start, remux hỏng, RTMP rớt — những thứ người dùng
     * thấy là "app lỗi" nhưng không hề sinh crash report.
     */
    fun error(where: String, t: Throwable) {
        runCatching {
            crash?.setCustomKey(Prop.LAST_ERROR, trim(where, MAX_NAME))
            crash?.recordException(t)
        }
        if (verbose) Log.w(TAG, "error at $where", t)
    }

    /** Khoá tuỳ biến bám theo crash report — trạng thái lúc app chết. */
    fun crashKey(key: String, value: Any?) {
        runCatching { crash?.setCustomKey(trim(key, MAX_NAME), value?.toString().orEmpty()) }
    }

    private fun trim(s: String, max: Int) = if (s.length <= max) s else s.take(max)

    /**
     * Bất cứ thứ gì có mùi nội dung người dùng đều bị thay bằng nhãn.
     *
     * Danh sách khoá nhạy cảm để chặn nhầm còn hơn sót: URL/stream key của live,
     * đường dẫn file, tên watermark do người dùng gõ. Ngoài danh sách, chuỗi nào
     * trông như URI (`scheme://`) hay đường dẫn tuyệt đối cũng bị cắt — event mới
     * thêm về sau sẽ tự động được che mà không phải nhớ sửa chỗ này.
     */
    private fun redact(key: String, value: String): String {
        val k = key.lowercase()
        val sensitive = SENSITIVE_KEYS.any { k.contains(it) }
        if (sensitive) return if (value.isBlank()) "empty" else "set"
        if (value.contains("://") || value.startsWith("/")) return "uri"
        return value
    }

    // "key" nằm trong danh sách này, nên param tên cài đặt phải là `setting`
    // chứ không phải `key` — không thì tên cài đặt bị che thành "set".
    private val SENSITIVE_KEYS = listOf(
        "url", "uri", "key", "path", "token", "name", "text", "query", "email",
    )

    /** Tên user property / custom key. Giữ ở một chỗ để không gõ lệch chính tả. */
    /**
     * BRAND / IS_PRO / QUALITY_PREF / AUDIO_PREF đi qua [setUserProperty] nên có mặt
     * ở **cả** GA4 và Crashlytics. REC_STATE và LAST_ERROR chỉ là custom key của
     * Crashlytics ([crashKey], [error]) — đổi quá nhanh để làm user property.
     */
    object Prop {
        const val BRAND = "brand"
        const val IS_PRO = "is_pro"
        const val QUALITY_PREF = "quality_pref"
        const val AUDIO_PREF = "audio_pref"
        const val REC_STATE = "rec_state"
        /** Chỗ xảy ra lỗi gần nhất (tên hàm), không phải mốc thời gian. */
        const val LAST_ERROR = "last_error"
        const val AD_CONSENT = "ad_consent"
        /** Lô I: "true" sau lần lưu thành công đầu tiên (FirstValue) — chia cohort D1/D7. */
        const val ACTIVATED = "activated"
    }
}
