package vn.fighttech.starter.ui

import android.content.res.Configuration
import android.content.res.Resources
import vn.fighttech.starter.R
import vn.fighttech.starter.core.Prefs

/**
 * The look of the whole app in one value: colours, corner radius, type weight, and whether the system bar icons
 * must be dark. Screens never hold a colour of their own; they ask [Ui], which reads [Skin.current].
 *
 * A new app in a different style changes this file and nothing else: edit the two Simple skins (the default on
 * first run, light or dark with the phone), delete the ones it does not want, or add more for the theme picker.
 */
class Skin(
    val id: String,
    val title: Int,
    /** Window background, and the two soft colour orbs drawn over it (0 = flat background). */
    val bg: Int, val orbA: Int, val orbB: Int,
    /** Cards and rows: fill, hairline rim, corner radius in dp. */
    val card: Int, val rim: Int, val radius: Float,
    val text: Int, val muted: Int,
    val accent: Int, val onAccent: Int,
    /** The Pro colour (crown, selected plan, paywall button) and the text drawn on it. */
    val gold: Int, val onGold: Int,
    val titleWeight: Int,
    /** True on a light background: status and navigation bar icons turn dark. */
    val light: Boolean,
) {
    companion object {
        val all = listOf(
            // The default: flat, black on white, no rims and no colour of its own, so the content carries the screen.
            Skin("simple", R.string.skin_simple,
                bg = 0xFFFFFFFF.toInt(), orbA = 0, orbB = 0,
                card = 0xFFF4F4F4.toInt(), rim = 0, radius = 20f,
                text = 0xFF0D0D0D.toInt(), muted = 0xFF6E6E6E.toInt(),
                accent = 0xFF0D0D0D.toInt(), onAccent = 0xFFFFFFFF.toInt(),
                gold = 0xFF0D0D0D.toInt(), onGold = 0xFFFFFFFF.toInt(), titleWeight = 600, light = true),
            // The same look when the phone is in dark mode.
            Skin("simple_dark", R.string.skin_simple_dark,
                bg = 0xFF212121.toInt(), orbA = 0, orbB = 0,
                card = 0xFF2F2F2F.toInt(), rim = 0, radius = 20f,
                text = 0xFFECECEC.toInt(), muted = 0xFFB4B4B4.toInt(),
                accent = 0xFFFFFFFF.toInt(), onAccent = 0xFF0D0D0D.toInt(),
                gold = 0xFFFFFFFF.toInt(), onGold = 0xFF0D0D0D.toInt(), titleWeight = 600, light = false),
            // Two examples of a stronger style, to show how far one Skin goes.
            Skin("night", R.string.skin_night,
                bg = 0xFF070B18.toInt(), orbA = 0xFF3D8BFF.toInt(), orbB = 0xFF8C6CFF.toInt(),
                card = 0x1AFFFFFF, rim = 0x2EFFFFFF, radius = 24f,
                text = 0xFFF4F7FF.toInt(), muted = 0xB3DCE4FF.toInt(),
                accent = 0xFF3D8BFF.toInt(), onAccent = 0xFFFFFFFF.toInt(),
                gold = 0xFFFFC94D.toInt(), onGold = 0xFF241A00.toInt(), titleWeight = 700, light = false),
            Skin("candy", R.string.skin_candy,
                bg = 0xFFFFF1F6.toInt(), orbA = 0xFFFF8FB8.toInt(), orbB = 0xFFB69CFF.toInt(),
                card = 0xCCFFFFFF.toInt(), rim = 0x33FF6FA5, radius = 30f,
                text = 0xFF3A2440.toInt(), muted = 0xFF8A6E90.toInt(),
                accent = 0xFFFF4F93.toInt(), onAccent = 0xFFFFFFFF.toInt(),
                gold = 0xFFFF9F1C.toInt(), onGold = 0xFFFFFFFF.toInt(), titleWeight = 800, light = true),
        )

        /** The user's choice; until they make one, Simple in the phone's light or dark mode. */
        val current: Skin get() = all.firstOrNull { it.id == Prefs.skin } ?: all.first { it.id == if (systemDark()) "simple_dark" else "simple" }

        private fun systemDark() =
            Resources.getSystem().configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    }
}
