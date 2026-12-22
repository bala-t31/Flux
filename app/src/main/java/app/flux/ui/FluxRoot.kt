package app.flux.ui

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.flux.AppContainer
import app.flux.R
import app.flux.service.FluxService
import app.flux.ui.components.AmbientBackground
import app.flux.ui.components.GlassTabBar
import app.flux.ui.components.TabItem
import app.flux.ui.screens.AppSheet
import app.flux.ui.screens.AppsScreen
import app.flux.ui.screens.DaySheet
import app.flux.ui.screens.ExcludedAppsSheet
import app.flux.ui.screens.HistoryScreen
import app.flux.ui.screens.InsightsScreen
import app.flux.ui.screens.LiveScreen
import app.flux.ui.screens.MacScreen
import app.flux.ui.screens.PairScreen
import app.flux.ui.screens.Onboarding
import app.flux.ui.screens.PlanSheet
import app.flux.ui.screens.SettingsScreen
import app.flux.ui.screens.TodayScreen
import app.flux.ui.screens.UpdateDialog
import app.flux.ui.theme.Flux
import app.flux.ui.theme.FluxMotion
import app.flux.update.UpdateState
import app.flux.util.Time
import app.flux.util.rememberHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

private val Tabs = listOf(
    TabItem("Today", R.drawable.ic_today),
    TabItem("History", R.drawable.ic_history),
    TabItem("Apps", R.drawable.ic_apps),
    TabItem("Insights", R.drawable.ic_insights),
)

