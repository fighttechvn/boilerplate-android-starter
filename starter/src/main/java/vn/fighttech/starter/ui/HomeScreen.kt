package vn.fighttech.starter.ui

import android.app.AlertDialog
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import vn.fighttech.kit.analytics.Analytics
import vn.fighttech.kit.analytics.Feature
import vn.fighttech.starter.R
import vn.fighttech.starter.ads.Ads
import vn.fighttech.starter.billing.Billing
import vn.fighttech.starter.core.AppConfig
import vn.fighttech.starter.core.Demo
import vn.fighttech.starter.core.DemoItem
import vn.fighttech.starter.core.Prefs
import vn.fighttech.starter.core.ProGate
import vn.fighttech.starter.core.UsageLog
import vn.fighttech.starter.ui.Ui.dp

/**
 * The demo home, and the pattern for a real one: a main action that counts as a success (dashboard, review
 * prompt, ad break), and a grid of items where some need Pro. Replace the content, keep the three calls in
 * [runAction] and the gate in [tap].
 */
class HomeScreen(private val a: MainActivity) {
    private val skin = Skin.current

    fun view(): View {
        val col = Ui.column(a, 20, 12)
        col.addView(Ui.row(a).apply {
            val c = Ui.column(a)
            c.addView(Ui.title(a, a.getString(R.string.home_hello), 26f))
            c.addView(Ui.muted(a, a.getString(R.string.home_sub)).apply { setPadding(0, a.dp(6), 0, 0) })
            addView(c, LinearLayout.LayoutParams(0, -2, 1f))
            if (!Billing.isPro) addView(Ui.text(a, a.getString(R.string.pro), 13f, 700, skin.onGold).apply {
                setPadding(a.dp(14), a.dp(9), a.dp(14), a.dp(9))
                background = Ui.ripple(Ui.shape(a, skin.gold, 99f))
                setOnClickListener { PaywallActivity.open(a, "home_pill") }
            }, LinearLayout.LayoutParams(-2, -2).apply { marginStart = a.dp(12) })
        }, Ui.lp(a, top = 8))

        // The main action.
        val selected = Demo.find(ProGate.usable(Prefs.selectedItem, Demo.items.map { it.id to it.pro }, Billing.isPro, Prefs.unlocked))
        col.addView(Ui.card(a,
            Ui.item(a, R.drawable.ic_bolt, a.getString(R.string.home_run), a.getString(R.string.home_run_sub)),
            Ui.button(a, a.getString(R.string.home_run), fill = selected.color, on = 0xFFFFFFFF.toInt()) { runAction() }.also {
                it.tag = "coach_action"
                it.layoutParams = Ui.lp(a, top = 4, bottom = 10, start = 10, end = 10)
            },
        ), Ui.lp(a, top = 20))

        col.addView(Ui.section(a, a.getString(R.string.home_items)))
        val grid = GridLayout(a).apply { columnCount = 2 }
        // The tour points at the first item a free user cannot use yet (ui/Coach.kt finds views by tag).
        val firstLocked = Demo.items.firstOrNull { ProGate.access(it.pro, it.id, Billing.isPro, Prefs.unlocked) == ProGate.Access.LOCKED }
        Demo.items.forEachIndexed { i, item ->
            grid.addView(tile(item, item.id == selected.id).apply { if (item === firstLocked) tag = "coach_locked" }, GridLayout.LayoutParams(GridLayout.spec(i / 2), GridLayout.spec(i % 2, 1f)).apply {
                width = 0; height = a.dp(118)
                setMargins(a.dp(if (i % 2 == 0) 0 else 6), a.dp(6), a.dp(if (i % 2 == 0) 6 else 0), a.dp(6))
            })
        }
        col.addView(grid)
        col.addView(View(a), LinearLayout.LayoutParams(1, a.dp(16)))
        return Ui.scroll(a, col)
    }

    private fun tile(item: DemoItem, selected: Boolean): View = FrameLayout(a).apply {
        val locked = ProGate.access(item.pro, item.id, Billing.isPro, Prefs.unlocked) == ProGate.Access.LOCKED
        background = Ui.ripple(Ui.shape(a, (item.color and 0x00FFFFFF) or 0x33000000, skin.radius, if (selected) item.color else skin.rim))
        addView(View(a).apply { background = Ui.shape(a, item.color, 99f) }, FrameLayout.LayoutParams(a.dp(34), a.dp(34)).apply { leftMargin = a.dp(14); topMargin = a.dp(14) })
        addView(Ui.column(a).apply {
            addView(Ui.text(a, a.getString(item.title), 16f, 700))
            addView(Ui.muted(a, a.getString(when { selected -> R.string.home_selected; item.pro -> R.string.pro; else -> R.string.item_free }), 12.5f).apply { setPadding(0, a.dp(3), 0, 0) })
        }, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { leftMargin = a.dp(14); rightMargin = a.dp(14); bottomMargin = a.dp(12) })
        if (locked) addView(Ui.proMark(a, lock = true), FrameLayout.LayoutParams(a.dp(24), a.dp(24), Gravity.END).apply { topMargin = a.dp(12); rightMargin = a.dp(12) })
        else if (selected) addView(Ui.icon(a, R.drawable.ic_check, item.color, 22), FrameLayout.LayoutParams(a.dp(22), a.dp(22), Gravity.END).apply { topMargin = a.dp(14); rightMargin = a.dp(14) })
        contentDescription = a.getString(item.title)
        setOnClickListener { Ui.tick(this); tap(item, locked) }
    }

    /** The gate every paid thing goes through: open → use it; locked → Pro, or one rewarded ad. */
    private fun tap(item: DemoItem, locked: Boolean) {
        if (!locked) { Prefs.selectedItem = item.id; Analytics.event("item_select", "item" to item.id); return }
        Analytics.event("item_locked", "item" to item.id)
        Ads.warmUp(a)
        val d = AlertDialog.Builder(a, Ui.dialogTheme())
            .setTitle(R.string.locked_title).setMessage(R.string.locked_body)
            .setPositiveButton(R.string.locked_pro) { _, _ -> PaywallActivity.open(a, "item_${item.id}") }
            .setNegativeButton(R.string.cancel, null)
        if (AppConfig.REWARDED_UNLOCK) d.setNeutralButton(R.string.locked_ad) { _, _ ->
            Ads.rewarded(a, "item_${item.id}") { r ->
                when (r) {
                    Ads.Reward.EARNED -> { Prefs.unlocked = Prefs.unlocked + item.id; Prefs.selectedItem = item.id; Ui.toast(a, R.string.unlocked_ok) }
                    Ads.Reward.NO_AD -> Ui.toast(a, R.string.locked_no_ad)
                    Ads.Reward.DISMISSED -> {}
                }
            }
        }
        d.show()
    }

    /** The app's main action. A real app does its work here, then keeps these calls in this order. */
    private fun runAction() {
        Prefs.usage = UsageLog.decode(Prefs.usage).add(UsageLog.today()).encode()
        Prefs.coreUses += 1
        // Counts the success, and asks for a Play review after a few in a row (kit-analytics ReviewRules).
        Feature.success(a, "demo_action", source = "home", core = true)
        Ui.toast(a, R.string.home_done)
        // A finished action is a natural break: an interstitial may show here, within the limits in Ads.
        Ads.breakpoint(a, "demo_action")
    }
}
