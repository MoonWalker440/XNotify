package app.xnotifier

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager

class MonitorService : Service() {
    companion object {
        @Volatile
        var running = false
        const val NOTIF_ID = 1
    }

    private var worker: Thread? = null
    private var wake: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null && !Store.enabled) {
            stopSelf()
            return START_NOT_STICKY
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(this, App.CH_WATCH)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("XNotify is running")
            .setContentText("Watching " + Store.accounts().size + " account(s)")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, n)
        }

        if (worker == null) {
            running = true
            if (Store.keepAwake) {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                val lock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "xnotifier:watch")
                lock.setReferenceCounted(false)
                lock.acquire()
                wake = lock
            }
            val t = Thread { loop() }
            t.isDaemon = true
            worker = t
            t.start()
        }
        return START_STICKY
    }

    private fun loop() {
        AppLog.add("Service started")
        while (running) {
            try {
                cycle()
            } catch (e: InterruptedException) {
                break
            } catch (e: Exception) {
                AppLog.add("Check failed: " + e.message)
            }
            // wait for the next check; with Telegram control on, listen for commands meanwhile
            val start = System.currentTimeMillis()
            while (running && System.currentTimeMillis() - start < Store.intervalSec * 1000L) {
                try {
                    if (Control.ready()) {
                        try {
                            Control.poll(this, 20)
                        } catch (e: java.io.IOException) {
                            nap(15_000) // error already logged; don't hammer
                        }
                    } else {
                        Thread.sleep(1000)
                    }
                } catch (e: InterruptedException) {
                    break
                } catch (e: Exception) {
                    AppLog.add("Control failed: " + e.message)
                    nap(15_000)
                }
            }
        }
        AppLog.add("Service stopped")
    }

    private fun nap(ms: Long) {
        try {
            Thread.sleep(ms)
        } catch (e: InterruptedException) {
            // the service is being stopped; the loop checks `running`
        }
    }

    private fun cycle() {
        Checker.runCycle(this, Long.MAX_VALUE, false) { running }
    }

    override fun onDestroy() {
        running = false
        worker?.interrupt()
        worker = null
        try {
            wake?.release()
        } catch (e: Exception) {
            // already released
        }
        wake = null
        super.onDestroy()
    }
}
