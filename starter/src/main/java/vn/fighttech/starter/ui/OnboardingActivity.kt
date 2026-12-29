package vn.fighttech.starter.ui

import android.app.Activity
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import vn.fighttech.kit.analytics.Analytics
import vn.fighttech.starter.R
import vn.fighttech.starter.billing.Billing
import vn.fighttech.starter.core.AppConfig
import vn.fighttech.starter.core.Prefs
import vn.fighttech.starter.ui.Ui.dp

/**
 * First run: a few pages that say what the app does, then Home. The pages are data ([steps]); a new app edits the
 * list and the strings. A step that needs something from the user (a permission, a choice) gets its own view in
 * [page]. No ad, no consent form and no permission prompt happens here.
 */
class OnboardingActivity : Activity() {
    class Step(val icon: Int, val title: Int, val body: Int)

    private val steps = listOf(
        Step(R.drawable.ic_star, R.string.ob_1_title, R.string.ob_1_body),
        Step(R.drawable.ic_chart, R.string.ob_2_title, R.string.ob_2_body),
        Step(R.drawable.ic_palette, R.string.ob_3_title, R.string.ob_3_body),
    )
    private var index = 0
    private lateinit var root: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        index = savedInstanceState?.getInt("index") ?: 0
        root = Ui.column(this, 24, 16).apply { background = Ui.backdrop() }
        setContentView(root)
        Ui.edgeToEdge(this, root)
        Ui.onBack(this, ::handleBack)
        Analytics.event("onboarding_start")
        build()
    }

    override fun onSaveInstanceState(outState: Bundle) { super.onSaveInstanceState(outState); outState.putInt("index", index) }

    /** Back goes to the page before; on the first page it leaves the app. */
    private fun handleBack(): Boolean { if (index == 0) return false; index--; build(); return true }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { if (!handleBack()) @Suppress("DEPRECATION") super.onBackPressed() }

    private fun build() {
        val skin = Skin.current
        val last = index == steps.lastIndex
        root.removeAllViews()
        root.addView(Ui.row(this).apply {
            gravity = Gravity.END
            addView(Ui.text(context, getString(R.string.ob_skip), 15f, 600, skin.muted).apply {
                setPadding(dp(12), dp(12), dp(12), dp(12))
                visibility = if (last) View.INVISIBLE else View.VISIBLE
                setOnClickListener { finishOnboarding(skipped = true) }
            })
        })
        root.addView(page(steps[index]), LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(Ui.row(this).apply {
            gravity = Gravity.CENTER
            steps.indices.forEach { i ->
                addView(View(context).apply {
                    background = GradientDrawable().apply { cornerRadius = dp(4).toFloat(); setColor(if (i == index) skin.accent else skin.muted and 0x55FFFFFF) }
                }, LinearLayout.LayoutParams(dp(if (i == index) 22 else 8), dp(8)).apply { marginStart = dp(4); marginEnd = dp(4) })
            }
        }, Ui.lp(this, bottom = 22))
        root.addView(Ui.button(this, getString(if (last) R.string.ob_start else R.string.ob_next)) {
            if (last) finishOnboarding(skipped = false) else { index++; Analytics.event("onboarding_step", "step" to index); build() }
        }, Ui.lp(this, bottom = 8))
    }

    private fun page(step: Step): View = Ui.column(this).apply {
        gravity = Gravity.CENTER
        val skin = Skin.current
        addView(FrameLayout(context).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor((skin.accent and 0x00FFFFFF) or 0x33000000); setStroke(dp(1), skin.rim) }
            addView(Ui.icon(context, step.icon, skin.accent, 56), FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER))
        }, LinearLayout.LayoutParams(dp(132), dp(132)))
        addView(Ui.title(context, getString(step.title)).apply { gravity = Gravity.CENTER }, Ui.lp(context, top = 36))
        addView(Ui.muted(context, getString(step.body), 16f).apply { gravity = Gravity.CENTER }, Ui.lp(context, top = 14, start = 8, end = 8))
        alpha = 0f; translationY = dp(12).toFloat()
        animate().alpha(1f).translationY(0f).setDuration(220).start()
    }

    private fun finishOnboarding(skipped: Boolean) {
        Prefs.onboarded = true
        Analytics.event("onboarding_done", "skipped" to skipped, "step" to index)
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP))
        if (AppConfig.PAYWALL_AFTER_ONBOARDING && !Billing.isPro) PaywallActivity.open(this, "onboarding")
        finish()
    }
}
