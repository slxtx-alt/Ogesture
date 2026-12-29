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

    @Test fun reachesEveryAppAndComesBack() {
        val h = historyOf("a", "b", "c", "d", "e")
        assertEquals(listOf("d", "c", "b", "a", null), List(5) { h.stepAndOpen(older = true) })
        assertEquals(listOf("b", "c", "d", "e", null), List(5) { h.stepAndOpen(older = false) })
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
        assertEquals(listOf("b", "c", "a", null), List(4) { h.stepAndOpen(older = true) })
    }

    @Test fun goingHomeReSorts() {
        val h = historyOf("a", "b", "c")
        assertEquals("b", h.stepAndOpen(older = true))
        h.onHome()
        h.onAppOpened("a")
        assertEquals(listOf("b", "c", null), List(3) { h.stepAndOpen(older = true) })
    }

    @Test fun fromHomeTheFirstStepOpensTheLastApp() {
        val h = historyOf("a", "b")
        h.onHome()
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

    @Test fun emptyHistoryHasNowhereToGo() {
        assertNull(AppSwitchHistory().step(older = true))
    }
}
