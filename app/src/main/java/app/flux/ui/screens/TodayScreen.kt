package app.flux.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.flux.AppContainer
import app.flux.R
import app.flux.data.AppSettings
import app.flux.data.Plan
import app.flux.data.PlanStatus
import app.flux.data.PlanType
import app.flux.data.db.Net
import app.flux.ui.byDay
import app.flux.ui.components.Banner
import app.flux.ui.components.Bar
import app.flux.ui.components.BarChart
import app.flux.ui.components.CardTitle
import app.flux.ui.components.FluxCard
import app.flux.ui.components.GlassIconButton
import app.flux.ui.components.LegendDot
import app.flux.ui.components.RollingText
import app.flux.ui.components.SplitRing
import app.flux.ui.components.TabPage
import app.flux.ui.components.pressable
import app.flux.ui.hoursOf
import app.flux.ui.theme.Flux
import app.flux.ui.theme.FluxType
import app.flux.ui.toSplit
import app.flux.update.UpdateState
import app.flux.util.Format
import app.flux.util.Time
import app.flux.util.rememberHaptics
import java.time.LocalDate

@Composable
fun TodayScreen(
    container: AppContainer,
    settings: AppSettings,
    today: LocalDate,
    nowMinute: Long,
    update: UpdateState,
    onUpdate: () -> Unit,
    onSettings: () -> Unit,
    onPlan: () -> Unit,
    onApp: (Int) -> Unit,
    onAllApps: () -> Unit,
    onLive: () -> Unit,
    onMac: () -> Unit = {},
) {
    val c = Flux.colors
    val db = container.database.usage()
    val excluded = remember(settings.excludedUids) { container.excludedList() }
    val dayStart = Time.startOfDay(today)

    val totalsFlow = remember(dayStart, excluded) { db.observeTotals(dayStart, Long.MAX_VALUE, excluded) }
    val split = totalsFlow.collectAsStateWithLifecycle(emptyList()).value.toSplit()
    val slotsFlow = remember(dayStart, excluded) { db.observeSlots(Time.startOfDay(today.minusDays(1)), Long.MAX_VALUE, excluded) }
    val slots by slotsFlow.collectAsStateWithLifecycle(emptyList())
    val appsFlow = remember(dayStart) { db.observeApps(dayStart, Long.MAX_VALUE, -1) }
    val apps by appsFlow.collectAsStateWithLifecycle(emptyList())
    val known by container.catalog.known.collectAsStateWithLifecycle()
    val lastSync by container.archiver.lastSync.collectAsStateWithLifecycle()
    val speed by container.meter.speed.collectAsStateWithLifecycle()

    val period = remember(settings, nowMinute / 15) { Plan.period(settings) }
    val planFlow = remember(period, excluded) {
        db.observeTotals(period?.first ?: 0L, period?.second ?: 0L, excluded)
    }
    val planTotals by planFlow.collectAsStateWithLifecycle(emptyList())
    val plan = period?.let { (from, to) ->
        PlanStatus(settings.planType, from, to, Plan.quotaBytes(settings), planTotals.filter { it.net == Net.MOBILE }.sumOf { it.total })
    }

    TabPage(
        title = "Today",
        subtitle = Format.date(today),
        trailing = { GlassIconButton(R.drawable.ic_settings, "Settings", onSettings, size = 44.dp) },
    ) {
        if (update is UpdateState.Available || update is UpdateState.Ready || update is UpdateState.Downloading) {
            item(key = "update") {
                val (title, action) = when (update) {
                    is UpdateState.Ready -> "Flux ${update.update.version} is ready" to "Install"
                    is UpdateState.Downloading -> "Downloading Flux ${update.update.version}…" to ""
                    is UpdateState.Available -> "Flux ${update.update.version} is here" to "Update"
                    else -> "" to ""
                }
                Banner(R.drawable.ic_download, title, "New features and fixes", action, onClick = onUpdate)
            }
        }

        item(key = "hero") { HeroCard(split) }

        item(key = "plan") {
            if (plan != null) PlanCard(plan, settings, onPlan)
            else Banner(R.drawable.ic_plan, "Add your data plan", "Get a daily quota ring, a forecast and alerts before you run out.", "Set up", onClick = onPlan)
        }

        item(key = "hours") {
            HourlyCard(slots.hoursOf(today), yesterday = slots.byDay()[today.minusDays(1)]?.total ?: 0L)
        }

        item(key = "apps") {
            FluxCard(Modifier.fillMaxWidth(), padding = 18.dp) {
                CardTitle("Top apps today", trailing = "See all", onTrailing = onAllApps)
                Spacer(Modifier.height(10.dp))
                val visible = apps.filter { it.uid !in settings.excludedUids }.take(5)
                if (visible.isEmpty()) {
                    Text("Nothing yet today. Apps show up here as they use data.", style = FluxType.caption, color = c.textSecondary)
                }
                val max = visible.firstOrNull()?.total ?: 1L
                visible.forEach { a ->
                    AppRow(
                        info = known[a.uid] ?: container.catalog.info(a.uid),
                        total = a.total, share = a.total.toFloat() / max,
                        detail = "↓ ${Format.bytes(a.rx)}  ↑ ${Format.bytes(a.tx)}",
                        onClick = { onApp(a.uid) },
                    )
                }
            }
        }

        item(key = "live") {
            val haptics = rememberHaptics()
            FluxCard(Modifier.fillMaxWidth().pressable(pressedScale = 0.98f, onPress = { haptics.click() }, onClick = onLive), padding = 18.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Live speed", style = FluxType.bodyStrong, color = c.textPrimary)
                        Text(speed.link.label + " · tap for speed test", style = FluxType.caption, color = c.textSecondary)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("↓ ${Format.speed(speed.down)}", style = FluxType.subhead, color = c.accent)
                        Text("↑ ${Format.speed(speed.up)}", style = FluxType.subhead, color = c.wifi)
                    }
                }
            }
        }

        item(key = "mac") { MacCard(container, today, onMac) }

        item(key = "sync") {
            Text(
                if (lastSync > 0) "History saved · last update ${Format.time(lastSync)}" else "Building your history…",
                style = FluxType.caption, color = c.textTertiary,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

/** The paired Mac's usage today (from NetPeek). Shown only when paired. */
@Composable
private fun MacCard(container: AppContainer, today: LocalDate, onMac: () -> Unit) {
    val c = Flux.colors
    val haptics = rememberHaptics()
    val status by container.sync.status.collectAsStateWithLifecycle()
    if (!status.paired) return
    val start = Time.startOfDay(today)
    val totals = remember(start) { container.database.mac().observeTotals(start, Long.MAX_VALUE) }
        .collectAsStateWithLifecycle(emptyList()).value
    FluxCard(Modifier.fillMaxWidth().pressable(pressedScale = 0.98f, onPress = { haptics.click() }, onClick = onMac), padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(status.macName.ifBlank { "Your Mac" }, style = FluxType.bodyStrong, color = c.textPrimary)
                Text(
                    if (status.lastSyncAt > 0) "Mac today · synced ${Format.time(status.lastSyncAt)}" else "Mac today · not synced yet",
                    style = FluxType.caption, color = c.textSecondary,
                )
            }
            Text(Format.bytes(totals.sumOf { it.total }), style = FluxType.statValue, color = c.wifi)
        }
    }
}

