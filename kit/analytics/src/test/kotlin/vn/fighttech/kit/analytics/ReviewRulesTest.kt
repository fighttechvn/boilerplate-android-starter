package vn.fighttech.kit.analytics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewRulesTest {
    private val r = ReviewRules(streakToAsk = 3, minHoursSinceFirst = 0, cooldownDays = 60, maxAsks = 3)
    private val t0 = 1_000_000_000_000L

    private fun succeed(s: ReviewRules.State, n: Int, at: Long = t0) = (1..n).fold(s) { acc, _ -> r.afterSuccess(acc, at) }

    @Test fun asksAfterThreeSuccessesInARow() {
        assertFalse(r.shouldAsk(succeed(ReviewRules.State(), 2), t0))
        assertTrue(r.shouldAsk(succeed(ReviewRules.State(), 3), t0))
    }

    @Test fun aFailureResetsTheRun() {
        val s = r.afterFailure(succeed(ReviewRules.State(), 2))
        assertEquals(0, s.streak)
        assertFalse(r.shouldAsk(succeed(s, 2), t0))
        assertTrue(r.shouldAsk(succeed(s, 3), t0))
    }

    @Test fun cooldownAndLifetimeCap() {
        var s = r.afterAsk(succeed(ReviewRules.State(), 3), t0)
        assertEquals(0, s.streak)
        s = succeed(s, 3)
        assertFalse(r.shouldAsk(s, t0 + 59 * ReviewRules.DAY))
        assertTrue(r.shouldAsk(s, t0 + 60 * ReviewRules.DAY))
        val capped = s.copy(asks = 3)
        assertFalse(r.shouldAsk(capped, t0 + 365 * ReviewRules.DAY))
    }

    @Test fun waitsForMinimumAgeWhenSet() {
        val aged = ReviewRules(minHoursSinceFirst = 24)
        val s = (1..3).fold(ReviewRules.State()) { acc, _ -> aged.afterSuccess(acc, t0) }
        assertFalse(aged.shouldAsk(s, t0 + 23 * ReviewRules.HOUR))
        assertTrue(aged.shouldAsk(s, t0 + 24 * ReviewRules.HOUR))
    }
}
