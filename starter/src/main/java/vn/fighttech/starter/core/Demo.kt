package vn.fighttech.starter.core

import vn.fighttech.starter.R

/** One thing on the demo home. A new app replaces this list with its own content (themes, tools, lessons…). */
class DemoItem(val id: String, val title: Int, val color: Int, val pro: Boolean)

object Demo {
    val items = listOf(
        DemoItem("classic", R.string.item_1, 0xFF3D8BFF.toInt(), pro = false),
        DemoItem("bright", R.string.item_2, 0xFFFFB020.toInt(), pro = false),
        DemoItem("calm", R.string.item_3, 0xFF2EC4A6.toInt(), pro = false),
        DemoItem("neon", R.string.item_4, 0xFFFF4FA3.toInt(), pro = true),
        DemoItem("aurora", R.string.item_5, 0xFF8C6CFF.toInt(), pro = true),
        DemoItem("midnight", R.string.item_6, 0xFF5B6B8C.toInt(), pro = true),
    )

    fun find(id: String) = items.firstOrNull { it.id == id } ?: items.first()
}

/** The one place that decides what a free user may use. Plain Kotlin: see ProGateTest. */
object ProGate {
    enum class Access { OPEN, LOCKED }

    fun access(itemIsPro: Boolean, itemId: String, isPro: Boolean, unlocked: Set<String>): Access =
        if (!itemIsPro || isPro || itemId in unlocked) Access.OPEN else Access.LOCKED

    fun historyDays(isPro: Boolean): Int = if (isPro) AppConfig.HISTORY_PRO else AppConfig.HISTORY_FREE

    /**
     * The item the app falls back to when the chosen one is no longer allowed (a subscription ended): the choice
     * is kept when still open, otherwise the first free item.
     */
    fun usable(selected: String, items: List<Pair<String, Boolean>>, isPro: Boolean, unlocked: Set<String>): String {
        val pro = items.firstOrNull { it.first == selected }?.second
        if (pro != null && access(pro, selected, isPro, unlocked) == Access.OPEN) return selected
        return items.firstOrNull { !it.second }?.first ?: selected
    }
}
