package com.ogesture.gesture

/**
 * Steps through the system's recent tasks. The system moves an app to the front as soon as it
 * is opened, so stepping through its list directly would bounce between two apps. This keeps
 * the row as it was when the user started, until they open something some other way.
 */
class TaskRow(private val launchMs: Long = 1_500L) {

    private var row = emptyList<Int>()
    private var cursor = -1
    private var lastStepMs = Long.MIN_VALUE

    /**
     * The task to open, or null when there is none that way.
     * [front] is the task on screen, or one not in [recent] for the home screen.
     */
    fun step(older: Boolean, front: Int, recent: List<Int>, nowMs: Long): Int? {
        // Right after a step the opened app may not be reported as the front one yet.
        val launching = lastStepMs != Long.MIN_VALUE && nowMs - lastStepMs < launchMs
        val here = row.getOrNull(cursor)
        val following = here != null && here in recent && row.containsAll(recent) &&
            (here == front || launching)
        if (following) {
            // Apps closed in the meantime drop out.
            row = row.filter { it in recent }
            cursor = row.indexOf(here)
        } else {
            row = recent
            cursor = recent.indexOf(front)
        }
        val target = if (older) cursor + 1 else cursor - 1
        val task = row.getOrNull(target) ?: return null
        cursor = target
        lastStepMs = nowMs
        return task
    }
}
