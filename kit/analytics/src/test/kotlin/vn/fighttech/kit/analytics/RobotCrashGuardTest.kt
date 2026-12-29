package vn.fighttech.kit.analytics

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RobotCrashGuardTest {
    @Test fun testLabMarkerIsRobot() = assertTrue(RobotCrashGuard.isRobot("true"))

    @Test fun normalDevicesAreNotRobots() {
        // Unset on every real phone; anything but the exact marker keeps Crashlytics on.
        assertFalse(RobotCrashGuard.isRobot(null))
        assertFalse(RobotCrashGuard.isRobot(""))
        assertFalse(RobotCrashGuard.isRobot("false"))
        assertFalse(RobotCrashGuard.isRobot("TRUE"))
        assertFalse(RobotCrashGuard.isRobot("1"))
    }

    @Test fun notActiveUntilProviderRuns() = assertFalse(RobotCrashGuard.active)
}

class RobotDeviceTest {
    private val x86 = arrayOf("x86_64", "x86")
    private val arm = arrayOf("arm64-v8a", "armeabi-v7a")

    @Test fun playRobotOnePlusOnX86() = assertTrue(RobotCrashGuard.isEmulatedDevice("OnePlus", "OnePlus8Pro", x86))

    @Test fun googleEmulatorImage() = assertTrue(RobotCrashGuard.isEmulatedDevice("Google", "sdk_gphone64_arm64", arm))

    @Test fun realPhonesAreNotRobots() {
        assertFalse(RobotCrashGuard.isEmulatedDevice("OnePlus", "OnePlus8Pro", arm))
        assertFalse(RobotCrashGuard.isEmulatedDevice("samsung", "a54xnsxx", arm))
        assertFalse(RobotCrashGuard.isEmulatedDevice("Google", "husky", arm))
    }

    @Test fun x86TabletsAndUnknownMakersStayReal() {
        assertFalse(RobotCrashGuard.isEmulatedDevice("Google", "brya", x86))
        assertFalse(RobotCrashGuard.isEmulatedDevice("Lenovo", "TB-X6C6F", x86))
        assertFalse(RobotCrashGuard.isEmulatedDevice(null, null, null))
    }
}
