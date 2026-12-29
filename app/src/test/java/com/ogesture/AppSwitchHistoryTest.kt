package com.ogesture

import com.ogesture.gesture.AppSwitchHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppSwitchHistoryTest {
    private fun historyOf(vararg opened: String) =
        AppSwitchHistory().apply { opened.forEach(::onAppOpened) }

    /** Steps, then reports the opened app the way the system does. */
    private fun AppSwitchHistory.stepAndOpen(older: Boolean): String? =
        step(older)?.also(::onAppOpened)

    /** What happens without Shizuku. */
    private fun AppSwitchHistory.goHome(nowMs: Long) {
        onHome(nowMs)?.let(::remove)
    }

    @Test fun reachesEveryAppAndComesBack() {
        val h = historyOf("a", "b", "c", "d", "e")
        assertEquals(listOf("d", "c", "b", "a", "e"), List(5) { h.stepAndOpen(older = true) })
        assertEquals(listOf("a", "b", "c", "d", "e"), List(5) { h.stepAndOpen(older = false) })
    }

    @Test fun lateReportsOfSteppedAppsDoNotReorder() {
        val h = historyOf("a", "b", "c")
        h.step(older = true)
        h.step(older = true)
        h.onAppOpened("c")
        h.onAppOpened("b")
        h.onAppOpened("a")
        assertEquals("b", h.step(older = false))
    }

    @Test fun openingAnotherAppReSorts() {
        val h = historyOf("a", "b", "c")
        assertEquals("b", h.stepAndOpen(older = true))
        h.onAppOpened("x")
        assertEquals(listOf("b", "c", "a", "x"), List(4) { h.stepAndOpen(older = true) })
    }

    @Test fun goingHomeReSorts() {
        val h = historyOf("a", "b", "c")
        assertEquals("b", h.stepAndOpen(older = true))
        h.goHome(0)
        h.onAppOpened("a")
        assertEquals(listOf("b", "c", "a"), List(3) { h.stepAndOpen(older = true) })
    }

    @Test fun fromHomeTheFirstStepOpensTheLastApp() {
        val h = historyOf("a", "b")
        h.goHome(0)
        assertNull(h.step(older = false))
        assertEquals("b", h.stepAndOpen(older = true))
        assertEquals("a", h.stepAndOpen(older = true))
    }

    @Test fun removedAppIsSkipped() {
        val h = historyOf("a", "b", "c")
        assertEquals("b", h.step(older = true))
        h.remove("b")
        assertEquals("a", h.step(older = true))
    }

    @Test fun appClosedInRecentsStaysClosed() {
        val h = historyOf("browser", "tiktok")
        h.onRecents(0)
        h.goHome(3_000)
        h.onAppOpened("gallery")
        assertEquals(listOf("browser", "gallery"), List(2) { h.stepAndOpen(older = true) })
    }

    @Test fun appsStayReachableAfterRecents() {
        val h = historyOf("a", "b", "c")
        h.onRecents(0)
        h.onAppOpened("b")
        assertEquals(listOf("c", "a"), List(2) { h.stepAndOpen(older = true) })
        h.onRecents(10_000)
        h.goHome(13_000)
        assertEquals("b", h.stepAndOpen(older = true))
    }

    @Test fun launcherReportingRecentsAsHomeForgetsNothing() {
        val h = historyOf("a", "b")
        h.onRecents(0)
        h.goHome(200)
        assertEquals("b", h.stepAndOpen(older = true))
    }

    @Test fun quickLooksAtRecentsForgetNothing() {
        val h = historyOf("a", "b", "c")
        for (start in listOf(0L, 10_000L, 20_000L)) {
            h.onRecents(start)
            h.onRecents(start + 200)
            h.goHome(start + 1_300)
        }
        assertEquals(listOf("c", "b", "a"), h.apps)
    }

    @Test fun carriesOnFromTheRememberedApps() {
        val h = AppSwitchHistory(historyOf("a", "b", "c").apps)
        assertEquals("b", h.stepAndOpen(older = true))
        h.onAppOpened("x")
        assertEquals(listOf("x", "b", "c", "a"), h.apps)
    }

    @Test fun onlyTheFirstHomeAfterRecentsForgets() {
        val h = historyOf("a", "b", "c")
        h.onRecents(0)
        h.goHome(3_000)
        h.goHome(3_100)
        assertEquals("b", h.stepAndOpen(older = true))
    }

    @Test fun aSingleAppHasNowhereToGo() {
        val h = historyOf("a")
        assertNull(h.step(older = true))
        assertNull(h.step(older = false))
    }

    @Test fun emptyHistoryHasNowhereToGo() {
        assertNull(AppSwitchHistory().step(older = true))
    }

    @Test fun keepsOnlyTheAppsStillOpen() {
        val h = historyOf("a", "b", "c", "d")
        h.onRecents(0)
        assertEquals("d", h.onHome(3_000))
        h.keepOnly(setOf("b", "d"))
        assertEquals(listOf("d", "b"), h.apps)
        assertEquals("d", h.stepAndOpen(older = true))
    }

    @Test fun keepsTheAppInFrontWhileStepping() {
        val h = historyOf("a", "b", "c", "d")
        assertEquals(listOf("c", "b"), List(2) { h.stepAndOpen(older = true) })
        h.keepOnly(setOf("a", "d"))
        assertEquals(listOf("a", "d", "b"), List(3) { h.stepAndOpen(older = true) })
    }
}
