package vn.fighttech.starter.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import vn.fighttech.kit.analytics.Analytics
import vn.fighttech.starter.BuildConfig
import vn.fighttech.starter.R
import vn.fighttech.starter.ads.Ads
import vn.fighttech.starter.billing.Billing
import vn.fighttech.starter.core.AppConfig
import vn.fighttech.starter.core.Prefs
import vn.fighttech.starter.ui.Ui.dp

/** Pro, the look, a few switches, and the links Play expects every app to have (privacy, terms, ad choices). */
class SettingsScreen(private val a: MainActivity) {
    private val skin = Skin.current

    fun view(): View {
        val col = Ui.column(a, 20, 12)
        col.addView(Ui.title(a, a.getString(R.string.set_title), 26f), Ui.lp(a, top = 8))

        col.addView(Ui.card(a,
            if (Billing.isPro) Ui.item(a, R.drawable.ic_crown, a.getString(R.string.set_pro), a.getString(R.string.set_pro_on), trailing = Ui.proMark(a))
            else Ui.item(a, R.drawable.ic_crown, a.getString(R.string.set_pro), a.getString(R.string.set_pro_sub)) { PaywallActivity.open(a, "settings") },
            Ui.item(a, R.drawable.ic_restore, a.getString(R.string.restore_purchases)) {
                Billing.refresh { ok -> Ui.toast(a, if (ok) R.string.restore_pro_ok else R.string.restore_pro_none) }
            },
        ), Ui.lp(a, top = 18))

        col.addView(Ui.section(a, a.getString(R.string.set_sec_look)))
        col.addView(Ui.card(a, skins(),
            Ui.item(a, R.drawable.ic_language, a.getString(R.string.set_language), a.getString(R.string.set_language_sub)) { openLanguage() },
        ))

        col.addView(Ui.section(a, a.getString(R.string.set_sec_general)))
        col.addView(Ui.card(a,
            Ui.item(a, R.drawable.ic_bolt, a.getString(R.string.set_haptics), trailing = Ui.toggle(a, Prefs.haptics) { Prefs.haptics = it }),
            Ui.item(a, R.drawable.ic_play, a.getString(R.string.set_tutorial)) { a.startTour() },
        ))

        col.addView(Ui.section(a, a.getString(R.string.set_sec_about)))
        val about = Ui.card(a,
            Ui.item(a, R.drawable.ic_star, a.getString(R.string.set_rate)) { rate() },
            Ui.item(a, R.drawable.ic_share, a.getString(R.string.set_share)) { share() },
            Ui.item(a, R.drawable.ic_mail, a.getString(R.string.set_feedback)) { feedback() },
            Ui.item(a, R.drawable.ic_shield, a.getString(R.string.privacy_policy)) { open(AppConfig.SITE + "/privacy") },
            Ui.item(a, R.drawable.ic_doc, a.getString(R.string.terms)) { open(AppConfig.SITE + "/terms") },
        )
        // Only where the law gives the user this choice (UMP decides); showing it elsewhere opens an empty form.
        if (Ads.enabled && Ads.privacyOptionsRequired(a)) about.addView(
            Ui.item(a, R.drawable.ic_shield, a.getString(R.string.set_privacy_options)) { Ads.privacyOptions(a) })
        col.addView(about)

        if (BuildConfig.DEBUG) {
            col.addView(Ui.section(a, a.getString(R.string.set_sec_debug)))
            col.addView(Ui.card(a,
                Ui.item(a, R.drawable.ic_bug, a.getString(R.string.set_debug_pro), trailing = Ui.toggle(a, Prefs.debugPro) { Billing.debugSetPro(it) }),
                Ui.item(a, R.drawable.ic_play, a.getString(R.string.set_debug_reset)) {
                    Prefs.onboarded = false
                    a.startActivity(Intent(a, OnboardingActivity::class.java)); a.finish()
                },
            ))
        }

        col.addView(Ui.muted(a, a.getString(R.string.set_version, BuildConfig.VERSION_NAME), 12.5f).apply { gravity = Gravity.CENTER }, Ui.lp(a, top = 22, bottom = 20))
        return Ui.scroll(a, col)
    }

    /** One swatch per [Skin]; choosing one rebuilds the window in it. */
    private fun skins(): View = Ui.column(a, 14, 12).apply {
        addView(Ui.text(a, a.getString(R.string.set_skin), 15.5f, 600))
        addView(Ui.row(a).apply {
            for (sk in Skin.all) {
                val on = sk.id == skin.id
                addView(Ui.column(a).apply {
                    gravity = Gravity.CENTER
                    addView(View(a).apply {
                        background = Ui.shape(a, sk.bg, 16f).apply { setStroke(a.dp(if (on) 2 else 1), if (on) skin.accent else skin.muted and 0x66FFFFFF) }
                        foreground = android.graphics.drawable.InsetDrawable(Ui.shape(a, sk.accent, 99f), a.dp(16))
                    }, LinearLayout.LayoutParams(a.dp(56), a.dp(56)))
                    addView(Ui.text(a, a.getString(sk.title), 12.5f, if (on) 700 else 500, if (on) skin.text else skin.muted).apply { gravity = Gravity.CENTER; setPadding(a.dp(2), a.dp(8), a.dp(2), 0) })
                    contentDescription = a.getString(sk.title)
                    isSelected = on
                    setOnClickListener { if (!on) { Analytics.event("skin_select", "skin" to sk.id); Prefs.skin = sk.id } }
                }, LinearLayout.LayoutParams(0, -2, 1f))
            }
        }, Ui.lp(a, top = 12))
    }

    private fun open(url: String) = runCatching { a.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }

    private val storeUrl get() = "https://play.google.com/store/apps/details?id=${a.packageName}"

    /**
     * The store page, not Play's in-app sheet: Play may decide not to show the sheet, and a row that does nothing
     * when tapped is a bug to the user. The sheet is asked for after successes (Feature.success in HomeScreen).
     */
    private fun rate() = open(storeUrl)

    private fun share() = runCatching {
        a.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, a.getString(R.string.set_share_text, a.getString(R.string.app_name), storeUrl)), null))
    }

    private fun feedback() = runCatching {
        a.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${AppConfig.SUPPORT_EMAIL}"))
            .putExtra(Intent.EXTRA_SUBJECT, "${a.getString(R.string.app_name)} ${BuildConfig.VERSION_NAME} (Android ${Build.VERSION.RELEASE}, ${Build.MODEL})"))
    }

    private fun openLanguage() = runCatching {
        if (Build.VERSION.SDK_INT >= 33) a.startActivity(Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.parse("package:${a.packageName}")))
        else a.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.packageName}")))
    }
}
