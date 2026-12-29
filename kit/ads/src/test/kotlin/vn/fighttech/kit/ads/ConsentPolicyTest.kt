package vn.fighttech.kit.ads

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The certified-flow decisions, which are the part of [AdsConsentGate] that can be tested
 * without a device: what a TCF string means for personalisation, and the two gates that keep
 * a flagged-off app from asking about ads or initialising an ad SDK.
 */
class ConsentPolicyTest {

    /** "1" at index purpose-1; the string is 1-based and can be shorter than the purpose. */
    @Test
    fun purposeGrantedReadsTheOneBit() {
        assertTrue(ConsentPolicy.purposeGranted("1011", 1))
        assertFalse(ConsentPolicy.purposeGranted("1011", 2))
        assertTrue(ConsentPolicy.purposeGranted("1011", 3))
        assertTrue(ConsentPolicy.purposeGranted("1011", 4))
    }

    @Test
    fun purposeOutsideTheStringIsNotGranted() {
        assertFalse(ConsentPolicy.purposeGranted("1011", 5))
        assertFalse(ConsentPolicy.purposeGranted("", 1))
        assertFalse(ConsentPolicy.purposeGranted("1011", 0))
    }

    /** No form was shown, or the user is outside the EEA/UK: ads stay personalised as before. */
    @Test
    fun noGdprMeansPersonalised() {
        assertTrue(ConsentPolicy.personalized(gdprApplies = 0, purposeConsents = ""))
        assertTrue(ConsentPolicy.personalized(gdprApplies = -1, purposeConsents = "0000"))
    }

    @Test
    fun gdprWithAllAdPurposesGrantedIsPersonalised() {
        assertTrue(ConsentPolicy.personalized(gdprApplies = 1, purposeConsents = "1011"))
        assertTrue(ConsentPolicy.personalized(gdprApplies = 1, purposeConsents = "1111111111"))
    }

    /** Declining any one of purposes 1, 3 and 4 drops the request to non-personalised. */
    @Test
    fun gdprWithAMissingAdPurposeIsNotPersonalised() {
        assertFalse(ConsentPolicy.personalized(gdprApplies = 1, purposeConsents = "0011"))
        assertFalse(ConsentPolicy.personalized(gdprApplies = 1, purposeConsents = "1001"))
        assertFalse(ConsentPolicy.personalized(gdprApplies = 1, purposeConsents = "1010"))
        assertFalse(ConsentPolicy.personalized(gdprApplies = 1, purposeConsents = "0000"))
        assertFalse(ConsentPolicy.personalized(gdprApplies = 1, purposeConsents = ""))
    }

    /** Purpose 2 (basic ads) is not one of ours: non-personalised ads still need no consent. */
    @Test
    fun purposeTwoDoesNotDecidePersonalisation() {
        assertTrue(ConsentPolicy.personalized(gdprApplies = 1, purposeConsents = "1111"))
        assertTrue(ConsentPolicy.personalized(gdprApplies = 1, purposeConsents = "1011"))
    }

    /** ads_enabled off: the user is never asked about ads the app will not show. */
    @Test
    fun adsFlagOffAsksNothing() {
        assertFalse(ConsentPolicy.mayAskConsent(AdFlags(ads = false)))
        assertTrue(ConsentPolicy.mayAskConsent(AdFlags(ads = true)))
        assertTrue(ConsentPolicy.mayAskConsent(AdFlags(ads = true, admob = false, unity = false)))
    }

    /** Both gates: the remote flag and UMP's own verdict. */
    @Test
    fun adsInitialiseOnlyWhenFlagAndConsentAllowIt() {
        assertTrue(ConsentPolicy.mayInitAds(AdFlags(ads = true), canRequestAds = true))
        assertFalse(ConsentPolicy.mayInitAds(AdFlags(ads = true), canRequestAds = false))
        assertFalse(ConsentPolicy.mayInitAds(AdFlags(ads = false), canRequestAds = true))
        assertFalse(ConsentPolicy.mayInitAds(AdFlags(ads = false), canRequestAds = false))
    }

    /** GDPR: the certified form wins over whatever the old toggle said. */
    @Test
    fun gdprUsesTheCertifiedAnswer() {
        assertFalse(ConsentPolicy.effectivePersonalized(true, false, AdConsent(asked = true, personalized = true)))
        assertTrue(ConsentPolicy.effectivePersonalized(true, true, AdConsent(asked = true, personalized = false)))
    }

    /** No GDPR: the user's own toggle stands; never touched it = personalised. */
    @Test
    fun outsideGdprTheToggleDecides() {
        assertTrue(ConsentPolicy.effectivePersonalized(false, true, AdConsent()))
        assertFalse(ConsentPolicy.effectivePersonalized(false, true, AdConsent(asked = true, personalized = false)))
        assertTrue(ConsentPolicy.effectivePersonalized(false, false, AdConsent(asked = true, personalized = true)))
    }
}
