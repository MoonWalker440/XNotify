package app.xnotifier

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.appcompat.app.AppCompatDelegate
import com.google.android.material.color.DynamicColors

class App : Application() {
    companion object {
        const val CH_WATCH = "watch"
        const val CH_ALERT = "alerts"
        const val CH_SILENT = "alerts_silent"
        const val CH_RING = "alerts_ring"
        const val CH_ALARM = "alerts_alarm"
        const val CH_STATUS = "status"
    }

    private fun nightModeFor(m: Int): Int = when (m) {
        1 -> AppCompatDelegate.MODE_NIGHT_NO
        2 -> AppCompatDelegate.MODE_NIGHT_YES
        else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
    }

    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        AppLog.load()
        AppCompatDelegate.setDefaultNightMode(nightModeFor(Store.themeMode))
        if (Store.dynamicColors) DynamicColors.applyToActivitiesIfAvailable(this)
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CH_WATCH, "Background service", NotificationManager.IMPORTANCE_LOW)
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_ALERT, "New posts", NotificationManager.IMPORTANCE_HIGH)
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_SILENT, "New posts (silent)", NotificationManager.IMPORTANCE_LOW)
        )
        val ring = NotificationChannel(CH_RING, "New posts (ringtone)", NotificationManager.IMPORTANCE_HIGH)
        ring.setSound(
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build()
        )
        nm.createNotificationChannel(ring)
        val alarm = NotificationChannel(CH_ALARM, "New posts (alarm)", NotificationManager.IMPORTANCE_HIGH)
        alarm.setSound(
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
        )
        alarm.enableVibration(true)
        nm.createNotificationChannel(alarm)
        nm.createNotificationChannel(
            NotificationChannel(CH_STATUS, "Status alerts", NotificationManager.IMPORTANCE_DEFAULT)
        )
    }
}
