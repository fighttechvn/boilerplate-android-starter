package vn.fighttech.kit.ads

import com.google.android.gms.ads.AdValue
import com.google.android.gms.ads.OnPaidEventListener
import com.google.android.gms.ads.ResponseInfo
import vn.fighttech.kit.analytics.Analytics

/**
 * Impression-level ad revenue (AdMob paid events) → GA4 `ad_impression`.
 *
 * AdMob calls the listener once per paid impression with the estimated earnings in micros. That includes
 * impressions served by mediation sources (Meta, Unity, AppLovin, …): [ResponseInfo] names the network that won.
 * The direct Unity Ads fallback in [AdsController] has no per-impression revenue API, so it is not counted here.
 */
internal object AdRevenue {

    fun listener(format: String, unit: String, info: () -> ResponseInfo?): OnPaidEventListener =
        OnPaidEventListener { v -> log(format, unit, info(), v) }

    private fun log(format: String, unit: String, info: ResponseInfo?, v: AdValue) {
        Analytics.adImpression(
            platform = "admob",
            source = info?.loadedAdapterResponseInfo?.adSourceName,
            format = format,
            unit = unit,
            value = v.valueMicros / 1_000_000.0,
            currency = v.currencyCode.ifBlank { "USD" },
            precision = precision(v.precisionType),
        )
    }

    private fun precision(type: Int) = when (type) {
        AdValue.PrecisionType.ESTIMATED -> "estimated"
        AdValue.PrecisionType.PUBLISHER_PROVIDED -> "publisher_provided"
        AdValue.PrecisionType.PRECISE -> "precise"
        else -> "unknown"
    }
}
