package vn.fighttech.kit.ads

import android.content.Context
import vn.fighttech.kit.analytics.RobotCrashGuard

/**
 * Play pre-launch reports and Firebase Test Lab run the app on robot devices. Ads there are
 * invalid traffic, and the SDKs' activities (UMP form, Unity full-screen, Play hsdp shim) crash
 * when the robot starts or restores them without their extras. On those devices [AdsConsentGate]
 * and [AdsController] skip UMP and every ad SDK init / load. Same detection as Crashlytics' guard.
 */
object TestLab {
    @Volatile private var cached: Boolean? = null

    fun active(context: Context): Boolean =
        cached ?: (RobotCrashGuard.active || RobotCrashGuard.detect(context.applicationContext)).also { cached = it }
}
