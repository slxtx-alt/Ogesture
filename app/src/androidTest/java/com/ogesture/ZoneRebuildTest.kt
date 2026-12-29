package com.ogesture

import android.accessibilityservice.GestureDescription
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ogesture.data.GestureAction
import com.ogesture.data.SettingsRepository
import com.ogesture.data.ZoneId
import com.ogesture.service.EdgeOverlayController
import com.ogesture.service.GestureDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Drives the real controller against a window manager that only keeps a list. */
@RunWith(AndroidJUnit4::class)
class ZoneRebuildTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private class FakeWindows(private val real: WindowManager) : WindowManager by real {
        // Delegation skips methods that have a default in the interface.
        override fun getCurrentWindowMetrics() = real.currentWindowMetrics

        val views = mutableListOf<View>()
        override fun addView(view: View, params: ViewGroup.LayoutParams) {
            view.layoutParams = params
            views += view
        }
        override fun updateViewLayout(view: View, params: ViewGroup.LayoutParams) {
            view.layoutParams = params
        }
        override fun removeView(view: View) { views -= view }

        /** The touch zones; indicators are never touchable, held zones are transparent. */
        fun zones() = views.filter { it.javaClass == View::class.java }
    }

    private object NoActions : GestureDispatcher {
        override fun trigger(action: GestureAction) = Unit
        override fun switchApp(older: Boolean) = Unit
        override fun replay(gesture: GestureDescription, onDone: (Boolean) -> Unit) = false
    }

    private fun waitFor(what: String, condition: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + 10_000
        while (SystemClock.uptimeMillis() < end) {
            var met = false
            instrumentation.runOnMainSync { met = condition() }
            if (met) return
            Thread.sleep(20)
        }
        throw AssertionError("Timed out waiting for $what")
    }

    private fun touchable(zone: View): Boolean {
        val params = zone.layoutParams as WindowManager.LayoutParams
        return params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE == 0
    }

    @Test
    fun touchReachingARemovedZoneDoesNotDisableTheNewOnes() {
        val windows = FakeWindows(context.getSystemService(WindowManager::class.java))
        val repo = SettingsRepository.get(context)
        val job = Job()
        lateinit var controller: EdgeOverlayController
        instrumentation.runOnMainSync {
            controller = EdgeOverlayController(
                context, windows, repo, NoActions, CoroutineScope(Dispatchers.Main.immediate + job),
            )
            controller.start()
        }
        try {
            waitFor("the first zones") { windows.zones().size == 3 }
            val removed = windows.zones().first()
            repo.shownZones.value = setOf(ZoneId.BOTTOM) // Any settings change replaces the zones.
            waitFor("the new zones") { windows.zones().size == 3 && removed !in windows.views }

            instrumentation.runOnMainSync {
                val now = SystemClock.uptimeMillis()
                val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 5f, 5f, 0)
                removed.dispatchTouchEvent(down)
                down.recycle()

                assertNotSame(removed, windows.zones().first())
                assertTrue("new zones must stay touchable", windows.zones().all(::touchable))
            }
        } finally {
            instrumentation.runOnMainSync { controller.stop() }
            job.cancel()
            repo.shownZones.value = emptySet()
        }
    }
}
