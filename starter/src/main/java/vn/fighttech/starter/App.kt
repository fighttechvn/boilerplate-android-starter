package vn.fighttech.starter

import android.app.Application
import vn.fighttech.kit.analytics.Analytics
import vn.fighttech.kit.analytics.InAppReview
import vn.fighttech.starter.ads.Ads
import vn.fighttech.starter.billing.Billing
import vn.fighttech.starter.core.Prefs

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        // Order matters: settings first, then analytics (no-op without google-services.json), then Pro, then ads.
        Prefs.init(this)
        Analytics.init(this, BuildConfig.BRAND, BuildConfig.TEST_ADS)
        Billing.init(this)
        Analytics.setPro(Billing.isPro)
        InAppReview.install(this)
        Ads.init(this)
    }
}
