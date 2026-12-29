package vn.fighttech.starter.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.TimeZone

class UsageLogTest {
    private val today = 20_000L

    @Test fun countsPerDay() {
        val log = UsageLog().add(today).add(today).add(today - 1)
        assertEquals(2, log.on(today))
        assertEquals(1, log.on(today - 1))
        assertEquals(0, log.on(today - 2))
    }

    @Test fun lastIsOldestFirstAndFillsEmptyDays() {
        val log = UsageLog().add(today - 2, 3).add(today, 1)
        assertEquals(listOf(0, 3, 0, 1), log.last(today, 4))
        assertEquals(4, log.total(today, 7))
    }

    @Test fun totalIgnoresDaysOutsideTheWindow() {
        val log = UsageLog().add(today - 7, 5).add(today - 6, 2)
        assertEquals(2, log.total(today, 7))
    }

    @Test fun streakEndsTodayOrYesterday() {
        val used = UsageLog().add(today - 2).add(today - 1).add(today)
        assertEquals(3, used.streak(today))
        // Nothing yet today: yesterday's streak still stands.
        assertEquals(2, UsageLog().add(today - 2).add(today - 1).streak(today))
        // A missed day ends it.
        assertEquals(0, UsageLog().add(today - 2).streak(today))
        assertEquals(1, UsageLog().add(today - 3).add(today).streak(today))
    }

    @Test fun encodeAndDecodeRoundTrip() {
        val log = UsageLog().add(today - 1, 4).add(today, 2)
        val back = UsageLog.decode(log.encode())
        assertEquals(4, back.on(today - 1))
        assertEquals(2, back.on(today))
        assertEquals(log.encode(), back.encode())
    }

    @Test fun decodeDropsBrokenPartsAndKeepsTheRest() {
        val log = UsageLog.decode("abc,${today}:3,${today - 1}:x,:,${today - 2}:-4,${today - 3}:1:2")
        assertEquals(3, log.on(today))
        assertEquals(0, log.on(today - 1))
        assertEquals(0, log.on(today - 2))
        assertEquals("${today}:3", log.encode())
        assertEquals("", UsageLog.decode("").encode())
    }

    @Test fun oldDaysAreDroppedWhenAdding() {
        val log = UsageLog().add(today - UsageLog.KEEP_DAYS, 9).add(today - UsageLog.KEEP_DAYS + 1, 7).add(today)
        assertEquals(0, log.on(today - UsageLog.KEEP_DAYS))
        assertEquals(7, log.on(today - UsageLog.KEEP_DAYS + 1))
    }

    @Test fun todayFollowsTheTimeZone() {
        val utc = TimeZone.getTimeZone("UTC")
        val hanoi = TimeZone.getTimeZone("Asia/Ho_Chi_Minh")
        val la = TimeZone.getTimeZone("America/Los_Angeles")
        // 2026-12-29 20:00 UTC = 30 Dec 03:00 in Hanoi = 29 Dec 12:00 in Los Angeles.
        val t = 1_798_574_400_000L
        val day = UsageLog.today(t, utc)
        assertEquals(t / 86_400_000L, day)
        assertEquals(day + 1, UsageLog.today(t, hanoi))
        assertEquals(day, UsageLog.today(t, la))
        // Before 1970 the day still rounds down.
        assertEquals(-1L, UsageLog.today(-1L, utc))
    }
}
