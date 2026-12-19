package app.xnotifier

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters

/** Battery-saver mode: Android runs this about every chosen interval, even after a phone restart. */
class CheckWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        if (!Store.enabled) return Result.success()
        if (Control.ready()) {
            try {
                Control.poll(applicationContext, 0) // answer commands that arrived since the last check
            } catch (e: Exception) {
                // logged by Control
            }
        }
        Checker.runCycle(applicationContext, System.currentTimeMillis() + 8 * 60_000L, true) { !isStopped }
        return Result.success()
    }
}
