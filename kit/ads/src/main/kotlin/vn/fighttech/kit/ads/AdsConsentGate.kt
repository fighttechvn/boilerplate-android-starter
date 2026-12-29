package vn.fighttech.kit.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import com.google.android.ump.ConsentDebugSettings
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The consent decisions, kept free of Android and of the UMP SDK so they are unit-testable —
 * same split as [AdNetworkPolicy]: the policy is a pure function, the SDK call sites are not.
 */
object ConsentPolicy {
    /**
     * The TCF purposes AdMob and Unity need before an ad may be personalised: 1 (store
     * information on the device), 3 (build an ad profile), 4 (select personalised ads).
     * Anything less, and the request goes out non-personalised instead of not at all.
     */
    val PERSONALISED_PURPOSES = listOf(1, 3, 4)

    /** One purpose of the `IABTCF_PurposeConsents` bit string, which is 1-based. */
    fun purposeGranted(purposeConsents: String, purpose: Int): Boolean =
        purpose >= 1 && purposeConsents.length >= purpose && purposeConsents[purpose - 1] == '1'

    /**
     * GDPR did not apply (no form shown, or outside the EEA/UK) → nothing restricts
     * personalisation; it did → every purpose in [PERSONALISED_PURPOSES] must be granted.
     */
    fun personalized(gdprApplies: Int, purposeConsents: String): Boolean =
        gdprApplies != 1 || PERSONALISED_PURPOSES.all { purposeGranted(purposeConsents, it) }

    /** Remote `ads_enabled` off = no ad SDK, so there is nothing to ask the user about either. */
    fun mayAskConsent(flags: AdFlags): Boolean = flags.ads

    /** Both gates must pass before an ad SDK is initialised: the remote flag and UMP. */
    fun mayInitAds(flags: AdFlags, canRequestAds: Boolean): Boolean = flags.ads && canRequestAds

    /**
     * Where GDPR applies the certified form is the answer. Elsewhere UMP asks nothing, so the
     * user's own settings toggle decides, and someone who never touched it gets personalised
     * ads.
     */
    fun effectivePersonalized(gdprApplies: Boolean, certified: Boolean, stored: AdConsent): Boolean =
        if (gdprApplies) certified else !stored.asked || stored.personalized
}

/**
 * The Google-certified consent flow (UMP / "Privacy & messaging" in the AdMob console), which
 * AdMob requires before serving to the EEA, the UK and Switzerland. It replaces the home-grown
 * question in [AdsConsent]: the message, the regions it applies to and the vendor list all come
 * from the AdMob console, so a legal change is a console edit rather than a release.
 *
 * [start] is the whole launch sequence in one call, in this order:
 *  1. [AdFlags] — `ads_enabled` off means no consent form *and* no ad SDK; the user is never
 *     asked about ads an app is not going to show;
 *  2. UMP — refresh the consent info and show the form when the user's region needs one;
 *  3. [AdsController.start] — only once UMP says ads may be requested, and with the
 *     personalisation that came out of the form (which also feeds Unity's consent metadata).
 *
 * Nothing here blocks the UI thread: the flags resolve on a worker thread and UMP is callback
 * driven. Every failure path still calls back, so a UMP outage degrades to "ads as before UMP
 * knew anything" (its own cached decision) rather than to a stuck launch or a crash.
 */
object AdsConsentGate {
    private const val TAG = "AdsConsentGate"

    /** IAB TCF v2 keys UMP writes into the app's default SharedPreferences. */
    private const val TCF_GDPR_APPLIES = "IABTCF_gdprApplies"
    private const val TCF_PURPOSE_CONSENTS = "IABTCF_PurposeConsents"

    /** Debug-only region override; [NONE] is what a release build uses. */
    enum class DebugGeography { NONE, EEA }

