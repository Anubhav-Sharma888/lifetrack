# LifeTrack Architecture (v3.1.0)

LifeTrack is a single-module native Android application (`com.lifetrack.app`) built around strict offline-first persistence, pure domain engines, and a Compose Material 3 **OLED Liquid Glass & 3D Studio** design system.

## Layering & Key Modules

Source root: `app/src/main/java/com/lifetrack/app/`

| Layer | Responsibility | Key Files |
| --- | --- | --- |
| `di/` | Hilt singleton bindings (`AppDatabase` with opt-in SQLCipher hook, `AlarmSchedulerBridge`) | `AppModule.kt` |
| `data/` | Room entities/DAOs, migrations `1 → 15`, transactional repositories, JSON/CSV export, AES-256-GCM export encryption, non-destructive merge import, SQLCipher Vault | `AppDatabase.kt`, `DatabaseMigrations.kt`, `DatabaseVault.kt`, `Models.kt`, `HabitRepository.kt`, `GoalModels.kt`, `GoalRepository.kt`, `GoalSession.kt`, `SessionRepository.kt`, `SessionRecoveryRepository.kt`, `HabitAlarm.kt`, `HabitAlarmRepository.kt`, `Backup.kt`, `BackupCrypto.kt`, `BackupInspector.kt`, `BackupMergeImport.kt`, `GoalPlanDocument.kt`, `GoalPlanImport.kt`, `CsvExport.kt` |
| `domain/` | Pure JVM, deterministic business logic (zero Android UI dependencies) | `Analytics.kt`, `Scheduling.kt`, `ProgressTracking.kt`, `StreakPolicy.kt`, `Achievements.kt`, `GoalTimeline.kt`, `GoalProgress.kt`, `GoalSessionAnalytics.kt`, `HabitAlarmRecurrence.kt`, `FocusTimerEngine.kt`, `PaceCalculator.kt`, `SessionHabitCredit.kt`, `CorrelationAnalytics.kt`, `BurnoutDetector.kt`, `DeepLinkRouter.kt`, `OfflineQrEncoder.kt` |
| `audio/` | Zero-asset procedural PCM stereo synthesis streamed via `AudioTrack` (Brown noise, Pink noise, Binaural 14 Hz / 40 Hz) | `FocusAudioEngine.kt` |
| `reminder/` | Exact-alarm ringing service (`setAlarmClock` + inexact fallback), live `IN_PROGRESS` session countdown notification (`Complete` / `+5 min`), daily local SAF auto-backup snapshot worker, WorkManager habit/session/backup nudges, daily check-in store (`DataStore`, intentionally outside Room backups) | `AlarmRingService.kt`, `HabitAlarmScheduler.kt`, `ActiveSessionNotification.kt`, `AutoBackupScheduler.kt`, `HabitReminderWorker.kt`, `SessionReminderScheduler.kt`, `SessionReminderWorker.kt`, `DailyCheckInReminder.kt`, `BackupReminderWorker.kt`, `ReminderPolicy.kt` |
| `tile/` | Android Quick Settings `TileService` with pure state resolver & App Lock guard | `QuickTileLogic.kt`, `LifeTrackQuickTileService.kt` |
| `widget/` | Two Glance home-screen widgets (Habits check-in list + Goal Countdown/Streak 7-day heatmap), both gated behind App Lock | `LifeTrackWidget.kt`, `GoalStreakWidget.kt`, `WidgetRefreshWorker.kt` |
| `ui/` | Jetpack Compose screens, ViewModels, `LiquidGlass.kt` 3D engine, `PrivacyMask.kt`, `NfcQrTriggerDialog.kt`, `ShareCardExporter.kt`, `AppLock.kt` | `LifeTrackApp.kt`, `Theme.kt`, `TodayScreen.kt`, `GoalsScreen.kt`, `GoalDetailScreen.kt`, `SessionsScreen.kt`, `SessionDetailScreen.kt`, `FocusTimerScreen.kt`, `AnalyticsScreen.kt`, `AchievementsScreen.kt`, `HabitDetailScreen.kt`, `SettingsScreen.kt`, `components/LiquidGlass.kt` |

