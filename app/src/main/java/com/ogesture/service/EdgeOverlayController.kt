package com.ogesture.service

import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.res.Configuration
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import com.ogesture.data.GestureSettings
import com.ogesture.data.SettingsRepository
import com.ogesture.data.ZoneConfig
import com.ogesture.data.ZoneId
import com.ogesture.data.gestureZones
import com.ogesture.gesture.SwipeDetector
import com.ogesture.gesture.TouchSample
import com.ogesture.ui.overlay.BackIndicator
import com.ogesture.ui.overlay.HomeHandle
import com.ogesture.ui.overlay.IndicatorStyle
import com.ogesture.ui.overlay.OverlayIndicator
import com.ogesture.ui.theme.systemAccent
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope

/**
 * Owns the gesture-zone and indicator windows. Extracted from the former `EdgeOverlayService`
 * so the same logic can run under the active [EdgeGestureAccessibilityService] using trusted
 * `TYPE_ACCESSIBILITY_OVERLAY` windows instead of `TYPE_APPLICATION_OVERLAY` + a foreground
 * service. Accessibility overlays are not hidden by `HIDE_NON_SYSTEM_OVERLAY_WINDOWS` on secure
 * screens (Settings, SubSettings), so gestures keep working there, and the system no longer
 * shows the persistent "displaying over other apps" notification for the app.
 *
 * The controller is created and destroyed by the accessibility service and must only be
 * touched from the main thread (window operations are main-thread only). [scope] is supplied
 * by the owner so its cancellation is tied to the service lifecycle.
 */
