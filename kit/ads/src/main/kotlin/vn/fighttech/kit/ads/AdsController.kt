package vn.fighttech.kit.ads

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.util.Log
import com.google.ads.mediation.admob.AdMobAdapter
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.unity3d.ads.IUnityAdsInitializationListener
import com.unity3d.ads.IUnityAdsLoadListener
import com.unity3d.ads.IUnityAdsShowListener
import com.unity3d.ads.UnityAds
import com.unity3d.ads.UnityAdsShowOptions
import com.unity3d.ads.metadata.MetaData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import vn.fighttech.kit.analytics.Analytics
import vn.fighttech.kit.analytics.Ev
import vn.fighttech.kit.analytics.Par

/**
 * AdMob first, Unity Ads as the fallback, wrapped so the rest of the app never touches
 * either SDK. An interstitial is loaded from AdMob; only when that fails to fill is
 * Unity asked, so one network having a bad hour does not empty the slot. The server can
 * reverse that order per app ([AdFlags.unityFirst]) without a new build.
 *
 * Two rules the callers rely on:
 *  - nothing here starts until [start] is called, and the app only calls it for a
 *    non-Pro user, so a paying user never loads an ad library at all;
 *  - every show path has a "no ad" branch. An ad that fails to fill must never
 *    block the user from getting back to their recording.
 */
object AdsController {

    private const val TAG = "AdsController"

    private val _initialized = MutableStateFlow(false)
    val initialized: StateFlow<Boolean> = _initialized.asStateFlow()

    /** True only when an interstitial is loaded and can be shown right now. */
    private val _interstitialReady = MutableStateFlow(false)
    val interstitialReady: StateFlow<Boolean> = _interstitialReady.asStateFlow()

    private var interstitialPlacement = ""
    private var admobUnit = ""
    /** Server-chosen order: Unity asked first, AdMob the fallback. See [AdFlags.unityFirst]. */
    private var unityFirst = false
    private var personalized = false
    private var showing = false
    private var loading = false
    /** Set the moment init is requested; `_initialized` only flips on a callback. */
    private var starting = false
    private var admobInit = false
    private var unityInit = false
    private var admobAd: InterstitialAd? = null
    private var unityLoaded = false
    private var appContext: Context? = null
    /** Cờ server của phiên này; mặc định cho tới khi [start] resolve xong. */
    private var flags = AdFlags.DEFAULT
    /** Lúc interstitial đang giữ được tải xong (ms, elapsedRealtime) — AdMob hết hạn sau 1 giờ. */
    private var readyAt = 0L
    /** Số lần liên tiếp cả hai mạng đều no-fill; quyết định chờ bao lâu trước lần thử lại. */
    private var retries = 0
    private var retryPending = false

    // ── M-K1: quảng cáo thưởng (cùng thác AdMob → Unity như interstitial) ──
    /** True khi có một quảng cáo thưởng đã tải, hiện được ngay. Luôn false khi tính năng tắt. */
    private val _rewardedReady = MutableStateFlow(false)
    val rewardedReady: StateFlow<Boolean> = _rewardedReady.asStateFlow()
    /** Cờ build + cờ server ([AdNetworkPolicy.rewardedOn]) cho phép quảng cáo thưởng trong phiên này. */
    private var rewardedAllowed = false
    private var admobRewardedUnit = ""
    private var rewardedPlacement = ""
    private var rewardedLoading = false
    private var rewardedShowing = false
    private var admobRewarded: RewardedAd? = null
    private var unityRewardedLoaded = false

