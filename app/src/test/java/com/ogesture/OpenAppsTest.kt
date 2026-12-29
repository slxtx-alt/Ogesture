package com.ogesture

import com.ogesture.service.OpenApps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpenAppsTest {
    @Test fun readsOnlyTheAppsRecentsShows() {
        val report = """
            ACTIVITY MANAGER RECENT TASKS (dumpsys activity recents)
              Recent tasks:
              * Recent #0: Task{1 #7 type=standard A=10001:hidden.app}
                realActivity={hidden.app/hidden.app.Main}

              Visible recent tasks (most recent first):
              * RecentTaskInfo #0:
                baseActivity={a.b/a.b.Main}
                topActivity={camera.app/camera.app.Main}
                realActivity={a.b/a.b.Main}
                baseIntent=Intent { cmp=other.app/.Main }
              * RecentTaskInfo #1:
                origActivity={c.d/c.d.Alias}
                realActivity={c.d/c.d.Main}
        """.trimIndent().lines()
        assertEquals(setOf("a.b", "c.d"), OpenApps.parse(report))
    }

    @Test fun nothingOpenIsNotTheSameAsUnreadable() {
        assertEquals(emptySet<String>(), OpenApps.parse(listOf("  Recent tasks:", "  * Recent #0: Task{1 #7 type=home}")))
        assertNull(OpenApps.parse(listOf("  Recent tasks:", "  * Recent #0: Task{1 #7 type=standard}")))
        assertNull(OpenApps.parse(emptyList()))
    }
}
