# Flux

A free, premium-feeling Android **data usage monitor** that keeps your history for years.
Kotlin + Jetpack Compose, minSdk 26. Same design language as [Volta](https://github.com/bala-t31/Volta).

| Area | What it does |
|---|---|
| **Today** | Rolling total, mobile vs Wi-Fi (sent/received), hour-by-hour chart, top apps, live speed |
| **History** | Week / month / year charts with paging, 6-month heatmap calendar, all-time records, day details |
| **Apps** | Every app by range and network, foreground vs background, 7/30/90-day detail, time-of-day profile |
| **Insights** | Weekly recap, daily rhythm, background data hogs, Wi-Fi split by network name, cost per GB |
| **Plan** | Daily (e.g. 2 GB/day) or monthly quota, reset time, ring + forecast, warning/limit alerts, recharge reminder |
| **Live** | Live speed graph, speed test (ping, download, upload) with saved history |
| **Everywhere** | Speed in the status bar, home-screen widgets (usage S/M/L + live speed), Quick Settings tile |
| **Backup** | Backup file in Google Drive (via the system picker) with daily auto-backup, restore, CSV export |

## How the history works

Android keeps per-app counters (`NetworkStatsManager`) for only a few weeks. Flux copies them into its own
Room database every hour (`data/Archiver.kt`): hourly slots for 90 days, then rolled into daily slots, so a
year of history stays a few MB. On first launch it backfills whatever Android still has (up to 90 days).

Needs **Usage access** (Settings → Usage access → Flux). Wi-Fi names need location permission (optional).

## Shipping an update

1. Bump `VERSION`, update `RELEASE_NOTES.md`, push to `main` (CI compiles it).
2. Push `main` to the `release` branch → GitHub Actions builds the signed APK and publishes release `vX.Y.Z`.
3. Installed copies check GitHub Releases, pop up "Flux X.Y.Z is here" and update themselves.

Repo secrets: `KEYSTORE_BASE64` (base64 of the release .jks) and `KEYSTORE_PASSWORD` (alias `flux`).
