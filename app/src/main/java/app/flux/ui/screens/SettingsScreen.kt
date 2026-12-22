package app.flux.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.flux.AppContainer
import app.flux.BuildConfig
import app.flux.R
import app.flux.data.AppSettings
import app.flux.data.Backup
import app.flux.data.PlanType
import app.flux.data.ThemeMode
import app.flux.service.FluxService
import app.flux.ui.components.ActionRow
import app.flux.ui.components.FluxCard
import app.flux.ui.components.Label
import app.flux.ui.components.RowDivider
import app.flux.ui.components.SecondaryButton
import app.flux.ui.components.SegmentedControl
import app.flux.ui.components.SheetPage
import app.flux.ui.components.SliderRow
import app.flux.ui.components.SwitchRow
import app.flux.ui.components.pressable
import app.flux.ui.theme.AccentOptions
import app.flux.ui.theme.Flux
import app.flux.ui.theme.FluxMotion
import app.flux.ui.theme.FluxType
import app.flux.util.Export
import app.flux.util.Format
import app.flux.util.rememberHaptics
import kotlinx.coroutines.launch

const val DEVELOPER_INSTAGRAM = "https://www.instagram.com/bala_t31/"
const val WEBSITE = "https://getfluxapp.netlify.app"
private const val GITHUB = "https://github.com/bala-t31/Flux"

