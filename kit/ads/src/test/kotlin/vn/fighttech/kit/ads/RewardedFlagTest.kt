package vn.fighttech.kit.ads

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M-K1: quảng cáo thưởng mặc định TẮT — chỉ bật khi build bật (`-PrewardedEnabled=true`) hoặc server
 * gửi `rewarded_enabled: true`; server tắt được kể cả khi build bật. `ads_enabled: false` tắt tất cả.
 */
class RewardedFlagTest {

    @Test
    fun offByDefault() {
        assertNull(AdFlags.DEFAULT.rewarded)
        assertFalse(AdNetworkPolicy.rewardedOn(AdFlags.DEFAULT, build = false))
    }

    @Test
    fun buildFlagTurnsItOnWhenServerIsSilent() {
        assertTrue(AdNetworkPolicy.rewardedOn(AdFlags.DEFAULT, build = true))
    }

    @Test
    fun serverWinsBothWays() {
        assertTrue(AdNetworkPolicy.rewardedOn(AdFlags(rewarded = true), build = false))
        assertFalse(AdNetworkPolicy.rewardedOn(AdFlags(rewarded = false), build = true))
    }

    @Test
    fun adsOffKillsRewarded() {
        assertFalse(AdNetworkPolicy.rewardedOn(AdFlags(ads = false, rewarded = true), build = true))
    }

    @Test
    fun parsesTheRewardedFlag() {
        assertEquals(true, AdFlags.parse("""{"flags":{"rewarded_enabled":true}}""")!!.rewarded)
        assertEquals(false, AdFlags.parse("""{"flags":{"rewarded_enabled":false}}""")!!.rewarded)
        // Thiếu hoặc sai kiểu = không ghi đè cờ build.
        assertNull(AdFlags.parse("""{"flags":{}}""")!!.rewarded)
        assertNull(AdFlags.parse("""{"flags":{"rewarded_enabled":"yes"}}""")!!.rewarded)
    }
}
