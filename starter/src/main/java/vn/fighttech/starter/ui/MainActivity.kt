package vn.fighttech.starter.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import vn.fighttech.kit.analytics.Analytics
import vn.fighttech.starter.R
import vn.fighttech.starter.ads.Ads
import vn.fighttech.starter.billing.Billing
import vn.fighttech.starter.core.Prefs
import vn.fighttech.starter.ui.Ui.dp

/**
 * The app's one main window: a content area, the banner slot and three tabs. A tab is a function that builds a
 * view ([HomeScreen], [DashboardScreen], [SettingsScreen]); the current one is built again whenever a setting or
 * Pro changes, so no screen keeps state that can go stale. A fourth tab is one more entry in [Tab].
 */
class MainActivity : Activity() {
    enum class Tab(val icon: Int, val label: Int) {
        HOME(R.drawable.ic_home, R.string.tab_home),
        DASHBOARD(R.drawable.ic_chart, R.string.tab_dashboard),
        SETTINGS(R.drawable.ic_settings, R.string.tab_settings),
    }

    private var tab = Tab.HOME
    private var coach: Coach? = null
    private var skinId = ""
    private lateinit var content: FrameLayout
    private lateinit var bar: LinearLayout
    private val refresh: () -> Unit = { runOnUiThread { if (!isFinishing) { if (skinId != Skin.current.id) recreate() else show(animate = false) } } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Prefs.onboarded) {
            startActivity(Intent(this, OnboardingActivity::class.java)); finish(); return
        }
        tab = Tab.entries.getOrElse(savedInstanceState?.getInt("tab") ?: 0) { Tab.HOME }
        skinId = Skin.current.id
        val root = Ui.column(this).apply { background = Ui.backdrop() }
        content = FrameLayout(this)
        bar = Ui.row(this)
        root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(Ads.banner(this), LinearLayout.LayoutParams(-1, -2))
        root.addView(bar, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)
        Ui.edgeToEdge(this, root)
        Prefs.addListener(refresh); Billing.addListener(refresh)
        Ui.onBack(this, ::handleBack)
        show(animate = false)
        if (!Prefs.tutorialDone) content.post { startTour() }
    }

    /** The first-run tour of Home (ui/Coach.kt). Also started from Settings. */
    fun startTour() {
        if (isFinishing || coach?.showing == true) return
        if (tab != Tab.HOME) { tab = Tab.HOME; show(animate = false) }
        Analytics.event("tutorial_start")
        coach = Coach(this, listOf(
            Coach.Step("coach_action", R.string.coach_1_title, R.string.coach_1_body),
            Coach.Step("coach_locked", R.string.coach_2_title, R.string.coach_2_body),
            Coach.Step("coach_dashboard", R.string.coach_3_title, R.string.coach_3_body),
        )) { skipped, step ->
            coach = null
            Analytics.event("tutorial_done", "skipped" to skipped, "step" to step)
            if (!Prefs.tutorialDone) Prefs.tutorialDone = true
        }.also { c -> content.post { c.start() } }
    }

    override fun onDestroy() { Prefs.removeListener(refresh); Billing.removeListener(refresh); super.onDestroy() }

    override fun onSaveInstanceState(outState: Bundle) { super.onSaveInstanceState(outState); outState.putInt("tab", tab.ordinal) }

    override fun onResume() {
        super.onResume()
        // A subscription can end while the app is in the background.
        Billing.refresh()
    }

    /** Back closes the tour first, then returns to Home, then leaves the app. */
    private fun handleBack(): Boolean {
        coach?.takeIf { it.showing }?.let { it.dismiss(skipped = true); return true }
        if (tab != Tab.HOME) { select(Tab.HOME); return true }
        return false
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { if (!handleBack()) @Suppress("DEPRECATION") super.onBackPressed() }

    fun select(t: Tab) {
        if (t == tab) return
        tab = t
        Analytics.event("tab_open", "tab" to t.name.lowercase())
        show(animate = true)
    }

    private fun show(animate: Boolean) {
        val scrollY = (content.getChildAt(0) as? android.widget.ScrollView)?.scrollY ?: 0
        val view: View = when (tab) {
            Tab.HOME -> HomeScreen(this).view()
            Tab.DASHBOARD -> DashboardScreen(this).view()
            Tab.SETTINGS -> SettingsScreen(this).view()
        }
        content.removeAllViews()
        content.addView(view)
        if (animate) { view.alpha = 0f; view.animate().alpha(1f).setDuration(160).start() }
        // Built again after a change: stay where the user was.
        else (view as? android.widget.ScrollView)?.post { view.scrollTo(0, scrollY) }
        buildBar()
    }

    private fun buildBar() {
        val skin = Skin.current
        bar.removeAllViews()
        bar.setPadding(dp(10), dp(6), dp(10), dp(8))
        for (t in Tab.entries) {
            val on = t == tab
            val color = if (on) skin.accent else skin.muted
            bar.addView(Ui.column(this).apply {
                gravity = Gravity.CENTER
                minimumHeight = dp(54)
                background = Ui.ripple(Ui.shape(context, 0, 16f), Ui.shape(context, 0xFFFFFFFF.toInt(), 16f))
                addView(Ui.icon(context, t.icon, color, 24))
                addView(Ui.text(context, getString(t.label), 11.5f, if (on) 700 else 500, color).apply { gravity = Gravity.CENTER; setPadding(0, dp(4), 0, 0) })
                contentDescription = getString(t.label)
                if (t == Tab.DASHBOARD) tag = "coach_dashboard"
                isSelected = on
                setOnClickListener { Ui.tick(this); select(t) }
            }, LinearLayout.LayoutParams(0, -2, 1f))
        }
    }
}
