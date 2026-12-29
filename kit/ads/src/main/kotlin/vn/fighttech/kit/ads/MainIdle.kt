package vn.fighttech.kit.ads

import android.os.Handler
import android.os.Looper

/**
 * Runs work on the main thread once it has nothing else queued, or after [timeoutMs] at the latest.
 * For SDK start-up calls that must be made on the main thread (UMP consent form, Play Billing
 * connection): made while the first screen is still being built, they showed up as start-up ANRs in
 * Crashlytics (Keypad Launcher 1.13.0).
 */
object MainIdle {
    private val main = Handler(Looper.getMainLooper())

    fun run(timeoutMs: Long = 3000L, block: () -> Unit) {
        main.post {
            var done = false
            val once = Runnable { if (!done) { done = true; block() } }
            Looper.myQueue().addIdleHandler { main.removeCallbacks(once); once.run(); false }
            main.postDelayed(once, timeoutMs)
        }
    }
}