@Composable
fun FluxRoot(container: AppContainer) {
    val c = Flux.colors
    val haptics = rememberHaptics()
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val updateState by container.updater.state.collectAsStateWithLifecycle()

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showPlan by rememberSaveable { mutableStateOf(false) }
    var showExcluded by rememberSaveable { mutableStateOf(false) }
    var showLive by rememberSaveable { mutableStateOf(false) }
    var showPair by rememberSaveable { mutableStateOf(false) }
    var showMac by rememberSaveable { mutableStateOf(false) }
    var openDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var openApp by rememberSaveable { mutableStateOf<Int?>(null) }

    var today by remember { mutableStateOf(Time.today()) }
    var nowMinute by remember { mutableLongStateOf(Time.now() / 60_000L) }
    var hasAccess by remember { mutableStateOf(container.stats.hasUsageAccess()) }

    // While visible: re-check permission, sync the archive, keep "today" fresh.
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            hasAccess = container.stats.hasUsageAccess()
            if (hasAccess) {
                launch { container.archiver.sync() }
            }
            var ticks = 0
            while (true) {
                delay(30_000)
                today = Time.today()
                nowMinute = Time.now() / 60_000L
                if (++ticks % 4 == 0 && hasAccess) container.archiver.sync()
            }
        }
    }

    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        container.settings.update { it.copy(wifiNames = granted) }
    }

    if (!hasAccess || !settings.onboarded) {
        Onboarding(container, hasAccess) {
            container.settings.update { it.copy(onboarded = true) }
            FluxService.start(container.appContext)
        }
        return
    }

    BackHandler(enabled = showPair) { showPair = false }
    BackHandler(enabled = !showPair && showMac) { showMac = false }
    BackHandler(enabled = openApp != null) { openApp = null }
    BackHandler(enabled = openApp == null && openDay != null) { openDay = null }
    BackHandler(enabled = openApp == null && openDay == null && (showPlan || showExcluded)) { showPlan = false; showExcluded = false }
    BackHandler(enabled = openApp == null && openDay == null && !showPlan && !showExcluded && (showSettings || showLive)) { showSettings = false; showLive = false }
    BackHandler(enabled = openApp == null && openDay == null && !showPlan && !showExcluded && !showSettings && !showLive && tab != 0) { tab = 0 }

    AmbientBackground(glow = c.accent, modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = tab,
            transitionSpec = {
                (fadeIn(tween(220, delayMillis = 40)) + scaleIn(FluxMotion.smooth(), initialScale = 0.985f)) togetherWith fadeOut(tween(110))
            },
            label = "tabs",
        ) { page ->
            when (page) {
                0 -> TodayScreen(
                    container = container, settings = settings, today = today, nowMinute = nowMinute,
                    update = updateState,
                    onUpdate = {
                        haptics.confirm()
                        if (updateState is UpdateState.Ready) container.updater.install() else container.updater.download()
                    },
                    onSettings = { showSettings = true },
                    onPlan = { showPlan = true },
                    onApp = { openApp = it },
                    onAllApps = { tab = 2 },
                    onLive = { showLive = true },
                    onMac = { showMac = true },
                )
                1 -> HistoryScreen(container, settings, today) { openDay = it.toEpochDay() }
                2 -> AppsScreen(container, settings, today) { openApp = it }
                else -> InsightsScreen(
                    container, settings, today,
                    onApp = { openApp = it },
                    onEnableWifiNames = {
                        if (container.wifi.hasPermission()) container.settings.update { it.copy(wifiNames = true) }
                        else locationPermission.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                    },
                )
            }
        }

        GlassTabBar(
            tabs = Tabs,
            selected = tab,
            onSelect = { tab = it },
            sideIcon = R.drawable.ic_speed,
            onSide = { showLive = true },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        )

        Overlay(showLive) { LiveScreen(container) { showLive = false } }
        Overlay(showSettings) {
            SettingsScreen(
                container = container,
                settings = settings,
                onChange = { container.settings.update(it) },
                onPlan = { showPlan = true },
                onExcluded = { showExcluded = true },
                onPairMac = { showPair = true },
                onMacPage = { showMac = true },
                onBack = { showSettings = false },
            )
        }
        Overlay(showPlan) { PlanSheet(settings, { container.settings.update(it) }) { showPlan = false } }
        Overlay(showExcluded) { ExcludedAppsSheet(container, settings, { container.settings.update(it) }) { showExcluded = false } }

        val dayValue = openDay
        val lastDay = remember { mutableStateOf<Long?>(null) }
        if (dayValue != null) lastDay.value = dayValue
        Overlay(dayValue != null) {
            lastDay.value?.let { d ->
                DaySheet(container, LocalDate.ofEpochDay(d), settings, onBack = { openDay = null }, onApp = { openApp = it })
            }
        }

        val appValue = openApp
        val lastApp = remember { mutableStateOf<Int?>(null) }
        if (appValue != null) lastApp.value = appValue
        Overlay(appValue != null) {
            lastApp.value?.let { uid ->
                AppSheet(
                    container, uid, settings, today,
                    onBack = { openApp = null },
                    onExclude = { on ->
                        container.settings.update { s -> s.copy(excludedUids = if (on) s.excludedUids + uid else s.excludedUids - uid) }
                    },
                )
            }
        }

        Overlay(showMac) { MacScreen(container, today) { showMac = false } }
        Overlay(showPair) { PairScreen(container, onDone = { showPair = false; showMac = true }, onBack = { showPair = false }) }

        // In-app update pop-up (once per version; the Today banner stays until updated).
        val available = (updateState as? UpdateState.Available)?.update
        var popupHidden by remember(available?.version) {
            mutableStateOf(available == null || container.updater.popupDismissed(available.version))
        }
        AnimatedVisibility(
            visible = available != null && !popupHidden,
            enter = fadeIn(tween(220)) + scaleIn(FluxMotion.lively(), initialScale = 0.9f),
            exit = fadeOut(tween(160)),
        ) {
            val shown = remember { mutableStateOf(available) }
            if (available != null) shown.value = available
            shown.value?.let { u ->
                UpdateDialog(
                    update = u,
                    onUpdate = {
                        popupHidden = true
                        container.updater.download()
                    },
                    onLater = {
                        popupHidden = true
                        container.updater.dismissPopup(u.version)
                    },
                )
            }
        }
    }
}

@Composable
private fun Overlay(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(FluxMotion.snappy<IntOffset>()) { it } + fadeIn(tween(200)),
        exit = slideOutHorizontally(FluxMotion.snappy<IntOffset>()) { it } + fadeOut(tween(180)),
    ) {
        content()
    }
}
