package vn.fighttech.kit.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import android.view.Gravity
import android.widget.FrameLayout
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.unity3d.services.banners.BannerErrorInfo
import com.unity3d.services.banners.BannerView
import com.unity3d.services.banners.UnityBannerSize
import vn.fighttech.kit.analytics.Analytics
import vn.fighttech.kit.analytics.Ev
import vn.fighttech.kit.analytics.Par

/**
 * A View banner slot for View-based screens: AdMob adaptive banner first (unit from
 * [AdsController.setAdmobBanner]), Unity [BannerView] for a no-fill or when AdMob is off by flag.
 * Collapses to zero height until something fills, so a screen never shows an empty grey box.
 * Call [load] when the SDKs may be up (after [AdsConsentGate.start]); it is safe to call again.
 */
class AdBanner(context: Context, private val unityPlacement: String = "Banner_Android") : FrameLayout(context) {
    private var admob: AdView? = null
    private var unity: BannerView? = null
    private var tried = false

    init {
        visibility = GONE
    }

    fun load() {
        if (tried || TestLab.active(context) || !AdsController.initialized.value || !AdsController.bannerAllowed()) return
        tried = true
        if (AdsController.admobBannerUsable()) loadAdMob() else loadUnity()
    }

    private fun loadAdMob() {
        val view = AdView(context).apply {
            adUnitId = AdsController.admobBannerUnit()
            val widthDp = (resources.displayMetrics.widthPixels / resources.displayMetrics.density).toInt()
            setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, widthDp))
            onPaidEventListener = AdRevenue.listener("banner", adUnitId) { responseInfo }
            adListener = object : AdListener() {
                override fun onAdLoaded() {
                    this@AdBanner.visibility = VISIBLE
                    Analytics.event(Ev.AD_SHOWN, Par.FORMAT to "banner", Par.OK to true)
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    Log.w(TAG, "admob banner failed: ${error.code}")
                    Analytics.event(Ev.AD_LOAD_FAIL, Par.FORMAT to "banner_admob", Par.REASON to error.code.toString())
                    removeView(admob)
                    admob?.destroy()
                    admob = null
                    loadUnity()
                }

                override fun onAdClicked() {
                    Analytics.event(Ev.AD_CLICK, Par.FORMAT to "banner")
                }
            }
        }
        admob = view
        addView(view, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        view.loadAd(AdsController.bannerRequest())
    }

    private fun loadUnity() {
        val activity = context as? Activity ?: return
        if (!AdsController.unityBannerUsable() || unityPlacement.isBlank()) return
        val view = BannerView(activity, unityPlacement, UnityBannerSize(320, 50)).apply {
            listener = object : BannerView.IListener {
                override fun onBannerLoaded(b: BannerView?) {
                    this@AdBanner.visibility = VISIBLE
                    Analytics.event(Ev.AD_SHOWN, Par.FORMAT to "banner_unity", Par.OK to true)
                }

                override fun onBannerShown(b: BannerView?) {}

                override fun onBannerClick(b: BannerView?) {
                    Analytics.event(Ev.AD_CLICK, Par.FORMAT to "banner_unity")
                }

                override fun onBannerFailedToLoad(b: BannerView?, error: BannerErrorInfo?) {
                    Analytics.event(Ev.AD_LOAD_FAIL, Par.FORMAT to "banner_unity", Par.REASON to error?.errorCode?.name?.lowercase())
                }

                override fun onBannerLeftApplication(b: BannerView?) {}
            }
        }
        unity = view
        val d = resources.displayMetrics.density
        addView(view, LayoutParams((320 * d).toInt(), (50 * d).toInt(), Gravity.CENTER))
        view.load()
    }

    /** Hides the slot for good (the user went Pro). */
    fun remove() {
        destroy()
        visibility = GONE
    }

    fun destroy() {
        admob?.destroy()
        admob = null
        unity?.destroy()
        unity = null
        removeAllViews()
    }

    override fun onDetachedFromWindow() {
        destroy()
        tried = false
        super.onDetachedFromWindow()
    }

    private companion object {
        const val TAG = "AdBanner"
    }
}
