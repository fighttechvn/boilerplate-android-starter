package vn.fighttech.starter.ui

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import vn.fighttech.starter.R
import vn.fighttech.starter.core.Prefs

/**
 * Small view builders, so screens are written in code (no XML layouts) and always in the current [Skin].
 * Everything a screen shows should come from here; a colour or radius typed into a screen will not follow the skin.
 */
object Ui {
    private val s get() = Skin.current

    fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun Context.dpF(v: Float) = v * resources.displayMetrics.density

    fun font(weight: Int = 400): Typeface =
        if (Build.VERSION.SDK_INT >= 28) Typeface.create(Typeface.DEFAULT, weight, false)
        else Typeface.create(Typeface.DEFAULT, if (weight >= 600) Typeface.BOLD else Typeface.NORMAL)

    fun shape(ctx: Context, fill: Int, radius: Float = s.radius, rim: Int = 0): GradientDrawable = GradientDrawable().apply {
        cornerRadius = ctx.dpF(radius); setColor(fill)
        if (rim != 0) setStroke(ctx.dp(1), rim)
    }

    /** The skin's card surface. */
    fun surface(ctx: Context, radius: Float = s.radius) = shape(ctx, s.card, radius, s.rim)

    /** [base] with a touch ripple clipped to [mask] (an opaque shape; needed when [base] is transparent). */
    fun ripple(base: Drawable, mask: Drawable? = null): Drawable =
        RippleDrawable(ColorStateList.valueOf(if (s.light) 0x22000000 else 0x33FFFFFF), base, mask)

    fun text(ctx: Context, t: CharSequence, size: Float = 15f, weight: Int = 400, color: Int = s.text): TextView = TextView(ctx).apply {
        text = t; setTextSize(TypedValue.COMPLEX_UNIT_SP, size); typeface = font(weight); setTextColor(color)
        includeFontPadding = false; setLineSpacing(0f, 1.15f)
    }

    fun title(ctx: Context, t: CharSequence, size: Float = 28f) = text(ctx, t, size, s.titleWeight)
    fun muted(ctx: Context, t: CharSequence, size: Float = 14f) = text(ctx, t, size, 400, s.muted)

    /** A pill button: filled ([primary]) or a card-coloured outline. */
    fun button(ctx: Context, t: CharSequence, primary: Boolean = true, fill: Int = s.accent, on: Int = s.onAccent, onClick: () -> Unit): TextView =
        text(ctx, t, 16f, 600, if (primary) on else s.text).apply {
            gravity = Gravity.CENTER
            minHeight = ctx.dp(52)
            setPadding(ctx.dp(22), ctx.dp(14), ctx.dp(22), ctx.dp(14))
            background = ripple(if (primary) shape(ctx, fill, 99f) else shape(ctx, s.card, 99f, s.rim))
            setOnClickListener { tick(this); onClick() }
        }

    fun icon(ctx: Context, res: Int, tint: Int = s.text, sizeDp: Int = 22): ImageView = ImageView(ctx).apply {
        setImageResource(res); setColorFilter(tint)
        layoutParams = LinearLayout.LayoutParams(ctx.dp(sizeDp), ctx.dp(sizeDp))
    }

