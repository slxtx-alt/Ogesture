package com.ogesture

import com.ogesture.gesture.TaskRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TaskRowTest {
    /** Behaves like the system: opening a task moves it to the front of the list. */
    private class Phone(vararg tasks: Int) {
        val recent = tasks.toMutableList()
        var front = tasks.firstOrNull() ?: HOME
        var now = 0L
        val row = TaskRow()

        fun open(task: Int) { recent.remove(task); recent.add(0, task); front = task }
        fun swipe(older: Boolean, afterMs: Long = 60_000): Int? {
            now += afterMs
            return row.step(older, front, recent.toList(), now)?.also(::open)
        }
    }

    @Test fun reachesEveryAppAndComesBack() {
        val p = Phone(5, 4, 3, 2, 1)
        assertEquals(listOf(4, 3, 2, 1, null), List(5) { p.swipe(older = true) })
        assertEquals(listOf(2, 3, 4, 5, null), List(5) { p.swipe(older = false) })
    }

    @Test fun fastSwipesDoNotWaitForTheAppToAppear() {
        val row = TaskRow()
        val recent = listOf(4, 3, 2, 1)
        assertEquals(3, row.step(true, 4, recent, 0))
        assertEquals(2, row.step(true, 4, recent, 200))
        assertEquals(1, row.step(true, 3, listOf(3, 4, 2, 1), 400))
    }

    @Test fun fromHomeTheFirstStepOpensTheLastApp() {
        val p = Phone(3, 2, 1)
        p.front = HOME
        assertNull(p.swipe(older = false))
        assertEquals(3, p.swipe(older = true))
        assertEquals(2, p.swipe(older = true))
    }

    @Test fun openingAnotherAppStartsOver() {
        val p = Phone(3, 2, 1)
        assertEquals(2, p.swipe(older = true))
        p.open(9)
        assertEquals(listOf(2, 3, 1, null), List(4) { p.swipe(older = true) })
    }

    @Test fun closedAppsDropOut() {
        val p = Phone(4, 3, 2, 1)
        assertEquals(3, p.swipe(older = true))
        p.recent.remove(2)
        assertEquals(1, p.swipe(older = true))
    }

    @Test fun nothingRecent() = assertNull(Phone().swipe(older = true))

    private companion object { const val HOME = -1 }
}
