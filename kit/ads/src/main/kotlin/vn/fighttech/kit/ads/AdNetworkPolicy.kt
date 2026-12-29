package vn.fighttech.kit.ads

/** The two networks [AdsController] can ask for an interstitial. */
enum class AdNetwork { ADMOB, UNITY }

/**
 * Who gets asked for an ad, as pure functions of the remote [AdFlags] and of what each
 * network can actually serve right now. [AdsController] is the only caller; keeping the
 * rule here makes the order testable without an ad SDK or an Android runtime.
 *
 * The rule itself, unchanged from the day the kit shipped: one network is asked, and the
 * other one only picks up its no-fill. [AdFlags.unityFirst] swaps which is which — it
 * never turns a network on, so a network whose flag is off is never asked either way.
 */
object AdNetworkPolicy {

    /** Whether [network] may be asked for ads at all under [flags]. */
    fun mayServe(flags: AdFlags, network: AdNetwork): Boolean = flags.ads && when (network) {
        AdNetwork.ADMOB -> flags.admob
        AdNetwork.UNITY -> flags.unity
    }

    /** The order the pair is asked in: AdMob first (the default) unless [unityFirst]. */
    fun order(unityFirst: Boolean): List<AdNetwork> =
        if (unityFirst) listOf(AdNetwork.UNITY, AdNetwork.ADMOB)
        else listOf(AdNetwork.ADMOB, AdNetwork.UNITY)

    /**
     * The network to ask for the next interstitial: the first one in [order] that is
     * usable (initialised and with a unit to ask for), or `null` when neither is.
     */
    fun first(unityFirst: Boolean, admobUsable: Boolean, unityUsable: Boolean): AdNetwork? =
        order(unityFirst).firstOrNull { usable(it, admobUsable, unityUsable) }

    /**
     * The network that picks up a no-fill from [failed], or `null` when there is none:
     * either [failed] was the fallback already (so the other one has been asked this
     * round) or the other one cannot serve.
     */
    fun fallback(
        unityFirst: Boolean,
        failed: AdNetwork,
        admobUsable: Boolean,
        unityUsable: Boolean,
    ): AdNetwork? {
        val order = order(unityFirst)
        if (order.first() != failed) return null
        return order[1].takeIf { usable(it, admobUsable, unityUsable) }
    }

    /**
     * M-K1: quảng cáo thưởng có chạy không. Tắt hẳn khi [AdFlags.ads] tắt; server nói rõ
     * ([AdFlags.rewarded] khác null) thì theo server, không thì theo cờ build [build] (mặc định tắt).
     */
    fun rewardedOn(flags: AdFlags, build: Boolean): Boolean = flags.ads && (flags.rewarded ?: build)

    private fun usable(network: AdNetwork, admobUsable: Boolean, unityUsable: Boolean): Boolean =
        if (network == AdNetwork.ADMOB) admobUsable else unityUsable
}