class EdgeOverlayController(
    private val context: Context,
    private val windowManager: WindowManager,
    private val repo: SettingsRepository,
    private val dispatcher: GestureDispatcher,
    private val scope: CoroutineScope,
) {
    private val activeViews = mutableMapOf<ZoneId, View>()
    private val indicators = mutableMapOf<ZoneId, OverlayIndicator>()
    private var attached = false
    private var settings = GestureSettings()
    private var shownZones = emptySet<ZoneId>()

    /** The colour the attached indicators were created with. */
    private var indicatorColor = 0
    private val mainHandler = Handler(Looper.getMainLooper())
    private var replaying = false

    // True while the foreground app is on the user's excluded list: zones stay untouchable
    // so every touch reaches the app natively, at the cost of gestures in that app.
    @Volatile
    private var passThrough = false

    // True while a finger holds a zone. The zone windows go untouchable + alpha 0 the
    // moment a stream starts: window-state changes only affect the targeting of NEW
    // touches (the held stream stays with the window that received ACTION_DOWN), and
    // applying them at ACTION_DOWN gives the asynchronous update the whole touch duration
    // to reach the input pipeline — so an unused touch can be re-injected the instant it
    // ends instead of stalling behind a fixed grace delay. A second finger landing
    // mid-hold passes to the app natively, which beats today's abort-and-drop.
    private var zonesHeld = false

    // The zone whose indicator covers the tap point of a replay in flight, or null. That
    // one indicator (the back arrow's edge strip) has to be hidden first — two stacked
    // overlay windows exceed Android's 0.8 obscuring-opacity cap for injected touches — and
    // the hide is issued only at replay time, so those replays keep the INJECT_DELAY_MS
    // grace for it to apply. Only the covering indicator is hidden: the rule is about what
    // sits over the tap point, so blanking the opposite edge cost a window update per
    // replay and bought nothing.
    private var indicatorHiddenForReplay: ZoneId? = null

    /** Display geometry the attached zones were laid out for. Null while nothing is attached. */
    private var lastGeometry: ScreenGeometry? = null

    // Rotation is applied to the display after the configuration change lands, so listen for
    // the display change itself rather than racing it: onDisplayChanged fires once the new
    // size is in effect. Configuration changes cover the rest (display-size/density settings,
    // multi-window, folding); both funnel into the same idempotent check.
    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            if (displayId == Display.DEFAULT_DISPLAY) rebuildIfGeometryChanged()
        }
    }

    /**
     * Starts the controller: observes the master gesture switch and the per-app pass-through
     * flow, and registers for display-geometry changes. Idempotent. Must be called once the
     * owning accessibility service is connected.
     */
    fun start() {
        (context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager)
            .registerDisplayListener(displayListener, mainHandler)

        scope.launch {
            combine(repo.masterEnabled, repo.gestureSettings, repo.shownZones, ::Triple)
                .distinctUntilChanged()
                .collect { (enabled, newSettings, tint) ->
                settings = newSettings
                shownZones = tint
                if (!enabled) {
                    detachAll()
                    return@collect
                }
                rebuild(gestureZones(newSettings))
            }
        }

        scope.launch {
            combine(
                EdgeGestureAccessibilityService.foregroundPackage,
                repo.excludedApps,
            ) { pkg, excluded -> pkg != null && pkg in excluded }
                .distinctUntilChanged()
                .collect { excluded ->
                    passThrough = excluded
                    applyZoneInteractivity()
                }
        }
    }

    /** Tears down every window and unregisters listeners. Safe to call more than once. */
    fun stop() {
        try {
            (context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager)
                .unregisterDisplayListener(displayListener)
        } catch (_: Throwable) { /* never registered */ }
        detachAll()
    }

    /**
     * Called by the owner on configuration changes so the zones re-lay out for the new
     * display geometry (rotation, density, multi-window, folding).
     */
    fun onConfigurationChanged(newConfig: Configuration) {
        // A new wallpaper or a switch to dark mode also lands here.
        if (activeViews.isNotEmpty() && resolveIndicatorColor() != indicatorColor) {
            rebuild(gestureZones(settings))
        } else {
            rebuildIfGeometryChanged()
        }
    }

    private fun resolveIndicatorColor(): Int =
        settings.indicatorColor.takeIf { it != GestureSettings.SYSTEM_COLOR }
            ?: systemAccent(context)

    /**
     * Zone windows are sized in pixels from the display's dimensions, and the system keeps
     * those pixel sizes across a rotation: a side zone measured as 90% of portrait height
     * would run off the bottom of a landscape screen, and the bottom zone would span less
     * than half its width. Re-lay them out whenever the geometry they were computed from
     * changes. Configuration changes that don't affect it (locale, theme, font scale) fall
     * out here, so this stays cheap to call from every signal.
     */
    private fun rebuildIfGeometryChanged() {
        if (activeViews.isEmpty()) return
        if (currentGeometry() == lastGeometry) return
        rebuild(gestureZones(settings))
    }

    /**
     * Full display size, density, and tappable nav-bar insets the zone layout depends on. The insets
     * are part of the comparison because a 90°→270° flip keeps the same width and height
     * while the 3-button bar jumps to the opposite side — the zones must re-lay out for
     * that even though the display size alone looks unchanged.
     */
    private data class ScreenGeometry(
        val width: Int,
        val height: Int,
        val density: Float,
        val navLeft: Int,
        val navRight: Int,
        val navBottom: Int,
    )

    private fun currentGeometry(): ScreenGeometry {
        val density = context.resources.displayMetrics.density
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            // Only the part of the bar that takes taps matters here. A 3-button bar reports its
            // full height; a gesture bar reports zero, because touches on it go to whatever is
            // underneath. Offsetting by navigationBars() instead would float the zone above a
            // gesture bar that never hands the swipe over, so swipes from the screen edge
            // would miss it. Visibility is ignored so that apps hiding the bar for full screen
            // don't move the zones onto buttons that can slide back in at any moment.
            val nav = metrics.windowInsets
                .getInsetsIgnoringVisibility(WindowInsets.Type.tappableElement())
            ScreenGeometry(
                metrics.bounds.width(), metrics.bounds.height(), density,
                nav.left, nav.right, nav.bottom,
            )
        } else {
            @Suppress("DEPRECATION")
            val metrics = context.resources.displayMetrics
            ScreenGeometry(metrics.widthPixels, metrics.heightPixels, density, 0, 0, 0)
        }
    }

    private fun rebuild(zones: List<ZoneConfig>) {
        detachAll()
        // Detaching kills any in-flight stream (e.g. a rotation mid-touch), so its UP will
        // never arrive to release the hold — clear it or the fresh windows start dead.
        zonesHeld = false
        // One snapshot for the whole pass, so every zone agrees on the screen it is sizing to
        // even if a rotation lands mid-rebuild; the listener re-runs us if it changed again.
        val geometry = currentGeometry()
        lastGeometry = geometry
        indicatorColor = resolveIndicatorColor()
        for (zone in zones) {
            val view = View(context).apply {
                // The app tints a touch area while its settings are open.
                setBackgroundColor(if (zone.id in shownZones) ZONE_TINT_COLOR else android.graphics.Color.TRANSPARENT)
            }
            val minDistanceDp = (if (zone.id == ZoneId.BOTTOM) settings.homeSwipeDp else settings.backSwipeDp).toFloat()
            // Only Back is cancellable: its arrow slides back into the edge with the finger,
            // so the cancel is visible.
            val cancelDistanceDp = if (zone.id == ZoneId.BOTTOM) null else minDistanceDp * SIDE_CANCEL_FRACTION
            val armDistancePx = minDistanceDp * context.resources.displayMetrics.density
            val sizes = if (zone.id == ZoneId.BOTTOM) settings.bottomSizes else settings.sideSizes
            val style = IndicatorStyle(
                mode = settings.indicatorMode,
                scale = sizes.getValue(settings.indicatorMode) / 100f,
                opacity = settings.indicatorOpacityPercent / 100f,
                color = indicatorColor,
                speed = settings.animationSpeedPercent / 100f,
            )
            val indicator: OverlayIndicator
            val feedback: SwipeDetector.Feedback
            when (zone.id) {
                ZoneId.LEFT_EDGE, ZoneId.RIGHT_EDGE -> {
                    val ind = BackIndicator(
                        context = context,
                        windowManager = windowManager,
                        fromLeftEdge = zone.id == ZoneId.LEFT_EDGE,
                        armDistancePx = armDistancePx,
                        edgeOffsetPx = if (zone.id == ZoneId.LEFT_EDGE) geometry.navLeft else geometry.navRight,
                        windowType = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                        style = style,
                    )
                    indicator = ind
                    feedback = object : SwipeDetector.Feedback {
                        override fun onStart(rawX: Float, rawY: Float) = ind.onGestureStart(rawY)
                        override fun onProgress(distancePx: Float, rawX: Float, rawY: Float) =
                            ind.onGestureProgress(distancePx, rawY)
                        override fun onArmed() {
                            ind.onArmed()
                            hapticTick()
                        }
                        override fun onDisarmed() {
                            ind.onDisarmed()
                            hapticTick()
                        }
                        override fun onEnd(fired: Boolean) = ind.onGestureEnd(fired)
                    }
                }
                ZoneId.BOTTOM -> {
                    // Only visible during a gesture: at rest it would double the pill that
                    // gesture-nav devices draw, or hover above a 3-button bar.
                    val risesToAction = zone.action != null || zone.longAction != null
                    val handle = HomeHandle(
                        context = context,
                        windowManager = windowManager,
                        bottomOffsetPx = geometry.navBottom,
                        look = style,
                    )
                    indicator = handle
                    feedback = object : SwipeDetector.Feedback {
                        override fun onStart(rawX: Float, rawY: Float) = handle.onGestureStart(rawX)
                        override fun onProgress(distancePx: Float, rawX: Float, rawY: Float) =
                            // Doesn't rise when swiping up would do nothing.
                            handle.onGestureProgress(if (risesToAction) distancePx else 0f, rawX)
                        override fun onArmed() = Unit
                        override fun onDisarmed() = Unit
                        override fun onHold() = handle.onHold()
                        override fun onSideArmed(direction: Int) {
                            handle.onSideArmed(direction)
                            hapticTick()
                        }
                        override fun onEnd(fired: Boolean) = handle.onGestureEnd(fired)
                    }
                }
            }
            view.setOnTouchListener(
                SwipeDetector(
                    context = context,
                    direction = zone.swipeDirection,
                    onShortSwipe = if (zone.action != null) {
                        { onZoneTriggered(zone, long = false) }
                    } else null,
                    onLongSwipe = if (zone.longAction != null) {
                        { onZoneTriggered(zone, long = true) }
                    } else null,
                    // Swipes over the nav bar reach the bottom zone via the bar's slippery
                    // handoff, so the finger has already travelled the bar's height before
                    // we get ACTION_DOWN — require only a short confirmation, not a full swipe.
                    minDistanceDp = minDistanceDp,
                    cancelDistanceDp = cancelDistanceDp,
                    holdMs = settings.holdMs.toLong(),
                    holdStillnessDp = settings.holdMovementDp.toFloat(),
                    onSideSwipe = if (zone.id == ZoneId.BOTTOM && settings.switchApps) {
                        // Swiping right pulls the previous app in from the left.
                        { toRight -> dispatcher.switchApp(older = toRight) }
                    } else null,
                    sideDistanceDp = settings.switchSwipeDp.toFloat(),
                    feedback = feedback,
                    onUnusedTouch = { samples -> replayUnusedTouch(samples) },
                    onStreamStart = {
                        zonesHeld = true
                        applyZoneInteractivity()
                    },
                    // Runs after onUnusedTouch, so a started replay has already set
                    // `replaying` and the zones stay untouchable through it.
                    onStreamEnd = {
                        zonesHeld = false
                        applyZoneInteractivity()
                    },
                )
            )
            // Switching between buttons and gestures, or hiding the bar over adb, changes the
            // insets without a configuration or display change. Posted, because a rebuild
            // removes the very view this is being dispatched to.
            view.setOnApplyWindowInsetsListener { _, insets ->
                mainHandler.post { rebuildIfGeometryChanged() }
                insets
            }
            val params = layoutParamsFor(zone, geometry)
            try {
                windowManager.addView(view, params)
                view.post {
                    val w = view.width
                    val h = view.height
                    if (w > 0 && h > 0) {
                        view.systemGestureExclusionRects = listOf(Rect(0, 0, w, h))
                    }
                }
                activeViews[zone.id] = view
                indicator.attach()
                indicators[zone.id] = indicator
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to add overlay for ${zone.id}", t)
            }
        }
        attached = activeViews.isNotEmpty()
        // Fresh windows come up touchable; re-apply in case an excluded app is in front.
        applyZoneInteractivity()
    }

    private fun detachAll() {
        for ((_, ind) in indicators) {
            ind.detach()
        }
        indicators.clear()
        if (activeViews.isEmpty()) {
            attached = false
            return
        }
        for ((_, v) in activeViews) {
            // A removed window can still be handed a touch that was already on its way, but
            // never the end of it. Listening to it would leave the zones held for good.
            v.setOnTouchListener(null)
            try {
                windowManager.removeView(v)
            } catch (_: Throwable) { /* ignore */ }
        }
        activeViews.clear()
        attached = false
    }

    /**
     * A consumed touch turned out not to be a gesture (tap, long-press, wrong-direction
     * drag...). Re-inject it through the accessibility service so it reaches the UI the
     * zone covered. The zone windows are already untouchable (held since the touch's
     * ACTION_DOWN), so the injected events cannot land back on us.
     */
    private fun replayUnusedTouch(samples: List<TouchSample>) {
        if (replaying || passThrough || samples.isEmpty()) return
        val first = samples.first()
        val last = samples.last()
        val movedPx = kotlin.math.hypot(last.x - first.x, last.y - first.y)
        val path = Path().apply {
            moveTo(first.x, first.y)
            if (movedPx < TAP_SLOP_PX) {
                // A tap: the recorded path is a single point. dispatchGesture needs a
                // non-zero path, and the target's click detector needs a realistic press
                // duration — a 1 ms same-point stroke registers as "completed" but never
                // clicks. Nudge the end by a sub-slop pixel so it's still a tap, not a drag.
                lineTo(first.x + 1f, first.y + 1f)
            } else {
                for (i in 1 until samples.size) lineTo(samples[i].x, samples[i].y)
            }
        }
        val rawDuration = last.timeMs - first.timeMs
        val longPressTimeout = android.view.ViewConfiguration.getLongPressTimeout().toLong()
        val duration = if (movedPx < TAP_SLOP_PX) {
            if (rawDuration >= longPressTimeout) {
                // A deliberate hold. The stroke has to outlast the long-press timeout so the
                // target's own long-press fires, but it does not have to re-enact the whole
                // hold — and the zones stay untouchable for the length of the stroke, so
                // mirroring a three-second press left the gesture edges dead for three
                // seconds afterwards. The floor keeps the cap clear of a raised "touch and
                // hold delay", where a flat 600ms would fall under the timeout and demote
                // the hold to a click.
                rawDuration.coerceAtMost(
                    maxOf(HOLD_STROKE_CAP_MS, longPressTimeout + HOLD_TIMEOUT_MARGIN_MS),
                )
            } else {
                // A click intent: the press already physically happened, so the replay
                // only needs a believable press, not a re-enactment — capping it is a
                // direct cut in perceived click latency (the click fires at stroke end).
                rawDuration.coerceIn(MIN_TAP_MS, TAP_STROKE_CAP_MS)
            }
        } else {
            rawDuration.coerceIn(1L, MAX_REPLAY_MS)
        }
        val gesture = try {
            GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0L, duration))
                .build()
        } catch (t: Throwable) {
            Log.w(TAG, "Could not build replay gesture", t)
            return
        }
        // The zones have been going untouchable + alpha 0 since this touch's ACTION_DOWN,
        // so the touch's own duration already counts toward the (asynchronous) settle
        // grace — only the remainder still has to be waited out. Real taps run ~80ms+,
        // which usually leaves nothing to wait for; a faster tap waits just the few ms
        // difference. A tap point under a still-visible indicator window is the
        // exception: that window is only hidden right here, so those replays need the
        // full grace for the hide to apply.
        val coveringIndicator = indicators.entries.firstOrNull {
            it.value.windowBounds()?.contains(first.x.toInt(), first.y.toInt()) == true
        }?.key
        val underIndicator = coveringIndicator != null
        val injectDelay = if (underIndicator) {
            INJECT_DELAY_MS
        } else {
            (INJECT_DELAY_MS - rawDuration).coerceAtLeast(0L)
        }
        Log.d(
            TAG,
            "Replaying unused touch: ${samples.size} samples over ${duration}ms" +
                if (underIndicator) " (under indicator, +${injectDelay}ms)" else "",
        )
        replaying = true
        indicatorHiddenForReplay = coveringIndicator
        applyZoneInteractivity()
        val finish = Runnable {
            if (replaying) {
                replaying = false
                indicatorHiddenForReplay = null
                applyZoneInteractivity()
            }
        }
        // Safety net in case the result callback never arrives.
        mainHandler.postDelayed(finish, duration + injectDelay + 1_000L)
        mainHandler.postDelayed({
            val dispatched = dispatcher.replay(gesture) { completed ->
                Log.d(TAG, "Replay finished, completed=$completed")
                mainHandler.removeCallbacks(finish)
                finish.run()
            }
            if (!dispatched) {
                Log.w(TAG, "dispatchGesture refused the replay")
                mainHandler.removeCallbacks(finish)
                finish.run()
            }
        }, injectDelay)
    }

    /**
     * Zone windows accept new touches only when no finger already holds one, no replay is
     * in flight, and the foreground app isn't excluded. In every other state they are
     * untouchable AND alpha 0: each non-touchable overlay window counts as 0.8 "obscuring
     * opacity", and where two of ours stack (side zone + back indicator) the combined
     * 0.96 exceeds Android's 0.8 cap, so the system would drop a replayed touch as
     * untrusted — and apps with their own tapjacking filters would drop real touches
     * flagged as obscured. Alpha-0 windows are exempt from both. Nothing is drawn in the
     * zones, so hiding them costs nothing visually (the debug tint blinks — debug only).
     *
     * Indicators stay visible through held touches and replays — they ARE the gesture
     * feedback — except the one indicator a replay is injecting underneath, and
     * pass-through, where hiding doubles as the "gestures off here" cue.
     */
    private fun applyZoneInteractivity() {
        val zonesInteractive = !zonesHeld && !replaying && !passThrough
        for ((_, view) in activeViews) {
            val lp = view.layoutParams as? WindowManager.LayoutParams ?: continue
            val newFlags = if (zonesInteractive) {
                lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            } else {
                lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            }
            val newAlpha = if (zonesInteractive) 1f else 0f
            if (newFlags == lp.flags && lp.alpha == newAlpha) continue
            lp.flags = newFlags
            lp.alpha = newAlpha
            try {
                windowManager.updateViewLayout(view, lp)
            } catch (_: Throwable) { /* window may be mid-detach */ }
        }
        for ((id, indicator) in indicators) {
            indicator.setWindowHidden(passThrough || id == indicatorHiddenForReplay)
        }
    }

    private fun onZoneTriggered(zone: ZoneConfig, long: Boolean) {
        val action = (if (long) zone.longAction else zone.action) ?: return
        // Side zones already ticked when their indicator armed.
        if (zone.id == ZoneId.BOTTOM) hapticTick()
        dispatcher.trigger(action)
    }

    private fun hapticTick() {
        if (settings.vibrationPercent == 0) return
        val amplitude = (settings.vibrationPercent * 255 / 100).coerceIn(1, 255)
        val effect = VibrationEffect.createOneShot(12L, amplitude)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val mgr = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            mgr?.defaultVibrator?.vibrate(effect)
        } else {
            @Suppress("DEPRECATION")
            val v = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            v?.vibrate(effect)
        }
    }

    private fun layoutParamsFor(
        zone: ZoneConfig,
        geometry: ScreenGeometry,
    ): WindowManager.LayoutParams {
        val thicknessPx = (zone.thicknessDp * geometry.density).toInt().coerceAtLeast(1)
        // Each zone is pinned to its physical edge (insets are not fitted) and then pushed
        // in by that edge's tappable nav-bar inset (zero for bar-free edges and for gesture
        // bars, which take no touches), so it sits just past a button bar — the bar sits at the bottom in portrait and moves to a side in landscape
        // with 3-button nav. The zones are accessibility overlays, which the system stacks
        // ABOVE the navigation bar, so a zone that reached across the inset would swallow
        // every Back/Home/Recents button tap and hand it back only through the replay
        // path. Keeping the zone off the bar costs no gesture: the bar is a "slippery"
        // window, so a swipe that starts on it slips to whatever is under the finger the
        // moment it leaves the bar — and that is the zone.
        val (widthPx, heightPx, gravity) = when (zone.id) {
            ZoneId.BOTTOM -> Triple(
                (geometry.width * zone.lengthPercent / 100).coerceAtLeast(1),
                thicknessPx,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
            )
            ZoneId.LEFT_EDGE -> Triple(
                thicknessPx,
                (geometry.height * zone.lengthPercent / 100).coerceAtLeast(1),
                Gravity.START or Gravity.CENTER_VERTICAL,
            )
            ZoneId.RIGHT_EDGE -> Triple(
                thicknessPx,
                (geometry.height * zone.lengthPercent / 100).coerceAtLeast(1),
                Gravity.END or Gravity.CENTER_VERTICAL,
            )
        }
        return WindowManager.LayoutParams(
            widthPx,
            heightPx,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            this.gravity = gravity
            // x/y offset away from the gravity edge, i.e. clear of that edge's bar.
            when (zone.id) {
                ZoneId.BOTTOM -> y = geometry.navBottom
                ZoneId.LEFT_EDGE -> x = geometry.navLeft
                ZoneId.RIGHT_EDGE -> x = geometry.navRight
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = 0
            }
        }
    }

    companion object {
        private const val TAG = "EdgeOverlayController"
        // An armed back swipe dragged back to within this distance of where it began is
        // cancelled, as a fraction of the distance that armed it. The gap between the two
        // keeps finger jitter around the arm point from flickering between them.
        private const val SIDE_CANCEL_FRACTION = 2f / 3f
        private const val MAX_REPLAY_MS = 3_000L

        // Grace for hiding an indicator window that covers the replay's tap point (side
        // edges: the back arrow's strip spans the whole edge) before injecting — window
        // state changes are asynchronous, and measured on device (Galaxy F16, Android 16)
        // a 50ms grace loses that race ~25% of the time, silently dropping the tap; 65ms
        // ran clean. Replays not under an indicator skip this entirely: the zones
        // themselves have been untouchable + alpha 0 since the touch's ACTION_DOWN.
        private const val INJECT_DELAY_MS = 65L

        // Floor for the synthetic press: a 1ms same-point stroke "completes" but never
        // clicks; 50ms clicks reliably (soak-tested).
        private const val MIN_TAP_MS = 50L

        // Cap for the synthetic press of a click-intent tap (held shorter than the system
        // long-press timeout). The click fires at stroke end, so every capped ms is
        // perceived latency removed. Holds at or past the long-press timeout get
        // HOLD_STROKE_CAP_MS instead, which still outlasts the timeout.
        private const val TAP_STROKE_CAP_MS = 60L

        // Cap for the synthetic press of a held tap. Long enough for the target's long-press
        // to fire, short enough that the zones — untouchable until the stroke ends — are not
        // dead for as long as the user happened to hold. Targets that measure the hold
        // itself (drag pickup, press-to-record) see the capped press instead of the real one.
        private const val HOLD_STROKE_CAP_MS = 600L
        private const val HOLD_TIMEOUT_MARGIN_MS = 100L
        private const val TAP_SLOP_PX = 12f

        private const val ZONE_TINT_COLOR = 0x552196F3 // translucent blue
    }
}

/**
 * Abstraction over the gesture-dispatch capabilities the controller needs from its owning
 * accessibility service: firing navigation actions and re-injecting unused touches. Keeps
 * the controller decoupled from the concrete service (and testable).
 */
interface GestureDispatcher {
    /** Fires a navigation action (Back/Home/Recents). */
    fun trigger(action: com.ogesture.data.GestureAction)

    /** Opens the previously used app, or steps back towards the newest, if there is one. */
    fun switchApp(older: Boolean)

    /**
     * Re-injects a touch the overlay consumed but didn't use, so it reaches the UI
     * underneath. Returns false if the gesture could not be dispatched; [onDone] always
     * runs otherwise, with whether the gesture played to completion.
     */
    fun replay(gesture: GestureDescription, onDone: (completed: Boolean) -> Unit): Boolean
}
