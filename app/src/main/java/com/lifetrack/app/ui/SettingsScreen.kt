package com.lifetrack.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.lifetrack.app.data.CsvExport
import com.lifetrack.app.reminder.AutoBackupScheduler
import com.lifetrack.app.reminder.AutoBackupStore
import com.lifetrack.app.reminder.AutoBackupWorker
import com.lifetrack.app.ui.components.LiquidGlassCanvas
import com.lifetrack.app.ui.components.LiquidGlassCard
import com.lifetrack.app.ui.components.StudioOrb3D
import com.lifetrack.app.ui.components.defaultTodayOrbs
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** SAF owns the save destination. Downloads is offered as the initial location. */
private class CreateInDownloads(mime: String) : ActivityResultContracts.CreateDocument(mime) {
    override fun createIntent(context: Context, input: String): Intent = super.createIntent(context, input).apply {
        putExtra(DocumentsContract.EXTRA_INITIAL_URI,
            DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Download"))
    }
}

@Composable
fun SettingsScreen(
    state: LifeTrackState,
    vm: HabitViewModel,
    onImport: () -> Unit = {},
    onSchedules: () -> Unit = {},
    onOpen: (Long) -> Unit
) {
    val context = LocalContext.current
    val versionName = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "unknown" }
    val settings = state.settings
    val latestSettings by rememberUpdatedState(settings)
    val busy by vm.busy.collectAsState()
    val operationError by vm.operationError.collectAsState()
    var themeDialog by remember { mutableStateOf(false) }
    var aboutDialog by remember { mutableStateOf(false) }
    var licensesDialog by remember { mutableStateOf(false) }
    var pendingEncryptedExport by rememberSaveable { mutableStateOf<String?>(null) }
    var encryptedExport by rememberSaveable { mutableStateOf(false) }
    var showResetConfirm by rememberSaveable { mutableStateOf(false) }
    // A password is deliberately never put into saved instance state or preferences.
    var backupPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    // The typed reset confirmation stays out of saved instance state too, like the backup password.
    var resetConfirmation by remember { mutableStateOf("") }
    var permissionMessage by remember { mutableStateOf<String?>(null) }
    var lockMessage by remember { mutableStateOf<String?>(null) }
    var vaultEnabled by remember { mutableStateOf(runCatching { vm.isDatabaseVaultEnabled() }.getOrDefault(false)) }
    var vaultDialog by rememberSaveable { mutableStateOf(false) }
    var vaultStatusMessage by remember { mutableStateOf<String?>(null) }
    var autoBackupUri by remember { mutableStateOf(AutoBackupStore.folderUri(context)) }
    var autoBackupLastAt by remember { mutableStateOf(AutoBackupStore.lastSnapshotAt(context)) }
    var autoBackupMessage by remember { mutableStateOf<String?>(null) }
    var autoBackupRunning by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            AutoBackupStore.saveFolder(context, uri)
            AutoBackupScheduler.sync(context)
            autoBackupUri = uri
            autoBackupMessage = "Daily offline snapshots scheduled (keeps latest ${AutoBackupStore.MAX_KEEP} files)."
        }
    }
    val export = rememberLauncherForActivityResult(CreateInDownloads("application/json")) { uri ->
        if (uri != null) {
            if (encryptedExport) { vm.clearOperationError(); pendingEncryptedExport = uri.toString(); backupPassword = ""; confirmPassword = "" }
            else vm.export(uri)
        }
    }
    val csvExport = rememberLauncherForActivityResult(CreateInDownloads(CsvExport.MIME)) { uri ->
        if (uri != null) vm.exportCsv(uri)
    }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.updateSettings(latestSettings.copy(backupReminder = true))
        else permissionMessage = "Notifications are off. You can enable them in Android settings and turn reminders on here."
    }
    // The reset dialog closes only once the erase is actually saved; a failure leaves it open with the error.
    LaunchedEffect(Unit) {
        vm.events.collect { if (it is UiEvent.DataReset) { showResetConfirm = false; resetConfirmation = "" } }
    }
    val launchExport: (Boolean) -> Unit = { encrypted ->
        encryptedExport = encrypted
        val prefix = if (encrypted) "lifetrack-encrypted" else "lifetrack"
        export.launch("$prefix-${state.today}-${System.currentTimeMillis()}.json")
    }
    val almanac = almanacColors()
    LiquidGlassCanvas(orbs = defaultTodayOrbs()) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("100% OFFLINE · LOCAL VAULT", style = AlmanacType.labelCaps, color = almanac.emerald)
            Text("Settings & Preferences", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold)
            Text("Your data. Your device.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LiquidGlassCard(
            shape = RoundedCornerShape(24.dp),
            tint = if (almanac.isDark) Color(0xCC0E201A) else Color(0xEBFFFFFF),
            rimAccent = almanac.emerald,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                StudioOrb3D(
                    size = 48.dp,
                    topColor = Color(0xFF5CFFB9),
                    midColor = Color(0xFF12B87A),
                    deepColor = Color(0xFF053B28)
                ) {
                    Icon(Icons.Outlined.Shield, null, Modifier.size(22.dp), tint = Color.White)
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Private by design", style = MaterialTheme.typography.titleLarge)
                    Text("No accounts, cloud sync, ads or tracking. Habits, notes and settings stay on this device.", style = MaterialTheme.typography.bodySmall)
                    Text("Uninstalling LifeTrack or clearing app storage deletes all local data. Export a backup regularly.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        SettingsSection("Cadence & notifications") {
            SettingsAction("Schedules & Reminders", "Habit schedules and daily check-ins", Icons.Outlined.Notifications, onClick = onSchedules)
        }
        SettingsSection("Privacy & security") {
            PreferenceSwitch("App lock", "Ask for your fingerprint or screen lock when LifeTrack opens · requires an enrolled screen lock",
                settings.appLockEnabled, !busy) { enable ->
                if (!enable) {
                    lockMessage = null
                    vm.updateSettings(settings.copy(appLockEnabled = false))
                } else if (appLockAvailable(context)) {
                    lockMessage = null
                    vm.updateSettings(settings.copy(appLockEnabled = true))
                } else lockMessage = "No screen lock or fingerprint is enrolled. Add one in Android settings, then turn app lock on."
            }
            lockMessage?.let {
                Text(it, Modifier.padding(horizontal = 16.dp, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HorizontalDivider()
            SettingsAction(
                title = "Database encryption (SQLCipher Vault)",
                subtitle = if (vaultEnabled) "AES-256 SQLCipher active · Android Keystore wrapped"
                else "Standard Android private storage · tap to enable AES-256 SQLCipher",
                icon = Icons.Outlined.EnhancedEncryption,
                enabled = !busy,
                onClick = { vaultStatusMessage = null; vaultDialog = true }
            )
            vaultStatusMessage?.let {
                Text(it, Modifier.padding(horizontal = 16.dp, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodySmall, color = almanac.emerald)
            }
        }
        SettingsSection("Display & accessibility") {
            SettingsAction("Theme", settings.theme.lowercase().replaceFirstChar(Char::titlecase), Icons.Outlined.DarkMode, !busy) { themeDialog = true }
            HorizontalDivider()
            PreferenceSwitch("Wallpaper colors", "Material You · Android 12 and later", settings.dynamicColor, Build.VERSION.SDK_INT >= 31 && !busy) { vm.updateSettings(settings.copy(dynamicColor = it)) }
            HorizontalDivider()
            PreferenceSwitch("Haptic feedback", "A gentle tick when you check in", settings.hapticsEnabled, !busy) { vm.updateSettings(settings.copy(hapticsEnabled = it)) }
            HorizontalDivider()
            PreferenceSwitch("Animations and celebrations", "Turn off motion and milestone confetti", settings.animationsEnabled, !busy) { vm.updateSettings(settings.copy(animationsEnabled = it)) }
        }
        SettingsSection("Data & backups") {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Backup history", style = MaterialTheme.typography.titleMedium)
                    val lastExport = settings.lastExportAt?.let { timestamp ->
                        Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault())
                            .format(DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm"))
                    }
                    Text(lastExport?.let { "Last export · $it" } ?: "No backup exported yet", style = AlmanacType.monoData)
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            SettingsAction("Export data", "Save a complete JSON backup · plain files contain your notes and journals unencrypted",
                Icons.Outlined.FileUpload, enabled = !busy) { launchExport(false) }
            HorizontalDivider()
            SettingsAction("Export encrypted backup", "Protect the file with a password · AES-256-GCM", Icons.Outlined.Lock, enabled = !busy) { launchExport(true) }
            HorizontalDivider()
            SettingsAction("Export CSV", "Habit details and check-in history · contains your notes unencrypted · analysis copy, not a backup",
                Icons.Outlined.TableView, enabled = !busy) { csvExport.launch("lifetrack-habits-${state.today}.csv") }
            HorizontalDivider()
            SettingsAction("Import data", "Restore a backup · replaces current data", Icons.Outlined.FileDownload, enabled = !busy, onClick = onImport)
            HorizontalDivider()
            PreferenceSwitch("Monthly backup reminder", "A reminder after 30 days", settings.backupReminder, !busy) { enabled ->
                if (enabled && Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else vm.updateSettings(settings.copy(backupReminder = enabled))
            }
            permissionMessage?.let {
                Text(it, Modifier.padding(horizontal = 16.dp, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HorizontalDivider()
            SettingsAction(
                title = "Automatic local folder backup",
                subtitle = if (autoBackupUri == null) "Off · pick a local phone folder for daily JSON snapshots (zero cloud)"
                else {
                    val lastText = autoBackupLastAt?.let { ts ->
                        Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault())
                            .format(DateTimeFormatter.ofPattern("d MMM, HH:mm"))
                    } ?: "pending first run"
                    "Daily SAF snapshots · keeps ${AutoBackupStore.MAX_KEEP} · $lastText"
                },
                icon = Icons.Outlined.FolderCopy,
                enabled = !busy && !autoBackupRunning,
                onClick = { folderPicker.launch(autoBackupUri) }
            )
            if (autoBackupUri != null) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(
                        enabled = !autoBackupRunning,
                        onClick = {
                            val target = autoBackupUri ?: return@TextButton
                            autoBackupRunning = true
                            autoBackupMessage = "Saving local snapshot…"
                            coroutineScope.launch {
                                val ok = AutoBackupWorker.runSnapshotNow(context, target)
                                autoBackupLastAt = AutoBackupStore.lastSnapshotAt(context)
                                autoBackupMessage = if (ok) "Snapshot saved to your local folder."
                                else AutoBackupStore.lastError(context) ?: "Snapshot failed — re-select folder."
                                autoBackupRunning = false
                            }
                        }
                    ) { Text(if (autoBackupRunning) "Saving…" else "Snapshot now") }
                    TextButton(
                        enabled = !autoBackupRunning,
                        onClick = {
                            AutoBackupStore.clearFolder(context)
                            AutoBackupScheduler.sync(context)
                            autoBackupUri = null
                            autoBackupMessage = "Automatic local snapshots turned off."
                        }
                    ) { Text("Disable") }
                }
            }
            autoBackupMessage?.let {
                Text(it, Modifier.padding(horizontal = 16.dp, vertical = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodySmall, color = almanac.emerald)
            }
            HorizontalDivider()
            SettingsAction("Reset LifeTrack", "Erase all local data and start fresh", Icons.Outlined.DeleteForever, enabled = !busy, destructive = true) {
                vm.clearOperationError()
                showResetConfirm = true
            }
        }
        val archived = state.habits.filter { it.isArchived }
        if (archived.isNotEmpty()) {
            SettingsSection("Archived habits (${archived.size})") {
                archived.forEachIndexed { index, habit ->
                    if (index > 0) HorizontalDivider()
                    SettingsAction("${habit.icon} ${habit.name}", "View history or restore", Icons.Outlined.Archive) { onOpen(habit.id) }
                }
            }
        }
        SettingsGroup {
            SettingsAction("About LifeTrack", "Version $versionName", Icons.Outlined.Info) { aboutDialog = true }
            HorizontalDivider()
            SettingsAction("Open-source licenses", "Runtime library license and notices", Icons.Outlined.Description) { licensesDialog = true }
        }
    }
    if (themeDialog) AlertDialog(onDismissRequest = { themeDialog = false }, title = { Text("Choose theme") }, text = {
        Column { listOf("SYSTEM", "LIGHT", "DARK").forEach { theme ->
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .clickable(role = Role.RadioButton) { vm.updateSettings(settings.copy(theme = theme)); themeDialog = false },
                verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = settings.theme == theme, onClick = null)
                Text(theme.lowercase().replaceFirstChar(Char::titlecase))
            }
        } }
    }, confirmButton = { TextButton(onClick = { themeDialog = false }) { Text("Done") } })
    if (showResetConfirm) ResetLifeTrackDialog(
        confirmation = resetConfirmation,
        busy = busy,
        error = operationError,
        onConfirmationChange = { if (it.length <= 16) resetConfirmation = it },
        onExport = launchExport,
        onErase = vm::resetAllData,
        onCancel = {
            vm.clearOperationError()
            showResetConfirm = false
            resetConfirmation = ""
        }
    )
    pendingEncryptedExport?.let { path -> AlertDialog(onDismissRequest = { if (!busy) { pendingEncryptedExport = null; backupPassword = ""; confirmPassword = "" } }, title = { Text("Protect this backup") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Choose a strong password of at least 10 characters. It is not saved anywhere in LifeTrack. A forgotten password cannot be recovered.")
            OutlinedTextField(backupPassword, { if (it.length <= 1024) backupPassword = it }, label = { Text("Backup password") }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password), singleLine = true)
            OutlinedTextField(confirmPassword, { if (it.length <= 1024) confirmPassword = it }, label = { Text("Repeat password") }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password), singleLine = true)
            Text("The selected file is written only after encryption succeeds. Keep a private copy of your password.", style = MaterialTheme.typography.bodySmall)
            operationError?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        }
    }, confirmButton = { TextButton(enabled = !busy && backupPassword.length >= 10 && backupPassword == confirmPassword, onClick = {
        vm.export(Uri.parse(path), backupPassword.toCharArray()) { pendingEncryptedExport = null; backupPassword = ""; confirmPassword = "" }
    }) { Text(if (busy) "Encrypting…" else "Encrypt and export") } }, dismissButton = { TextButton(enabled = !busy, onClick = { pendingEncryptedExport = null; backupPassword = ""; confirmPassword = "" }) { Text("Cancel") } }) }
    if (vaultDialog) AlertDialog(
        onDismissRequest = { if (!busy) vaultDialog = false },
        title = { Text(if (vaultEnabled) "Disable SQLCipher Vault?" else "Enable SQLCipher Vault?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (vaultEnabled)
                        "This decrypts your local database back to standard Android SQLite storage after verifying integrity. Export a backup first as a precaution."
                    else
                        "This encrypts lifetrack.db at rest using SQLCipher AES-256 with a random passphrase wrapped in the Android Keystore. Export an encrypted JSON backup first — if your device Keystore is ever wiped, an external backup is your recovery copy."
                )
                Text(
                    "LifeTrack verifies PRAGMA integrity_check before swapping files and requires an app restart to finish switching drivers.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                operationError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy,
                onClick = {
                    val target = !vaultEnabled
                    vm.toggleDatabaseVault(target) { result ->
                        when (result) {
                            is com.lifetrack.app.data.VaultResult.Success -> {
                                vaultEnabled = target
                                vaultStatusMessage = result.message
                                vaultDialog = false
                            }
                            is com.lifetrack.app.data.VaultResult.Failure -> {
                                vaultStatusMessage = result.reason
                            }
                        }
                    }
                }
            ) {
                Text(if (busy) "Working…" else if (vaultEnabled) "Decrypt & disable" else "Encrypt with SQLCipher")
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = { vaultDialog = false }) { Text("Cancel") }
        }
    )
    if (aboutDialog) AlertDialog(onDismissRequest = { aboutDialog = false }, title = { Text("LifeTrack $versionName") }, text = {
        Text("An offline habit companion. Every habit has its own Day 1.\n\nAll user records live in a local Room database. There is no Internet permission or automatic cloud backup. Choose plain JSON for readability or optional password encryption for a private portable copy.\n\nLocal habit reminders are inexact and may be deferred by Android.\n\nCharts: Vico. Reordering: Calvin Reorderable. AndroidX, Kotlin and Hilt. Runtime libraries use Apache 2.0.", Modifier.verticalScroll(rememberScrollState()))
    }, confirmButton = { TextButton(onClick = { aboutDialog = false }) { Text("Close") } })
    if (licensesDialog) {
        val license by produceState<String?>(null) {
            value = withContext(Dispatchers.IO) { context.assets.open("LICENSE-APACHE-2.0.txt").bufferedReader().use { it.readText() } }
        }
        AlertDialog(onDismissRequest = { licensesDialog = false }, title = { Text("Open-source licenses") }, text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("AndroidX, Kotlin, kotlinx.coroutines, kotlinx.serialization, Dagger/Hilt, Vico by Patryk & Patrick, and Reorderable by Calvin Liang are distributed under Apache License 2.0.\n\nThe bundled typefaces Newsreader, Plus Jakarta Sans and JetBrains Mono are distributed under the SIL Open Font License 1.1; their license texts ship in the app assets (OFL-*.txt).\n\n")
                Text(license ?: "Loading license…", style = MaterialTheme.typography.bodySmall)
            }
        }, confirmButton = { TextButton(onClick = { licensesDialog = false }) { Text("Close") } })
    }
    }
}

@Composable
private fun PreferenceSwitch(title: String, detail: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
internal fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = AlmanacType.labelCaps, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SettingsGroup(content = content)
    }
}

@Composable
internal fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    LiquidGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), content = content)
}

@Composable
internal fun SettingsIcon(icon: ImageVector, destructive: Boolean = false) {
    val almanac = almanacColors()
    val accent = if (destructive) almanac.coral else almanac.emerald
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = if (almanac.isDark) 0.16f else 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.34f))
    ) {
        Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(20.dp), tint = accent)
        }
    }
}

@Composable
internal fun SettingsAction(title: String, subtitle: String, icon: ImageVector, enabled: Boolean = true,
    destructive: Boolean = false, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    ListItem(
        headlineContent = { Text(title, color = if (destructive) colors.error else colors.onSurface) },
        supportingContent = { Text(subtitle) },
        leadingContent = { SettingsIcon(icon, destructive) },
        trailingContent = { Icon(Icons.Outlined.ChevronRight, null, tint = if (destructive) colors.error else colors.onSurfaceVariant) },
        modifier = Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
    )
}
