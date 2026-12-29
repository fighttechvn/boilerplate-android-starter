package vn.fighttech.kit.analytics

import android.app.ActivityManager
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.google.firebase.crashlytics.FirebaseCrashlytics

/**
 * Play pre-launch / Firebase Test Lab robots must never produce Crashlytics reports: their
 * crashes are noise from monkey input, not from users. This provider runs at initOrder 99,
 * right after FirebaseInitProvider (100), before Application.onCreate. On a robot it turns
 * collection off and drops anything queued. On every other device it does nothing: collection
 * keeps its manifest / default state, it is never switched off for a real user.
 *
 * Code that would turn collection back on must check [active] first.
 */
class RobotCrashGuard : ContentProvider() {

    override fun onCreate(): Boolean {
        val ctx = context ?: return true
        if (!detect(ctx)) return true
        active = true
        try {
            FirebaseCrashlytics.getInstance().apply {
                setCrashlyticsCollectionEnabled(false)
                deleteUnsentReports()
            }
            Log.i(TAG, "Test Lab device: Crashlytics collection off")
        } catch (t: Throwable) {
            // No Firebase app (no google-services.json): nothing would be reported anyway.
            Log.i(TAG, "Test Lab device, Crashlytics not available: ${t.javaClass.simpleName}")
        }
        silenceUncaught()
        return true
    }

    /**
     * setCrashlyticsCollectionEnabled(false) only applies from the NEXT launch, so a crash in the robot's
     * first run (it starts SDK activities directly) would still be sent. Crashlytics installed its uncaught
     * handler during FirebaseInitProvider; replace it with one that just ends the process. RuntimeInit
     * still logs FATAL EXCEPTION, so Play's pre-launch report keeps the trace. Robot only.
     */
    private fun silenceUncaught() {
        val kill = Thread.UncaughtExceptionHandler { _, _ ->
            android.os.Process.killProcess(android.os.Process.myPid())
            kotlin.system.exitProcess(10)
        }
        Thread.setDefaultUncaughtExceptionHandler(kill)
        // Crashlytics 21 finishes its setup on a worker thread and may wrap the default handler after this
        // provider ran. Put ours back once the main loop starts and again a little later.
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val reset = Runnable { Thread.setDefaultUncaughtExceptionHandler(kill) }
        main.post(reset)
        main.postDelayed(reset, 1_500)
        main.postDelayed(reset, 5_000)
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    companion object {
        private const val TAG = "RobotCrashGuard"
        const val TEST_LAB_KEY = "firebase.test.lab"

        /** True once this process was found to run on a Test Lab / pre-launch robot. */
        @Volatile
        @JvmStatic
        var active: Boolean = false
            private set

        /** The decision, kept pure for unit tests: only the exact Test Lab marker counts. */
        @JvmStatic
        fun isRobot(testLabSetting: String?): Boolean = testLabSetting == "true"

        /** Phone makers that never ship an x86 phone: such a device is an emulator wearing their name. */
        private val PHONE_OEMS = setOf(
            "oneplus", "huawei", "honor", "samsung", "xiaomi", "redmi", "oppo", "vivo", "realme",
            "motorola", "lge", "sony", "nokia", "hmd global", "zte", "tecno", "infinix",
        )

        /**
         * Play pre-launch robots do not always set the Test Lab marker: Mochi Days 1.0.5 got 6 robot crashes
         * from "OnePlus8Pro" x86_64 / Android 11 with Crashlytics fully on. So the marker
         * is one signal of several: monkey / test harness, Google emulator images, and an x86 build that claims
         * a phone maker's name. ChromeOS (x86, real users) is never a robot.
         */
        @JvmStatic
        fun detect(context: Context): Boolean {
            val flag = try {
                Settings.System.getString(context.contentResolver, TEST_LAB_KEY)
            } catch (_: Exception) {
                null
            }
            if (isRobot(flag)) return true
            if (ActivityManager.isUserAMonkey()) return true
            if (Build.VERSION.SDK_INT >= 29 && ActivityManager.isRunningInUserTestHarness()) return true
            val chromeOs = try {
                context.packageManager.hasSystemFeature("org.chromium.arc") ||
                    context.packageManager.hasSystemFeature("org.chromium.arc.device_management")
            } catch (_: Exception) {
                false
            }
            return !chromeOs && isEmulatedDevice(Build.MANUFACTURER, Build.PRODUCT, Build.SUPPORTED_ABIS)
        }

        /** Pure part of [detect], for unit tests. */
        @JvmStatic
        fun isEmulatedDevice(manufacturer: String?, product: String?, abis: Array<String>?): Boolean {
            if (product?.startsWith("sdk_gphone") == true) return true
            val x86 = abis?.firstOrNull()?.startsWith("x86") == true
            return x86 && manufacturer?.trim()?.lowercase() in PHONE_OEMS
        }
    }
}
