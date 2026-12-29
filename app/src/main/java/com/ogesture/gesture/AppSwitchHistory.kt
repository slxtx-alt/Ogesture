package com.ogesture.gesture

/**
 * The order apps were last used in, for stepping between them from the bottom edge. Held in
 * memory only.
 *
 * Stepping doesn't re-sort: the apps stay in a fixed row, however long the user stays in one,
 * so every app can be reached and every step undone. The row is re-sorted once the user goes
 * home or opens an app some other way.
 */
class AppSwitchHistory {

    private val order = ArrayList<String>()
    private var cursor = 0
    private var atHome = false
    private val stepTargets = HashSet<String>()

    fun onAppOpened(pkg: String) {
        // Opening the apps we step to reports them too, possibly late and out of order.
        if (pkg in stepTargets) return
        settle()
        atHome = false
        moveToFront(pkg)
    }

    fun onHome() {
        settle()
        atHome = true
    }

    /** The app to open for one step, or null when there is none that way. */
    fun step(older: Boolean): String? {
        val target = when {
            atHome -> if (older) 0 else return null
            older -> cursor + 1
            else -> cursor - 1
        }
        val pkg = order.getOrNull(target) ?: return null
        // The app being left may still have a report on its way as well.
        if (!atHome) stepTargets += order[cursor]
        atHome = false
        cursor = target
        stepTargets += pkg
        return pkg
    }

    /** Forgets an app that could not be opened, so the next step skips it. */
    fun remove(pkg: String) {
        val index = order.indexOf(pkg)
        if (index < 0) return
        order.removeAt(index)
        if (index <= cursor && cursor > 0) cursor--
    }

    private fun settle() {
        order.getOrNull(cursor)?.let(::moveToFront)
        cursor = 0
        stepTargets.clear()
    }

    private fun moveToFront(pkg: String) {
        order.remove(pkg)
        order.add(0, pkg)
        while (order.size > MAX_APPS) order.removeAt(order.lastIndex)
    }

    private companion object {
        const val MAX_APPS = 20
    }
}
