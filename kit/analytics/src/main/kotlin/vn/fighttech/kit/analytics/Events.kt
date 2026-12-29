package vn.fighttech.kit.analytics

import android.os.SystemClock

/**
 * Danh mục event. Mọi tên event/param đều phải lấy từ đây, đừng gõ chuỗi trần tại
 * chỗ gọi: GA4 không có schema, gõ lệch một ký tự là sinh ra một event mới trông
 * y hệt cái cũ và không ai phát hiện cho tới lúc đọc báo cáo.
 *
 * Quy ước: snake_case, tên event ≤ 40 ký tự, không dùng tiền tố `firebase_`,
 * `google_`, `ga_` (Firebase chiếm sẵn). Đặt tên theo *việc đã xảy ra*
 * (`rec_start`), không theo *màn hình* — màn hình đổi liên tục, hành vi thì không.
 */
object Ev {
    // --- Vòng đời ghi hình -------------------------------------------------
    const val REC_START = "rec_start"
    const val REC_STOP = "rec_stop"
    /** File lưu xong nhưng không có track âm thanh dù cấu hình có bật tiếng. */
    const val REC_AUDIO_EMPTY = "rec_audio_empty"
    /** Đã gọi Play In-App Review (Play tự quyết có hiện hay không). */
    const val REVIEW_REQUESTED = "review_requested"
    const val REC_PAUSE = "rec_pause"
    const val REC_RESUME = "rec_resume"
    const val REC_FAIL = "rec_fail"
    const val REC_SEGMENT = "rec_segment"
    /** Người dùng đánh dấu khoảnh khắc hay lúc quay (param: count = số marker của phiên). */
    const val REC_MARKER = "rec_marker"
    /** PlayRec PR-1: tắt/bật mic một chạm lúc quay (value = on/off; ok=false khi engine không hỗ trợ). */
    const val REC_MIC_TOGGLE = "rec_mic_toggle"
    /** PlayRec PR-6: "Lưu replay" (duration = giây đã ghi, value = cửa sổ đệm). */
    const val REC_REPLAY_SAVE = "rec_replay_save"
    /** PlayRec PR-3: bật Không làm phiền lúc bắt đầu quay (ok, reason = no_access/refused). */
    const val REC_DND = "rec_dnd"
    const val SCREENSHOT = "screenshot"
    const val CRASH_RECOVERED = "crash_recovered"
    const val PERMISSION_RESULT = "permission_result"

    // --- Overlay / lối vào -------------------------------------------------
    const val FACECAM_TOGGLE = "facecam_toggle"
    const val BRUSH_TOGGLE = "brush_toggle"
    const val BUBBLE_ACTION = "bubble_action"

    // --- Cài đặt -----------------------------------------------------------
    const val SETTING_CHANGED = "setting_changed"
    const val PROFILE_APPLIED = "profile_applied"

    // --- Thư viện + bộ công cụ media ---------------------------------------
    /** Một event chung cho mọi công cụ, phân biệt bằng param [Par.TOOL]. */
    const val TOOL_RUN = "tool_run"
    const val VIDEO_ACTION = "video_action"
    /** Nén theo dung lượng ra file vượt đích (kèm kết quả nén lại). */
    const val COMPRESS_OVERSHOOT = "compress_overshoot"
    const val COMPRESS_PREVIEW = "compress_preview"
    const val FRAME_SUGGEST = "frame_suggest"
    const val COVER_EXPORT = "cover_export"

    // --- Live / cast -------------------------------------------------------
    const val LIVE_START = "live_start"
    const val LIVE_END = "live_end"
    const val CAST_SEARCH = "cast_search"
    const val CAST_START = "cast_start"

