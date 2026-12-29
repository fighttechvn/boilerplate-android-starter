package vn.fighttech.starter.ads

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import vn.fighttech.kit.ads.AdBanner
import vn.fighttech.kit.ads.AdsConsentGate
import vn.fighttech.kit.ads.AdsController
import vn.fighttech.kit.analytics.Analytics
import vn.fighttech.starter.BuildConfig
import vn.fighttech.starter.billing.Billing
import vn.fighttech.starter.core.Prefs
import vn.fighttech.starter.ui.OnboardingActivity
import vn.fighttech.starter.ui.PaywallActivity

/**
 * Ads over kit-ads: AdMob mediates (Unity bidding only), Unity direct is the fallback, and the fighttech-api flags
 * (`/api/v1/flags?package=`) switch every format without an app update. Ad unit ids come from
 * android/ads-ids.properties (`<brand>.banner` …); debug builds always use Google's sample units.
 *
 * Rules every app copied from this one starts with:
 *  - Nothing ad-related (consent form included) starts before onboarding is done and the main action ran once.
 *  - Never on onboarding or the paywall.
 *  - Interstitials only at a break the user finished ([breakpoint]), at most one full-screen ad every 2 minutes,
 *    never in the first minute after launch.
 *  - Pro: no SDK, no banner, no full-screen ad.
 */
object Ads {
    private const val UNITY_INTERSTITIAL = "Interstitial_Android"
    private const val UNITY_REWARDED = "Rewarded_Android"
    private const val GAP_MS = 120_000L
    private const val LAUNCH_GRACE_MS = 60_000L

    private var started = false
    private var lastFull = 0L
    private val launchedAt = SystemClock.elapsedRealtime()
    private val banners = mutableListOf<AdBanner>()

    val enabled get() = !Billing.isPro

    private fun noAdsOn(a: Activity) = a is OnboardingActivity || a is PaywallActivity

    /** Ads may start: onboarding finished and the main action ran at least once. */
    fun gateOpen() = Prefs.onboarded && Prefs.coreUses > 0

    fun init(app: Application) {
        vn.fighttech.kit.ads.AdFlags.endpoint = vn.fighttech.starter.core.AppConfig.AD_FLAGS_URL
        AdsController.setAdmobBanner(BuildConfig.ADMOB_BANNER)
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(a: Activity) {
                if (!enabled || noAdsOn(a) || !gateOpen()) return
                if (!started) start(a)
                banners.forEach { it.load() }
            }
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityStarted(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
    }

    private fun start(a: Activity) {
        started = true
        AdsConsentGate.start(
            a,
            gameId = BuildConfig.UNITY_GAME_ID,
            interstitialPlacement = UNITY_INTERSTITIAL,
            testMode = BuildConfig.TEST_ADS,
            admobInterstitial = BuildConfig.ADMOB_INTERSTITIAL,
            admobRewarded = BuildConfig.ADMOB_REWARDED,
            rewardedPlacement = UNITY_REWARDED,
            rewardedEnabled = true,
            onAbandoned = { started = false },
        )
        // Banners attached before the SDK was ready load once it is.
        val view = a.window.decorView
        var tries = 0
        view.postDelayed(object : Runnable {
            override fun run() {
                if (AdsController.initialized.value) banners.forEach { it.load() }
                else if (++tries < 30) view.postDelayed(this, 1_000)
            }
        }, 1_000)
    }

    fun proChanged() {
        Analytics.setPro(Billing.isPro)
        if (Billing.isPro) banners.toList().forEach { it.remove() }
    }

    /** A banner slot: zero height until filled, nothing for Pro. */
    fun banner(a: Activity): View {
        val b = AdBanner(a)
        if (!enabled) return b
        b.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) { if (enabled) { banners += b; if (gateOpen() && started) b.load() } }
            override fun onViewDetachedFromWindow(v: View) { banners -= b }
        })
        return b
    }

    /** A natural break the user just completed ([where] is logged); [then] runs after the ad, or at once. */
    fun breakpoint(a: Activity, where: String, then: () -> Unit = {}) {
        val now = SystemClock.elapsedRealtime()
        if (!enabled || !gateOpen() || noAdsOn(a) || now - lastFull < GAP_MS || now - launchedAt < LAUNCH_GRACE_MS ||
            !AdsController.interstitialAvailable()) {
            if (enabled && started) AdsController.loadInterstitial()
            then(); return
        }
        lastFull = now
        Analytics.event("ad_break", "where" to where)
        AdsController.showInterstitial(a) { then() }
    }

    enum class Reward { EARNED, DISMISSED, NO_AD }

    /** User-initiated rewarded ad; [Reward.EARNED] only from the SDK's reward callback. */
    fun rewarded(a: Activity, where: String, done: (Reward) -> Unit) {
        if (!enabled || !gateOpen()) { done(Reward.NO_AD); return }
        Analytics.event("ad_rewarded_offer", "where" to where)
        if (!started) start(a)
        if (!AdsController.rewardedReady.value) {
            if (AdsController.initialized.value) AdsController.loadRewarded()
            done(Reward.NO_AD); return
        }
        lastFull = SystemClock.elapsedRealtime()
        AdsController.showRewarded(a) { ok -> done(if (ok) Reward.EARNED else Reward.DISMISSED) }
    }

    /** Starts consent and the SDKs early so a rewarded ad can load (the user looked at a locked item). */
    fun warmUp(a: Activity) { if (enabled && !started && gateOpen()) start(a) }

    fun privacyOptionsRequired(ctx: Context) = AdsConsentGate.privacyOptionsRequired(ctx)
    fun privacyOptions(a: Activity) = AdsConsentGate.showPrivacyOptions(a)
}
