package vn.fighttech.starter.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.widget.LinearLayout
import vn.fighttech.starter.R
import vn.fighttech.starter.billing.Billing
import vn.fighttech.starter.core.AppConfig
import vn.fighttech.starter.core.Prefs
import vn.fighttech.starter.core.ProGate
import vn.fighttech.starter.core.UsageLog
import vn.fighttech.starter.ui.Ui.dp

/** Numbers from [UsageLog]: today, the week, the streak, and a bar per day (7 days free, 30 with Pro). */
class DashboardScreen(private val a: MainActivity) {
    private val skin = Skin.current

    fun view(): View {
        val log = UsageLog.decode(Prefs.usage)
        val today = UsageLog.today()
        val days = ProGate.historyDays(Billing.isPro)
        val col = Ui.column(a, 20, 12)
        col.addView(Ui.title(a, a.getString(R.string.dash_title), 26f), Ui.lp(a, top = 8))

        col.addView(Ui.row(a).apply {
            addView(stat(log.on(today), R.string.dash_today), LinearLayout.LayoutParams(0, -2, 1f))
            addView(stat(log.total(today, 7), R.string.dash_week), LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = a.dp(10) })
            addView(stat(log.streak(today), R.string.dash_streak), LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = a.dp(10) })
        }, Ui.lp(a, top = 18))

        col.addView(Ui.section(a, a.getString(if (days > AppConfig.HISTORY_FREE) R.string.dash_chart_30 else R.string.dash_chart)))
        val values = log.last(today, days)
        col.addView(Ui.column(a, 16, 16).apply {
            background = Ui.surface(a)
            if (values.all { it == 0 }) addView(Ui.muted(a, a.getString(R.string.dash_empty)).apply { setPadding(0, a.dp(28), 0, a.dp(28)) })
            else addView(Bars(a, values, skin.accent, (skin.accent and 0x00FFFFFF) or 0x33000000), LinearLayout.LayoutParams(-1, a.dp(150)))
        })

        if (!Billing.isPro) col.addView(Ui.card(a,
            Ui.item(a, R.drawable.ic_chart, a.getString(R.string.dash_more), a.getString(R.string.dash_more_sub), trailing = Ui.proMark(a)) {
                PaywallActivity.open(a, "dashboard_history")
            },
        ), Ui.lp(a, top = 14))
        col.addView(View(a), LinearLayout.LayoutParams(1, a.dp(16)))
        return Ui.scroll(a, col)
    }

    private fun stat(value: Int, label: Int): View = Ui.column(a, 14, 16).apply {
        background = Ui.surface(a)
        addView(Ui.text(a, value.toString(), 28f, 800))
        addView(Ui.muted(a, a.getString(label), 12.5f).apply { setPadding(0, a.dp(6), 0, 0) })
        contentDescription = "${a.getString(label)}: $value"
    }

    /** One rounded bar per day, the last one (today) in the full accent colour. */
    private class Bars(ctx: Context, private val values: List<Int>, private val strong: Int, private val soft: Int) : View(ctx) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val r = RectF()
        override fun onDraw(c: Canvas) {
            val n = values.size
            val max = (values.maxOrNull() ?: 0).coerceAtLeast(1)
            val slot = width.toFloat() / n
            val w = (slot * 0.62f).coerceAtMost(height * 0.2f)
            values.forEachIndexed { i, v ->
                val h = if (v == 0) w * 0.3f else (height * (v.toFloat() / max)).coerceAtLeast(w)
                val x = slot * i + (slot - w) / 2
                p.color = if (i == n - 1) strong else if (v == 0) soft else (strong and 0x00FFFFFF) or 0x99000000.toInt()
                r.set(x, height - h, x + w, height.toFloat())
                c.drawRoundRect(r, w / 2, w / 2, p)
            }
        }
    }
}