    // --- Kiếm tiền ---------------------------------------------------------
    /** Banner Pro hiện ra. Mẫu số của phễu. */
    const val PRO_IMPRESSION = "pro_impression"
    /** Người dùng bấm nút mua. */
    const val PRO_CLICK = "pro_click"
    const val PRO_RESTORE = "pro_restore"
    /** Sheet thanh toán của Play đã mở được hay chưa (chưa phải "đã mua"). */
    const val PRO_FLOW = "pro_flow"
    /** Đã mua thật: purchase mới, chưa acknowledge. Tử số của phễu. */
    const val PRO_PURCHASE = "pro_purchase"
    const val AD_INIT = "ad_init"
    const val AD_SHOWN = "ad_shown"
    const val AD_LOAD_FAIL = "ad_load_fail"
    const val AD_CLICK = "ad_click"
    const val AD_DISMISS = "ad_dismiss"
    const val AD_CONSENT = "ad_consent"
    /**
     * Màn Premium (paywall) hiện ra — kèm [Par.SOURCE] = nơi mở
     * (settings | quota | locked:<option> | banner | result | launch | switch | ads).
     */
    const val PAYWALL_VIEW = "paywall_view"
    /** Người dùng free chạm trần lượt xuất trong ngày. */
    const val QUOTA_HIT = "quota_hit"
    /** Người dùng bấm vào một tuỳ chọn đang khoá Pro. */
    const val PRO_LOCKED = "pro_locked"
    /** Paywall đóng — [Par.REASON] = bought | restored | dismiss (✕/back/để sau) | exit_decline (từ chối offer giữ chân). */
    const val PAYWALL_CLOSE = "paywall_close"
    /** Một offer đặc biệt (exit / win-back) được bày ra — kèm [Par.OFFER]. */
    const val PRO_OFFER_VIEW = "pro_offer_view"

    // --- Onboarding --------------------------------------------------------
    const val ONBOARD_DONE = "onboard_done"
    const val ONBOARD_STEP = "onboard_step"
    const val WIZARD_DONE = "wizard_done"
    const val TRANSFER = "transfer"

    // --- Lô I: giá trị đầu tiên, quay lại, lan truyền (docs/PLAN-FEATURES-2026-10-I.md) ---
    /** Lần lưu thành công ĐẦU TIÊN của bản cài (một lần): source = sample|own|share_in|template|shortcut|widget|notification|legacy, ms, tool. */
    const val FIRST_VALUE = "first_value"
    /** Gợi ý ngữ cảnh (KitHint): app = app đích nếu là gợi ý chéo, id, action = show|apply|dismiss. */
    const val HINT = "hint"
    /** Áp một mẫu/preset: app, id, source = landing|editor|link|family. */
    const val TEMPLATE_APPLY = "template_apply"
    /** Lỗi thân thiện (KitErrors): where, cause, action = show|fix_*|retry|report (+ ok). */
    const val ERROR_HELP = "error_help"
    /** Thông báo hữu ích (KitNudge): option = loại, action = sent|open|dismiss|off|optin. */
    const val NUDGE = "nudge"

    // --- Lô J: hiệu năng & độ bền -------------------------------------------
    /** Một lần xuất đã đo (ExportPerf, lấy mẫu 10 %): tool, ok, rtf (thùng 0,25), tier, therm, perf. */
    const val EXPORT_PERF = "export_perf"
    /** Process chết lần trước (ApplicationExitInfo): reason, during = export|rec|idle, tool, value = importance. */
    const val PROC_EXIT = "proc_exit"
    /** Dọn rác lúc mở app (TempSweeper): mb, count = số file, value = số dòng pending mồ côi. */
    const val CACHE_SWEPT = "cache_swept"
    /** Wake lock của một lần xuất (WakeBudget): ms, value = phút đã dùng trong ngày. */
    const val WAKE_BUDGET = "wake_budget"
}

