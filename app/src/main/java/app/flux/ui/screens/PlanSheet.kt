package app.flux.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.flux.AppContainer
import app.flux.data.AppInfo
import app.flux.data.AppSettings
import app.flux.data.Plan
import app.flux.data.PlanType
import app.flux.ui.components.AppIcon
import app.flux.ui.components.Chip
import app.flux.ui.components.FluxCard
import app.flux.ui.components.FluxSwitch
import app.flux.ui.components.Label
import app.flux.ui.components.SegmentedControl
import app.flux.ui.components.SheetPage
import app.flux.ui.components.pressable
import app.flux.ui.theme.Flux
import app.flux.ui.theme.FluxType
import app.flux.util.Format
import app.flux.util.Time
import app.flux.util.rememberHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

private val DailyPresets = listOf(1024, 1536, 2048, 2560, 3072, 5120)
private val MonthlyPresets = listOf(10 * 1024, 25 * 1024, 50 * 1024, 75 * 1024, 100 * 1024, 300 * 1024)
private val ValidityPresets = listOf(1, 7, 28, 30, 56, 84, 365)

@Composable
fun PlanSheet(settings: AppSettings, onChange: ((AppSettings) -> AppSettings) -> Unit, onBack: () -> Unit) {
    val c = Flux.colors
    val s = settings
    SheetPage(title = "Data plan", subtitle = "Quota, reset time and recharge", onBack = onBack) {
        item(key = "type") {
            FluxCard(Modifier.fillMaxWidth(), padding = 18.dp) {
                Text("How is your plan counted?", style = FluxType.bodyStrong, color = c.textPrimary)
                Spacer(Modifier.height(10.dp))
                SegmentedControl(PlanType.entries.map { it.label }, s.planType.ordinal, { i ->
                    val type = PlanType.entries[i]
                    onChange {
                        it.copy(
                            planType = type,
                            planQuotaMb = when {
                                type == PlanType.Daily && it.planQuotaMb > 10 * 1024 -> 2048
                                type == PlanType.Monthly && it.planQuotaMb < 5 * 1024 -> 50 * 1024
                                else -> it.planQuotaMb
                            },
                        )
                    }
                })
                Spacer(Modifier.height(8.dp))
                Text(
                    when (s.planType) {
                        PlanType.None -> "Flux still records everything — you just won't get a quota ring or alerts."
                        PlanType.Daily -> "A fresh quota every day, like 1.5 GB/day or 2 GB/day packs."
                        PlanType.Monthly -> "One allowance for the whole billing cycle."
                    },
                    style = FluxType.caption, color = c.textSecondary,
                )
            }
        }
        if (s.planType != PlanType.None) {
            item(key = "quota") {
                FluxCard(Modifier.fillMaxWidth(), padding = 18.dp) {
                    Text(if (s.planType == PlanType.Daily) "Data per day" else "Data per cycle", style = FluxType.bodyStrong, color = c.textPrimary)
                    Spacer(Modifier.height(8.dp))
                    Stepper(
                        value = Format.bytes(s.planQuotaMb * Plan.MB),
                        onMinus = { onChange { it.copy(planQuotaMb = (it.planQuotaMb - step(it)).coerceAtLeast(256)) } },
                        onPlus = { onChange { it.copy(planQuotaMb = it.planQuotaMb + step(it)) } },
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (if (s.planType == PlanType.Daily) DailyPresets else MonthlyPresets).forEach { mb ->
                            Chip(Format.bytes(mb * Plan.MB), s.planQuotaMb == mb) { onChange { it.copy(planQuotaMb = mb) } }
                        }
                    }
                }
            }
            item(key = "reset") {
                FluxCard(Modifier.fillMaxWidth(), padding = 18.dp) {
                    if (s.planType == PlanType.Daily) {
                        Text("Quota resets at", style = FluxType.bodyStrong, color = c.textPrimary)
                        Spacer(Modifier.height(8.dp))
                        Stepper(
                            value = Format.time(Time.at(Time.today(), s.planResetMinute)),
                            onMinus = { onChange { it.copy(planResetMinute = (it.planResetMinute - 30 + 1440) % 1440) } },
                            onPlus = { onChange { it.copy(planResetMinute = (it.planResetMinute + 30) % 1440) } },
                        )
                    } else {
                        Text("Cycle starts on day", style = FluxType.bodyStrong, color = c.textPrimary)
                        Spacer(Modifier.height(8.dp))
                        Stepper(
                            value = "${s.planCycleDay}",
                            onMinus = { onChange { it.copy(planCycleDay = if (it.planCycleDay <= 1) 31 else it.planCycleDay - 1) } },
                            onPlus = { onChange { it.copy(planCycleDay = if (it.planCycleDay >= 31) 1 else it.planCycleDay + 1) } },
                        )
                    }
                }
            }
            item(key = "rechargeLabel") { Label("RECHARGE (OPTIONAL)") }
            item(key = "recharge") {
                FluxCard(Modifier.fillMaxWidth(), padding = 18.dp) {
                    Text("Pack started", style = FluxType.bodyStrong, color = c.textPrimary)
                    Spacer(Modifier.height(8.dp))
                    val start = if (s.planStartEpochDay > 0) LocalDate.ofEpochDay(s.planStartEpochDay) else null
                    Stepper(
                        value = start?.let { Format.date(it) } ?: "Not set",
                        onMinus = { onChange { it.copy(planStartEpochDay = (if (it.planStartEpochDay > 0) it.planStartEpochDay else Time.today().toEpochDay()) - 1) } },
                        onPlus = { onChange { it.copy(planStartEpochDay = minOf((if (it.planStartEpochDay > 0) it.planStartEpochDay else Time.today().toEpochDay() - 1) + 1, Time.today().toEpochDay())) } },
                    )
                    Spacer(Modifier.height(16.dp))
                    Text("Valid for", style = FluxType.bodyStrong, color = c.textPrimary)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ValidityPresets.forEach { d ->
                            Chip("$d day${if (d == 1) "" else "s"}", s.planValidityDays == d) { onChange { it.copy(planValidityDays = d) } }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("Price paid", style = FluxType.bodyStrong, color = c.textPrimary)
                    Spacer(Modifier.height(8.dp))
                    var text by remember { mutableStateOf(if (s.planPrice > 0) s.planPrice.toString() else "") }
                    Row(
                        Modifier.fillMaxWidth().clip(CircleShape).background(c.fillMuted.copy(alpha = if (c.isDark) 0.6f else 1f)).padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(s.currency, style = FluxType.title, color = c.textSecondary)
                        Spacer(Modifier.width(8.dp))
                        BasicTextField(
                            value = text,
                            onValueChange = { v ->
                                val digits = v.filter { it.isDigit() }.take(6)
                                text = digits
                                onChange { it.copy(planPrice = digits.toIntOrNull() ?: 0) }
                            },
                            singleLine = true,
                            textStyle = FluxType.title.copy(color = c.textPrimary),
                            cursorBrush = SolidColor(c.accent),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Plan.rechargeExpiry(s)?.let {
                        Text("Pack ends ${Format.date(it)}. Flux reminds you a day before.", style = FluxType.caption, color = c.textSecondary)
                    }
                    Plan.costPerGb(s)?.let {
                        Text("That's about ${s.currency}${String.format(java.util.Locale.US, "%.1f", it)} per GB.", style = FluxType.caption, color = c.textSecondary)
                    }
                }
            }
        }
    }
}

private fun step(s: AppSettings): Int = if (s.planType == PlanType.Monthly) 1024 else 256

@Composable
private fun Stepper(value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    val c = Flux.colors
    val haptics = rememberHaptics()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        StepButton("−") { haptics.segment(); onMinus() }
        Text(value, style = FluxType.title, color = c.textPrimary, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        StepButton("+") { haptics.segment(); onPlus() }
    }
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    val c = Flux.colors
    Box(
        Modifier
            .size(44.dp)
            .pressable(pressedScale = 0.88f, onClick = onClick)
            .clip(CircleShape)
            .background(c.accent.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = FluxType.title, color = c.accent)
    }
}

/** Pick apps to leave out of totals (e.g. the hotspot, a work VPN, an app you don't care about). */
@Composable
fun ExcludedAppsSheet(container: AppContainer, settings: AppSettings, onChange: ((AppSettings) -> AppSettings) -> Unit, onBack: () -> Unit) {
    val c = Flux.colors
    val known by container.catalog.known.collectAsStateWithLifecycle()
    val installed by produceState<List<AppInfo>>(emptyList()) {
        value = withContext(Dispatchers.IO) { container.catalog.installedApps() }
    }
    val special = known.values.filter { it.kind != AppInfo.Kind.App }.distinctBy { it.uid }
    val all = (special + installed).distinctBy { it.uid }
        .sortedWith(compareByDescending<AppInfo> { it.uid in settings.excludedUids }.thenBy { it.label.lowercase() })

    SheetPage(title = "Left-out apps", subtitle = "${settings.excludedUids.size} hidden from totals", onBack = onBack) {
        item(key = "hint") {
            Text(
                "Left-out apps are still recorded, just not counted in Today, History, widgets or plan alerts.",
                style = FluxType.caption, color = c.textSecondary, modifier = Modifier.padding(horizontal = 6.dp),
            )
        }
        if (installed.isEmpty()) item(key = "loading") { Text("Loading apps…", style = FluxType.caption, color = c.textTertiary, modifier = Modifier.padding(6.dp)) }
        items(all, key = { it.uid }) { app ->
            FluxCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(app, size = 36.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(app.label, style = FluxType.body, color = c.textPrimary, maxLines = 1)
                        if (app.packageName != null) Text(app.packageName, style = FluxType.caption, color = c.textTertiary, maxLines = 1)
                    }
                    FluxSwitch(app.uid in settings.excludedUids, { on ->
                        onChange { st -> st.copy(excludedUids = if (on) st.excludedUids + app.uid else st.excludedUids - app.uid) }
                    })
                }
            }
        }
    }
}

