package com.ogesture.tasks

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import com.ogesture.gesture.TaskRow
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

/**
 * Changes apps through the system's own recent-apps list, by way of Shizuku. The helper process
 * is started by the first swipe and stopped after a minute without one, so it costs nothing
 * while it isn't used. Main thread only.
 */
class SystemTasks(context: Context, private val scope: CoroutineScope) {

    enum class Status { NOT_RUNNING, NOT_ALLOWED, READY }

    private val row = TaskRow()
    private var service: CompletableDeferred<ITaskService>? = null
    private var idleStop: Job? = null

    private val args = Shizuku.UserServiceArgs(
        ComponentName(context.packageName, TaskService::class.java.name),
    ).daemon(false).processNameSuffix("tasks").version(SERVICE_VERSION)

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            service?.complete(ITaskService.Stub.asInterface(binder))
        }

        override fun onServiceDisconnected(name: ComponentName) {
            service = null
        }
    }

    /** Returns false if the system's list can't be used, so the caller can fall back. */
    suspend fun switch(older: Boolean): Boolean {
        if (status() != Status.READY) return false
        return try {
            val tasks = withTimeoutOrNull(CONNECT_TIMEOUT_MS) { connect().await() }
            if (tasks == null) {
                stop()
                return false
            }
            val list = withContext(Dispatchers.IO) { tasks.recentTasks() }.asList()
            val target = row.step(older, list.first(), list.drop(1), SystemClock.uptimeMillis())
            if (target != null) withContext(Dispatchers.IO) { tasks.open(target, older) }
            stopWhenIdle()
            true
        } catch (e: Exception) {
            Log.w(TAG, "Could not use the system's recent apps", e)
            stop()
            false
        }
    }

    fun stop() {
        idleStop?.cancel()
        if (service == null) return
        service = null
        try {
            Shizuku.unbindUserService(args, connection, true)
        } catch (_: Exception) { /* Shizuku itself has stopped */ }
    }

    private fun connect(): CompletableDeferred<ITaskService> =
        service ?: CompletableDeferred<ITaskService>().also {
            service = it
            Shizuku.bindUserService(args, connection)
        }

    private fun stopWhenIdle() {
        idleStop?.cancel()
        idleStop = scope.launch {
            delay(IDLE_STOP_MS)
            stop()
        }
    }

    companion object {
        private const val TAG = "OgestureTasks"
        private const val SERVICE_VERSION = 1
        private const val CONNECT_TIMEOUT_MS = 3_000L
        private const val IDLE_STOP_MS = 60_000L

        fun status(): Status = when {
            !Shizuku.pingBinder() || Shizuku.isPreV11() -> Status.NOT_RUNNING
            Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED -> Status.NOT_ALLOWED
            else -> Status.READY
        }
    }
}
