package vn.fighttech.kit.ads

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The remote flags decide whether an app shows ads at all, so a parse that silently
 * turns a flag the wrong way is a revenue bug nobody sees. These pin the answers the
 * endpoint actually sends, plus the shapes it sends when it is broken.
 */
class AdFlagsTest {

    @Test
    fun parsesTheServerDocument() {
        val f = AdFlags.parse(
            """{"package":"app.web.hiddencam","flags":{"ads_enabled":true,"admob_enabled":false,"unity_enabled":true,"unity_first":true}}""",
        )!!
        assertTrue(f.ads)
        assertFalse(f.admob)
        assertTrue(f.unity)
        assertTrue(f.unityFirst)
    }

    @Test
    fun aFlagMissingFromTheAnswerKeepsItsDefault() {
        val f = AdFlags.parse("""{"flags":{"admob_enabled":false}}""")!!
        assertFalse(f.admob)
        assertEquals(AdFlags.DEFAULT.ads, f.ads)
        assertEquals(AdFlags.DEFAULT.unity, f.unity)
        assertEquals(AdFlags.DEFAULT.unityFirst, f.unityFirst)
    }

    @Test
    fun anEmptyFlagsObjectIsTheDefaults() {
        assertEquals(AdFlags.DEFAULT, AdFlags.parse("""{"flags":{}}"""))
    }

    @Test
    fun wrongTypesAndUnknownFlagsKeepTheDefaults() {
        val f = AdFlags.parse(
            """{"flags":{"ads_enabled":"nope","admob_enabled":null,"unity_enabled":0,"unity_first":[1],"brand_new":false}}""",
        )!!
        assertEquals(AdFlags.DEFAULT, f)
    }

    /** Đúng tài liệu server đang trả cho recgo: banner AdMob tắt, interstitial + banner chung bật. */
    @Test
    fun formatFlagsAreParsedAndDefaultOn() {
        val f = AdFlags.parse(
            """{"flags":{"interstitial_enabled":true,"banner_enabled":true,"admob_banner_enabled":false}}""",
        )!!
        assertTrue(f.interstitial)
        assertTrue(f.banner)
        assertFalse(f.admobBanner)
        assertFalse(AdFlags.parse("""{"flags":{"interstitial_enabled":false}}""")!!.interstitial)
        assertFalse(AdFlags.parse("""{"flags":{"banner_enabled":false}}""")!!.banner)
        assertTrue(AdFlags.DEFAULT.interstitial && AdFlags.DEFAULT.banner && AdFlags.DEFAULT.admobBanner)
    }

    @Test
    fun notAFlagsDocumentIsNull() {
        assertNull(AdFlags.parse(""))
        assertNull(AdFlags.parse("<html>502 Bad Gateway</html>"))
        assertNull(AdFlags.parse("""{"error":"unknown package"}"""))
        assertNull(AdFlags.parse("""{"flags":[1]}"""))
        assertNull(AdFlags.parse("""{"flags":null}"""))
    }

    @Test
    fun unityFirstIsParsedBothWaysAndDefaultsOff() {
        assertTrue(AdFlags.parse("""{"flags":{"unity_first":true}}""")!!.unityFirst)
        assertFalse(AdFlags.parse("""{"flags":{"unity_first":false}}""")!!.unityFirst)
        assertFalse(AdFlags.parse("""{"flags":{"ads_enabled":true}}""")!!.unityFirst)
    }

    @Test
    fun adsOffIsCarriedThrough() {
        val f = AdFlags.parse("""{"flags":{"ads_enabled":false}}""")!!
        assertFalse(f.ads)
    }

    @Test
    fun builtInDefaultsAreAllOnWithAdmobFirst() {
        val d = AdFlags.DEFAULT
        assertTrue(d.ads)
        assertTrue(d.admob)
        assertTrue(d.unity)
        assertFalse(d.unityFirst)
    }
}
