package com.ogesture.ui.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.ogesture.data.IndicatorMode
import kotlin.math.abs
import kotlin.math.exp

/**
 * The bottom edge's gesture feedback: a bar that lifts off the edge after the finger,
 * widens a little when Recents opens, and slides along the edge when changing apps. The
 * novelty modes draw a [BottomEmblem] in its place, which moves the same way.
 *
 * Its window is only visible while it draws. At rest it holds no drawing surface, and taps
 * handed back to the app at the bottom edge don't have to wait for it to be hidden first.
 */
class HomeHandle(
    context: Context,
    private val windowManager: WindowManager,
    private val bottomOffsetPx: Int,
    private val look: IndicatorStyle,
) : OverlayIndicator {

    private val density = context.resources.displayMetrics.density
    private val view = HandleView(context).apply { visibility = View.INVISIBLE }
    private var attached = false
    private var suppressed = false
    private var showing = false
    private var startX = 0f

    override fun attach() {
        if (attached) return
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            ((if (look.mode == IndicatorMode.NORMAL) WINDOW_HEIGHT_DP else EMBLEM_WINDOW_HEIGHT_DP) * density * look.scale.coerceAtLeast(1f)).toInt(),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = bottomOffsetPx
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) fitInsetsTypes = 0
        }
        try {
            windowManager.addView(view, params)
            attached = true
        } catch (_: Throwable) {
            // Cosmetic; the gesture works without it.
        }
    }

    override fun detach() {
        if (!attached) return
        try {
            windowManager.removeView(view)
        } catch (_: Throwable) {
        }
        attached = false
    }

    override fun setWindowHidden(hidden: Boolean) {
        suppressed = hidden
        applyVisibility()
    }

    override fun windowBounds(): Rect? {
        if (!attached || suppressed || !showing) return null
        val loc = IntArray(2)
        view.getLocationOnScreen(loc)
        return Rect(loc[0], loc[1], loc[0] + view.width, loc[1] + view.height)
    }

    fun onGestureStart(rawX: Float) {
        startX = rawX
        view.reset()
    }

    fun onGestureProgress(distancePx: Float, rawX: Float) {
        val dx = rawX - startX
        // A tap wobbles a little; don't flash the pill for one.
        if (!showing && maxOf(distancePx, abs(dx)) < SHOW_AFTER_DP * density) return
        setShowing(true)
        view.follow(distancePx.coerceAtLeast(0f), dx)
    }

    fun onHold() = view.hold()

    fun onSideArmed(direction: Int) = view.sideArmed(direction)

    fun onGestureEnd(fired: Boolean) {
        if (showing) view.finish(fired)
    }

    private fun setShowing(value: Boolean) {
        if (showing == value) return
        showing = value
        applyVisibility()
    }

    private fun applyVisibility() {
        view.visibility = if (showing && !suppressed) View.VISIBLE else View.INVISIBLE
    }

    /** A value that glides towards its target, at a rate independent of the frame rate. */
    private class Glide(var value: Float = 0f, var target: Float = value) {
        fun snap(to: Float) { value = to; target = to }
        fun advance(factor: Float): Boolean {
            value += (target - value) * factor
            if (abs(target - value) < 0.005f * maxOf(1f, abs(target))) value = target
            return value != target
        }
    }

    private inner class HandleView(context: Context) : View(context) {
        private val unit = density * look.scale
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = look.color }

        private val lift = Glide()
        private val shift = Glide()
        private val barWidth = Glide()
        private val barHeight = BAR_HEIGHT_DP * unit
        private val opacity = Glide()

        // How far an emblem has come up from below the edge, from 0 to 1.
        private val entry = Glide()
        private val turn = Glide()
        private var drift = 0f
        private val glides = listOf(lift, shift, barWidth, opacity, entry, turn)
        private val emblem =
            if (look.mode == IndicatorMode.NORMAL) null else BottomEmblem(look.mode, unit, look.color)

        private var held = false
        private var direction = 0
        private var sideways = false
        private var ending = false
        private var lastFrameMs = 0L

        private val fadeAfterHold = Runnable {
            opacity.target = 0f
            wake()
        }

        fun reset() {
            removeCallbacks(fadeAfterHold)
            held = false
            direction = 0
            sideways = false
            ending = false
            lift.snap(0f)
            shift.snap(0f)
            barWidth.snap(REST_WIDTH_DP * unit)
            opacity.snap(0f)
            entry.snap(0f)
            turn.snap(0f)
            drift = 0f
            setShowing(false)
        }

        fun follow(up: Float, dx: Float) {
            if (ending) return
            if (!held) opacity.target = 1f
            entry.target = 1f
            turn.target = turnFor((up + dx) / density)
            // Follows closely at first, then with growing resistance.
            val maxLift = MAX_LIFT_DP * unit
            if (!sideways) lift.target = maxLift * (1f - exp(-up / (maxLift * 1.6f)))
            val maxShift = width * 0.3f
            shift.target = maxShift * (dx / (abs(dx) + maxShift))
            wake()
        }

        fun hold() {
            held = true
            barWidth.target = HOLD_WIDTH_DP * unit
            wake()
            // Recents is open now; get out of the way of its buttons.
            postDelayed(fadeAfterHold, look.duration(HOLD_SHOWN_MS))
        }

        fun sideArmed(newDirection: Int) {
            direction = newDirection
            sideways = true
            // Slides along the edge, not above it.
            lift.target = 0f
            wake()
        }

        fun finish(fired: Boolean) {
            ending = true
            opacity.target = 0f
            when {
                fired && direction != 0 -> shift.target = direction * width * 0.6f
                fired -> lift.target += 24f * unit
                else -> { lift.target = 0f; shift.target = 0f; entry.target = 0f }
            }
            wake()
        }

        private fun wake() {
            if (lastFrameMs == 0L) lastFrameMs = SystemClock.uptimeMillis()
            postInvalidateOnAnimation()
        }

        override fun onDraw(canvas: Canvas) {
            val now = SystemClock.uptimeMillis()
            val elapsed = (now - lastFrameMs).coerceIn(1L, 50L)
            lastFrameMs = now
            val factor = 1f - exp(-elapsed * look.speed / GLIDE_MS)
            var moving = false
            for (glide in glides) moving = glide.advance(factor) || moving

            if (emblem?.turns == true && opacity.target > 0f) {
                drift += elapsed * DRIFT_DEGREES_PER_SECOND / 1000f
                moving = true
            }

            val alpha = (opacity.value * look.opacity * 255).toInt().coerceIn(0, 255)
            val cx = width / 2f + shift.value
            val bottom = height - REST_MARGIN_DP * density - lift.value
            if (emblem != null) {
                drawEmblem(canvas, emblem, cx, bottom, alpha)
            } else {
                val halfWidth = barWidth.value / 2f
                val top = bottom - barHeight
                val radius = barHeight / 2f
                fill.alpha = alpha
                canvas.drawRoundRect(cx - halfWidth, top, cx + halfWidth, bottom, radius, radius, fill)
            }
            if (moving) {
                postInvalidateOnAnimation()
            } else {
                lastFrameMs = 0L
                if (ending) post { if (ending) setShowing(false) }
            }
        }

        private fun drawEmblem(canvas: Canvas, emblem: BottomEmblem, cx: Float, bottom: Float, alpha: Int) {
            // Grows where the bar would widen.
            val growth = barWidth.value / (REST_WIDTH_DP * unit)
            val hidden = height + emblem.radius
            val shown = emblem.centreY(height, bottom, lift.value, growth)
            canvas.save()
            canvas.translate(cx, hidden + (shown - hidden) * entry.value)
            canvas.scale(growth, growth)
            val raised = (lift.value / (MAX_LIFT_DP * unit)).coerceIn(0f, 1f)
            emblem.draw(canvas, alpha, raised, turned = turn.value + drift)
            canvas.restore()
        }
    }

    private companion object {
        const val WINDOW_HEIGHT_DP = 150f
        const val EMBLEM_WINDOW_HEIGHT_DP = 190f
        const val SHOW_AFTER_DP = 4f
        const val REST_WIDTH_DP = 108f
        const val HOLD_WIDTH_DP = 148f
        const val BAR_HEIGHT_DP = 5f
        const val REST_MARGIN_DP = 7f
        const val MAX_LIFT_DP = 64f

        /** Time constant of the glide: about two thirds of the way there after this long. */
        const val GLIDE_MS = 45f

        const val HOLD_SHOWN_MS = 220L
    }
}
