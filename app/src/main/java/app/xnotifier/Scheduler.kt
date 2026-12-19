package app.xnotifier

import android.content.Context
import android.content.Intent
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/**
 * Two ways to run the checks:
 *  - live mode (interval under 15 minutes): a foreground service that stays on - fast, uses more battery
 *  - battery-saver mode (15 minutes or more): Android's WorkManager wakes the app for each check
 */
object Scheduler {
    const val SAVER_MIN_SEC = 900
    private const val WORK_NAME = "tweet-check"
    private const val NOW_NAME = "tweet-check-now"

    /** Live mode keeps a service running. Also used when Telegram control should answer within seconds. */
    fun isLive(): Boolean = Store.intervalSec < SAVER_MIN_SEC || (Store.controlOn && Store.controlLive && Store.botToken.isNotEmpty())

    fun isActive(): Boolean = Store.enabled && (!isLive() || MonitorService.running)

    fun start(ctx: Context) {
        Store.enabled = true
        cancelAll(ctx)
        if (isLive()) {
            ctx.startForegroundService(Intent(ctx, MonitorService::class.java))
        } else {
            val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            val wm = WorkManager.getInstance(ctx)
            val periodic = PeriodicWorkRequest.Builder(CheckWorker::class.java, Store.intervalSec.toLong(), TimeUnit.SECONDS)
                .setConstraints(net)
                .build()
            wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, periodic)
            // and one check right now, so you don't wait a whole interval for the first one
            val now = OneTimeWorkRequest.Builder(CheckWorker::class.java).setConstraints(net).build()
            wm.enqueueUniqueWork(NOW_NAME, ExistingWorkPolicy.REPLACE, now)
        }
        XWidget.update(ctx)
    }

    fun stop(ctx: Context) {
        Store.enabled = false
        cancelAll(ctx)
        XWidget.update(ctx)
    }

    private fun cancelAll(ctx: Context) {
        val wm = WorkManager.getInstance(ctx)
        wm.cancelUniqueWork(WORK_NAME)
        wm.cancelUniqueWork(NOW_NAME)
        ctx.stopService(Intent(ctx, MonitorService::class.java))
    }
}
