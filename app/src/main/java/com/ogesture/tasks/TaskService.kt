package com.ogesture.tasks

import android.app.ActivityManager
import android.app.TaskInfo
import android.content.Context
import android.os.Binder
import android.os.Bundle
import android.util.Log
import androidx.annotation.Keep
import kotlin.system.exitProcess

/**
 * Reads the system's recent-apps list and reopens tasks from it — the list the Recents screen
 * shows. Only the shell user may do this, so Shizuku runs this class in a process of its own;
 * it is never used inside the app. The calls aren't public API, hence the reflection.
 */
@Keep
class TaskService @Keep constructor(private val context: Context) : ITaskService.Stub() {

    private val taskManager: Any by lazy {
        Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null)!!
    }

    override fun recentTasks(): IntArray {
        val userId = Binder.getCallingUid() / UIDS_PER_USER
        val slice = call("getRecentTasks", MAX_TASKS, ActivityManager.RECENT_IGNORE_UNAVAILABLE, userId)!!
        @Suppress("UNCHECKED_CAST")
        val tasks = slice.javaClass.getMethod("getList").invoke(slice)
            as List<ActivityManager.RecentTaskInfo>
        @Suppress("DEPRECATION") // taskId is -1 for apps that aren't running; this never is.
        val ids = tasks.filter(::isApp).map { it.persistentId }
        val front = (call("getFocusedRootTaskInfo") as TaskInfo?)?.taskId
        return intArrayOf(if (front in ids) front!! else NO_TASK) + ids
    }

    override fun open(taskId: Int, older: Boolean): Boolean = try {
        call("startActivityFromRecents", taskId, switchAnimation(context, older))
        true
    } catch (e: Exception) {
        Log.w(TAG, "Could not open task", e)
        false
    }

    override fun destroy() = exitProcess(0)

    /** Leaves out the home screen and the Recents screen itself. */
    private fun isApp(task: TaskInfo): Boolean {
        val type = TaskInfo::class.java.getMethod("getActivityType").invoke(task) as Int
        return type != ACTIVITY_TYPE_HOME && type != ACTIVITY_TYPE_RECENTS
    }

    private fun call(name: String, vararg args: Any?): Any? {
        val types = args.map { if (it is Int) Int::class.javaPrimitiveType!! else Bundle::class.java }
        return Class.forName("android.app.IActivityTaskManager")
            .getMethod(name, *types.toTypedArray())
            .invoke(taskManager, *args)
    }

    companion object {
        const val NO_TASK = -1
        private const val TAG = "OgestureTasks"
        private const val MAX_TASKS = 50
        private const val UIDS_PER_USER = 100_000
        private const val ACTIVITY_TYPE_HOME = 2
        private const val ACTIVITY_TYPE_RECENTS = 3
    }
}
