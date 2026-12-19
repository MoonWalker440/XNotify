package app.xnotifier

import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast

/** Quick settings tile: pull down the notification shade, tap to start or stop XNotify. */
class QuickTile : TileService() {
    override fun onStartListening() {
        refresh()
    }

    override fun onClick() {
        val msg = Toggle.toggle(this)
        if (msg != "Started" && msg != "Stopped") Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
        refresh()
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val on = Scheduler.isActive()
        tile.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "XNotify"
        if (Build.VERSION.SDK_INT >= 29) tile.subtitle = Toggle.statusLine()
        tile.icon = Icon.createWithResource(this, R.drawable.ic_stat)
        tile.updateTile()
    }
}