@Composable
private fun HeroCard(split: app.flux.ui.Split) {
    val c = Flux.colors
    val (value, unit) = Format.split(split.total)
    FluxCard(Modifier.fillMaxWidth(), padding = 22.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("USED TODAY", style = FluxType.label, color = c.textSecondary)
                Row(verticalAlignment = Alignment.Bottom) {
                    RollingText(value, FluxType.bigValue, c.textPrimary)
                    Text(" $unit", style = FluxType.title, color = c.textSecondary, modifier = Modifier.padding(bottom = 6.dp))
                }
            }
            val total = split.total.coerceAtLeast(1).toFloat()
            Box(contentAlignment = Alignment.Center) {
                SplitRing(split.mobile / total, split.wifi / total, c.accent, c.wifi, Modifier.size(84.dp), width = 11.dp)
                Icon(painterResource(R.drawable.ic_flux), null, tint = c.textSecondary, modifier = Modifier.size(24.dp))
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NetTile("Mobile data", R.drawable.ic_mobile, c.accent, split.mobile, split.mobileRx, split.mobileTx, Modifier.weight(1f))
            NetTile("Wi-Fi", R.drawable.ic_wifi, c.wifi, split.wifi, split.wifiRx, split.wifiTx, Modifier.weight(1f))
        }
    }
}

@Composable
private fun NetTile(label: String, icon: Int, color: Color, total: Long, rx: Long, tx: Long, modifier: Modifier) {
    val c = Flux.colors
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(color.copy(alpha = if (c.isDark) 0.12f else 0.09f))
            .padding(14.dp),
    ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(icon), null, tint = color, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(label, style = FluxType.caption, color = c.textSecondary)
            }
            Spacer(Modifier.height(6.dp))
            Text(Format.bytes(total), style = FluxType.statValue, color = c.textPrimary)
            Spacer(Modifier.height(4.dp))
            Text("↓ ${Format.bytes(rx)}  ↑ ${Format.bytes(tx)}", style = FluxType.caption, color = c.textSecondary, maxLines = 1)
    }
}

