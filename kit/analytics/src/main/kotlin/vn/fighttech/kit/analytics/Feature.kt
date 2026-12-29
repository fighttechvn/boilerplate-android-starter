package vn.fighttech.kit.analytics

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock

/**
 * Usage and outcome of an app's features, for GA4 reports on what is used and how well it works.
 *
 * Every call logs one `feature_use` event (or `feature_error`), so a single GA4 exploration with the
 * custom dimensions `feature` and `result` shows usage, success rate and failure points per feature:
 * - `feature`: what was used (snake_case, e.g. `theme_apply`, `widget_pin`, `mood_log`).
 * - `result`: `success`, `fail` or `cancel`.
 * - `source`: where the user started it (screen or entry point), optional.
 * - `use_count`: this feature's lifetime successes on this device (1 = first use, activation).
 * - `streak`: core-feature successes in a row (what the in-app review waits for).
 * - `duration_ms`: time from [start] to the outcome, when the caller timed it.
 * - `stage` / `error`: for failures, the step that failed and the exception class.
 *
 * Failures also go to Crashlytics as non-fatals (with `feature` / `stage` custom keys) when there is
 * an exception, so the error cases have a stack trace next to the GA4 rate.
 *
 * [core] marks the app's main job (applying a theme, pinning a widget, logging a mood). A run of
 * core successes may open the Play in-app review ([InAppReview]); a core failure resets the run.
 */
object Feature {
    const val EV_USE = "feature_use"
    const val EV_ERROR = "feature_error"
    private const val PREFS = "kit_feature"

    private val started = HashMap<String, Long>()

    /** Starts the clock for [feature]: the next outcome logged for it carries `duration_ms`. */
    fun start(feature: String) {
        synchronized(started) { started[feature] = SystemClock.elapsedRealtime() }
    }

    fun success(ctx: Context, feature: String, source: String? = null, core: Boolean = false, extra: Map<String, Any?> = emptyMap()) {
        val p = prefs(ctx)
        val count = p.getLong(KEY_COUNT + feature, 0L) + 1
        p.edit().putLong(KEY_COUNT + feature, count).apply()
        val streak = if (core) InAppReview.onCoreSuccess(ctx) else InAppReview.streak(ctx)
        log(ctx, EV_USE, feature, "success", source, extra,
            "use_count" to count, "streak" to streak, "core" to core)
        if (count == 1L) Analytics.event("feature_first_use", "feature" to feature, "source" to source)
    }

    fun cancel(ctx: Context, feature: String, source: String? = null, extra: Map<String, Any?> = emptyMap()) {
        log(ctx, EV_USE, feature, "cancel", source, extra)
    }

    /**
     * A feature that did not do what the user asked. [stage] names the step that failed
     * (`permission`, `load`, `save`, `pin`...). With [error], a Crashlytics non-fatal is recorded too.
     */
    fun fail(
        ctx: Context, feature: String, stage: String, error: Throwable? = null, source: String? = null,
        core: Boolean = false, extra: Map<String, Any?> = emptyMap(),
    ) {
        if (core) InAppReview.onCoreFailure(ctx)
        val errName = error?.let { it::class.java.simpleName.ifEmpty { "Throwable" } }
        log(ctx, EV_USE, feature, "fail", source, extra, "stage" to stage, "error" to errName)
        log(ctx, EV_ERROR, feature, "fail", source, extra, "stage" to stage, "error" to errName)
        if (error != null) {
            Analytics.crashKey("feature", feature)
            Analytics.crashKey("feature_stage", stage)
            Analytics.error("$feature:$stage", error)
        }
    }

    private fun log(
        ctx: Context, event: String, feature: String, result: String, source: String?,
        extra: Map<String, Any?>, vararg more: Pair<String, Any?>,
    ) {
        Analytics.ensure(ctx)
        val dur = synchronized(started) { started.remove(feature) }?.let { SystemClock.elapsedRealtime() - it }
        val params = ArrayList<Pair<String, Any?>>(8 + extra.size)
        params += "feature" to feature
        params += "result" to result
        params += "source" to source
        params += "duration_ms" to dur
        params.addAll(more)
        extra.forEach { (k, v) -> params += k to v }
        Analytics.event(event, *params.toTypedArray())
    }

    internal fun prefs(ctx: Context): SharedPreferences = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private const val KEY_COUNT = "count_"
}
