# LifeTrack Privacy Disclosure

Applies to **LifeTrack 3.1.0** (`com.lifetrack.app`), the native Android application.

## Offline-First Guarantee

LifeTrack has **no `INTERNET` permission**, no user accounts, no remote server, no analytics SDK, no advertising SDK, and no automatic cloud sync. Manifest and extraction rules (`android:allowBackup="false"`, `res/xml/backup_rules.xml`, `res/xml/data_extraction_rules.xml`) disable automatic Android cloud backup and device-transfer backup.

## Local Storage & Optional Encryption

All user records — habits, logs, pauses, freezes, Smart Streak decisions, activities and entries, daily mood/journal reflections, achievement acknowledgments, goal roadmaps, schedule revisions, habit-goal links, study sessions, ringing alarms, and settings — live in a Room SQLite database (`lifetrack.db`, schema **15**) inside Android private app storage.

- **Standard mode (default):** Protected by Android private app storage and device-level file-based encryption.
- **SQLCipher Vault mode (opt-in in Settings → Privacy & security):** Encrypts `lifetrack.db` at rest with **SQLCipher AES-256**, using a randomly generated 32-byte passphrase wrapped by an Android Keystore `AES-256-GCM` master key stored in `noBackupFilesDir/lifetrack_vault_key.bin`.
- **Biometric App Lock (opt-in):** Uses `BiometricPrompt` + `FLAG_SECURE` to block screenshots, recents previews, widget data reads, and Quick Settings Tile labels while locked. `appLockEnabled` is stripped from exports so restores never silently weaken your lock.
- **Privacy Mask (on-demand):** Redacts and blurs private journal text and habit notes inside the UI while showcasing charts or streaks.
- **Local Daily Nudge Time:** Stored separately in `preferencesDataStore("daily_reminder_prefs")` so the device-local nudge time stays outside portable backups.

## Permissions & System Components

| Permission / Feature | How It Is Used |
| --- | --- |
| `VIBRATE` | Optional haptic feedback on check-ins and alarms |
| `POST_NOTIFICATIONS` | Opt-in habit, study session, backup, and alarm notifications (private lock-screen visibility requested) |
| `SCHEDULE_EXACT_ALARM` | User-configured exact habit ringing alarms via `AlarmManager.setAlarmClock`; gracefully falls back to inexact delivery if revoked |
| `USE_FULL_SCREEN_INTENT` | Full-screen ringing alarm display when the device is locked |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Sustained alarm audio playback in `AlarmRingService` |
| `RECEIVE_BOOT_COMPLETED` | Reconciling scheduled alarms and reminders after reboot or timezone/app-update events |
| `NFC` (optional hardware) | Reading/writing optional offline `lifetrack://` tags; all deep links route behind App Lock |
| `AudioTrack` (no permission) | Procedural in-memory synthesis of brown noise, pink noise, and binaural beats; zero recording, zero network |
| `FileProvider` (cache only) | Sharing user-generated `1080 × 1350` PNG summary/trophy cards from `cacheDir/shared_cards/` only when you tap **Share** |

Note: WorkManager also merges AndroidX's normal `WAKE_LOCK` and `ACCESS_NETWORK_STATE` permissions. Observing network state does not grant internet access.

## Widgets, Quick Settings Tile & Shortcuts

- **`LifeTrackWidget` & `GoalStreakWidget`:** Read directly from Room with no duplicate database. While App Lock is enabled, both display a locked placeholder and read zero habit/goal records.
- **`LifeTrackQuickTileService`:** Shows `"Locked — tap to open"` with zero data read while App Lock is enabled.
- **Static App Shortcuts:** Launch deep links (`lifetrack://focus`, `lifetrack://mood`, `lifetrack://checkin`) strictly inside `AppLockGate`.

## Exports, Imports & Data Deletion

- **JSON backups (`v1–v14`):** Plain readable JSON or optional password-encrypted JSON (`lifetrack-encrypted` v1: `AES-256-GCM`, 128-bit tag, 16-byte random salt, 12-byte IV, `PBKDF2-HMAC-SHA256` at `600,000` iterations; decryption accepts `210,000–600,000`). Plain JSON cap `10 MiB`; encrypted envelope cap `15 MiB`. Passwords are never persisted and cannot be recovered.
- **Import modes:** Both **Replace all** and non-destructive **Merge (keep existing)** validate the full file before writing in one transaction. Invalid files or wrong passwords leave existing records untouched.
- **CSV export:** Read-only spreadsheet export; never updates backup timestamps.
- **Android SAF & auto-snapshots:** Files are written only to the provider you select in the system picker. Opt-in automatic daily local folder snapshots (`AutoBackupWorker`) write `lifetrack-auto-*.json` files to that persisted folder URI (retaining the latest 7) and never contact the network. If you explicitly choose a cloud drive provider, that provider's own privacy policy applies.
- **Retention:** Uninstalling LifeTrack or clearing app storage permanently deletes local data (exported files remain wherever you saved them).