/** Tên param. Xem chú thích SENSITIVE_KEYS trong [Analytics] trước khi đặt tên mới. */
object Par {
    const val SOURCE = "source"          // home | bubble | shortcut | notification | magic | tile
    const val QUALITY = "quality"
    const val FPS = "fps"
    const val BITRATE = "bitrate_mbps"
    const val AUDIO = "audio"
    const val AUTO_QUALITY = "auto_quality"
    const val FACECAM = "facecam"
    const val WATERMARK = "watermark"
    const val REGION = "region"
    const val CRASH_SAFE = "crash_safe"
    const val LIVE = "live"
    const val TIME_LAPSE = "time_lapse"
    const val COUNTDOWN = "countdown_sec"
    const val ORIENTATION = "orientation"
    const val SPLIT_MIN = "split_minutes"
    const val SPLIT_MB = "split_mb"
    const val SAVE_TREE = "save_sd"
    const val DURATION = "duration_sec"
    const val SEGMENTS = "segments"
    const val INDEX = "index"
    const val TRIGGER = "trigger"         // size | time
    const val STAGE = "stage"             // start | segment | stop
    const val REASON = "reason"
    const val OK = "ok"
    const val ENABLED = "enabled"
    const val COUNT = "count"
    const val MS = "ms"
    const val TOOL = "tool"
    const val ACTION = "action"
    const val FORMAT = "format"           // banner | interstitial
    /** Tên cài đặt. KHÔNG đặt là "key" — [Analytics] sẽ che mất giá trị. */
    const val SETTING = "setting"
    const val VALUE = "value"
    const val SCREEN = "screen"
    const val STEP = "step"
    const val SIZE_KB = "size_kb"
    /** Gói Premium: monthly | yearly | lifetime. */
    const val PLAN = "plan"
    /** Id offer trên Play Console (trial3d, exit40…); không có = base plan trần. */
    const val OFFER = "offer"
    const val OPTION = "option"
    const val TAB = "tab"

    // --- Lô I ---
    /** Loại lỗi đã phân loại (KitErrors.ErrKind.code): storage | source_gone | codec | memory | hdr | input | unknown. */
    const val CAUSE = "cause"
    /** Id gợi ý / mẫu (không bao giờ là tên file). */
    const val ID = "id"
    /** App anh em liên quan (tên thương hiệu viết thường: vidmin, slicely…). */
    const val APP = "app"
    /** Nơi xảy ra (tool key, màn…). */
    const val WHERE = "where"

    // --- Lô J ---
    /**
     * Chuỗi hiệu năng gộp của một lần chạy (ExportPerf.Sample.perf), vd `hw:1|tier:M|th:0-1|rtf:1.25|fb:sw`.
     * Một param cho `tool_run` (đã sát trần 25 param).
     */
    const val PERF = "perf"
    /** Thời lượng nguồn / thời gian chạy, thùng 0,25 (> 1 = nhanh hơn thời gian thực). */
    const val RTF = "rtf"
    /** DeviceTier: L | M | H. */
    const val TIER = "tier"
    /** Mức nhiệt đầu-cuối job (KitThermal), vd `0-2`. */
    const val THERM = "therm"
    /** Đang làm gì khi process chết: export | rec | idle. */
    const val DURING = "during"
    const val MB = "mb"
}

/** Nguồn khởi động một phiên quay/chụp. */
object Src {
    const val HOME = "home"
    const val BUBBLE = "bubble"
    const val SHORTCUT = "shortcut"
    const val NOTIFICATION = "notification"
    const val MAGIC = "magic"
    const val TILE = "tile"
}

/**
 * Bọc một lần chạy tool media và bắn [Ev.TOOL_RUN] đúng một lần.
 *
 * `ok` = kết quả khác null, vì mọi tool trong `core.media` đều trả null khi hỏng
 * chứ không ném. Trường hợp ném thật vẫn được ghi (reason = tên exception) rồi
 * ném tiếp — hàm này đo, không nuốt lỗi.
 *
 * `inline` để lambda gọi được suspend function: mọi call site đều nằm trong
 * `scope.launch { }`.
 */
inline fun <T> trackTool(
    tool: String,
    vararg extra: Pair<String, Any?>,
    block: () -> T,
): T {
    val t0 = SystemClock.elapsedRealtime()
    val out = runCatching(block)
    Analytics.event(
        Ev.TOOL_RUN,
        Par.TOOL to tool,
        Par.OK to (out.isSuccess && out.getOrNull() != null),
        Par.MS to (SystemClock.elapsedRealtime() - t0).toInt(),
        Par.REASON to out.exceptionOrNull()?.let { it::class.java.simpleName },
        *extra,
    )
    out.exceptionOrNull()?.let { Analytics.error("tool.$tool", it) }
    return out.getOrThrow()
}