@Composable
fun SettingsScreen(
    container: AppContainer,
    settings: AppSettings,
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    onPlan: () -> Unit,
    onExcluded: () -> Unit,
    onPairMac: () -> Unit,
    onMacPage: () -> Unit,
    onBack: () -> Unit,
) {
    val c = Flux.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    var message by remember { mutableStateOf<String?>(null) }

    val createBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(Backup.MIME)) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            onChange { it.copy(backupUri = uri.toString(), autoBackup = true) }
            scope.launch {
                val r = container.backup.write(uri)
                message = r.fold({ "Backed up (${Format.bytes(it)}). Flux will refresh this file every day." }, { "Backup failed: ${it.message}" })
                if (r.isSuccess) haptics.confirm() else haptics.reject()
            }
        }
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val r = container.backup.restore(uri)
            if (r.isSuccess) container.backup.restart()
            else message = "Couldn't restore: ${r.exceptionOrNull()?.message}"
        }
    }
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        onChange { it.copy(wifiNames = granted) }
        if (!granted) message = "Wi-Fi names need location permission. You can allow it in Android settings."
    }

    SheetPage(title = "Settings", onBack = onBack) {
        // ---------- Appearance ----------
        item(key = "appLabel") { Label("APPEARANCE") }
        item(key = "appearance") {
            FluxCard(Modifier.fillMaxWidth(), padding = 18.dp) {
                Text("Theme", style = FluxType.bodyStrong, color = c.textPrimary)
                Spacer(Modifier.height(10.dp))
                SegmentedControl(
                    options = ThemeMode.entries.map { it.label },
                    selected = settings.theme.ordinal,
                    onSelect = { i -> onChange { it.copy(theme = ThemeMode.entries[i]) } },
                )
                Spacer(Modifier.height(20.dp))
                Text("Accent color", style = FluxType.bodyStrong, color = c.textPrimary)
                Text(AccentOptions.getOrElse(settings.accent) { AccentOptions[0] }.name, style = FluxType.caption, color = c.textSecondary)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    AccentOptions.forEachIndexed { i, option ->
                        val selected = i == settings.accent
                        val ring by animateFloatAsState(if (selected) 1f else 0f, FluxMotion.lively(), label = "accent")
                        Box(
                            Modifier
                                .size(38.dp)
                                .pressable(pressedScale = 0.85f, onPress = { haptics.tick() }) { onChange { it.copy(accent = i) } }
                                .border(2.dp, (if (c.isDark) option.dark else option.light).copy(alpha = ring), CircleShape)
                                .padding(5.dp)
                                .clip(CircleShape)
                                .background(if (c.isDark) option.dark else option.light),
                        )
                    }
                }
            }
        }
        item(key = "feel") {
            FluxCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                SwitchRow("Haptics", "Crisp taps on buttons, switches and charts", settings.haptics) { v -> onChange { it.copy(haptics = v) } }
            }
        }

        // ---------- Status bar ----------
        item(key = "sbLabel") { Label("STATUS BAR & NOTIFICATION") }
        item(key = "sb") {
            FluxCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                SwitchRow("Live speed in status bar", "Shows the current speed as the notification icon", settings.liveSpeed) { v ->
                    onChange { it.copy(liveSpeed = v) }; FluxService.refresh(context)
                }
                RowDivider()
                SwitchRow("Today's usage in notification", "Mobile and Wi-Fi totals for today", settings.notifUsage) { v ->
                    onChange { it.copy(notifUsage = v) }; FluxService.refresh(context)
                }
                RowDivider()
                SwitchRow("Show on lock screen", null, settings.notifLockScreen) { v ->
                    onChange { it.copy(notifLockScreen = v) }; FluxService.refresh(context)
                }
            }
        }

        // ---------- Plan & alerts ----------
        item(key = "planLabel") { Label("DATA PLAN & ALERTS") }
        item(key = "plan") {
            FluxCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                ActionRow(
                    "Data plan",
                    when (settings.planType) {
                        PlanType.None -> "Not set"
                        PlanType.Daily -> "${Format.bytes(settings.planQuotaMb * 1024L * 1024L)} per day"
                        PlanType.Monthly -> "${Format.bytes(settings.planQuotaMb * 1024L * 1024L)} per month"
                    },
                    onClick = onPlan,
                )
                RowDivider()
                SwitchRow("Warn me early", "When I've used ${settings.alertWarnPercent}% of my quota", settings.alertWarn) { v -> onChange { it.copy(alertWarn = v) } }
                SliderRow("Warning level", settings.alertWarnPercent, 50..95, 5, settings.alertWarn) { v -> onChange { it.copy(alertWarnPercent = v) } }
                RowDivider()
                SwitchRow("Limit reached", "When the whole quota is used", settings.alertLimit) { v -> onChange { it.copy(alertLimit = v) } }
                RowDivider()
                SwitchRow("Recharge reminder", "A day before your pack ends", settings.alertRecharge) { v -> onChange { it.copy(alertRecharge = v) } }
            }
        }

        // ---------- Tracking ----------
        item(key = "trackLabel") { Label("TRACKING") }
        item(key = "track") {
            FluxCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                SwitchRow(
                    "Wi-Fi network names",
                    "Split Wi-Fi usage by network. Needs location permission; nothing leaves your phone.",
                    settings.wifiNames && container.wifi.hasPermission(),
                ) { v ->
                    if (v && !container.wifi.hasPermission()) locationPermission.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                    else onChange { it.copy(wifiNames = v) }
                }
                RowDivider()
                ActionRow("Left-out apps", if (settings.excludedUids.isEmpty()) "None" else "${settings.excludedUids.size} hidden from totals", onClick = onExcluded)
                RowDivider()
                ActionRow(
                    "Usage access",
                    if (container.stats.hasUsageAccess()) "Allowed — Flux can read data usage" else "Not allowed — tap to fix",
                ) {
                    runCatching { context.startActivity(container.stats.usageAccessIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
            }
        }

        // ---------- Mac (NetPeek) ----------
        item(key = "macLabel") { Label("MAC (NETPEEK)") }
        item(key = "mac") {
            MacSection(container, onPairMac, onMacPage) { message = it }
        }

        // ---------- Backup ----------
        item(key = "backupLabel") { Label("BACKUP & RESTORE") }
        item(key = "backup") {
            FluxCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                ActionRow(
                    if (settings.backupUri.isEmpty()) "Back up to Google Drive" else "Change backup file",
                    "Pick Drive (or any folder) in the file picker",
                ) { createBackup.launch(Backup.SUGGESTED_NAME) }
                if (settings.backupUri.isNotEmpty()) {
                    RowDivider()
                    SwitchRow(
                        "Daily auto-backup",
                        if (settings.lastBackupAt > 0) "Last backup ${Format.dateTime(settings.lastBackupAt)}" else "Not backed up yet",
                        settings.autoBackup,
                    ) { v -> onChange { it.copy(autoBackup = v) } }
                    RowDivider()
                    ActionRow("Back up now") {
                        scope.launch {
                            val r = container.backup.write(Uri.parse(settings.backupUri))
                            message = r.fold({ "Backed up (${Format.bytes(it)})." }, { "Backup failed — pick the file again." })
                            if (r.isSuccess) haptics.confirm() else haptics.reject()
                        }
                    }
                }
                RowDivider()
                ActionRow("Restore from backup", "Brings back all history from a Flux backup file") { openBackup.launch(arrayOf("*/*")) }
                RowDivider()
                ActionRow("Export as spreadsheet (CSV)", "Every app, every day") {
                    scope.launch {
                        runCatching { context.startActivity(Export.csv(context, container.database, container.catalog)) }
                    }
                }
            }
        }
        message?.let { m ->
            item(key = "message") {
                Text(m, style = FluxType.caption, color = c.accent, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp))
            }
        }

        // ---------- About ----------
        item(key = "aboutLabel") { Label("ABOUT") }
        item(key = "about") { AboutCard() }
        item(key = "links") {
            FluxCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                ActionRow("Website", "getfluxapp.netlify.app") { open(context, WEBSITE) }
                RowDivider()
                ActionRow("Source on GitHub", "bala-t31/Flux") { open(context, GITHUB) }
                RowDivider()
                ActionRow("Check for updates", "You have ${BuildConfig.VERSION_NAME}") {
                    scope.launch {
                        container.updater.checkIfDue(force = true)
                        message = if (container.updater.state.value is app.flux.update.UpdateState.None) "You're on the latest version." else "An update is available — see Today."
                    }
                }
            }
        }
        item(key = "footer") {
            Text(
                "Flux ${BuildConfig.VERSION_NAME} · Free forever. No ads, no account.\nYour data never leaves your phone.",
                style = FluxType.caption, color = c.textTertiary,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Pairing with NetPeek on a Mac: status, away switch, sync now, unpair. */
@Composable
private fun MacSection(container: AppContainer, onPair: () -> Unit, onMacPage: () -> Unit, onMessage: (String) -> Unit) {
    val c = Flux.colors
    val scope = rememberCoroutineScope()
    val status by container.sync.status.collectAsStateWithLifecycle()
    var confirmUnpair by remember { mutableStateOf(false) }
    FluxCard(Modifier.fillMaxWidth(), padding = 0.dp) {
        if (!status.paired) {
            ActionRow(
                "Pair with your Mac",
                "With NetPeek on your Mac, each app shows the other device's usage. Scan once, no account.",
                onClick = onPair,
            )
            return@FluxCard
        }
        ActionRow(
            status.macName.ifBlank { "Your Mac" },
            when {
                status.running -> "Syncing…"
                status.lastError != null -> status.lastError
                status.lastSyncAt > 0 -> "Last synced ${Format.dateTime(status.lastSyncAt)}"
                else -> "Not synced yet"
            },
            onClick = onMacPage,
        )
        RowDivider()
        SwitchRow(
            "Sync when away from home",
            if (!status.macAway) "Turned off on your Mac, so it's off for both."
            else "Uses an encrypted online mailbox when you're not on the same Wi-Fi. Turning it off stops it on both devices.",
            status.away,
        ) { v -> scope.launch { container.sync.setAway(v) } }
        RowDivider()
        ActionRow("Sync now") { scope.launch { container.sync.syncNow() } }
        RowDivider()
        if (!confirmUnpair) {
            ActionRow("Unpair", accent = true) { confirmUnpair = true }
        } else {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Text("Unpair from ${status.macName.ifBlank { "your Mac" }}?", style = FluxType.bodyStrong, color = c.textPrimary)
                Text("Keep or delete the Mac's history on this phone?", style = FluxType.caption, color = c.textSecondary)
                Spacer(Modifier.height(12.dp))
                SecondaryButton("Unpair, keep Mac history") {
                    confirmUnpair = false
                    scope.launch { container.sync.unpair(keepHistory = true); onMessage("Unpaired. The Mac's history was kept.") }
                }
                Spacer(Modifier.height(8.dp))
                SecondaryButton("Unpair and delete Mac history") {
                    confirmUnpair = false
                    scope.launch { container.sync.unpair(keepHistory = false); onMessage("Unpaired. The Mac's history was deleted.") }
                }
                Spacer(Modifier.height(8.dp))
                SecondaryButton("Cancel") { confirmUnpair = false }
            }
        }
    }
}

/** Developer shout-out with photo and an Instagram feedback button. */
@Composable
private fun AboutCard() {
    val c = Flux.colors
    val context = LocalContext.current
    val haptics = rememberHaptics()
    FluxCard(Modifier.fillMaxWidth(), padding = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(R.drawable.developer),
                contentDescription = "Tanmoy, developer of Flux",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(68.dp)
                    .border(2.dp, c.accent, CircleShape)
                    .padding(3.dp)
                    .clip(CircleShape),
            )
            Spacer(Modifier.width(16.dp))
            Column {
                Text("Made with ♥ by", style = FluxType.caption, color = c.textSecondary)
                Text("Tanmoy", style = FluxType.title, color = c.textPrimary)
                Text("@bala_t31", style = FluxType.caption, color = c.textSecondary)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("Found a bug or have an idea? I read every message.", style = FluxType.caption, color = c.textSecondary)
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .pressable(onPress = { haptics.click() }) { open(context, DEVELOPER_INSTAGRAM) }
                .clip(CircleShape)
                .background(Brush.horizontalGradient(listOf(Color(0xFF833AB4), Color(0xFFE1306C), Color(0xFFF77737))))
                .padding(vertical = 13.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("Send feedback on Instagram", style = FluxType.bodyStrong, color = Color.White)
        }
    }
}

fun open(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
