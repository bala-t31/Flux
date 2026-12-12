package app.flux.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import android.graphics.drawable.Icon
import app.flux.MainActivity
import app.flux.R
import app.flux.data.Speed
import app.flux.update.AppUpdate
import app.flux.update.UpdateActionReceiver
import app.flux.util.Format

object Notifications {
    const val CHANNEL_STATUS = "flux_status"
    const val CHANNEL_ALERTS = "flux_alerts"
    const val CHANNEL_UPDATES = "flux_updates"
    const val ID_STATUS = 1
    private const val ID_ALERT = 100
    private const val ID_RECHARGE = 101
    private const val ID_UPDATE = 200

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_STATUS, "Live speed & today's usage", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Network speed in the status bar and today's data usage."
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_SECRET
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERTS, "Data alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Warnings when you're close to or over your data limit, and recharge reminders."
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_UPDATES, "App updates", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Pops up when a new version of Flux is ready."
            }
        )
    }

    /** The always-on notification: live speed (as the status-bar icon) and today's usage. */
    fun status(
        context: Context,
        speed: Speed?,
        liveSpeed: Boolean,
        showUsage: Boolean,
        lockScreen: Boolean,
        todayMobile: Long,
        todayWifi: Long,
    ): Notification {
        val title = when {
            liveSpeed && speed != null -> "↓ ${Format.speed(speed.down)}   ↑ ${Format.speed(speed.up)}"
            showUsage -> "Today: ${Format.bytes(todayMobile + todayWifi)}"
            else -> "Flux is keeping your data history"
        }
        val text = if (showUsage) "Mobile ${Format.bytes(todayMobile)} · Wi-Fi ${Format.bytes(todayWifi)}" else "Tap to open Flux"
        val b = Notification.Builder(context, CHANNEL_STATUS)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openApp(context))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_STATUS)
            .setVisibility(if (lockScreen) Notification.VISIBILITY_PUBLIC else Notification.VISIBILITY_SECRET)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }
        if (liveSpeed && speed != null) {
            b.setSmallIcon(Icon.createWithBitmap(speedIcon(speed.total)))
        } else {
            b.setSmallIcon(R.drawable.ic_stat_flux)
        }
        return b.build()
    }

    /** Draws "2.4 / MB/s" as a white status-bar icon, like the speed meters people know. */
    private fun speedIcon(bps: Long): Bitmap {
        val size = 96
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val (value, unit) = Format.speedCompact(bps)
        val top = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            textSize = if (value.length >= 4) 50f else 62f
        }
        val bottom = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            textSize = 36f
        }
        canvas.drawText(value, size / 2f, 56f, top)
        canvas.drawText(unit, size / 2f, 92f, bottom)
        return bmp
    }

    fun alert(context: Context, title: String, text: String) {
        val n = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_flux)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        post(context, ID_ALERT, n)
    }

    fun recharge(context: Context, title: String, text: String) {
        val n = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_flux)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        post(context, ID_RECHARGE, n)
    }

    fun updateAvailable(context: Context, update: AppUpdate) {
        val download = PendingIntent.getBroadcast(
            context, 1,
            Intent(context, UpdateActionReceiver::class.java).setAction(UpdateActionReceiver.ACTION_DOWNLOAD),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_stat_flux)
            .setContentTitle("Flux ${update.version} is here")
            .setContentText("Tap to update — it only takes a moment.")
            .setStyle(NotificationCompat.BigTextStyle().bigText(releaseSummary(update)))
            .setContentIntent(download)
            .addAction(0, "Update now", download)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .build()
        post(context, ID_UPDATE, n)
    }

    fun updateReady(context: Context, update: AppUpdate, installIntent: Intent) {
        val install = PendingIntent.getActivity(
            context, 2, installIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_stat_flux)
            .setContentTitle("Flux ${update.version} is ready")
            .setContentText("Tap to install.")
            .setContentIntent(install)
            .addAction(0, "Install", install)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        post(context, ID_UPDATE, n)
    }

    /** First few lines of the release notes, cleaned of markdown. */
    fun releaseSummary(update: AppUpdate): String {
        val lines = update.notes.lines()
            .map { it.trim().removePrefix("*").removePrefix("-").removePrefix("#").trim() }
            .filter { it.isNotEmpty() && !it.startsWith("http") && !it.contains("Full Changelog") && !it.startsWith("What's Changed") }
            .take(3)
        return if (lines.isEmpty()) "Tap to update — it only takes a moment." else lines.joinToString("\n")
    }

    @SuppressLint("MissingPermission")
    fun post(context: Context, id: Int, notification: Notification) {
        if (!canPost(context)) return
        NotificationManagerCompat.from(context).notify(id, notification)
    }

    private fun canPost(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
