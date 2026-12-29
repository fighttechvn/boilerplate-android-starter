package vn.fighttech.kit.analytics

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import com.google.android.play.core.review.ReviewManagerFactory
import java.lang.ref.WeakReference

/**
 * Google Play in-app review (native Play Core sheet), asked right after the user has succeeded at the
 * app's main feature several times in a row ([ReviewRules]), on the app's own screen.
 *
 * [Feature.success] with `core = true` feeds the streak. When the rules allow an ask, the sheet opens on
 * the activity in front after a short pause (so the success feedback is seen first); if none of the app's
 * own activities is in front (a widget pinned from the home screen), it waits as `pending` and opens on the
 * next resume of one of them. Robots (Test Lab / pre-launch) never see it.
 *
 * Events: `review_prompt` with `trigger`, `streak` and `result` = `requested` | `launched` | `failed`.
 */
object InAppReview {
    const val EV = "review_prompt"
    private const val DELAY_MS = 1200L

    @Volatile var rules = ReviewRules()
    @Volatile private var installed = false
    private var resumed: WeakReference<Activity>? = null
    private val main by lazy { Handler(Looper.getMainLooper()) }

    /** Tracks the activity in front; called from [Analytics.ensure] / [Analytics.init], so apps need not. */
    fun install(app: Application) {
        if (installed) return
        installed = true
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(a: Activity) {
                if (!isOwn(a)) return
                resumed = WeakReference(a)
                if (pending(a)) main.postDelayed({ askIfPending(a, "resume") }, DELAY_MS)
            }
            override fun onActivityPaused(a: Activity) { if (resumed?.get() === a) resumed = null }
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityStarted(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
    }

    fun streak(ctx: Context): Int = state(ctx).streak

    internal fun onCoreSuccess(ctx: Context): Int {
        val now = System.currentTimeMillis()
        val s = rules.afterSuccess(state(ctx), now)
        save(ctx, s)
        if (rules.shouldAsk(s, now)) {
            Feature.prefs(ctx).edit().putBoolean(K_PENDING, true).apply()
            val front = (ctx as? Activity)?.takeIf { isOwn(it) } ?: resumed?.get()
            if (front != null) main.postDelayed({ askIfPending(front, "streak") }, DELAY_MS)
        }
        return s.streak
    }

    internal fun onCoreFailure(ctx: Context) = save(ctx, rules.afterFailure(state(ctx)))

    /**
     * Asks now if the app's own rules allow it, for callers with their own moment (e.g. launches over
     * days); shares the cooldown and lifetime cap with the streak path.
     */
    fun request(activity: Activity, trigger: String): Boolean {
        val now = System.currentTimeMillis()
        val s = state(activity)
        if (s.asks >= rules.maxAsks || (s.lastAskAt != 0L && now - s.lastAskAt < rules.cooldownDays * ReviewRules.DAY)) return false
        launch(activity, trigger)
        return true
    }

    private fun askIfPending(a: Activity, trigger: String) {
        if (!pending(a) || a.isFinishing || a.isDestroyed || resumed?.get() !== a) return
        launch(a, trigger)
    }

    private fun launch(a: Activity, trigger: String) {
        if (RobotCrashGuard.active) return
        val streak = streak(a)
        save(a, rules.afterAsk(state(a), System.currentTimeMillis()))
        Feature.prefs(a).edit().putBoolean(K_PENDING, false).apply()
        Analytics.event(EV, "trigger" to trigger, "streak" to streak, "result" to "requested")
        try {
            val manager = ReviewManagerFactory.create(a)
            manager.requestReviewFlow().addOnCompleteListener { task ->
                if (!task.isSuccessful) {
                    Analytics.event(EV, "trigger" to trigger, "result" to "failed", "stage" to "request")
                    return@addOnCompleteListener
                }
                if (a.isFinishing || a.isDestroyed) return@addOnCompleteListener
                try {
                    manager.launchReviewFlow(a, task.result).addOnCompleteListener {
                        Analytics.event(EV, "trigger" to trigger, "streak" to streak, "result" to "launched")
                    }
                } catch (t: Throwable) {
                    Analytics.event(EV, "trigger" to trigger, "result" to "failed", "stage" to "launch")
                    Analytics.error("review_launch", t)
                }
            }
        } catch (t: Throwable) {
            Analytics.error("review_request", t)
        }
    }

    private fun pending(ctx: Context) = Feature.prefs(ctx).getBoolean(K_PENDING, false)

    /** The app's own screens, not an ad / billing / Play activity running in its process. */
    private fun isOwn(a: Activity): Boolean {
        val cls = a.javaClass.name
        return SDK_PREFIXES.none { cls.startsWith(it) }
    }

    private val SDK_PREFIXES = listOf(
        "com.google.android.gms.", "com.google.android.play.", "com.android.billingclient.", "com.unity3d.",
        "com.applovin.", "com.facebook.", "com.bytedance.", "com.mbridge.", "com.ironsource.", "com.vungle.",
        "com.inmobi.", "com.google.android.ump.",
    )

    private fun state(ctx: Context): ReviewRules.State {
        val p = Feature.prefs(ctx)
        return ReviewRules.State(p.getInt(K_STREAK, 0), p.getLong(K_FIRST, 0L), p.getLong(K_LAST, 0L), p.getInt(K_ASKS, 0))
    }

    private fun save(ctx: Context, s: ReviewRules.State) {
        Feature.prefs(ctx).edit().putInt(K_STREAK, s.streak).putLong(K_FIRST, s.firstSuccessAt)
            .putLong(K_LAST, s.lastAskAt).putInt(K_ASKS, s.asks).apply()
    }

    private const val K_STREAK = "review_streak"
    private const val K_FIRST = "review_first"
    private const val K_LAST = "review_last_ask"
    private const val K_ASKS = "review_asks"
    private const val K_PENDING = "review_pending"
}
