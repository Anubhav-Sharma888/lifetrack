# Upgrading LifeTrack

LifeTrack **3.1.0** (`applicationId = "com.lifetrack.app"`) runs **Room schema 15** with additive, non-destructive migrations from every historical schema (`1 → 15`) and reads all **JSON backup formats `v1–v14`** (upgrading older backups in memory automatically while keeping plain exports key-free when newer features are unused). Official GitHub Release APKs (`v2.8.0-preview.2` onward) are signed with the persistent LifeTrack release key under `com.lifetrack.app` so installing a newer GitHub Release APK updates your existing installation seamlessly in place.

> **Consolidating older preview installs (`com.lifetrack.app.preview`, etc.):** Earlier development previews (`v1.8`–`v2.7`) used temporary suffix application IDs or ephemeral CI debug keys, causing Android to install them alongside `com.lifetrack.app`. Open the preview app → **Settings → Export JSON backup**, install the latest `com.lifetrack.app` APK, open **Settings → Import backup**, verify your data, and only then uninstall the old preview copy.

## What's New When Upgrading to 3.1.0

- **Zero schema migration required:** Upgrading from `3.0.0` (schema 15) keeps every habit, log, goal, session, alarm, and preference intact automatically.
- **Non-Destructive Full-Backup Merge Import:** The Import dialog now offers **Merge (keep existing)** alongside **Replace all**. Merge mode never deletes existing records or overwrites local `AppSettings`; it matches habits by `(name, startDate)`, activities by `(name, unit)`, and goals/phases/milestones/tasks/sessions/alarms by canonical UUID.
- **Opt-In SQLCipher Database-at-Rest Vault:** Existing plaintext `lifetrack.db` databases remain untouched by default. Enabling Vault Mode in **Settings → Privacy & security → Database encryption (SQLCipher Vault)** exports a verified encrypted copy (`PRAGMA integrity_check == "ok"`), wraps the random 32-byte key in the Android Keystore, swaps atomically, and prompts for an app restart. **Export an encrypted JSON backup before enabling Vault Mode** so you always have a portable recovery copy.

## Preserve Your Installation

1. Export a plain or encrypted JSON backup from **Settings → Data & backups** before major upgrades or enabling SQLCipher Vault Mode.
2. Update using the same package ID (`com.lifetrack.app`) and **same release signing certificate**. Never uninstall or clear storage to bypass a signature mismatch — either permanently deletes local data.
3. Open LifeTrack after updating; Room migrates automatically on first access. Verify your habits, goals, sessions, and alarms, then export a fresh backup.

## Schema & Backup Format Evolution

| Line | Room Schema | Backup Formats | Highlights |
| --- | --- | --- | --- |
| v1.x | `1 → 10` | `v1–v9` | Core habits, logs, pauses, freezes, activities + directional tracking (`v5`), Smart Streaks (`v6`), daily reflections (`v7`), achievement acknowledgments (`v8`), flexible scheduling (`v9`) |
| v2.x | `11 → 15` | `v10–v14` | Goal Roadmaps (`v10`), goal schedule revisions (`v11`), `goal_habit_links` & Goal Plan JSON (`v12`), Study Sessions (`v13`), session recovery, analytics & ringing alarms (`v14`) |
| v3.0–v3.1 | `15` (unchanged) | `v1–v14` | OLED Liquid Glass & 3D Studio UI, Focus Timer & AOD mode, offline AudioTrack synth, pace calculator, habit auto-credit, Quick Tile, GoalStreakWidget, NFC/QR triggers, Privacy Mask, local correlations, burnout detector, share cards, merge import, opt-in SQLCipher Vault |

See [README.md](README.md), [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md), [PRIVACY.md](PRIVACY.md), and [docs/VALIDATION.md](docs/VALIDATION.md) for full details.