@Composable
private fun PlanCard(plan: PlanStatus, settings: AppSettings, onPlan: () -> Unit) {
    val c = Flux.colors
    val haptics = rememberHaptics()
    val ringColor = when {
        plan.over -> c.danger
        plan.fraction >= settings.alertWarnPercent / 100f -> c.warning
        else -> c.accent
    }
    FluxCard(Modifier.fillMaxWidth().pressable(pressedScale = 0.98f, onPress = { haptics.click() }, onClick = onPlan), padding = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.Center) {
                SplitRing(plan.fraction.coerceAtMost(1f), 0f, ringColor, ringColor, Modifier.size(92.dp), width = 12.dp)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(Format.percent(plan.fraction.coerceAtMost(9.99f)), style = FluxType.statValue, color = c.textPrimary)
                    Text("used", style = FluxType.caption, color = c.textSecondary)
                }
            }
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Text(if (settings.planType == PlanType.Daily) "DAILY QUOTA" else "THIS CYCLE", style = FluxType.label, color = c.textSecondary)
                Text(
                    if (plan.over) "Over by ${Format.bytes(plan.used - plan.quota)}" else "${Format.bytes(plan.remaining)} left",
                    style = FluxType.title, color = if (plan.over) c.danger else c.textPrimary,
                )
                Text("${Format.bytes(plan.used)} of ${Format.bytes(plan.quota)}", style = FluxType.caption, color = c.textSecondary)
                Spacer(Modifier.height(6.dp))
                Text("Resets in ${Format.duration(plan.resetsInMs)}", style = FluxType.caption, color = c.textSecondary)
            }
        }
        val forecast = plan.forecastLimitAt()
        Spacer(Modifier.height(14.dp))
        val (msg, color) = when {
            plan.over -> "You're over your quota. Mobile data may be slowed or charged." to c.danger
            forecast != null -> "At this pace you'll run out at ${Format.time(forecast)}." to c.warning
            else -> "On track — about ${Format.bytes(plan.projected())} by the reset." to c.accent
        }
        Text(msg, style = FluxType.caption, color = color)
        Plan.rechargeDaysLeft(settings)?.let { left ->
            Spacer(Modifier.height(4.dp))
            Text(
                when {
                    left < 0 -> "Your pack has ended — recharge to keep data going."
                    left == 0L -> "Your pack ends today."
                    else -> "Pack ends in $left day${if (left == 1L) "" else "s"}."
                },
                style = FluxType.caption,
                color = if (left <= 1) c.warning else c.textSecondary,
            )
        }
    }
}

@Composable
private fun HourlyCard(hours: List<Bar>, yesterday: Long) {
    val c = Flux.colors
    var selected by rememberSaveable { mutableStateOf<Int?>(null) }
    val total = hours.sumOf { it.total }
    FluxCard(Modifier.fillMaxWidth(), padding = 18.dp) {
        val sel = selected
        if (sel != null) {
            CardTitle("${Format.hourLabel(sel)} – ${Format.hourLabel((sel + 1) % 24)}", trailing = Format.bytes(hours[sel].total))
            Text("Mobile ${Format.bytes(hours[sel].a)} · Wi-Fi ${Format.bytes(hours[sel].b)}", style = FluxType.caption, color = c.textSecondary)
        } else {
            CardTitle("Hour by hour", trailing = Format.bytes(total))
            val diff = if (yesterday > 0) ((total - yesterday) * 100 / yesterday) else null
            Text(
                if (diff == null) "Tap a bar for details" else if (diff >= 0) "$diff% more than all of yesterday" else "${-diff}% less than all of yesterday",
                style = FluxType.caption, color = c.textSecondary,
            )
        }
        Spacer(Modifier.height(14.dp))
        BarChart(
            bars = hours,
            labels = (0 until 24).map { Format.hourLabel(it) },
            colorA = c.accent, colorB = c.wifi,
            selected = selected, onSelect = { selected = it },
            labelEvery = 6, height = 130.dp,
            highlight = Time.hourOfDay(Time.now()).takeIf { selected == null },
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            LegendDot(c.accent, "Mobile")
            LegendDot(c.wifi, "Wi-Fi")
        }
    }
}
