package com.ogesture.service

import android.content.pm.PackageManager
import android.os.IBinder
import android.os.Parcel
import android.os.ParcelFileDescriptor
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper

/**
 * The apps the Recents screen shows, which only the shell user may ask for, by way of Shizuku.
 *
 * It asks the activity manager for the report behind `dumpsys activity recents`. That needs
 * neither a helper process, which HyperOS crashes, nor any non-public API.
 */
object OpenApps {
    enum class Access { NOT_RUNNING, NOT_ALLOWED, READY }

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var reading: Deferred<Set<String>?>? = null

    fun access(): Access = when {
        !Shizuku.pingBinder() || Shizuku.isPreV11() -> Access.NOT_RUNNING
        Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED -> Access.NOT_ALLOWED
        else -> Access.READY
    }

    /** Package names, or null if they can't be had. Main thread only. */
    suspend fun read(): Set<String>? {
        // A call into the system can't be interrupted, so don't pile up behind a stuck one.
        if (reading?.isActive == true) return null
        val report = scope.async {
            try {
                parse(recentsReport())
            } catch (e: Exception) {
                Log.w(TAG, "Could not read the open apps", e)
                null
            }
        }
        reading = report
        return withTimeoutOrNull(TIMEOUT_MS) { report.await() }
    }

    private fun recentsReport(): List<String> {
        val activityManager = ShizukuBinderWrapper(SystemServiceHelper.getSystemService("activity"))
        val (source, sink) = ParcelFileDescriptor.createPipe()
        // Read while it is being written: a long report doesn't fit into the pipe.
        scope.async {
            val data = Parcel.obtain()
            val reply = Parcel.obtain()
            try {
                sink.use { data.writeFileDescriptor(it.fileDescriptor) }
                data.writeStringArray(arrayOf("recents"))
                activityManager.transact(IBinder.DUMP_TRANSACTION, data, reply, 0)
                reply.readException()
            } catch (e: Exception) {
                Log.w(TAG, "Could not ask for the open apps", e)
            } finally {
                data.recycle()
                reply.recycle()
            }
        }
        return ParcelFileDescriptor.AutoCloseInputStream(source).bufferedReader().use { it.readLines() }
    }

    /** Null if this isn't the report as we know it. */
    internal fun parse(report: List<String>): Set<String>? {
        val start = report.indexOfFirst { it.trim().startsWith("Visible recent tasks") }
        if (start < 0) {
            // The heading is left out when there is nothing to list below it.
            val understood = report.any { it.trim() == "Recent tasks:" } && report.none { "type=standard" in it }
            return if (understood) emptySet() else null
        }
        return report.drop(start).mapNotNullTo(mutableSetOf()) { ACTIVITY.find(it)?.groupValues?.get(1) }
    }

    /** Not the top one: that can be another app's screen, opened from inside this one. */
    private val ACTIVITY = Regex("""^\s*(?:base|orig|real)Activity=\{([^/}]+)/""")
    private const val TAG = "OgestureOpenApps"
    private const val TIMEOUT_MS = 2_000L
}