    /**
     * Debug knobs for testing the form: [geography] pretends the device is in the EEA and
     * [testDeviceHashedIds] are the ids UMP prints in logcat ("Use ConsentDebugSettings.Builder
     * .addTestDeviceHashedId"). An emulator needs no id. Ignored unless something sets it, so a
     * release build never carries a region override.
     */
    data class Debug(
        val geography: DebugGeography = DebugGeography.NONE,
        val testDeviceHashedIds: List<String> = emptyList(),
    ) {
        val enabled: Boolean get() = geography != DebugGeography.NONE || testDeviceHashedIds.isNotEmpty()
    }

    /**
     * What UMP ended up deciding: whether an ad may be requested at all, whether it may be
     * personalised, and whether this user must be offered a way back into the form
     * ("Privacy options", mandatory where the form was shown).
     */
    data class State(
        val canRequestAds: Boolean,
        val personalized: Boolean,
        val privacyOptionsRequired: Boolean,
        val error: String? = null,
    )

    private val _state = MutableStateFlow<State?>(null)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Null until the flow has resolved once; drives the "Privacy options" row in settings. */
    val state: StateFlow<State?> = _state.asStateFlow()

    /**
     * Flags, then the certified form, then the ad SDKs. Safe to call on every launch:
     * [AdsController.start] is idempotent and UMP only shows a form when it has to.
     */
    fun start(
        activity: Activity,
        gameId: String,
        interstitialPlacement: String,
        testMode: Boolean,
        admobInterstitial: String = "",
        debug: Debug = Debug(),
        /** M-K1: xem [AdsController.start] — mặc định không có quảng cáo thưởng. */
        admobRewarded: String = "",
        rewardedPlacement: String = "",
        rewardedEnabled: Boolean = false,
        /** The activity was gone before the flags came back: nothing ran, call [start] again later. */
        onAbandoned: () -> Unit = {},
    ) {
        val app = activity.applicationContext
        // Robot devices (Play pre-launch / Test Lab): no UMP form, no ad SDK, see [TestLab].
        if (TestLab.active(app)) { Log.i(TAG, "Test Lab device: consent + ads skipped"); return }
        AdFlags.resolve(app) { flags ->
            activity.runOnUiThread {
                if (activity.isFinishing || activity.isDestroyed) { onAbandoned(); return@runOnUiThread }
                if (!ConsentPolicy.mayAskConsent(flags)) {
                    Log.i(TAG, "ads off by remote flags: no consent form, no ad SDK")
                    return@runOnUiThread
                }
                resolve(activity, debug) { state ->
                    if (!ConsentPolicy.mayInitAds(flags, state.canRequestAds)) {
                        Log.i(TAG, "ads not initialised: flags=$flags state=$state")
                        return@resolve
                    }
                    scope.launch {
                        val stored = runCatching { AdsConsent.consent(app).first() }.getOrDefault(AdConsent())
                        val personalized =
                            ConsentPolicy.effectivePersonalized(gdprApplies(app), state.personalized, stored)
                        AdsController.start(
                            app, gameId, interstitialPlacement, personalized, testMode,
                            admobInterstitial = admobInterstitial,
                            admobRewarded = admobRewarded,
                            rewardedPlacement = rewardedPlacement,
                            rewardedEnabled = rewardedEnabled,
                        )
                    }
                }
            }
        }
    }

    /**
     * Refreshes the consent info and shows the form when the region requires one, then reports
     * the outcome on the main thread, exactly once — including when the request or the form
     * fails, where UMP's last cached decision is what the state carries.
     */
    fun resolve(activity: Activity, debug: Debug = Debug(), onResolved: (State) -> Unit = {}) {
        val info = UserMessagingPlatform.getConsentInformation(activity)
        val params = ConsentRequestParameters.Builder()
            .apply { debugSettings(activity, debug)?.let { setConsentDebugSettings(it) } }
            .build()
        info.requestConsentInfoUpdate(
            activity, params,
            {
                // Loading the form builds a WebView on the main thread. Wait until the first screen
                // has settled: done straight away it blocked app start (ANR, Keypad Launcher 1.13.0).
                MainIdle.run {
                    if (activity.isFinishing || activity.isDestroyed) {
                        finish(activity, info, "activity gone before the consent form", onResolved)
                    } else {
                        UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { formError ->
                            finish(activity, info, formError?.message, onResolved)
                        }
                    }
                }
            },
            { requestError -> finish(activity, info, requestError.message, onResolved) },
        )
    }

