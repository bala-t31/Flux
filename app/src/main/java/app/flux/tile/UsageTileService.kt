package app.flux.tile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import app.flux.MainActivity
import app.flux.R
import app.flux.data.db.Net
import app.flux.flux
import app.flux.util.Format
import app.flux.util.Time
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Quick Settings tile: today's total, with the mobile/Wi-Fi split underneath. */
class UsageTileService : TileService() {

    private var scope: CoroutineScope? = null

    override fun onStartListening() {
        super.onStartListening()
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        scope = s
        s.launch { refresh() }
    }

    override fun onStopListening() {
        scope?.cancel()
        scope = null
        super.onStopListening()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private suspend fun refresh() {
        val tile = qsTile ?: return
        val c = flux
        val totals = withContext(Dispatchers.IO) {
            runCatching { c.database.usage().totals(Time.startOfDay(Time.today()), Long.MAX_VALUE, c.excludedList()) }
                .getOrDefault(emptyList())
        }
        val mobile = totals.filter { it.net == Net.MOBILE }.sumOf { it.total }
        val wifi = totals.filter { it.net == Net.WIFI }.sumOf { it.total }
        tile.icon = Icon.createWithResource(this, R.drawable.ic_stat_flux)
        tile.label = Format.bytes(mobile + wifi)
        tile.state = Tile.STATE_ACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = "Mobile ${Format.short(mobile)} · Wi-Fi ${Format.short(wifi)}"
        }
        tile.updateTile()
    }

    companion object {
        fun requestRefresh(context: Context) {
            TileService.requestListeningState(context, ComponentName(context, UsageTileService::class.java))
        }
    }
}
