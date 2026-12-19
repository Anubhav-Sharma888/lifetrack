# Third-party notices

LifeTrack is licensed under the [MIT License](LICENSE). It uses the following runtime and development libraries under their respective upstream licenses. Dependency versions are pinned in [`app/build.gradle.kts`](app/build.gradle.kts).

| Component | License / source |
| --- | --- |
| Kotlin, kotlinx.serialization, kotlinx.coroutines | Apache 2.0 — [JetBrains Kotlin](https://github.com/JetBrains/kotlin) |
| AndroidX Compose, Material 3, Room, Lifecycle, Navigation, WorkManager, Glance, DataStore, Biometric, SQLite KTX | Apache 2.0 — [AndroidX](https://android.googlesource.com/platform/frameworks/support/) |
| Dagger / Hilt 2.56.2 | Apache 2.0 — [Google Dagger](https://github.com/google/dagger) |
| SQLCipher for Android 4.6.1 | BSD-3-Clause — [Zetetic sqlcipher-android](https://github.com/sqlcipher/sqlcipher-android) |
| Vico 2.1.2 | Apache 2.0 — [Vico](https://github.com/patrykandpatrick/vico/tree/v2.1.2) |
| Reorderable 2.4.3 | Apache 2.0 — [Calvin Reorderable](https://github.com/Calvin-LL/Reorderable/tree/v2.4.3) |
| Gradle Wrapper | Apache 2.0 — [Gradle](https://github.com/gradle/gradle) |
| JUnit 4 (test only) | Eclipse Public License 1.0 — [JUnit](https://github.com/junit-team/junit4) |
| Robolectric 4.14.1 (test only) | MIT — [Robolectric](https://github.com/robolectric/robolectric) |
| Newsreader, Plus Jakarta Sans, JetBrains Mono (variable fonts) | SIL Open Font License 1.1 — [google/fonts](https://github.com/google/fonts); bundled under `app/src/main/res/font/` and `tools/web-preview/dist/fonts/` with OFL license texts |

The Apache License 2.0 text is available at [apache.org](https://www.apache.org/licenses/LICENSE-2.0). Consult each upstream repository for full notices when redistributing modified upstream code.