## Room Database Schema (Version 15)

Exported JSON schemas live in `app/schemas/com.lifetrack.app.data.AppDatabase/1.json` through `15.json`. Every upgrade path from schema `1` to `15` is an explicit additive migration registered in `AppModule.kt` with **no destructive fallback** enabled.

| Domain | Tables |
| --- | --- |
| Habits & Tracking | `habits`, `habit_logs`, `habit_pauses`, `freeze_usage`, `streak_protections`, `reminder_deliveries` |
| Activities & Reflections | `activities`, `activity_entries`, `daily_reflections`, `achievement_acknowledgments` |
| Preferences | `app_settings` (canonical preference store; `appLockEnabled` is stripped from backups) |
| Goal Roadmaps | `goals`, `goal_phases`, `goal_milestones`, `goal_tasks`, `goal_task_dependencies`, `goal_schedule_revisions`, `goal_habit_links` |
| Sessions & Alarms | `goal_sessions`, `habit_alarms` |

`DailyReminderStore` (`reminder/DailyCheckInReminder.kt`) intentionally uses a separate `preferencesDataStore("daily_reminder_prefs")` file so the device-local daily nudge time stays outside portable backup archives.

## Backup & Import Architecture

- **Format versions:** `v1–v14` (additive `@EncodeDefault(NEVER)` fields keep plain exports key-free when newer features are unused).
- **Export encryption:** Optional `lifetrack-encrypted` envelope v1 (`AES-256-GCM`, 128-bit tag, 16-byte random salt, 12-byte IV, `PBKDF2-HMAC-SHA256` with `600,000` iterations; decryption accepts `210,000–600,000`). Plain JSON cap: `10 MiB`; encrypted envelope cap: `15 MiB`.
- **Two full-backup import modes:**
  1. **Replace all** (`HabitRepository.importFrom`): validates completely before clearing tables in one transaction; preserves local `appLockEnabled`.
  2. **Merge (keep existing)** (`BackupMergeImport.mergeIntoDatabase`): never deletes rows or overwrites local `AppSettings`; matches habits by `(name, startDate)`, activities by `(name, unit)`, and goals/phases/milestones/tasks/sessions/alarms by permanent canonical UUID; idempotent on repeated imports.
- **Partial Goal Plan import:** Separate document contract (`kind: "lifetrack.goal-plan"`, `schemaVersion: 1`) documented in [`GOAL_PLAN_FORMAT.md`](GOAL_PLAN_FORMAT.md).

## Opt-In SQLCipher Database-at-Rest Vault

- Managed by `data/DatabaseVault.kt` using `net.zetetic:sqlcipher-android:4.6.1`.
- Off by default so existing plaintext `lifetrack.db` upgrades seamlessly and Robolectric unit tests run against platform SQLite.
- Enabling Vault Mode generates a 32-byte `SecureRandom` key wrapped with an Android Keystore `AES-256-GCM` master key (stored in `noBackupFilesDir/lifetrack_vault_key.bin`), checkpoints WAL, converts via `sqlcipher_export`, verifies `PRAGMA integrity_check == "ok"`, and swaps atomically.
- Disabling Vault Mode performs the symmetric verified export back to plaintext SQLite.

## Security & Offline Invariants

- **No `INTERNET` permission:** verified in `app/src/main/AndroidManifest.xml`.
- **No automatic cloud/device-transfer backups:** `android:allowBackup="false"`, `res/xml/backup_rules.xml`, and `res/xml/data_extraction_rules.xml`.
- **App Lock boundary:** `AppLockGate` wraps all routes, deep links (`lifetrack://session`, `lifetrack://checkin`, `lifetrack://focus`, `lifetrack://mood`, `lifetrack://settings`), and NFC triggers, sets `FLAG_SECURE`, and prevents `LifeTrackWidget`, `GoalStreakWidget`, and `LifeTrackQuickTileService` from reading or exposing records while locked.
