package com.ogesture.gesture

/**
 * The order apps were last used in, for stepping between them from the bottom edge.
 * [remembered] is the order from before the service was last restarted.
 *
 * Stepping doesn't re-sort: the apps stay in a fixed row, however long the user stays in one,
 * so every app can be reached and every step undone. Stepping past either end carries on from
 * the other, so a swipe never does nothing while there is another app. The row is re-sorted
 * once the user goes home or opens an app some other way.
 */
class AppSwitchHistory(remembered: List<String> = emptyList()) {

    private val order = ArrayList(remembered)
    private var cursor = 0
    private var atHome = false
    private val stepTargets = HashSet<String>()
    private var recentsSinceMs: Long? = null

    fun onAppOpened(pkg: String) {
        // Opening the apps we step to reports them too, possibly late and out of order.
        if (pkg in stepTargets) return
        settle()
        atHome = false
        recentsSinceMs = null
        moveToFront(pkg)
    }

    /**
     * Returns the app that was probably just closed, if any. Android doesn't tell apps what gets
     * closed in Recents, but spending a while there and then going to the home screen, rather
     * than to an app, most likely means it was the last used one. A quick look means nothing, or
     * else a few of them would leave nothing to step to.
     */
    fun onHome(nowMs: Long): String? {
        settle()
        atHome = true
        val since = recentsSinceMs ?: return null
        recentsSinceMs = null
        return if (nowMs - since >= CLOSING_TAKES_MS) order.firstOrNull() else null
    }

    fun onRecents(nowMs: Long) {
        settle()
        atHome = true
        // Reported twice when it was our gesture that opened it.
        if (recentsSinceMs == null) recentsSinceMs = nowMs
    }

    /** The app to open for one step, or null when there is no other. */
    fun step(older: Boolean): String? {
        val target = when {
            atHome -> if (older) 0 else return null
            order.size < 2 -> return null
            else -> (cursor + if (older) 1 else -1).mod(order.size)
        }
        val pkg = order.getOrNull(target) ?: return null
        // The app being left may still have a report on its way as well.
        if (!atHome) stepTargets += order[cursor]
        atHome = false
        recentsSinceMs = null
        cursor = target
        stepTargets += pkg
        return pkg
    }

    /** Every app, last used first. */
    val apps: List<String> get() = order.toList()

    fun clear() {
        order.clear()
        settle()
    }

    /** Forgets every app that isn't in [open], except the one in front. */
    fun keepOnly(open: Set<String>) {
        val front = if (atHome) null else order.getOrNull(cursor)
        order.filter { it != front && it !in open }.forEach(::remove)
    }

    /** Forgets an app that was closed or could not be opened, so the next step skips it. */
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

        /** Opening Recents, swiping an app away and leaving takes at least this long. */
        const val CLOSING_TAKES_MS = 1_500L
    }
}
