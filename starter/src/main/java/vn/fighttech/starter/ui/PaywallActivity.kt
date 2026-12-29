package vn.fighttech.starter.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import vn.fighttech.kit.analytics.Analytics
import vn.fighttech.starter.R
import vn.fighttech.starter.billing.Billing
import vn.fighttech.starter.billing.Plan
import vn.fighttech.starter.core.AppConfig
import vn.fighttech.starter.ui.Ui.dp

/**
 * Pro: what it gives, three plans (yearly preselected), restore, terms and privacy. Prices and the free trial come
 * from Play, never from the app. Every way in passes a `source` so the paywall's conversion can be read per entry.
 */
class PaywallActivity : Activity() {
    private var plan = Plan.YEARLY
    private lateinit var col: LinearLayout
    private val source get() = intent.getStringExtra("source") ?: "unknown"
    private val listener: () -> Unit = { runOnUiThread { if (Billing.isPro) { Ui.toast(this, R.string.pro_welcome); finish() } else build() } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val skin = Skin.current
        col = Ui.column(this, 22, 8)
        setContentView(Ui.scroll(this, col).apply {
            // A flat skin stays flat; a skin with orbs gets its Pro colour as the first one.
            background = if (skin.orbA == 0) Ui.backdrop() else Ui.backdrop(skin.gold, skin.orbB) })
        Ui.edgeToEdge(this, col)
        Billing.addListener(listener)
        if (Billing.offers.isEmpty()) Billing.load()
        Analytics.event("paywall_view", "source" to source)
        build()
    }

    override fun onDestroy() { Billing.removeListener(listener); super.onDestroy() }

    private fun build() {
        val skin = Skin.current
        col.removeAllViews()
        col.addView(Ui.row(this).apply {
            gravity = Gravity.END
            addView(Ui.iconButton(context, R.drawable.ic_close, R.string.close) { Analytics.event("paywall_close", "source" to source); finish() })
        })
        col.addView(FrameLayout(this).apply {
            addView(FrameLayout(context).apply {
                background = Ui.shape(context, skin.gold, 99f)
                addView(Ui.icon(context, R.drawable.ic_crown, skin.onGold, 44), FrameLayout.LayoutParams(dp(44), dp(44), Gravity.CENTER))
            }, FrameLayout.LayoutParams(dp(92), dp(92), Gravity.CENTER))
        }, Ui.lp(this, h = dp(110), top = 4))
        col.addView(Ui.title(this, getString(R.string.pw_title)).apply { gravity = Gravity.CENTER }, Ui.lp(this, top = 10))
        col.addView(Ui.muted(this, getString(R.string.pw_sub), 15f).apply { gravity = Gravity.CENTER }, Ui.lp(this, top = 8, bottom = 14))
        for (b in listOf(R.string.pw_b1, R.string.pw_b2, R.string.pw_b3)) col.addView(Ui.row(this).apply {
            setPadding(dp(8), dp(7), 0, dp(7))
            addView(Ui.icon(context, R.drawable.ic_check, skin.gold, 20), LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(12) })
            addView(Ui.text(context, getString(b), 15.5f, 500), LinearLayout.LayoutParams(0, -2, 1f))
        })
        for (p in listOf(Plan.YEARLY, Plan.MONTHLY, Plan.LIFETIME)) col.addView(planRow(p), Ui.lp(this, top = 10))
        val offer = Billing.offers[plan]
        val cta = when {
            offer == null -> getString(R.string.pw_unavailable)
            offer.trialDays > 0 -> getString(R.string.pw_trial, offer.trialDays)
            else -> getString(R.string.pw_continue)
        }
        col.addView(Ui.button(this, cta, fill = skin.gold, on = skin.onGold) {
            if (!Billing.buy(this, plan, source)) Ui.toast(this, R.string.pw_unavailable)
        }.apply { alpha = if (offer == null) 0.6f else 1f }, Ui.lp(this, top = 18))
        col.addView(Ui.text(this, getString(R.string.restore_purchases), 14f, 600).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(16), 0, dp(8))
            setOnClickListener { Billing.refresh { ok -> Ui.toast(this@PaywallActivity, if (ok) R.string.restore_pro_ok else R.string.restore_pro_none) } }
        })
        col.addView(Ui.muted(this, getString(R.string.pw_legal), 11.5f).apply { gravity = Gravity.CENTER; setPadding(dp(8), dp(6), dp(8), dp(4)) })
        col.addView(Ui.row(this).apply {
            gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(24))
            addView(link(R.string.terms, "/terms")); addView(link(R.string.privacy_policy, "/privacy"))
        })
    }

    private fun link(label: Int, path: String): View = Ui.text(this, getString(label), 12.5f, 600, Skin.current.muted).apply {
        setPadding(dp(12), dp(12), dp(12), dp(12))
        setOnClickListener { runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(AppConfig.SITE + path))) } }
    }

    private fun planRow(p: Plan): LinearLayout {
        val skin = Skin.current
        val o = Billing.offers[p]
        val sel = p == plan
        return Ui.row(this).apply {
            setPadding(dp(18), dp(16), dp(18), dp(16))
            background = Ui.shape(context, if (sel) (skin.gold and 0x00FFFFFF) or 0x33000000 else skin.card, skin.radius - 2f, if (sel) skin.gold else skin.rim)
            val c = Ui.column(context)
            c.addView(Ui.text(context, getString(when (p) { Plan.YEARLY -> R.string.plan_yearly; Plan.MONTHLY -> R.string.plan_monthly; Plan.LIFETIME -> R.string.plan_lifetime }), 16.5f, 700))
            c.addView(Ui.muted(context, when (p) {
                Plan.YEARLY -> if ((o?.trialDays ?: 0) > 0) getString(R.string.plan_yearly_trial, o!!.trialDays) else getString(R.string.plan_yearly_sub)
                Plan.MONTHLY -> getString(R.string.plan_monthly_sub)
                Plan.LIFETIME -> getString(R.string.plan_lifetime_sub)
            }, 12.5f).apply { setPadding(0, dp(3), 0, 0) })
            addView(c, LinearLayout.LayoutParams(0, -2, 1f))
            if (p == Plan.YEARLY) addView(Ui.text(context, getString(R.string.best_value), 11f, 700, skin.onGold).apply {
                setPadding(dp(8), dp(4), dp(8), dp(4)); background = Ui.shape(context, skin.gold, 99f)
            }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(10) })
            addView(Ui.text(context, o?.price ?: "—", 17f, 700))
            isSelected = sel
            setOnClickListener { plan = p; Analytics.event("paywall_plan", "plan" to p.id); build() }
        }
    }

    companion object {
        fun open(c: Context, source: String) = c.startActivity(Intent(c, PaywallActivity::class.java).putExtra("source", source))
    }
}
