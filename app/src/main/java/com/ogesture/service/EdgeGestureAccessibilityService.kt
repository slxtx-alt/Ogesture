package com.ogesture.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.annotation.StringRes
import com.ogesture.MainActivity
import androidx.core.content.edit
import com.ogesture.R
import com.ogesture.data.GestureAction
import com.ogesture.data.SettingsRepository
import com.ogesture.gesture.AppSwitchHistory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class EdgeGestureAccessibilityService : AccessibilityService(), GestureDispatcher {

    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private val handler = Handler(Looper.getMainLooper())
    private val repo by lazy { SettingsRepository.get(this) }

    // Owns the gesture-zone and indicator windows. Created when the service binds and
    // destroyed when it unbinds, so the windows follow the accessibility-service lifecycle
    // exactly: Android rebinds the service after process death and the controller comes
    // back with it, re-attaching zones if the master switch is still on — no foreground
    // service or boot receiver is needed for that revival.
    private var controller: EdgeOverlayController? = null

    // The gesture zones are accessibility-overlay windows, which the system does not hide on
    // secure screens and does not tie to a foreground service. The only requirement this
    // service can observe besides its own binding is unrestricted battery (the system and
    // OEM battery managers can still kill the process if it is restricted). It rarely changes,
    // so it is re-checked when the screen turns on rather than on a timer.
    private val screenOnReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = syncMasterEnabled()
    }

    // Keyboards fire window-state events with their own package when they open, but there is
    // no matching event when they close — treating one as "the foreground app" would silently
    // end pass-through while the user is still inside an excluded app. So IME packages are
    // ignored for foreground tracking. Manifest <queries> grants visibility of IMEs only.
    @Volatile private var imePackages: Set<String> = emptySet()

    // Recently used apps, for changing apps from the bottom edge. Package names only. Stored,
    // because updates, reboots and battery managers restart this service, and the gesture would
    // have nowhere to go each time. Nothing is kept while the gesture is off.
    private val historyStore by lazy { getSharedPreferences("recent_apps", Context.MODE_PRIVATE) }
    private val history by lazy {
        AppSwitchHistory(historyStore.getString("apps", null)?.split(' ').orEmpty())
    }
    private var storedApps = emptyList<String>()
    private var switchingApps = true
    private var skipClosedApps = true

    private fun storeHistory() {
        val apps = history.apps
        if (apps == storedApps) return
        storedApps = apps
        historyStore.edit {
            if (apps.isEmpty()) remove("apps") else putString("apps", apps.joinToString(" "))
        }
    }

    private var homeScreens: Set<ComponentName> = emptySet()
    private var homePackages: Set<String> = emptySet()

    private fun refreshHomeScreens() {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        homeScreens = packageManager.queryIntentActivities(home, 0)
            // Settings declares a negative-priority stand-in home for use during boot.
            .filter { it.priority >= 0 }
            .mapTo(mutableSetOf()) {
                // Windows report the real class, not the alias it was found under.
                ComponentName(it.activityInfo.packageName, it.activityInfo.targetActivity ?: it.activityInfo.name)
            }
        homePackages = homeScreens.mapTo(mutableSetOf()) { it.packageName }
    }

    // Whether each package seen so far has a launcher entry, and whether each window class is
    // one of its screens. Looking these up is a call into the system, and the foreground
    // changes far too often to repeat it every time.
    private val launchable = HashMap<String, Boolean>()
    private val screens = HashMap<ComponentName, Boolean>()

    /** False for dialogs, panels and widgets, which report their app without it being open. */
    private fun isScreen(pkg: String, className: String): Boolean =
        screens.getOrPut(ComponentName(pkg, className)) {
            try {
                packageManager.getActivityInfo(ComponentName(pkg, className), 0)
                true
            } catch (_: PackageManager.NameNotFoundException) {
                false
            }
        }

    private fun recordForeground(pkg: String, className: String) {
        when {
            ComponentName(pkg, className) in homeScreens -> {
                val probablyClosed = history.onHome(SystemClock.uptimeMillis())
                // Some launchers report Recents as the home screen, so it may still be open.
                if (recentsOpened) forgetClosedApps(probablyClosed)
            }
            // A launcher's settings and panels are neither the home screen nor an app.
            pkg in homePackages -> Unit
            // System dialogs and panels have no launcher entry and aren't apps to return to.
            launchable[pkg] == true && isScreen(pkg, className) ->
                appOpened(pkg)
        }
    }

    private var recentsOpened = false
    private var closedAppsCheck: Job? = null

    private fun onRecents() {
        recentsOpened = true
        history.onRecents(SystemClock.uptimeMillis())
    }

    private fun appOpened(pkg: String) {
        history.onAppOpened(pkg)
        if (recentsOpened) {
            recentsOpened = false
            forgetClosedApps(null)
        }
    }

    /**
     * After a visit to Recents. With Shizuku the system says which apps are still there; without
     * it, [guess] has to do. Swipes never wait for this.
     */
    private fun forgetClosedApps(guess: String?) {
        closedAppsCheck?.cancel()
        closedAppsCheck = scope.launch {
            if (skipClosedApps && OpenApps.access() == OpenApps.Access.READY) {
                // An app can take a moment to go after its card has.
                delay(CLOSED_APPS_CHECK_AFTER_MS)
                val open = OpenApps.read()
                if (open != null) history.keepOnly(open) else guess?.let(history::remove)
            } else {
                guess?.let(history::remove)
            }
            storeHistory()
        }
    }

    /** Android gives apps no recent-apps list to ask for, only what this service has seen. */
    override fun switchApp(older: Boolean) {
        while (true) {
            val pkg = history.step(older) ?: return
            // The same intent a launcher sends, so a running app comes back as it was left.
            val intent = packageManager.getLaunchIntentForPackage(pkg)
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            try {
                startActivity(requireNotNull(intent), switchAnimation(this, older))
                return
            } catch (t: Exception) {
                // Uninstalled, most likely. On to the next one.
                Log.w(TAG, "Could not switch app", t)
                history.remove(pkg)
            }
        }
    }

    private fun refreshImePackages() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager ?: return
        imePackages = try {
            imm.inputMethodList.mapTo(mutableSetOf()) { it.packageName }
        } catch (_: Throwable) {
            imePackages
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        refreshImePackages()
        refreshHomeScreens()
        controller = EdgeOverlayController(
            context = this,
            windowManager = getSystemService(WINDOW_SERVICE) as android.view.WindowManager,
            repo = repo,
            dispatcher = this,
            scope = scope,
        ).also { it.start() }
        // Being here means the accessibility requirement has just been met. If that was the
        // one thing missing, gestures come back now rather than the next time the screen turns on;
        // the controller's master flow then attaches the zones.
        syncMasterEnabled()
        scope.launch {
            repo.gestureSettings.map { it.skipClosedApps }.distinctUntilChanged().collect { skipClosedApps = it }
        }
        scope.launch {
            repo.gestureSettings.map { it.switchApps }.distinctUntilChanged().collect { on ->
                switchingApps = on
                if (!on) {
                    closedAppsCheck?.cancel()
                    history.clear()
                    storeHistory()
                }
            }
        }
        registerReceiver(screenOnReceiver, IntentFilter(Intent.ACTION_SCREEN_ON))
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        controller?.onConfigurationChanged(newConfig)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        tearDown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        tearDown()
        scope.cancel()
        super.onDestroy()
    }

    /** Runs on unbind and again on destroy, whichever of them the system gets to. */
    private fun tearDown() {
        if (instance == null) return
        instance = null
        unregisterReceiver(screenOnReceiver)
        controller?.stop()
        controller = null
    }

    /**
     * Background safety net, both ways. If gestures are on but something they need has gone
     * away, turn the switch off and say why; if the app turned them off earlier and
     * everything is back, turn them on again. The accessibility requirement is implied —
     * this only runs while the service is bound. The in-app screen does the same, faster,
     * while it is open; whichever gets there first wins and only that one tells the user.
     *
     * Which way to go is decided inside the store, not from a cached mirror of it — a mirror
     * would still be empty on the first call from [onServiceConnected], and stale by an IO
     * round trip afterwards. Each call is a no-op unless there was something to change.
     */
    private fun syncMasterEnabled() {
        val missingReason = GestureRequirements.missingReason(this)
        scope.launch {
            if (missingReason != null) {
                if (repo.disableForMissingRequirement()) toast(missingReason)
            } else if (repo.restoreIfAutoDisabled()) {
                toast(R.string.toast_gestures_on)
            }
        }
    }

    private fun toast(@StringRes message: Int) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Only the foreground package name is read — never window content. It drives the
        // per-app pass-through: zones go untouchable while an excluded app is in front.
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) {
            // Our overlays report this package too; only the app's own screen is an app.
            if (switchingApps && event.className == MainActivity::class.java.name) {
                appOpened(pkg)
                storeHistory()
            }
            return
        }
        if (pkg !in launchable) {
            // First sighting: it may be a newly installed keyboard or home screen.
            refreshImePackages()
            refreshHomeScreens()
            launchable[pkg] = packageManager.getLaunchIntentForPackage(pkg) != null
        }
        if (pkg in imePackages) return
        // Recents opened some other way, such as its button.
        val className = event.className?.toString().orEmpty()
        if (className.contains("recents", ignoreCase = true)) {
            onRecents()
        } else if (switchingApps) {
            recordForeground(pkg, className)
            storeHistory()
        }
        foregroundPackage.value = pkg
    }

    override fun onInterrupt() { /* no-op */ }

    override fun trigger(action: GestureAction) {
        when (action) {
            GestureAction.BACK -> performGlobalAction(GLOBAL_ACTION_BACK)
            GestureAction.HOME -> performGlobalAction(GLOBAL_ACTION_HOME)
            GestureAction.RECENTS -> {
                onRecents()
                performGlobalAction(GLOBAL_ACTION_RECENTS)
            }
        }
    }

    /**
     * Re-injects a touch the overlay consumed but didn't use, so it reaches the UI
     * underneath. Returns false if the gesture could not be dispatched; onDone always
     * runs otherwise, with whether the gesture played to completion.
     */
    override fun replay(gesture: GestureDescription, onDone: (completed: Boolean) -> Unit): Boolean =
        dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) = onDone(true)
                override fun onCancelled(gestureDescription: GestureDescription?) = onDone(false)
            },
            handler,
        )

    companion object {
        private const val TAG = "EdgeGestureA11y"
        private const val CLOSED_APPS_CHECK_AFTER_MS = 700L

        @Volatile
        var instance: EdgeGestureAccessibilityService? = null
            private set

        /**
         * Package of the app currently in front, from window-state-changed events (never
         * window content). Dialogs and keyboards can briefly report their own package;
         * the overlay only compares it against the user's excluded list, so that noise
         * at worst flips pass-through for a moment.
         */
        val foregroundPackage = MutableStateFlow<String?>(null)

        /** True iff the service appears in the system's enabled-accessibility-services setting. */
        fun isEnabledInSettings(context: Context): Boolean {
            val expected = "${context.packageName}/${EdgeGestureAccessibilityService::class.java.name}"
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ) ?: return false
            val splitter = TextUtils.SimpleStringSplitter(':').apply { setString(enabled) }
            while (splitter.hasNext()) {
                if (splitter.next().equals(expected, ignoreCase = true)) return true
            }
            return false
        }

        /** True iff the system has actually bound this service in the current process. */
        fun isBound(): Boolean = instance != null
    }
}
