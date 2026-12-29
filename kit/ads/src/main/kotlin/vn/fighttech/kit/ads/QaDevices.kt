package vn.fighttech.kit.ads

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import android.util.Log
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.google.android.gms.ads.identifier.AdvertisingIdClient
import java.security.MessageDigest

/**
 * The team's QA phones. On one of them Unity initialises in test mode and AdMob serves test ads even in a release
 * build from Play, so tapping through an ad never counts as real traffic.
 *
 * The advertising ID is the match key (Settings → Google → Ads): unlike ANDROID_ID it is the same for every app and
 * signing key. Read it from the `QaDevices` logcat line on the phone and add it to [devices] (and to the AdMob and
 * Unity dashboards); when someone resets it, replace it. AdMob's test-device id is md5(ANDROID_ID), which differs per
 * app and signing key, so it is computed at runtime instead of being listed.
 *
 * The list ships empty. An advertising ID identifies a real phone: keep a filled list out of a public repository.
 */
object QaDevices {
    private const val TAG = "QaDevices"

    private class Device(val name: String, val adId: String)

    private val devices = listOf<Device>(
        // Device("Pixel (QA)", "00000000-0000-0000-0000-000000000000"),
    )

    @Volatile private var checked = false

    /** True on a QA phone, once [check] has run (AdFlags.resolve runs it before any ad SDK starts). */
    @Volatile var qa = false
        private set

    /** AdMob test-device id of this phone when it is a QA phone, else null. */
    @Volatile var admobTestDeviceId: String? = null
        private set

    /** Blocking (Play services IPC): call off the main thread. Runs once per process; false on any error. */
    @SuppressLint("HardwareIds")
    @Synchronized
    fun check(ctx: Context): Boolean {
        if (checked) return qa
        checked = true
        val app = ctx.applicationContext
        val adId = runCatching { AdvertisingIdClient.getAdvertisingIdInfo(app).id }
            .onFailure { Log.w(TAG, "no advertising id: ${it.message}") }
            .getOrNull().orEmpty().lowercase()
        val hit = devices.firstOrNull { adId.isNotEmpty() && it.adId == adId }
        val androidId = runCatching { Settings.Secure.getString(app.contentResolver, Settings.Secure.ANDROID_ID) }.getOrNull()
        // Logged in release too: it is how a new QA phone's ids are read. Logcat only.
        Log.w(TAG, "adId=$adId androidId=$androidId qa=${hit?.name ?: "no"}")
        if (hit != null && !androidId.isNullOrEmpty()) {
            admobTestDeviceId = adMobHash(androidId)
            runCatching { MobileAds.setRequestConfiguration(MobileAds.getRequestConfiguration().toBuilder().setTestDeviceIds(listOf(admobTestDeviceId)).build()) }
            Log.w(TAG, "QA device → AdMob test device id $admobTestDeviceId, Unity test mode")
        }
        qa = hit != null
        return qa
    }

    /** A RequestConfiguration builder that keeps this phone's AdMob test-device id (setRequestConfiguration replaces all). */
    fun configBuilder(): RequestConfiguration.Builder =
        RequestConfiguration.Builder().also { b -> admobTestDeviceId?.let { b.setTestDeviceIds(listOf(it)) } }

    /** The id AdMob logs in "setTestDeviceIds(…)": uppercase md5 of ANDROID_ID. */
    internal fun adMobHash(androidId: String): String =
        MessageDigest.getInstance("MD5").digest(androidId.toByteArray()).joinToString("") { "%02X".format(it) }
}
