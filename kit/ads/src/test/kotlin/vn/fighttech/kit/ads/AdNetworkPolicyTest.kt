package vn.fighttech.kit.ads

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The kit is shared by every app in the family (RecGo, PlayRec, Vidmin, the hidden-cam
 * builds…), so the default order — AdMob asked first, Unity only picking up its no-fill —
 * must stay exactly that no matter what the remote flags do. These pin both orders and
 * every "one network is missing" combination.
 */
class AdNetworkPolicyTest {

    // --- mayServe: the flags decide who is allowed at all -------------------------------

    @Test
    fun adsOffLetsNeitherNetworkServe() {
        val f = AdFlags(ads = false)
        assertFalse(AdNetworkPolicy.mayServe(f, AdNetwork.ADMOB))
        assertFalse(AdNetworkPolicy.mayServe(f, AdNetwork.UNITY))
    }

    @Test
    fun eachNetworkHasItsOwnSwitch() {
        assertFalse(AdNetworkPolicy.mayServe(AdFlags(admob = false), AdNetwork.ADMOB))
        assertTrue(AdNetworkPolicy.mayServe(AdFlags(admob = false), AdNetwork.UNITY))
        assertFalse(AdNetworkPolicy.mayServe(AdFlags(unity = false), AdNetwork.UNITY))
        assertTrue(AdNetworkPolicy.mayServe(AdFlags(unity = false), AdNetwork.ADMOB))
    }

    @Test
    fun defaultFlagsLetBothServe() {
        assertTrue(AdNetworkPolicy.mayServe(AdFlags.DEFAULT, AdNetwork.ADMOB))
        assertTrue(AdNetworkPolicy.mayServe(AdFlags.DEFAULT, AdNetwork.UNITY))
    }

    @Test
    fun unityFirstNeverTurnsANetworkOn() {
        val f = AdFlags(unity = false, unityFirst = true)
        assertFalse(AdNetworkPolicy.mayServe(f, AdNetwork.UNITY))
        assertTrue(AdNetworkPolicy.mayServe(f, AdNetwork.ADMOB))
    }

    // --- order ------------------------------------------------------------------------

    @Test
    fun theDefaultOrderIsAdmobThenUnity() {
        assertEquals(listOf(AdNetwork.ADMOB, AdNetwork.UNITY), AdNetworkPolicy.order(unityFirst = false))
    }

    @Test
    fun unityFirstReversesTheOrder() {
        assertEquals(listOf(AdNetwork.UNITY, AdNetwork.ADMOB), AdNetworkPolicy.order(unityFirst = true))
    }

    // --- first: who is asked for the next interstitial ---------------------------------

    @Test
    fun bothUsableAsksAdmobByDefault() {
        assertEquals(AdNetwork.ADMOB, AdNetworkPolicy.first(unityFirst = false, admobUsable = true, unityUsable = true))
    }

    @Test
    fun bothUsableAsksUnityWhenUnityFirst() {
        assertEquals(AdNetwork.UNITY, AdNetworkPolicy.first(unityFirst = true, admobUsable = true, unityUsable = true))
    }

    @Test
    fun onlyUnityUsableAsksUnityWhicheverOrder() {
        assertEquals(AdNetwork.UNITY, AdNetworkPolicy.first(unityFirst = false, admobUsable = false, unityUsable = true))
        assertEquals(AdNetwork.UNITY, AdNetworkPolicy.first(unityFirst = true, admobUsable = false, unityUsable = true))
    }

    @Test
    fun onlyAdmobUsableAsksAdmobWhicheverOrder() {
        assertEquals(AdNetwork.ADMOB, AdNetworkPolicy.first(unityFirst = false, admobUsable = true, unityUsable = false))
        assertEquals(AdNetwork.ADMOB, AdNetworkPolicy.first(unityFirst = true, admobUsable = true, unityUsable = false))
    }

