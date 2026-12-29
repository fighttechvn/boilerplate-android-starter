package vn.fighttech.starter.ui

import android.app.Activity
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.LinearLayout
import vn.fighttech.starter.R
import vn.fighttech.starter.ui.Ui.dp

/**
 * The first-run tour: the screen dims, one control stays lit, and a bubble beside it says what it does.
 *
 * A step names its control by view tag, not by reference, because screens are built again whenever a setting
 * changes; the tour looks the tag up on every frame, so it follows the control through a rebuild, a scroll or a
 * rotation. A step whose control is not on screen (the Pro pill for a Pro user) is skipped.
 *
 * To add a step: give the view a tag (`view.tag = "coach_x"`) and add a [Step] to the list in MainActivity.
 */
class Coach(private val a: Activity, private val steps: List<Step>, private val onEnd: (skipped: Boolean, step: Int) -> Unit) {
    class Step(val tag: String, val title: Int, val body: Int)

    private val skin = Skin.current
    private val content get() = a.findViewById<FrameLayout>(android.R.id.content)
    private val overlay = Overlay()
    private var index = 0

    val showing get() = overlay.parent != null

    fun start() {
        index = -1
        content.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        next()
    }

    /** Ends the tour; [skipped] when the user left before the last step. */
    fun dismiss(skipped: Boolean) {
        if (!showing) return
        content.removeView(overlay)
        onEnd(skipped, index)
    }

    private fun target(i: Int): View? = content.getChildAt(0)?.findViewWithTag<View>(steps[i].tag)?.takeIf { it.isShown }

    private fun next() {
        var i = index + 1
        while (i < steps.size && target(i) == null) i++
        if (i >= steps.size) { dismiss(skipped = false); return }
        index = i
        // Bring the control on screen first; the hole follows it on the next frame.
        target(i)?.let { it.requestRectangleOnScreen(Rect(0, -a.dp(24), it.width, it.height + a.dp(24)), false) }
        overlay.show(steps[i], last = (i + 1 until steps.size).none { target(it) != null })
    }

    private inner class Overlay : FrameLayout(a), ViewTreeObserver.OnPreDrawListener {
        private val scrim = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xB3000000.toInt() }
        private val arrow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = skin.accent }
        private val hole = RectF()
        private val path = Path()
        private val pad = a.dp(6).toFloat()
        private var bubble: View? = null
        private var above = false

        init {
            setWillNotDraw(false)
            // Everything under the tour is off limits until it ends: a tap outside the bubble does nothing.
            isClickable = true
            isFocusable = true
        }

        override fun onAttachedToWindow() { super.onAttachedToWindow(); viewTreeObserver.addOnPreDrawListener(this) }
        override fun onDetachedFromWindow() { viewTreeObserver.removeOnPreDrawListener(this); super.onDetachedFromWindow() }

        fun show(step: Step, last: Boolean) {
            removeAllViews()
            val shown = steps.indices.count { target(it) != null }
            val at = (0..index).count { target(it) != null }
            val b = Ui.column(a, 18, 16).apply {
                background = Ui.shape(a, skin.accent, 18f)
                elevation = a.dp(8).toFloat()
                addView(Ui.text(a, a.getString(step.title), 17f, 700, skin.onAccent))
                addView(Ui.text(a, a.getString(step.body), 14.5f, 400, skin.onAccent).apply { alpha = 0.86f; setPadding(0, a.dp(6), 0, 0) })
                addView(Ui.row(a).apply {
                    addView(Ui.text(a, a.getString(R.string.coach_step, at, shown), 13f, 500, skin.onAccent).apply { alpha = 0.7f },
                        LinearLayout.LayoutParams(0, -2, 1f))
                    if (!last) addView(Ui.text(a, a.getString(R.string.coach_skip), 14f, 600, skin.onAccent).apply {
                        alpha = 0.86f; gravity = Gravity.CENTER; minHeight = a.dp(44); setPadding(a.dp(14), 0, a.dp(14), 0)
                        setOnClickListener { dismiss(skipped = true) }
                    })
                    addView(Ui.text(a, a.getString(if (last) R.string.coach_done else R.string.coach_next), 14.5f, 700, skin.accent).apply {
                        gravity = Gravity.CENTER; minHeight = a.dp(40); setPadding(a.dp(18), 0, a.dp(18), 0)
                        background = Ui.shape(a, skin.onAccent, 99f)
                        setOnClickListener { Ui.tick(this); if (last) dismiss(skipped = false) else next() }
                    })
                }, Ui.lp(a, top = 12))
                // Read out as one message when the step appears.
                contentDescription = "${a.getString(step.title)}. ${a.getString(step.body)}"
                accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
                alpha = 0f
            }
            val w = (a.resources.displayMetrics.widthPixels - a.dp(40)).coerceAtMost(a.dp(360))
            addView(b, LayoutParams(w, -2))
            bubble = b
            hole.setEmpty()
            b.animate().alpha(1f).setDuration(180).start()
        }

        /** Every frame: where is the control now? Moves the hole and the bubble when it changed. */
        override fun onPreDraw(): Boolean {
            val t = target(index) ?: return true
            val b = bubble ?: return true
            if (b.height == 0) return true
            val me = IntArray(2); val it = IntArray(2)
            getLocationInWindow(me); t.getLocationInWindow(it)
            val l = (it[0] - me[0]).toFloat() - pad; val top = (it[1] - me[1]).toFloat() - pad
            val r = l + t.width + 2 * pad; val bottom = top + t.height + 2 * pad
            if (hole.left == l && hole.top == top && hole.right == r && hole.bottom == bottom) return true
            hole.set(l, top, r, bottom)
            val gap = a.dp(14)
            above = bottom + gap + b.height > height - a.dp(24)
            b.translationX = (hole.centerX() - b.width / 2f).coerceIn(a.dp(20).toFloat(), (width - b.width - a.dp(20)).toFloat().coerceAtLeast(a.dp(20).toFloat()))
            b.translationY = if (above) (top - gap - b.height).coerceAtLeast(a.dp(24).toFloat()) else bottom + gap
            invalidate()
            return true
        }

        override fun onDraw(c: Canvas) {
            if (hole.isEmpty) { c.drawPaint(scrim); return }
            val rad = a.dp(1) * (skin.radius.coerceAtMost(hole.height() / 2 / a.dp(1)))
            path.reset(); path.fillType = Path.FillType.EVEN_ODD
            path.addRect(0f, 0f, width.toFloat(), height.toFloat(), Path.Direction.CW)
            path.addRoundRect(hole, rad, rad, Path.Direction.CW)
            c.drawPath(path, scrim)
            // The pointer from the bubble to the control.
            val b = bubble ?: return
            val s = a.dp(9).toFloat()
            val x = hole.centerX().coerceIn(b.translationX + 3 * s, b.translationX + b.width - 3 * s)
            val base = if (above) b.translationY + b.height - 1 else b.translationY + 1
            val tip = if (above) base + s else base - s
            path.reset(); path.fillType = Path.FillType.WINDING
            path.moveTo(x - s, base); path.lineTo(x + s, base); path.lineTo(x, tip); path.close()
            c.drawPath(path, arrow)
        }
    }
}
