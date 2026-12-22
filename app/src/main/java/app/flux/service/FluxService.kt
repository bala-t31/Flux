package app.flux.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import app.flux.data.db.Net
import app.flux.flux
import app.flux.tile.UsageTileService
import app.flux.util.Time
import app.flux.widget.FluxWidgets
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

/**
 * Keeps Flux recording: samples live speed every second while the screen is on, copies
 * Android's counters into the archive every few minutes, splits Wi-Fi by network name,
 * fires plan alerts, refreshes widgets and runs the daily auto-backup.
 */
class FluxService : LifecycleService() {

    @Volatile private var screenOn = true
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            screenOn = intent.action != Intent.ACTION_SCREEN_OFF
        }
    }

    private var todayMobile = 0L
    private var todayWifi = 0L
    private var lastTitleKey = ""

    override fun onCreate() {
        super.onCreate()
        val c = flux
        ServiceCompat.startForeground(
            this,
            Notifications.ID_STATUS,
            buildStatus(),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
        )
        screenOn = getSystemService(PowerManager::class.java)?.isInteractive ?: true
        ContextCompat.registerReceiver(
            this, screenReceiver,
            IntentFilter().apply { addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF) },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        // Fast loop: live speed (status bar + speed widget).
        lifecycleScope.launch {
            var tick = 0L
            while (isActive) {
                if (screenOn) {
                    val speed = c.meter.sample()
                    val s = c.settings.settings.value
                    if (s.liveSpeed) {
                        val key = "${speed.down / 1024}/${speed.up / 1024}"
                        if (key != lastTitleKey) {
                            lastTitleKey = key
                            Notifications.post(this@FluxService, Notifications.ID_STATUS, buildStatus())
                        }
                    }
                    if (tick % 3 == 0L) launch { runCatching { FluxWidgets.refreshSpeed(this@FluxService) } }
                    tick++
                    delay(1_000)
                } else {
                    c.meter.sample()
                    delay(10_000)
                }
            }
        }

        // Slow loop: archive, Wi-Fi names, alerts, widgets, backup, updates.
        lifecycleScope.launch {
            var lastSync = 0L
            var lastWifi = 0L
            while (isActive) {
                val now = Time.now()
                if (now - lastWifi >= 60_000L) {
                    lastWifi = now
                    val delta = c.meter.takeWifiDelta()
                    if (c.settings.settings.value.wifiNames) runCatching { c.wifi.record(delta) }
                }
                val interval = if (screenOn) 5 * 60_000L else 30 * 60_000L
                if (now - lastSync >= interval) {
                    lastSync = now
                    runCatching { c.archiver.sync() }
                    launch { runCatching { c.sync.runScheduled() } } // NetPeek: direct on Wi-Fi, else mailbox
                    refreshToday()
                    Notifications.post(this@FluxService, Notifications.ID_STATUS, buildStatus())
                    runCatching { Alerts.check(this@FluxService, c) }
                    runCatching { FluxWidgets.refreshAll(this@FluxService) }
                    runCatching { UsageTileService.requestRefresh(this@FluxService) }
                    runCatching { c.autoBackupIfDue() }
                    runCatching { c.updater.checkIfDue() }
                }
                delay(30_000)
            }
        }
    }

    private suspend fun refreshToday() {
        val c = flux
        val from = Time.startOfDay(Time.today())
        val totals = runCatching { c.database.usage().totals(from, Long.MAX_VALUE, c.excludedList()) }.getOrDefault(emptyList())
        todayMobile = totals.filter { it.net == Net.MOBILE }.sumOf { it.total }
        todayWifi = totals.filter { it.net == Net.WIFI }.sumOf { it.total }
    }

    private fun buildStatus() = flux.let { c ->
        val s = c.settings.settings.value
        Notifications.status(
            this, c.meter.speed.value, s.liveSpeed, s.notifUsage, s.notifLockScreen, todayMobile, todayWifi,
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_REFRESH) {
            lifecycleScope.launch {
                refreshToday()
                Notifications.post(this@FluxService, Notifications.ID_STATUS, buildStatus())
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenReceiver) }
        super.onDestroy()
    }

    companion object {
        const val ACTION_REFRESH = "app.flux.action.REFRESH"

        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, FluxService::class.java)) }
        }

        /** Re-draws the notification right away (after a settings change). */
        fun refresh(context: Context) {
            runCatching {
                ContextCompat.startForegroundService(context, Intent(context, FluxService::class.java).setAction(ACTION_REFRESH))
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            FluxService.start(context)
        }
    }
}
