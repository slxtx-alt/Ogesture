package com.ogesture.ui.overlay

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import com.ogesture.data.IndicatorMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp

/**
 * A gesture-navigation style back arrow that peeks out from a side edge while the user
 * drags, mirroring the system back indicator: it slides out with the drag, pulses when
 * the gesture arms, dims if the finger is dragged back to the edge to cancel, and retracts
 * (or fades out) when the finger lifts. In the novelty modes an [EmblemView] takes the
 * arrow's place, and turns or swings as it is dragged in.
 *
 * Lives in its own non-touchable full-height overlay window so it can be drawn without
 * affecting the touch zones. The window is only visible during a swipe: at rest it holds no
 * drawing surface, and taps handed back to the app don't have to wait for it to be hidden. The
 * window type is supplied by the owner so the same indicator can be added as an accessibility overlay (trusted, works on secure screens)
 * or — for any future caller — an application overlay.
 */
class BackIndicator(
    context: Context,
    private val windowManager: WindowManager,
    private val fromLeftEdge: Boolean,
    private val armDistancePx: Float,
    /**
     * How far in from the physical edge the arrow should peek — the nav-bar inset when
     * the 3-button bar occupies this edge (landscape), else 0. Without it the arrow
     * would slide out underneath the opaque bar and never be seen.
     */
    private val edgeOffsetPx: Int = 0,
    /**
     * WindowManager layout type for the indicator window. Defaults to an accessibility
     * overlay so the indicator survives on secure system screens (Settings, SubSettings)
     * the way the touch zones do.
     */
    private val windowType: Int = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
    private val style: IndicatorStyle = IndicatorStyle(),
) : OverlayIndicator {
    private val density = context.resources.displayMetrics.density
    private val normal = style.mode == IndicatorMode.NORMAL
    private val swings = style.mode == IndicatorMode.HOLY
    private val pillSizePx = density * style.scale * when {
        normal -> PILL_SIZE_DP
        swings -> CROSS_SIZE_DP
        else -> EMBLEM_SIZE_DP
    }
    private val peekPx = (PEEK_DP * density)

    private val root = FrameLayout(context).apply {
        alpha = style.opacity
        visibility = View.INVISIBLE
    }
    private val arrow = (if (normal) BackArrowView(context, style) else EmblemView(context, style)).apply {
        val size = pillSizePx.toInt()
        // Hangs from its top.
        if (swings) {
            pivotX = pillSizePx / 2f
            pivotY = 0f
        }
        layoutParams = FrameLayout.LayoutParams(size, size).apply {
            gravity = (if (fromLeftEdge) Gravity.START else Gravity.END) or Gravity.TOP
        }
        alpha = 0f
    }
    private var attached = false
    private var windowHidden = false
    private var swung = false
    private val windowLocation = IntArray(2)
    private var anchorRawY = 0f

    /**
     * The cross swinging out once the swipe has armed: slowly and for a while, like something
     * heavy on a chain, from the tilt it came in with.
     */
    private val swing = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = style.duration(SWING_MS)
        interpolator = LinearInterpolator()
        addUpdateListener {
            val t = it.animatedValue as Float
            arrow.rotation = inward * ARMED_TILT_DEGREES * (1f - t) * exp(-SWING_DECAY * t) *
                cos(t * SWINGS * 2f * PI.toFloat())
        }
    }

    private val turns = !normal && !swings
    private var dragTurn = 0f

    /** Keeps a star turning slowly while the finger rests. Runs during a swipe only. */
    private val drift = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = (360_000 / DRIFT_DEGREES_PER_SECOND).toLong()
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener { arrow.rotation = inward * (dragTurn + it.animatedValue as Float) }
    }

    /** The way a turning or swinging emblem moves when it comes in from this edge. */
    private val inward get() = if (fromLeftEdge) 1f else -1f

    init {
        root.addView(arrow)
    }

    override fun attach() {
        if (attached) return
        val params = WindowManager.LayoutParams(
            // Room for the pulse when the gesture arms.
            (pillSizePx * (if (swings) SWING_ROOM else ARMED_SCALE) + peekPx).toInt(),
            WindowManager.LayoutParams.MATCH_PARENT,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = (if (fromLeftEdge) Gravity.START else Gravity.END) or Gravity.TOP
            // With START/END gravity, x offsets away from that edge — clear of the nav bar.
            x = edgeOffsetPx
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = 0
            }
        }
        try {
            windowManager.addView(root, params)
            attached = true
        } catch (_: Throwable) {
            // Indicator is cosmetic; the gesture keeps working without it.
        }
    }

    override fun detach() {
        swing.cancel()
        drift.cancel()
        if (!attached) return
        try {
            windowManager.removeView(root)
        } catch (_: Throwable) {
        }
        attached = false
    }

    override fun setWindowHidden(hidden: Boolean) {
        if (!attached) return
        windowHidden = hidden
        val lp = root.layoutParams as? WindowManager.LayoutParams ?: return
        val newAlpha = if (hidden) 0f else 1f
        if (lp.alpha == newAlpha) return
        lp.alpha = newAlpha
        try {
            windowManager.updateViewLayout(root, lp)
        } catch (_: Throwable) {
        }
    }

    override fun windowBounds(): Rect? {
        if (!attached || windowHidden || root.visibility != View.VISIBLE) return null
        val loc = IntArray(2)
        root.getLocationOnScreen(loc)
        return Rect(loc[0], loc[1], loc[0] + root.width, loc[1] + root.height)
    }

    fun onGestureStart(rawY: Float) {
        arrow.animate().cancel()
        swing.cancel()
        swung = false
        drift.cancel()
        turn(0f)
        root.visibility = View.INVISIBLE
        arrow.scaleX = 1f
        arrow.scaleY = 1f
        arrow.alpha = 1f
        anchorRawY = rawY
        arrow.translationY = pillY(rawY)
        applyProgress(0f)
    }

    fun onGestureProgress(distancePx: Float, rawY: Float) {
        // A tap wobbles a little; that isn't a swipe yet.
        if (distancePx >= SHOW_AFTER_DP * density) {
            root.visibility = View.VISIBLE
            if (turns && !drift.isStarted) drift.start()
        }
        arrow.translationY = pillY(followedRawY(rawY))
        applyProgress((distancePx / armDistancePx).coerceIn(0f, 1f))
        turn(distancePx)
    }

    /** Stars turn with the finger; the cross trails behind its top until armed. */
    private fun turn(distancePx: Float) {
        when {
            // Shown by the next frame of [drift].
            turns -> dragTurn = turnFor(distancePx / density)
            swings && !swung -> arrow.rotation =
                inward * (ENTRY_TILT_DEGREES + (ARMED_TILT_DEGREES - ENTRY_TILT_DEGREES) *
                    (distancePx / armDistancePx).coerceIn(0f, 1f))
        }
    }

    /**
     * The pill anchors where the gesture began and only drifts a fraction of the finger's
     * vertical travel, so it nods toward the drag without chasing the finger.
     */
    private fun followedRawY(rawY: Float): Float =
        anchorRawY + (rawY - anchorRawY) * FOLLOW_FRACTION

    /** rawY is in display coordinates; the window may not start at display y=0. */
    private fun pillY(rawY: Float): Float {
        root.getLocationOnScreen(windowLocation)
        return rawY - windowLocation[1] - pillSizePx / 2f
    }

    fun onArmed() {
        arrow.alpha = 1f
        applyProgress(1f)
        if (swings) {
            swung = true
            swing.start()
        }
        arrow.scaleX = 1f
        arrow.scaleY = 1f
        arrow.animate()
            .scaleX(ARMED_SCALE).scaleY(ARMED_SCALE)
            .setInterpolator(OvershootInterpolator())
            .setDuration(style.duration(160L))
            .start()
    }

    /**
     * The finger came back to the edge: lifting now does nothing. The arrow dims so the
     * cancel reads at a glance, and keeps tracking the finger in case it swipes out again.
     */
    fun onDisarmed() {
        arrow.animate().cancel()
        swing.cancel()
        swung = false
        arrow.scaleX = 1f
        arrow.scaleY = 1f
        arrow.alpha = DISARMED_ALPHA
    }

    fun onGestureEnd(fired: Boolean) {
        drift.cancel()
        swing.cancel()
        val retractX = if (fromLeftEdge) -pillSizePx else pillSizePx
        arrow.animate()
            .translationX(retractX)
            .rotationBy(if (normal) 0f else -inward * RETRACT_TURN_DEGREES)
            .alpha(0f)
            // The cross takes a moment to get moving.
            .setInterpolator(if (swings) AccelerateInterpolator() else null)
            .withEndAction { root.visibility = View.INVISIBLE }
            .setDuration(style.duration(if (swings) 300L else if (fired) 140L else 200L))
            .start()
    }

    /** 0 = fully hidden behind the edge, 1 = fully peeked out. */
    private fun applyProgress(fraction: Float) {
        val hidden = if (fromLeftEdge) -pillSizePx else pillSizePx
        val shown = if (fromLeftEdge) peekPx else -peekPx
        arrow.translationX = hidden + (shown - hidden) * fraction
    }

    private companion object {
        const val PILL_SIZE_DP = 36f
        const val EMBLEM_SIZE_DP = 48f
        const val CROSS_SIZE_DP = 68f
        const val RETRACT_TURN_DEGREES = 20f

        // The cross: how far it lags behind while it comes in, then how it rocks.
        const val ENTRY_TILT_DEGREES = 45f
        const val ARMED_TILT_DEGREES = 24f
        const val SWINGS = 3f
        const val SWING_DECAY = 2.2f
        const val SWING_MS = 3_000L
        const val SWING_ROOM = 1.5f
        const val PEEK_DP = 10f
        const val SHOW_AFTER_DP = 4f
        const val ARMED_SCALE = 1.12f
        const val DISARMED_ALPHA = 0.4f

        // Vertical follow: the pill moves this fraction of the finger's vertical travel,
        // so it hints at the drag direction without tracking it.
        const val FOLLOW_FRACTION = 0.25f
    }
}

/** A round dark pill with a left-pointing "back" chevron, whichever edge it comes from. */
private class BackArrowView(context: Context, style: IndicatorStyle) : View(context) {

    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = style.color
        this.style = Paint.Style.FILL
    }
    private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = style.contrastColor
        this.style = Paint.Style.STROKE
        strokeWidth = 2.2f * style.scale * context.resources.displayMetrics.density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val chevron = Path()

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val cx = w / 2f
        val cy = h / 2f
        val arm = w * 0.13f
        val tip = cx - arm * 0.7f
        val tail = cx + arm * 0.7f
        chevron.reset()
        chevron.moveTo(tail, cy - arm * 1.4f)
        chevron.lineTo(tip, cy)
        chevron.lineTo(tail, cy + arm * 1.4f)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawCircle(width / 2f, height / 2f, width / 2f, pillPaint)
        canvas.drawPath(chevron, arrowPaint)
    }
}