    @Test
    fun neitherUsableAsksNobody() {
        assertNull(AdNetworkPolicy.first(unityFirst = false, admobUsable = false, unityUsable = false))
        assertNull(AdNetworkPolicy.first(unityFirst = true, admobUsable = false, unityUsable = false))
    }

    // --- fallback: who picks up a no-fill ---------------------------------------------

    @Test
    fun unityPicksUpAnAdmobNoFillInTheDefaultOrder() {
        assertEquals(
            AdNetwork.UNITY,
            AdNetworkPolicy.fallback(unityFirst = false, failed = AdNetwork.ADMOB, admobUsable = true, unityUsable = true),
        )
    }

    @Test
    fun admobPicksUpAUnityNoFillWhenUnityWasFirst() {
        assertEquals(
            AdNetwork.ADMOB,
            AdNetworkPolicy.fallback(unityFirst = true, failed = AdNetwork.UNITY, admobUsable = true, unityUsable = true),
        )
    }

    @Test
    fun theFallbackNetworkFailingEndsTheRound() {
        // Unity is the fallback by default: when it comes back empty, AdMob has already
        // been asked this round, so nobody is asked again (no ping-pong between the two).
        assertNull(
            AdNetworkPolicy.fallback(unityFirst = false, failed = AdNetwork.UNITY, admobUsable = true, unityUsable = true),
        )
        assertNull(
            AdNetworkPolicy.fallback(unityFirst = true, failed = AdNetwork.ADMOB, admobUsable = true, unityUsable = true),
        )
    }

    @Test
    fun thereIsNoFallbackWhenTheOtherNetworkIsNotUsable() {
        assertNull(
            AdNetworkPolicy.fallback(unityFirst = false, failed = AdNetwork.ADMOB, admobUsable = true, unityUsable = false),
        )
        assertNull(
            AdNetworkPolicy.fallback(unityFirst = true, failed = AdNetwork.UNITY, admobUsable = false, unityUsable = true),
        )
    }

    @Test
    fun aNetworkAskedOutOfOrderGetsNoFallback() {
        // unityFirst but Unity is not usable, so AdMob was asked first; its no-fill has
        // nowhere to go, because the network ahead of it in the order cannot serve.
        assertNull(
            AdNetworkPolicy.fallback(unityFirst = true, failed = AdNetwork.ADMOB, admobUsable = true, unityUsable = false),
        )
        assertNull(
            AdNetworkPolicy.fallback(unityFirst = false, failed = AdNetwork.UNITY, admobUsable = false, unityUsable = true),
        )
    }

    /**
     * The whole decision, written out as the kit behaved before the rule moved here:
     * `loadInterstitial` asked one network, each load failure fell back only when its own
     * network was the one asked first. If this table ever changes, the order changed.
     */
    @Test
    fun theFullTableMatchesTheShippedBehaviour() {
        for (unityFirst in listOf(false, true)) {
            for (admob in listOf(false, true)) {
                for (unity in listOf(false, true)) {
                    val legacyFirst = if (unityFirst) {
                        if (unity) AdNetwork.UNITY else AdNetwork.ADMOB.takeIf { admob }
                    } else {
                        if (admob) AdNetwork.ADMOB else AdNetwork.UNITY.takeIf { unity }
                    }
                    assertEquals(
                        "first(unityFirst=$unityFirst, admob=$admob, unity=$unity)",
                        legacyFirst,
                        AdNetworkPolicy.first(unityFirst, admob, unity),
                    )
                    assertEquals(
                        "fallback(admob failed, unityFirst=$unityFirst, admob=$admob, unity=$unity)",
                        if (!unityFirst && unity) AdNetwork.UNITY else null,
                        AdNetworkPolicy.fallback(unityFirst, AdNetwork.ADMOB, admob, unity),
                    )
                    assertEquals(
                        "fallback(unity failed, unityFirst=$unityFirst, admob=$admob, unity=$unity)",
                        if (unityFirst && admob) AdNetwork.ADMOB else null,
                        AdNetworkPolicy.fallback(unityFirst, AdNetwork.UNITY, admob, unity),
                    )
                }
            }
        }
    }
}
