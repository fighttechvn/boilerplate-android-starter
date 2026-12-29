package vn.fighttech.starter.core

/**
 * How many times the main action ran on each day, the data behind the dashboard. Days are epoch days in the
 * phone's time zone. Plain Kotlin, no Android: see UsageLogTest.
 */
class UsageLog(private val days: Map<Long, Int> = emptyMap()) {

    fun add(day: Long, n: Int = 1): UsageLog {
        val m = days.toMutableMap()
        m[day] = (m[day] ?: 0) + n
        // Older than the longest history the app shows is never read again.
        return UsageLog(m.filterKeys { it > day - KEEP_DAYS })
    }

    fun on(day: Long): Int = days[day] ?: 0

    /** Counts of the [n] days ending at [today], oldest first. */
    fun last(today: Long, n: Int): List<Int> = (n - 1 downTo 0).map { on(today - it) }

    fun total(today: Long, n: Int): Int = last(today, n).sum()

    /** Days in a row with at least one use, ending today or, when today is still empty, yesterday. */
    fun streak(today: Long): Int {
        var day = if (on(today) > 0) today else today - 1
        var n = 0
        while (on(day) > 0) { n++; day-- }
        return n
    }

    fun encode(): String = days.entries.sortedBy { it.key }.joinToString(",") { "${it.key}:${it.value}" }

    companion object {
        const val KEEP_DAYS = 60

        /** Unreadable parts are dropped, never thrown: a broken value must not cost the rest of the history. */
        fun decode(s: String): UsageLog = UsageLog(s.split(',').mapNotNull { part ->
            val (d, c) = part.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
            val day = d.toLongOrNull() ?: return@mapNotNull null
            val count = c.toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
            day to count
        }.toMap())

        fun today(nowMs: Long = System.currentTimeMillis(), zone: java.util.TimeZone = java.util.TimeZone.getDefault()): Long =
            Math.floorDiv(nowMs + zone.getOffset(nowMs), 86_400_000L)
    }
}