    /** Round icon button, 44dp so it is easy to hit. */
    fun iconButton(ctx: Context, res: Int, desc: Int, onClick: () -> Unit): ImageView = ImageView(ctx).apply {
        setImageResource(res); setColorFilter(s.text); contentDescription = ctx.getString(desc)
        setPadding(ctx.dp(11), ctx.dp(11), ctx.dp(11), ctx.dp(11))
        background = ripple(GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(s.card); setStroke(ctx.dp(1), s.rim) })
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(ctx.dp(44), ctx.dp(44))
    }

    fun column(ctx: Context, padH: Int = 0, padV: Int = 0): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL; setPadding(ctx.dp(padH), ctx.dp(padV), ctx.dp(padH), ctx.dp(padV))
    }

    fun row(ctx: Context): LinearLayout = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }

    /** LinearLayout params with margins in dp. */
    fun lp(ctx: Context, w: Int = ViewGroup.LayoutParams.MATCH_PARENT, h: Int = ViewGroup.LayoutParams.WRAP_CONTENT, weight: Float = 0f,
           top: Int = 0, bottom: Int = 0, start: Int = 0, end: Int = 0): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(w, h, weight).apply {
            topMargin = ctx.dp(top); bottomMargin = ctx.dp(bottom); marginStart = ctx.dp(start); marginEnd = ctx.dp(end)
        }

    /** A settings-style row: icon, title and subtitle, a trailing view or a chevron; the whole row is the target. */
    fun item(ctx: Context, icon: Int, title: CharSequence, sub: CharSequence? = null, trailing: View? = null, onClick: (() -> Unit)? = null): LinearLayout =
        row(ctx).apply {
            minimumHeight = ctx.dp(60)
            setPadding(ctx.dp(14), ctx.dp(12), ctx.dp(14), ctx.dp(12))
            if (icon != 0) addView(FrameLayout(ctx).apply {
                background = shape(ctx, (s.accent and 0x00FFFFFF) or 0x26000000, 12f)
                addView(ImageView(ctx).apply { setImageResource(icon); setColorFilter(s.accent) }, FrameLayout.LayoutParams(ctx.dp(20), ctx.dp(20), Gravity.CENTER))
            }, LinearLayout.LayoutParams(ctx.dp(38), ctx.dp(38)).apply { marginEnd = ctx.dp(14) })
            val col = column(ctx)
            col.addView(text(ctx, title, 15.5f, 600))
            if (sub != null) col.addView(muted(ctx, sub, 13f).apply { setPadding(0, ctx.dp(3), 0, 0) })
            addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (trailing != null) addView(trailing, LinearLayout.LayoutParams(-2, -2).apply { marginStart = ctx.dp(10) })
            else if (onClick != null) addView(icon(ctx, R.drawable.ic_chevron_right, s.muted, 20))
            // A row with a switch and nothing else to do flips it, wherever it is touched.
            val tap = onClick ?: (trailing as? Switch)?.let { sw -> { sw.toggle() } }
            if (tap != null) { background = ripple(shape(ctx, Color.TRANSPARENT, s.radius - 4f), shape(ctx, Color.WHITE, s.radius - 4f)); setOnClickListener { tick(this); tap() } }
        }

    fun card(ctx: Context, vararg children: View): LinearLayout = column(ctx).apply {
        background = surface(ctx); setPadding(ctx.dp(4), ctx.dp(4), ctx.dp(4), ctx.dp(4))
        children.forEach { addView(it) }
    }

    fun section(ctx: Context, t: CharSequence): TextView = text(ctx, t.toString().uppercase(), 12.5f, 700, s.muted).apply {
        letterSpacing = 0.1f; setPadding(ctx.dp(6), ctx.dp(22), 0, ctx.dp(10))
    }

    fun toggle(ctx: Context, on: Boolean, onChange: (Boolean) -> Unit): Switch = Switch(ctx).apply {
        isChecked = on
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        // On: the accent colour on a paler track of it, so the state reads without relying on position alone.
        thumbTintList = ColorStateList(states, intArrayOf(s.accent, if (s.light) 0xFFFAFAFA.toInt() else 0xFFB8B8B8.toInt()))
        trackTintList = ColorStateList(states, intArrayOf((s.accent and 0x00FFFFFF) or 0x80000000.toInt(), if (s.light) 0x44000000 else 0x55FFFFFF))
        setOnCheckedChangeListener { _, b -> onChange(b) }
    }

    fun scroll(ctx: Context, child: View): ScrollView = ScrollView(ctx).apply {
        isVerticalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; isFillViewport = true; addView(child)
    }

    /** The small Pro mark on something a free user cannot use yet. */
    fun proMark(ctx: Context, lock: Boolean = false): ImageView = ImageView(ctx).apply {
        setImageResource(if (lock) R.drawable.ic_lock else R.drawable.ic_crown); setColorFilter(s.onGold)
        setPadding(ctx.dp(5), ctx.dp(5), ctx.dp(5), ctx.dp(5))
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(s.gold) }
        contentDescription = ctx.getString(R.string.pro)
        layoutParams = LinearLayout.LayoutParams(ctx.dp(24), ctx.dp(24))
    }

    /**
     * Edge to edge: the window draws behind the system bars, bar icons follow the skin, and [v] gets the bar
     * insets as padding on top of its own.
     */
    fun edgeToEdge(a: Activity, v: View, top: Boolean = true, bottom: Boolean = true) {
        a.window.statusBarColor = Color.TRANSPARENT; a.window.navigationBarColor = Color.TRANSPARENT
        var flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        if (s.light) flags = flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        @Suppress("DEPRECATION")
        a.window.decorView.systemUiVisibility = flags
        val l = v.paddingLeft; val t = v.paddingTop; val r = v.paddingRight; val b = v.paddingBottom
        v.setOnApplyWindowInsetsListener { view, ins ->
            val (it, ib) = if (Build.VERSION.SDK_INT >= 30) ins.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()).let { i -> i.top to i.bottom }
            else @Suppress("DEPRECATION") (ins.systemWindowInsetTop to ins.systemWindowInsetBottom)
            view.setPadding(l, t + if (top) it else 0, r, b + if (bottom) ib else 0); ins
        }
        v.requestApplyInsets()
    }

    /** The skin's window background: its colour with two soft orbs, or flat when the skin has none. */
    fun backdrop(a: Int = s.orbA, b: Int = s.orbB): Drawable = object : Drawable() {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val bg = s.bg
        private val strong = if (s.light) 0x59000000 else 0x66000000
        override fun draw(c: Canvas) {
            val w = bounds.width().toFloat(); val h = bounds.height().toFloat()
            c.drawColor(bg)
            if (a != 0) {
                p.shader = RadialGradient(w * 0.1f, h * 0.08f, w * 0.9f, (a and 0x00FFFFFF) or strong, a and 0x00FFFFFF, Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, w, h, p)
            }
            if (b != 0) {
                p.shader = RadialGradient(w * 0.95f, h * 0.55f, w * 0.85f, (b and 0x00FFFFFF) or (strong - 0x19000000), b and 0x00FFFFFF, Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, w, h, p)
            }
        }
        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(cf: ColorFilter?) {}
        @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.OPAQUE
    }

    /**
     * Back, the same on every Android version. With predictive back (Android 13+, on by default from 16)
     * Activity.onBackPressed is no longer called, so an activity that does something of its own on Back registers
     * here in onCreate and also forwards onBackPressed to the same [handle] for older phones.
     * [handle] returns true when it used the press; otherwise the activity closes.
     */
    fun onBack(a: Activity, handle: () -> Boolean) {
        if (Build.VERSION.SDK_INT >= 33) a.onBackInvokedDispatcher.registerOnBackInvokedCallback(
            android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT) { if (!handle()) a.finishAfterTransition() }
    }

    /** The system dialog that matches the skin: light on a light skin, dark on a dark one. */
    fun dialogTheme(): Int = if (s.light) android.R.style.Theme_DeviceDefault_Light_Dialog_Alert else android.R.style.Theme_DeviceDefault_Dialog_Alert

    /** The short tap vibration, when the user left it on. */
    fun tick(v: View) { if (Prefs.haptics) v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }

    fun toast(ctx: Context, res: Int) = Toast.makeText(ctx, res, Toast.LENGTH_SHORT).show()
}