    /**
     * Re-opens the certified form so the user can change their answer. This is the "Privacy
     * options" entry point AdMob requires wherever [State.privacyOptionsRequired] is true.
     */
    fun showPrivacyOptions(activity: Activity, onDone: (State) -> Unit = {}) {
        val info = UserMessagingPlatform.getConsentInformation(activity)
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { error ->
            finish(activity, info, error?.message, onDone)
        }
    }

    /** Same, from a Compose `LocalContext`, which is usually a wrapper around the activity. */
    fun showPrivacyOptions(context: Context, onDone: (State) -> Unit = {}) {
        var c: Context? = context
        while (c is ContextWrapper && c !is Activity) c = c.baseContext
        (c as? Activity)?.let { showPrivacyOptions(it, onDone) }
            ?: Log.w(TAG, "privacy options: no activity behind $context")
    }

    /** True once UMP says this user must be offered the form again from the app's own UI. */
    fun privacyOptionsRequired(context: Context): Boolean = runCatching {
        UserMessagingPlatform.getConsentInformation(context).privacyOptionsRequirementStatus ==
            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
    }.getOrDefault(false)

    /** Debug only: forgets the stored answer so the next [start] asks again. */
    fun reset(context: Context) {
        runCatching { UserMessagingPlatform.getConsentInformation(context).reset() }
            .onFailure { Log.w(TAG, "consent reset failed: ${it.message}") }
        _state.value = null
    }

    /**
     * Personalisation as the TCF string left it. No string (consent never required) reads as
     * personalised, which is what an app outside the EEA/UK has always done.
     */
    fun personalized(context: Context): Boolean {
        val prefs = context.applicationContext
            .getSharedPreferences("${context.packageName}_preferences", Context.MODE_PRIVATE)
        val applies = runCatching { prefs.getInt(TCF_GDPR_APPLIES, 0) }.getOrDefault(0)
        val purposes = runCatching { prefs.getString(TCF_PURPOSE_CONSENTS, "") }.getOrNull().orEmpty()
        return ConsentPolicy.personalized(applies, purposes)
    }

    /** Whether the TCF string says GDPR applies to this user (EEA, UK, Switzerland). */
    fun gdprApplies(context: Context): Boolean {
        val prefs = context.applicationContext
            .getSharedPreferences("${context.packageName}_preferences", Context.MODE_PRIVATE)
        return runCatching { prefs.getInt(TCF_GDPR_APPLIES, 0) }.getOrDefault(0) == 1
    }

    private fun debugSettings(context: Context, debug: Debug): ConsentDebugSettings? {
        if (!debug.enabled) return null
        return ConsentDebugSettings.Builder(context)
            .apply {
                // Without this a region override only applies to devices registered in AdMob.
                setForceTesting(true)
                if (debug.geography == DebugGeography.EEA) {
                    setDebugGeography(ConsentDebugSettings.DebugGeography.DEBUG_GEOGRAPHY_EEA)
                }
                debug.testDeviceHashedIds.forEach { addTestDeviceHashedId(it) }
            }
            .build()
    }

    private fun finish(
        context: Context,
        info: ConsentInformation,
        error: String?,
        onResolved: (State) -> Unit,
    ) {
        error?.let { Log.w(TAG, "consent form: $it") }
        val state = State(
            canRequestAds = runCatching { info.canRequestAds() }.getOrDefault(false),
            personalized = personalized(context),
            privacyOptionsRequired = privacyOptionsRequired(context),
            error = error,
        )
        _state.value = state
        Log.i(TAG, "consent resolved: $state")
        // Keeps the store the settings UI reads — and the ad SDKs — on the certified answer.
        // Outside GDPR there is no certified answer, and the user's own toggle stands.
        if (gdprApplies(context)) AdsConsent.record(context, state.personalized)
        onResolved(state)
    }
}
