package vn.fighttech.starter.core

import android.content.Context
import android.content.SharedPreferences

/** Every setting of the app in one SharedPreferences file. Read anywhere, written on the main thread. */
object Prefs {
    private lateinit var sp: SharedPreferences
    private val listeners = mutableListOf<() -> Unit>()

    fun init(context: Context) {
        if (::sp.isInitialized) return
        sp = context.applicationContext.getSharedPreferences("starter", Context.MODE_PRIVATE)
    }

    fun addListener(l: () -> Unit) { listeners += l }
    fun removeListener(l: () -> Unit) { listeners -= l }
    private fun changed() = listeners.toList().forEach { it() }
    private fun put(block: SharedPreferences.Editor.() -> Unit) { sp.edit().apply(block).apply(); changed() }

    // --- lifecycle
    var onboarded: Boolean get() = sp.getBoolean("onboarded", false); set(v) = put { putBoolean("onboarded", v) }
    /** Times the user finished the app's main action. No ad SDK starts before the first one. */
    var coreUses: Int get() = sp.getInt("core_uses", 0); set(v) = put { putInt("core_uses", v) }

    /** The tour on Home (ui/Coach.kt) was finished or skipped. */
    var tutorialDone: Boolean get() = sp.getBoolean("tutorial_done", false); set(v) = put { putBoolean("tutorial_done", v) }

    // --- Pro
    /** Last answer from Play, so Pro does not flicker offline. Written by Billing only. */
    var proCache: Boolean get() = sp.getBoolean("pro", false); set(v) = put { putBoolean("pro", v) }
    /** Debug builds only (Settings → Debug build). */
    var debugPro: Boolean get() = sp.getBoolean("debug_pro", false); set(v) = put { putBoolean("debug_pro", v) }
    /** Pro items opened one at a time with a rewarded ad. */
    var unlocked: Set<String>
        get() = sp.getStringSet("unlocked", emptySet()) ?: emptySet()
        set(v) = put { putStringSet("unlocked", v) }

    // --- look and behaviour
    /** Empty until the user picks a theme: the app then follows the phone's light or dark mode (ui/Skin.kt). */
    var skin: String get() = sp.getString("skin", "") ?: ""; set(v) = put { putString("skin", v) }
    var haptics: Boolean get() = sp.getBoolean("haptics", true); set(v) = put { putBoolean("haptics", v) }

    // --- demo content
    var selectedItem: String get() = sp.getString("item", "classic") ?: "classic"; set(v) = put { putString("item", v) }
    /** [UsageLog] in its text form. */
    var usage: String get() = sp.getString("usage", "") ?: ""; set(v) = put { putString("usage", v) }
}
