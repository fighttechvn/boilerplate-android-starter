package vn.fighttech.kit.analytics

/**
 * When a core-feature success may open the Play in-app review sheet. Pure, so it is unit tested.
 *
 * The user has to succeed [streakToAsk] times in a row (a failure resets the streak, a cancel does not),
 * at least [minHoursSinceFirst] hours after their first success, at most [maxAsks] times in the app's
 * life and [cooldownDays] apart. Play adds its own quota on top, so an ask may show nothing.
 */
data class ReviewRules(
    val streakToAsk: Int = 3,
    val minHoursSinceFirst: Int = 0,
    val cooldownDays: Int = 60,
    val maxAsks: Int = 3,
) {
    data class State(
        val streak: Int = 0,
        val firstSuccessAt: Long = 0L,
        val lastAskAt: Long = 0L,
        val asks: Int = 0,
    )

    fun afterSuccess(s: State, now: Long) =
        s.copy(streak = s.streak + 1, firstSuccessAt = if (s.firstSuccessAt == 0L) now else s.firstSuccessAt)

    fun afterFailure(s: State) = s.copy(streak = 0)

    fun afterAsk(s: State, now: Long) = s.copy(streak = 0, lastAskAt = now, asks = s.asks + 1)

    fun shouldAsk(s: State, now: Long): Boolean =
        s.streak >= streakToAsk &&
            s.asks < maxAsks &&
            s.firstSuccessAt > 0L && now - s.firstSuccessAt >= minHoursSinceFirst * HOUR &&
            (s.lastAskAt == 0L || now - s.lastAskAt >= cooldownDays * DAY)

    companion object {
        const val HOUR = 60L * 60 * 1000
        const val DAY = 24 * HOUR
    }
}
