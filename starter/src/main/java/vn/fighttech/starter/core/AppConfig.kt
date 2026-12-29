package vn.fighttech.starter.core

/** What a new app sets once: its links and the few product rules the screens read. */
object AppConfig {
    /** The landing site (landing/ in this module): SITE + "/privacy" and SITE + "/terms" must be live before Play. */
    const val SITE = "https://starter.web.app"
    const val SUPPORT_EMAIL = "support@example.com"

    /**
     * Optional server that switches ad networks and formats without an update (kit-ads AdFlags documents the
     * answer it expects). Empty = no request is made and the built-in defaults apply.
     */
    const val AD_FLAGS_URL = ""

    /** Show the paywall once, right after onboarding. */
    const val PAYWALL_AFTER_ONBOARDING = true

    /** A Pro item can be opened for good with one rewarded ad. */
    const val REWARDED_UNLOCK = true

    /** Days of history on the dashboard: free and Pro. */
    const val HISTORY_FREE = 7
    const val HISTORY_PRO = 30
}