    /**
     * Initialises the SDKs. [personalizedAds] is the stored consent answer: Unity gets it
     * in MetaData *before* init and AdMob gets it as `npa` on every request, so the very
     * first ad request already carries it — see [AdsConsent]. A blank [admobInterstitial]
     * or [gameId] leaves that network out; both blank means no ads at all. The remote
     * [AdFlags] can switch either network (or both) off on top of that, and swap which
     * one is asked first.
     */
    fun start(
        context: Context,
        gameId: String,
        interstitialPlacement: String,
        personalizedAds: Boolean,
        testMode: Boolean,
        admobInterstitial: String = "",
        /** M-K1: unit AdMob rewarded; trống = AdMob không phục vụ rewarded. */
        admobRewarded: String = "",
        /** M-K1: placement Unity rewarded (`Rewarded_Android`); trống = Unity không phục vụ rewarded. */
        rewardedPlacement: String = "",
        /** M-K1: cờ build `rewardedEnabled` (mặc định tắt); server ghi đè được ([AdFlags.rewarded]). */
        rewardedEnabled: Boolean = false,
    ) {
        if (_initialized.value || starting || (gameId.isBlank() && admobInterstitial.isBlank())) return
        // Robot devices (Play pre-launch / Test Lab): no ad SDK at all, see [TestLab].
        if (TestLab.active(context)) { Log.i(TAG, "Test Lab device: ad SDKs skipped"); return }
        starting = true
        val app = context.applicationContext
        appContext = app
        // The server decides which networks run (see [AdFlags]); the build only says
        // which units exist. The answer arrives on a worker thread, SDK init wants main.
        AdFlags.resolve(app) { flags ->
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                begin(app, flags, gameId, interstitialPlacement, personalizedAds, testMode, admobInterstitial)
                setupRewarded(flags, admobRewarded, rewardedPlacement, rewardedEnabled)
            }
        }
    }

    private fun begin(
        app: Context,
        flags: AdFlags,
        gameId: String,
        interstitialPlacement: String,
        personalizedAds: Boolean,
        testMode: Boolean,
        admobInterstitial: String,
    ) {
        val unityId = if (AdNetworkPolicy.mayServe(flags, AdNetwork.UNITY)) gameId else ""
        admobUnit = if (AdNetworkPolicy.mayServe(flags, AdNetwork.ADMOB)) admobInterstitial else ""
        unityFirst = flags.unityFirst
        this.flags = flags
        if (unityId.isBlank() && admobUnit.isBlank()) {
            Log.i(TAG, "ads off by remote flags: $flags")
            return
        }
        this.interstitialPlacement = interstitialPlacement
        personalized = personalizedAds
        applyConsent(app, personalizedAds)
        if (admobUnit.isNotBlank()) {
            // J-K8: Google khuyên gọi initialize trên luồng nền (ANR lúc mở app); callback quay về main.
            Thread({
                runCatching {
                    MobileAds.initialize(app) {
                        main.post {
                            admobInit = true
                            onNetworkReady()
                        }
                    }
                }.onFailure { Log.w(TAG, "admob init failed", it) }
            }, "ads-init").start()
        }
        if (unityId.isNotBlank()) {
            // J-K8: build tắt quảng cáo gỡ initializer Unity khỏi App Startup (xem UnityStartup) —
            // bật lại bằng cờ debug thì chạy initializer đó ngay trước khi init.
            UnityStartup.ensure(app)
            UnityAds.initialize(
                app,
                unityId,
                testMode || QaDevices.qa,
                object : IUnityAdsInitializationListener {
                    override fun onInitializationComplete() {
                        unityInit = true
                        onNetworkReady()
                    }

                    override fun onInitializationFailed(
                        error: UnityAds.UnityAdsInitializationError?,
                        message: String?,
                    ) {
                        // Not fatal: the app simply runs without this network this session.
                        Log.w(TAG, "unity init failed: $error $message")
                        Analytics.event(Ev.AD_INIT, Par.OK to false, Par.REASON to error?.name?.lowercase(),
                            Par.FORMAT to "unity")
                    }
                },
            )
        }
    }

    private val main by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }

    private fun onNetworkReady() {
        if (!_initialized.value) {
            _initialized.value = true
            Analytics.event(Ev.AD_INIT, Par.OK to true)
        }
        // AdMob is the main network. When Unity comes up first, give AdMob a few seconds:
        // loading now would fill the interstitial and rewarded slots from the fallback.
        if (!unityFirst && admobUnit.isNotBlank() && !admobInit) {
            if (!admobWaitPosted) {
                admobWaitPosted = true
                main.postDelayed({ loadFullScreen() }, ADMOB_WAIT_MS)
            }
            return
        }
        loadFullScreen()
    }

    private var admobWaitPosted = false
    private const val ADMOB_WAIT_MS = 5_000L

    private fun loadFullScreen() {
        loadInterstitial()
        loadRewarded()
        loadAppOpen()
    }

    /**
     * Records a *change* of mind about personalised ads — the settings toggle, or the
     * first-run dialog. Unity picks the new value up for the next ad request. The
     * stored answer is replayed into the SDK by [start] on later launches, so this is
     * only for the moment the user actually chooses. Persisted by [AdsConsent].
     */
    fun setPersonalizedAds(context: Context, consent: Boolean) {
        personalized = consent
        Analytics.event(Ev.AD_CONSENT, Par.ENABLED to consent)
        Analytics.setUserProperty(Analytics.Prop.AD_CONSENT, consent.toString())
        applyConsent(context, consent)
    }

    /** The MetaData write on its own — [start] reuses it without re-logging a choice. */
    private fun applyConsent(context: Context, consent: Boolean) {
        MetaData(context.applicationContext).apply {
            set("gdpr.consent", consent)
            set("privacy.consent", consent)
            commit()
        }
    }

    private fun adRequest(): AdRequest = AdRequest.Builder().apply {
        // Non-personalised ads when the user said no (or has not answered).
        if (!personalized) {
            addNetworkExtrasBundle(AdMobAdapter::class.java, Bundle().apply { putString("npa", "1") })
        }
    }.build()

    /** Whether that network is initialised and has a unit to ask for. */
    private fun admobUsable() = admobInit && admobUnit.isNotBlank()

    private fun unityUsable() = unityInit && interstitialPlacement.isNotBlank()

    /**
     * Fetches the next interstitial into memory, asking the first network of the pair and
     * leaving the other as the fallback for a no-fill ([AdFlags.unityFirst] picks which is
     * which). Safe to call when one is already loaded or a load is in flight.
     */
    fun loadInterstitial() {
        dropIfStale()
        if (!_initialized.value || !flags.interstitial || _interstitialReady.value || loading) return
        when (AdNetworkPolicy.first(unityFirst, admobUsable(), unityUsable())) {
            AdNetwork.ADMOB -> requestAdMob()
            AdNetwork.UNITY -> loadUnity()
            null -> Unit
        }
    }

    /** Asks the other network of the pair after [failed] came back empty, if there is one. */
    private fun loadFallbackFor(failed: AdNetwork) {
        when (AdNetworkPolicy.fallback(unityFirst, failed, admobUsable(), unityUsable())) {
            AdNetwork.ADMOB -> requestAdMob()
            AdNetwork.UNITY -> loadUnity()
            null -> scheduleRetry()
        }
    }

    /**
     * Cả thác đều no-fill → thử lại sau 30 s, 1, 2, 4, 8 phút rồi dừng tới lần gọi [loadInterstitial]
     * kế tiếp (bắt đầu quay, mở màn kết quả…). Trước đây một lần no-fill lúc mở app (mạng chưa sẵn,
     * máy vừa mở khoá) bỏ trống slot cả phiên — người dùng lưu xong vẫn không có quảng cáo để hiện.
     */
    private fun scheduleRetry() {
        if (retryPending || retries >= MAX_RETRIES) return
        retryPending = true
        val wait = RETRY_BASE_MS shl retries
        retries++
        main.postDelayed({ retryPending = false; loadInterstitial() }, wait)
    }

    /**
     * Interstitial giữ quá [MAX_AGE_MS] bị bỏ và tải lại: AdMob coi bản tải hơn 1 giờ là hết hạn
     * (show lỗi / không tính impression), Unity cũng làm mới nội dung theo giờ. App để mở nền lâu
     * (quay màn hình dài) là trường hợp thường gặp ở đây.
     */
    private fun dropIfStale() {
        if (!_interstitialReady.value || showing) return
        if (android.os.SystemClock.elapsedRealtime() - readyAt < MAX_AGE_MS) return
        Log.i(TAG, "interstitial stale, reloading")
        admobAd = null
        unityLoaded = false
        _interstitialReady.value = false
    }

    /** Có interstitial còn hạn để hiện ngay không — người gọi dùng thay cho [interstitialReady].value. */
    fun interstitialAvailable(): Boolean {
        dropIfStale()
        if (!_interstitialReady.value) loadInterstitial()
        return _interstitialReady.value && !showing
    }

    private fun markReady() {
        readyAt = android.os.SystemClock.elapsedRealtime()
        retries = 0
        _interstitialReady.value = true
    }

    private fun requestAdMob() {
        if (!admobUsable() || loading) return
        loading = true
        // InterstitialAd.load must run on the main thread.
        android.os.Handler(android.os.Looper.getMainLooper()).post { loadAdMob() }
    }

    private fun loadAdMob() {
        val ctx = appContext ?: run { loading = false; return }
        InterstitialAd.load(ctx, admobUnit, adRequest(), object : InterstitialAdLoadCallback() {
            override fun onAdLoaded(ad: InterstitialAd) {
                Log.i(TAG, "admob interstitial loaded")
                loading = false
                ad.onPaidEventListener = AdRevenue.listener("interstitial", admobUnit) { ad.responseInfo }
                admobAd = ad
                markReady()
            }

            override fun onAdFailedToLoad(error: LoadAdError) {
                Log.w(TAG, "admob load failed: ${error.code} ${error.message}")
                Analytics.event(Ev.AD_LOAD_FAIL, Par.FORMAT to "interstitial_admob",
                    Par.REASON to error.code.toString())
                loading = false
                // Only a fallback when AdMob was asked first; otherwise Unity already tried.
                loadFallbackFor(AdNetwork.ADMOB)
            }
        })
    }

    private fun loadUnity() {
        if (!unityInit || interstitialPlacement.isBlank() || loading) return
        loading = true
        UnityAds.load(
            interstitialPlacement,
            object : IUnityAdsLoadListener {
                override fun onUnityAdsAdLoaded(placementId: String?) {
                    loading = false
                    unityLoaded = true
                    markReady()
                }

                override fun onUnityAdsFailedToLoad(
                    placementId: String?,
                    error: UnityAds.UnityAdsLoadError?,
                    message: String?,
                ) {
                    loading = false
                    _interstitialReady.value = false
                    // The mirror image of the AdMob branch: fall back only when Unity was first.
                    loadFallbackFor(AdNetwork.UNITY)
                    Log.w(TAG, "load failed: $error $message")
                    // Chỉ đo lỗi load, không đo load thành công: fill rate đã có sẵn
                    // trên dashboard, ở đây chỉ cần biết vì sao người dùng KHÔNG thấy quảng cáo.
                    Analytics.event(Ev.AD_LOAD_FAIL, Par.FORMAT to "interstitial",
                        Par.REASON to error?.name?.lowercase())
                }
            },
        )
    }

    /**
     * Shows the loaded interstitial. [onFinished] runs exactly once either way —
     * immediately when there is no ad to show, otherwise when the user is done with
     * it — so the caller can treat it as "the ad moment is over".
     */
    fun showInterstitial(activity: Activity, onFinished: () -> Unit) {
        dropIfStale()
        if (!canShowOver(activity)) { onFinished(); return }
        if (!flags.interstitial || !_interstitialReady.value || showing) {
            Analytics.event(Ev.AD_SHOWN, Par.FORMAT to "interstitial", Par.OK to false,
                Par.REASON to if (showing) "already_showing" else "not_ready")
            onFinished()
            return
        }
        showing = true
        _interstitialReady.value = false
        var finished = false
        val done = {
            if (!finished) {
                finished = true
                showing = false
                onFinished()
                // Have the next one ready before the user needs it.
                loadInterstitial()
            }
        }
        val admob = admobAd
        if (admob != null) {
            admobAd = null
            admob.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdShowedFullScreenContent() {
                    Analytics.event(Ev.AD_SHOWN, Par.FORMAT to "interstitial", Par.OK to true)
                }

                override fun onAdClicked() {
                    Analytics.event(Ev.AD_CLICK, Par.FORMAT to "interstitial")
                }

                override fun onAdDismissedFullScreenContent() {
                    Analytics.event(Ev.AD_DISMISS, Par.FORMAT to "interstitial", Par.REASON to "admob")
                    done()
                }

                override fun onAdFailedToShowFullScreenContent(error: AdError) {
                    Log.w(TAG, "admob show failed: ${error.code} ${error.message}")
                    Analytics.event(Ev.AD_SHOWN, Par.FORMAT to "interstitial", Par.OK to false,
                        Par.REASON to error.code.toString())
                    done()
                }
            }
            admob.show(activity)
            return
        }
        unityLoaded = false
        UnityAds.show(
            activity,
            interstitialPlacement,
            UnityAdsShowOptions(),
            object : IUnityAdsShowListener {
                override fun onUnityAdsShowFailure(
                    placementId: String?,
                    error: UnityAds.UnityAdsShowError?,
                    message: String?,
                ) {
                    Log.w(TAG, "show failed: $error $message")
                    Analytics.event(Ev.AD_SHOWN, Par.FORMAT to "interstitial", Par.OK to false,
                        Par.REASON to error?.name?.lowercase())
                    done()
                }

                override fun onUnityAdsShowStart(placementId: String?) {
                    Analytics.event(Ev.AD_SHOWN, Par.FORMAT to "interstitial", Par.OK to true)
                }

                override fun onUnityAdsShowClick(placementId: String?) {
                    Analytics.event(Ev.AD_CLICK, Par.FORMAT to "interstitial")
                }

                override fun onUnityAdsShowComplete(
                    placementId: String?,
                    state: UnityAds.UnityAdsShowCompletionState?,
                ) {
                    // SKIPPED vs COMPLETED: chỉ số này quyết định có nên giữ
                    // interstitial sau mỗi 3 lần lưu hay không.
                    Analytics.event(Ev.AD_DISMISS, Par.FORMAT to "interstitial",
                        Par.REASON to state?.name?.lowercase())
                    done()
                }
            },
        )
    }

    // ── Banner: AdMob trước (khi có unit + cờ), Unity BannerView đỡ ──────────────────────

    private var admobBannerUnit = ""

    /** Unit AdMob banner của app (trống = banner chỉ Unity). Gọi trước khi slot banner dựng. */
    fun setAdmobBanner(unit: String) {
        admobBannerUnit = unit
    }

    /** Cờ server có cho dựng banner không (mặc định bật cho tới khi cờ về). */
    fun bannerAllowed(): Boolean = flags.ads && flags.banner

    /** Banner hỏi AdMob trước được không: SDK đã init, có unit, cờ `admob_enabled` + `admob_banner_enabled`. */
    fun admobBannerUsable(): Boolean =
        admobInit && admobBannerUnit.isNotBlank() && AdNetworkPolicy.mayServe(flags, AdNetwork.ADMOB) && flags.admobBanner

    fun admobBannerUnit(): String = admobBannerUnit

    /** Request có `npa` đúng theo đồng ý của người dùng — banner dùng chung với interstitial. */
    fun bannerRequest(): AdRequest = adRequest()

    /** Unity may fill the banner slot: SDK up and `unity_enabled`. */
    fun unityBannerUsable(): Boolean = unityInit && AdNetworkPolicy.mayServe(flags, AdNetwork.UNITY)

    // ── App open (AdMob only): shown when the app returns to the foreground ─────────────

    private var appOpenUnit = ""
    private var appOpenAd: com.google.android.gms.ads.appopen.AppOpenAd? = null
    private var appOpenAt = 0L
    private var appOpenLoading = false
    private var appOpenShowing = false

    /** Unit AdMob app-open của app (trống = không có app-open). Gọi trước [start]. */
    fun setAdmobAppOpen(unit: String) {
        appOpenUnit = unit
    }

    private fun appOpenUsable() =
        admobInit && appOpenUnit.isNotBlank() && flags.appOpen && AdNetworkPolicy.mayServe(flags, AdNetwork.ADMOB)

    /** Loads one app-open ad (kept up to 4 h, AdMob's limit). No-op when not usable or already held. */
    fun loadAppOpen() {
        if (!appOpenUsable() || appOpenLoading) return
        if (appOpenAd != null && android.os.SystemClock.elapsedRealtime() - appOpenAt < APP_OPEN_MAX_AGE_MS) return
        appOpenLoading = true
        val ctx = appContext ?: run { appOpenLoading = false; return }
        com.google.android.gms.ads.appopen.AppOpenAd.load(ctx, appOpenUnit, adRequest(),
            object : com.google.android.gms.ads.appopen.AppOpenAd.AppOpenAdLoadCallback() {
                override fun onAdLoaded(ad: com.google.android.gms.ads.appopen.AppOpenAd) {
                    appOpenLoading = false
                    ad.onPaidEventListener = AdRevenue.listener("app_open", appOpenUnit) { ad.responseInfo }
                    appOpenAd = ad
                    appOpenAt = android.os.SystemClock.elapsedRealtime()
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    appOpenLoading = false
                    Analytics.event(Ev.AD_LOAD_FAIL, Par.FORMAT to "app_open", Par.REASON to error.code.toString())
                }
            })
    }

    /** Shows the held app-open ad, if any, over [activity]; otherwise starts loading one for next time. */
    fun showAppOpen(activity: Activity) {
        if (!canShowOver(activity)) return
        val ad = appOpenAd
        if (ad == null || appOpenShowing || showing || rewardedShowing ||
            android.os.SystemClock.elapsedRealtime() - appOpenAt >= APP_OPEN_MAX_AGE_MS) {
            loadAppOpen()
            return
        }
        appOpenAd = null
        appOpenShowing = true
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                Analytics.event(Ev.AD_SHOWN, Par.FORMAT to "app_open", Par.OK to true)
            }

            override fun onAdClicked() {
                Analytics.event(Ev.AD_CLICK, Par.FORMAT to "app_open")
            }

            override fun onAdDismissedFullScreenContent() {
                appOpenShowing = false
                Analytics.event(Ev.AD_DISMISS, Par.FORMAT to "app_open")
                loadAppOpen()
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                appOpenShowing = false
                Analytics.event(Ev.AD_SHOWN, Par.FORMAT to "app_open", Par.OK to false, Par.REASON to error.code.toString())
                loadAppOpen()
            }
        }
        ad.show(activity)
    }

    /**
     * A full-screen ad may only go over a live activity, and never on a Test Lab robot (no SDK
     * is started there). The held ad is kept for the next show when this says no.
     */
    private fun canShowOver(activity: Activity): Boolean =
        !TestLab.active(activity) && !activity.isFinishing && !activity.isDestroyed

    /** A full-screen ad (interstitial, rewarded or app open) is on screen right now. */
    fun fullScreenShowing(): Boolean = showing || rewardedShowing || appOpenShowing

    private const val APP_OPEN_MAX_AGE_MS = 4 * 60 * 60 * 1000L

    private const val MAX_AGE_MS = 50 * 60 * 1000L
    private const val RETRY_BASE_MS = 30_000L
    private const val MAX_RETRIES = 5

    // ── M-K1: quảng cáo thưởng ───────────────────────────────────────────────────────────

    private fun setupRewarded(flags: AdFlags, admobUnit: String, placement: String, build: Boolean) {
        rewardedAllowed = AdNetworkPolicy.rewardedOn(flags, build)
        admobRewardedUnit = if (AdNetworkPolicy.mayServe(flags, AdNetwork.ADMOB)) admobUnit else ""
        rewardedPlacement = if (AdNetworkPolicy.mayServe(flags, AdNetwork.UNITY)) placement else ""
        if (!rewardedAllowed) Log.i(TAG, "rewarded off (flags=$flags build=$build)")
        // SDK đã sẵn trước khi cờ về (memo) → tải luôn; không thì onNetworkReady sẽ gọi.
        loadRewarded()
    }

    private fun admobRewardedUsable() = admobInit && admobRewardedUnit.isNotBlank()

    private fun unityRewardedUsable() = unityInit && rewardedPlacement.isNotBlank()

    /**
     * Tải sẵn một quảng cáo thưởng (AdMob trước, Unity đỡ no-fill — hoặc ngược lại theo
     * [AdFlags.unityFirst]). Không làm gì khi tính năng tắt, chưa init, đã có sẵn hoặc đang tải.
     */
    fun loadRewarded() {
        if (!rewardedAllowed || !_initialized.value || _rewardedReady.value || rewardedLoading) return
        when (AdNetworkPolicy.first(unityFirst, admobRewardedUsable(), unityRewardedUsable())) {
            AdNetwork.ADMOB -> requestAdMobRewarded()
            AdNetwork.UNITY -> loadUnityRewarded()
            null -> Unit
        }
    }

    private fun rewardedFallbackFor(failed: AdNetwork) {
        when (AdNetworkPolicy.fallback(unityFirst, failed, admobRewardedUsable(), unityRewardedUsable())) {
            AdNetwork.ADMOB -> requestAdMobRewarded()
            AdNetwork.UNITY -> loadUnityRewarded()
            null -> Unit
        }
    }

    private fun requestAdMobRewarded() {
        if (!admobRewardedUsable() || rewardedLoading) return
        rewardedLoading = true
        main.post {
            val ctx = appContext ?: run { rewardedLoading = false; return@post }
            RewardedAd.load(ctx, admobRewardedUnit, adRequest(), object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    rewardedLoading = false
                    ad.onPaidEventListener = AdRevenue.listener("rewarded", admobRewardedUnit) { ad.responseInfo }
                    admobRewarded = ad
                    _rewardedReady.value = true
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    Log.w(TAG, "admob rewarded load failed: ${error.code} ${error.message}")
                    Analytics.event(Ev.AD_LOAD_FAIL, Par.FORMAT to "rewarded_admob", Par.REASON to error.code.toString())
                    rewardedLoading = false
                    rewardedFallbackFor(AdNetwork.ADMOB)
                }
            })
        }
    }

    private fun loadUnityRewarded() {
        if (!unityRewardedUsable() || rewardedLoading) return
        rewardedLoading = true
        UnityAds.load(
            rewardedPlacement,
            object : IUnityAdsLoadListener {
                override fun onUnityAdsAdLoaded(placementId: String?) {
                    rewardedLoading = false
                    unityRewardedLoaded = true
                    _rewardedReady.value = true
                }

                override fun onUnityAdsFailedToLoad(
                    placementId: String?,
                    error: UnityAds.UnityAdsLoadError?,
                    message: String?,
                ) {
                    rewardedLoading = false
                    Log.w(TAG, "unity rewarded load failed: $error $message")
                    Analytics.event(Ev.AD_LOAD_FAIL, Par.FORMAT to "rewarded", Par.REASON to error?.name?.lowercase())
                    rewardedFallbackFor(AdNetwork.UNITY)
                }
            },
        )
    }

    /**
     * Hiện quảng cáo thưởng. [onClosed] chạy đúng một lần: `true` khi người dùng xem hết (được thưởng),
     * `false` khi bỏ giữa chừng / không có quảng cáo / lỗi hiện. Người gọi chỉ trao thưởng khi `true`.
     */
    fun showRewarded(activity: Activity, onClosed: (rewarded: Boolean) -> Unit) {
        if (!canShowOver(activity)) { onClosed(false); return }
        if (!_rewardedReady.value || rewardedShowing) {
            Analytics.event(Ev.AD_SHOWN, Par.FORMAT to "rewarded", Par.OK to false,
                Par.REASON to if (rewardedShowing) "already_showing" else "not_ready")
            onClosed(false)
            return
        }
        rewardedShowing = true
        _rewardedReady.value = false
        var earned = false
        var finished = false
        val done = { reason: String ->
            if (!finished) {
                finished = true
                rewardedShowing = false
                Analytics.event(Ev.AD_DISMISS, Par.FORMAT to "rewarded", Par.REASON to reason)
                onClosed(earned)
                loadRewarded()
            }
        }
        val admob = admobRewarded
        if (admob != null) {
            admobRewarded = null
            admob.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdShowedFullScreenContent() {
                    Analytics.event(Ev.AD_SHOWN, Par.FORMAT to "rewarded", Par.OK to true)
                }

                override fun onAdClicked() {
                    Analytics.event(Ev.AD_CLICK, Par.FORMAT to "rewarded")
                }

                override fun onAdDismissedFullScreenContent() {
                    done(if (earned) "completed" else "skipped")
                }

                override fun onAdFailedToShowFullScreenContent(error: AdError) {
                    Log.w(TAG, "admob rewarded show failed: ${error.code} ${error.message}")
                    Analytics.event(Ev.AD_SHOWN, Par.FORMAT to "rewarded", Par.OK to false, Par.REASON to error.code.toString())
                    done("show_failed")
                }
            }
            admob.show(activity) { earned = true }
            return
        }
        unityRewardedLoaded = false
        UnityAds.show(
            activity,
            rewardedPlacement,
            UnityAdsShowOptions(),
            object : IUnityAdsShowListener {
                override fun onUnityAdsShowFailure(
                    placementId: String?,
                    error: UnityAds.UnityAdsShowError?,
                    message: String?,
                ) {
                    Log.w(TAG, "unity rewarded show failed: $error $message")
                    Analytics.event(Ev.AD_SHOWN, Par.FORMAT to "rewarded", Par.OK to false, Par.REASON to error?.name?.lowercase())
                    done("show_failed")
                }

                override fun onUnityAdsShowStart(placementId: String?) {
                    Analytics.event(Ev.AD_SHOWN, Par.FORMAT to "rewarded", Par.OK to true)
                }

                override fun onUnityAdsShowClick(placementId: String?) {
                    Analytics.event(Ev.AD_CLICK, Par.FORMAT to "rewarded")
                }

                override fun onUnityAdsShowComplete(
                    placementId: String?,
                    state: UnityAds.UnityAdsShowCompletionState?,
                ) {
                    earned = state == UnityAds.UnityAdsShowCompletionState.COMPLETED
                    done(if (earned) "completed" else "skipped")
                }
            },
        )
    }
}
