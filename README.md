# LifeTrack

**A 100% offline-first native Android habit tracker, goal roadmap planner, and focus execution studio** built with Kotlin, Jetpack Compose Material 3 (**OLED Liquid Glass & 3D Studio** UI), Room, Hilt, WorkManager, Glance, and opt-in SQLCipher encryption.

[![Latest Release](https://img.shields.io/github/v/release/Anubhav-Sharma888/lifetrack?color=10b981&label=release)](https://github.com/Anubhav-Sharma888/lifetrack/releases/latest)
[![Download APK](https://img.shields.io/badge/Download-Signed%20APK%20v3.1.0-3b82f6?logo=android&logoColor=white)](https://github.com/Anubhav-Sharma888/lifetrack/releases/latest)
[![Release Workflow](https://github.com/Anubhav-Sharma888/lifetrack/actions/workflows/lifetrack-release.yml/badge.svg)](https://github.com/Anubhav-Sharma888/lifetrack/actions/workflows/lifetrack-release.yml)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.1.21-7f52ff?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/Compose-BOM%202025.05.01-4285f4?logo=jetpackcompose&logoColor=white)](app/build.gradle.kts)
[![Min SDK](https://img.shields.io/badge/Android-API%2026%2B%20(minSdk%2026)-3ddc84?logo=android&logoColor=white)](app/build.gradle.kts)
[![Offline First](https://img.shields.io/badge/Internet%20Permission-NONE-0f172a)](app/src/main/AndroidManifest.xml)
[![License: MIT](https://img.shields.io/badge/License-MIT-f59e0b.svg)](LICENSE)

> **No accounts. No `INTERNET` permission. No analytics SDKs. No cloud sync.** All habits, journals, goals, study sessions, alarms, and backups stay strictly on your device.

---

## Visual Walkthrough (All Core & v3.1 Screens)

> *UI Design Previews exported directly from the official [LifeTrack Figma Liquid Glass 3D Redesign](https://www.figma.com/design/CC1ZeYe2hMTtvAcMY0Iie4) (`v3.0` + `v3.1`). Replaceable with physical-device captures after device QA.*

### Daily Habits, Themes & Roadmaps

| Today — OLED Dark Glass | Today — Porcelain Light Glass | Goals & Roadmaps Hub | Analytics & Telemetry |
| :---: | :---: | :---: | :---: |
| ![Today OLED Dark](docs/screenshots/01_today_oled.png) | ![Today Porcelain Light](docs/screenshots/02_today_light.png) | ![Goals Roadmap](docs/screenshots/03_goals_roadmap.png) | ![Analytics Telemetry](docs/screenshots/04_analytics_telemetry.png) |
| Hero completion ring, 7-day recording strip, spine-free 3D habit cards, Privacy Mask toggle, and peeking **Up Next · Sessions** carousel. | Full daylight Porcelain Light Glass theme selectable from **Settings → Theme** with crisp contrast and soft ambient halos. | Multi-level `Goals → Phases → Milestones → Tasks` hub with status filters, progress telemetry, AI Plan Import, and Study Sessions shortcut. | Today / Week / Month glowing rings, matched You vs. You comparisons, 28-day heatmap, streaks, mood breakdown, and offline share card trigger. |

### Study Execution, Trophies & Ambient Surfaces

| Study Sessions & Recovery | 3D Achievements Gallery | Focus Timer & Audio Synth | AOD Clock, Widget & Tile |
| :---: | :---: | :---: | :---: |
| ![Study Sessions](docs/screenshots/05_study_sessions.png) | ![3D Achievements Gallery](docs/screenshots/06_trophies_vault.png) | ![Focus Timer & Offline Audio](docs/screenshots/07_v31_focus_audio.png) | ![AOD Clock, Widget & Quick Tile](docs/screenshots/08_v31_aod_widget_tile.png) |
| Planned wall-clock vs UTC actual sessions, awaiting-review recovery, snooze/partial/skip decisions, and burnout warning banner. | Studio-lit 3D milestone orbs with persisted acknowledgments, progress bars, and one-tap **Share Trophy Card** (`1080×1350` PNG). | Pomodoro, Countdown & Stopwatch modes, live Kotlin `AudioTrack` Brown/Pink/Binaural synthesis, and opt-in linked habit auto-credit. | Burn-in-safe `#000000` OLED AOD clock (`±18 dp/min` shift), second Glance **Goal & 7-Day Streak** widget, Quick Tile, and app shortcuts. |

### On-Device Intelligence, Security & Physical Triggers

| Correlations, Burnout & Privacy Mask | SQLCipher Vault, Merge Import & NFC/QR |
| :---: | :---: |
| ![Correlations & Burnout](docs/screenshots/09_v31_correlations_burnout.png) | ![SQLCipher Vault, Merge Import & NFC/QR](docs/screenshots/10_v31_vault_merge_nfc.png) |
| Local Pearson `r` & Spearman `ρ` correlation insights (same-day and next-day lag), rolling 4-week overcommitment detector with `+7d` reschedule, blurred private notes, and offline Wrapped share card. | Opt-in AES-256 SQLCipher database-at-rest Vault (Android Keystore wrapped), non-destructive **Merge (keep existing)** full-backup import, and pure-Kotlin QR / NFC sticker triggers (`lifetrack://`). |

---

## Quick Start — Installing & Updating

1. Download **`LifeTrack-3.1.0.apk`** (and optional `.sha256` checksum) from [GitHub Releases](https://github.com/Anubhav-Sharma888/lifetrack/releases/latest).
2. Install on Android **8.0 / API 26 or later**.
3. **In-place updates:** All official releases from `v2.8.0-preview.2` onward share the canonical package **`com.lifetrack.app`** and persistent 4096-bit release signing key — installing a newer release APK updates right over your existing app without creating duplicates or losing data.
4. Coming from an older pre-`v2.8` debug-signed preview fork (`com.lifetrack.app.preview`)? Read [UPGRADE.md](UPGRADE.md) to export your JSON backup and merge/import it safely before removing the old preview app.

---

## Complete Feature Guide (`v3.1.0`)

### 1. Habits, Flexible Scheduling & Smart Streaks
- **Three scheduling modes** with immutable effective-date history: `WEEKDAYS`, `EVERY_N_DAYS` cadence grids, and `WEEKLY_QUOTA` (`X times/week`, ISO Mon–Sun).
- **Quantitative targets & exact undo:** Increment partial amounts (`IN_PROGRESS` until reaching target), long-press for notes/status, and undo safely without overwriting newer edits.
- **Smart Streaks & Monthly Freeze:** Choose `STRICT`, `AUTOMATIC` (partial-credit threshold), or `MANUAL` per-day streak decisions, plus one app-wide monthly streak freeze.
- **Daily mood & journal reflections:** Optional 1–5 mood and 2,000-char journal entry per local date, redactable/blurred on demand via the **Privacy Mask** toggle.
- **Exact Ringing Alarms:** Foreground `AlarmRingService` (`mediaPlayback`) using `AlarmManager.setAlarmClock` when `SCHEDULE_EXACT_ALARM` is granted, with graceful inexact fallback and reboot/timezone reconciliation.

### 2. Goal Roadmaps, Pace Velocity & AI Plan Import
- **Structured hierarchy:** `Goals → Phases → Milestones → Tasks` with directed prerequisite dependency edges, DFS cycle detection, and permanent canonical UUIDs.
- **Non-destructive rescheduling:** Shifts task/phase/milestone/goal dates while recording audit rows in `goal_schedule_revisions` (never fabricating completion timestamps).
- **Smart Exam & Deadline Pace Calculator:** Dynamically computes required tasks/day or directional units/day (e.g., book pages/day) with `0 / 3 / 7d` early-finish buffer chips. Skipped tasks remain honestly counted as uncompleted work.
- **Goal Plan JSON (`lifetrack.goal-plan` v1):** Import AI-generated or hand-authored roadmaps with UUID duplicate classification (`Keep existing` / `Use imported` / `Copy as new` / `Skip`) and one-transaction rollback. See [docs/GOAL_PLAN_FORMAT.md](docs/GOAL_PLAN_FORMAT.md).

### 3. Study Sessions, Live Focus Timer & Procedural Audio
- **Timezone-safe sessions:** Planned wall-clock intent stored in an IANA zone alongside UTC actual execution evidence, with partial/skip/snooze recovery and planned-vs-actual analytics.
- **Peeking Today Carousel:** Upcoming and active `IN_PROGRESS` sessions surface in a horizontal peeking `LazyRow` on `TodayScreen` with one-tap Focus Timer launch.
- **Live Liquid-Glass Focus Timer & AOD Mode:** Pomodoro, Countdown, and Stopwatch modes, preset durations (`15/25/45/60/90m`), `FLAG_KEEP_SCREEN_ON`, and an ultra-dim `#000000` OLED clock face that drifts `±18 dp/min` to prevent burn-in.
- **Zero-Asset Focus Audio Synthesizer:** Real-time procedural stereo PCM streamed via Kotlin `AudioTrack` (`Brown Noise`, `Pink Noise`, `Binaural 14 Hz`, `Binaural 40 Hz`) — zero MP3 downloads.
- **Live Countdown Notification Actions:** `IN_PROGRESS` sessions display a native Android `Chronometer` countdown notification (lock-screen private) with **`Complete`** and **`+5 min`** buttons.
- **Opt-In Habit-to-Session Auto-Credit:** Check linked quantitative habits when completing a study session (or finishing the Focus Timer) to credit minutes/hours automatically without double data entry.

### 4. Android-Native Friction Reducers
- **Quick Settings Tile (`TileService`):** Pull down the shade to complete your top due habit in one tap or launch the active Focus Timer (shows `"Locked — tap to open"` with zero data read when App Lock is on).
- **App Shortcuts:** Long-press the launcher icon for **Start Focus**, **Log Mood**, or **Quick Check-in**.
- **Two Glance Home-Screen Widgets:** Today's check-in widget + the OLED **Goal Countdown & 7-Day Heatmap Streak** widget (both App Lock safe).
- **Physical NFC Tags & Offline QR Triggers:** Pure-Kotlin QR matrix encoder (Versions 1–4) and optional NFC NDEF URI writer for `lifetrack://checkin/<id>` and `lifetrack://session/<uuid>` desk/gym stickers — always gated behind `AppLockGate`.

### 5. On-Device Analytics & 120 Hz Performance
- **Correlation Matrix (Zero Cloud AI):** Computes Pearson `r` and tie-aware Spearman `ρ` across mood, habit completion rate, study minutes, and workout/directional activities (both same-day and next-day lag) with observational threshold-split insights.
- **Burnout & Overcommitment Detector:** Flags weeks where scheduled sessions + tasks + milestones exceed rolling 4-week execution capacity, offering one-tap non-destructive `+7d` overflow session rescheduling.
- **Shareable `1080×1350` Progress & Trophy Cards:** Rendered offline onto Android `Bitmap`/`Canvas` and shared via `FileProvider`.
- **120 Hz Shader Caching & Baseline Profile:** `LiquidGlass.kt` caches radial/vertical/sweep gradients via `Modifier.drawWithCache`, paired with startup hot-path rules in `app/src/main/baseline-prof.txt` installed via `androidx.profileinstaller`.

### 6. Privacy, Backups & SQLCipher Encryption
- **Room Schema 15 (20 tables):** Explicit additive migrations `1 → 15` with exported schemas in `app/schemas/` and zero destructive fallback.
- **Backups (`v1–v14`) + Merge Import:** Export plain JSON, password-encrypted JSON (`AES-256-GCM`, 600k `PBKDF2-HMAC-SHA256`), or CSV. Import offers both **Replace all** and non-destructive **Merge (keep existing)** (matching habits by `(name, startDate)`, activities by `(name, unit)`, and goals/sessions/alarms by UUID; never deletes rows or overwrites local settings).
- **Automatic Daily Local SAF Snapshots:** Pick a phone folder once in **Settings → Data & backups** to save daily `lifetrack-auto-*.json` snapshots offline (retaining the latest 7 files).
- **Opt-In SQLCipher Database-at-Rest Vault:** Encrypts `lifetrack.db` on disk with **AES-256 SQLCipher** (`net.zetetic:sqlcipher-android:4.6.1`) using a random 32-byte passphrase wrapped in the Android Keystore (`PRAGMA integrity_check == "ok"` verified before atomic swap).
- **Biometric App Lock & Privacy Mask:** `BiometricPrompt` + `FLAG_SECURE` lock gate across all routes, deep links, widgets, and Quick Tile, complemented by on-demand note/journal blurring.

---

## Permissions ([`AndroidManifest.xml`](app/src/main/AndroidManifest.xml))

| Permission | Purpose |
| --- | --- |
| `VIBRATE` | Optional haptic feedback on check-ins and alarms |
| `POST_NOTIFICATIONS` | Opt-in habit, session, countdown, backup, and alarm notifications |
| `SCHEDULE_EXACT_ALARM` | Exact habit ringing alarms via `AlarmManager.setAlarmClock` (inexact fallback if denied) |
| `USE_FULL_SCREEN_INTENT` | Full-screen lock-screen display for active ringing alarms |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Sustained alarm audio playback in `AlarmRingService` |
| `RECEIVE_BOOT_COMPLETED` | Reconciling alarms and reminders after reboot, time/zone change, or update |
| `NFC` (hardware optional) | Reading/writing optional offline `lifetrack://` desk/gym tags |
| `INTERNET` | **Not declared** — LifeTrack has zero network access |

---

## Building & Testing From Source

- **Prerequisites:** Android Studio, JDK 17 or 21, Android SDK Platform 36, Build Tools 35.0.0 (`minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`, AGP `8.10.1`, Kotlin `2.1.21`).
- **Run full verification locally:**
  ```bash
  ./gradlew --max-workers=2 --no-parallel --no-daemon assembleDebug testDebugUnitTest lintDebug
  ```
  (Windows: `gradlew.bat --max-workers=2 --no-parallel --no-daemon assembleDebug testDebugUnitTest lintDebug`)
- **Automated release CI:** Pushing a `v*` tag triggers [`.github/workflows/lifetrack-release.yml`](.github/workflows/lifetrack-release.yml), which verifies canonical `applicationId`, runs the full unit/UI test suite, `lintDebug`, R8 `assembleRelease`, `apksigner` verification, SHA-256 checksums, and publishes the signed APK to GitHub Releases.

---

## Documentation Map

- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) — Layering, Room schema 15 (all 20 tables), backup v1–v14, merge import, and SQLCipher Vault internals
- [UPGRADE.md](UPGRADE.md) — In-place update rules, migrating from older preview forks, SQLCipher & merge import guidance
- [PRIVACY.md](PRIVACY.md) — Offline-first privacy and exact permission disclosures
- [docs/GOAL_PLAN_FORMAT.md](docs/GOAL_PLAN_FORMAT.md) — `lifetrack.goal-plan` JSON specification & AI prompt guide
- [docs/VALIDATION.md](docs/VALIDATION.md) — Verification records & historical reports (`docs/validation/`)
- [docs/WORK_PROGRESS.md](docs/WORK_PROGRESS.md) — Development session history & QA checklist
- [tools/web-preview/](tools/web-preview/) — Standalone localhost browser preview (separate storage, not shipped in APK)
- [LICENSE](LICENSE) & [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) — MIT license and third-party attributions
