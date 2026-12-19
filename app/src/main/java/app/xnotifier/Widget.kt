package app.xnotifier

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Start/Stop from anywhere: used by the home screen widget and the quick settings tile. */
object Toggle {
    fun toggle(ctx: Context): String {
        return try {
            if (Scheduler.isActive()) {
                Scheduler.stop(ctx)
                "Stopped"
            } else if (Store.accounts().isEmpty()) {
                "Add an account in the app first"
            } else {
                Scheduler.start(ctx)
                "Started"
            }
        } catch (e: Exception) {
            // Android can refuse to start a service from the background; the app itself can always do it
            "Open XNotify and press Start"
        }
    }

    fun statusLine(): String = when {
        !Scheduler.isActive() -> "Stopped"
        Store.paused -> "Paused"
        Scheduler.isLive() -> "Running (live)"
        else -> "Active (battery saver)"
    }

    fun lastLine(): String {
        val last = Store.lastRun
        return if (last == 0L) "No check yet" else "Last check " + SimpleDateFormat("d MMM HH:mm", Locale.getDefault()).format(Date(last))
    }
}

class XWidget : AppWidgetProvider() {
    companion object {
        const val ACTION_TOGGLE = "app.xnotifier.TOGGLE"

        fun update(ctx: Context) {
            try {
                val mgr = AppWidgetManager.getInstance(ctx)
                val ids = mgr.getAppWidgetIds(ComponentName(ctx, XWidget::class.java))
                if (ids.isEmpty()) return
                val rv = RemoteViews(ctx.packageName, R.layout.widget)
                val on = Scheduler.isActive()
                rv.setTextViewText(R.id.widget_status, (if (on) "● " else "○ ") + Toggle.statusLine())
                rv.setTextViewText(R.id.widget_last, Toggle.lastLine())
                rv.setTextViewText(R.id.widget_toggle, if (on) "Stop" else "Start")
                val toggle = PendingIntent.getBroadcast(
                    ctx, 0, Intent(ctx, XWidget::class.java).setAction(ACTION_TOGGLE), PendingIntent.FLAG_IMMUTABLE
                )
                rv.setOnClickPendingIntent(R.id.widget_toggle, toggle)
                val open = PendingIntent.getActivity(ctx, 1, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
                rv.setOnClickPendingIntent(R.id.widget_root, open)
                mgr.updateAppWidget(ids, rv)
            } catch (e: Exception) {
                // a widget problem must never break checking
            }
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        update(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_TOGGLE) {
            Toggle.toggle(context)
            update(context)
        }
    }
}
