package app.flux.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) { System("System"), Light("Light"), Dark("Dark") }

/** How the mobile plan is counted. Daily = Indian-style "1.5 GB/day" packs. */
enum class PlanType(val label: String) { None("No plan"), Daily("Daily"), Monthly("Monthly") }

data class AppSettings(
    val theme: ThemeMode = ThemeMode.System,
    val accent: Int = 0,
    val haptics: Boolean = true,
    // Notification / status bar
    val liveSpeed: Boolean = true,
    val notifUsage: Boolean = true,
    val notifLockScreen: Boolean = false,
    // Plan
    val planType: PlanType = PlanType.None,
    /** Quota in MB (per day for Daily, per cycle for Monthly). */
    val planQuotaMb: Int = 2048,
    /** Minute of day the daily quota resets (0 = midnight). */
    val planResetMinute: Int = 0,
    /** Day of month a monthly cycle starts. */
    val planCycleDay: Int = 1,
    /** Recharge: epoch day the pack started, how long it lasts, what it cost. */
    val planStartEpochDay: Long = 0,
    val planValidityDays: Int = 28,
    val planPrice: Int = 0,
    val currency: String = "₹",
    // Alerts
    val alertWarn: Boolean = true,
    val alertWarnPercent: Int = 85,
    val alertLimit: Boolean = true,
    val alertRecharge: Boolean = true,
    // Privacy & data
    val excludedUids: Set<Int> = emptySet(),
    val wifiNames: Boolean = false,
    // Backup
    val autoBackup: Boolean = false,
    val backupUri: String = "",
    val lastBackupAt: Long = 0,
    // Bookkeeping
    val onboarded: Boolean = false,
    val lastSeenVersion: String = "",
)

/** Global switch read by Haptics so every tap respects the setting. */
object HapticsConfig {
    @Volatile var enabled: Boolean = true
}

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    init {
        HapticsConfig.enabled = _settings.value.haptics
    }

    @Synchronized
    fun update(transform: (AppSettings) -> AppSettings) {
        val s = transform(_settings.value)
        _settings.value = s
        HapticsConfig.enabled = s.haptics
        prefs.edit()
            .putString("theme", s.theme.name)
            .putInt("accent", s.accent)
            .putBoolean("haptics", s.haptics)
            .putBoolean("liveSpeed", s.liveSpeed)
            .putBoolean("notifUsage", s.notifUsage)
            .putBoolean("notifLockScreen", s.notifLockScreen)
            .putString("planType", s.planType.name)
            .putInt("planQuotaMb", s.planQuotaMb)
            .putInt("planResetMinute", s.planResetMinute)
            .putInt("planCycleDay", s.planCycleDay)
            .putLong("planStartEpochDay", s.planStartEpochDay)
            .putInt("planValidityDays", s.planValidityDays)
            .putInt("planPrice", s.planPrice)
            .putString("currency", s.currency)
            .putBoolean("alertWarn", s.alertWarn)
            .putInt("alertWarnPercent", s.alertWarnPercent)
            .putBoolean("alertLimit", s.alertLimit)
            .putBoolean("alertRecharge", s.alertRecharge)
            .putStringSet("excludedUids", s.excludedUids.map { it.toString() }.toSet())
            .putBoolean("wifiNames", s.wifiNames)
            .putBoolean("autoBackup", s.autoBackup)
            .putString("backupUri", s.backupUri)
            .putLong("lastBackupAt", s.lastBackupAt)
            .putBoolean("onboarded", s.onboarded)
            .putString("lastSeenVersion", s.lastSeenVersion)
            .apply()
    }

    private inline fun <reified E : Enum<E>> enumPref(key: String, default: E): E =
        runCatching { enumValueOf<E>(prefs.getString(key, default.name)!!) }.getOrDefault(default)

    private fun load(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            theme = enumPref("theme", d.theme),
            accent = prefs.getInt("accent", d.accent),
            haptics = prefs.getBoolean("haptics", d.haptics),
            liveSpeed = prefs.getBoolean("liveSpeed", d.liveSpeed),
            notifUsage = prefs.getBoolean("notifUsage", d.notifUsage),
            notifLockScreen = prefs.getBoolean("notifLockScreen", d.notifLockScreen),
            planType = enumPref("planType", d.planType),
            planQuotaMb = prefs.getInt("planQuotaMb", d.planQuotaMb),
            planResetMinute = prefs.getInt("planResetMinute", d.planResetMinute),
            planCycleDay = prefs.getInt("planCycleDay", d.planCycleDay),
            planStartEpochDay = prefs.getLong("planStartEpochDay", d.planStartEpochDay),
            planValidityDays = prefs.getInt("planValidityDays", d.planValidityDays),
            planPrice = prefs.getInt("planPrice", d.planPrice),
            currency = prefs.getString("currency", d.currency) ?: d.currency,
            alertWarn = prefs.getBoolean("alertWarn", d.alertWarn),
            alertWarnPercent = prefs.getInt("alertWarnPercent", d.alertWarnPercent),
            alertLimit = prefs.getBoolean("alertLimit", d.alertLimit),
            alertRecharge = prefs.getBoolean("alertRecharge", d.alertRecharge),
            excludedUids = prefs.getStringSet("excludedUids", emptySet()).orEmpty().mapNotNull { it.toIntOrNull() }.toSet(),
            wifiNames = prefs.getBoolean("wifiNames", d.wifiNames),
            autoBackup = prefs.getBoolean("autoBackup", d.autoBackup),
            backupUri = prefs.getString("backupUri", d.backupUri) ?: "",
            lastBackupAt = prefs.getLong("lastBackupAt", d.lastBackupAt),
            onboarded = prefs.getBoolean("onboarded", d.onboarded),
            lastSeenVersion = prefs.getString("lastSeenVersion", d.lastSeenVersion) ?: "",
        )
    }
}
