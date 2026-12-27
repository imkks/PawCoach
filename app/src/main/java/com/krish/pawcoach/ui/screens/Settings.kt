package com.krish.pawcoach.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.krish.pawcoach.data.AutoDownloadMode
import com.krish.pawcoach.data.AutoDownloadPlanner
import com.krish.pawcoach.data.CurriculumPath
import com.krish.pawcoach.data.formatBytes
import com.krish.pawcoach.platform.AutoDownloads
import com.krish.pawcoach.platform.PackManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.krish.pawcoach.PawViewModel
import com.krish.pawcoach.ui.Route
import com.krish.pawcoach.ui.art.PawIcon
import com.krish.pawcoach.ui.art.PawIconName
import com.krish.pawcoach.ui.components.ChipPill
import com.krish.pawcoach.ui.components.PawProgressBar
import com.krish.pawcoach.ui.components.PrimaryButton
import com.krish.pawcoach.ui.components.ScreenHeader
import com.krish.pawcoach.ui.components.SecondaryButton
import com.krish.pawcoach.ui.components.SectionTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


/**
 * Settings: Premium status, appearance, notifications, language, backup
 * export/import via the system file picker (SAF), re-run quiz, reset, and
 * an honest about/seed-content note. Everything stays on this phone.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: PawViewModel, nav: (Route) -> Unit, back: () -> Unit) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val user = ui.user

    var message by remember { mutableStateOf<String?>(null) }
    var showResetConfirm by remember { mutableStateOf(false) }

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        message = if (granted) {
            "Notifications on."
        } else {
            "Off in Android settings."
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri == null) {
            message = "Export cancelled."
        } else {
            message = try {
                val json = vm.exportBackup()
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(json.toByteArray(Charsets.UTF_8))
                } ?: throw IllegalStateException("Could not open the chosen file")
                "Backup saved."
            } catch (e: Exception) {
                "Export failed (${e.message ?: "unknown error"})."
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) {
            message = "Import cancelled."
        } else {
            message = try {
                val json = context.contentResolver.openInputStream(uri)
                    ?.bufferedReader(Charsets.UTF_8)
                    ?.use { it.readText() }
                    ?: throw IllegalStateException("Could not open the chosen file")
                if (vm.importBackup(json)) {
                    "Backup imported."
                } else {
                    "Not a PawCoach backup."
                }
            } catch (e: Exception) {
                "Import failed (${e.message ?: "unknown error"}). Data untouched."
            }
        }
    }

    LazyColumn(
        state = androidx.compose.foundation.lazy.rememberLazyListState(),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            ScreenHeader(
                title = "Settings",
                onBack = back
            )
        }

        if (message != null) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                        PawIcon(
                            name = PawIconName.Check,
                            modifier = Modifier.size(24.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = message!!,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f)
                        )
                }
            }
        }

        // ---- Videos: auto-download, quiet progress -------------------------
        item {
            val scope = rememberCoroutineScope()
            val registry = remember(context) { PackManager.loadManifest(context) }
            val dog = user.activeDog()
            val path = remember(dog?.programmeId, dog?.ageGroup) {
                dog?.let {
                    CurriculumPath.queueForAnchor(
                        it.programmeId, CurriculumPath.bandOf(it.ageGroup)
                    )
                }.orEmpty()
            }
            var mode by remember { mutableStateOf(AutoDownloads.mode(context)) }
            var paused by remember { mutableStateOf(AutoDownloads.isPaused(context)) }
            var refresh by remember { mutableIntStateOf(0) }
            val autoWorks by remember(context) {
                WorkManager.getInstance(context.applicationContext)
                    .getWorkInfosForUniqueWorkFlow(AutoDownloads.UNIQUE_WORK_NAME)
            }.collectAsStateWithLifecycle(initialValue = emptyList())
            val autoWork = autoWorks.firstOrNull()
            val finishedCount = autoWorks.count { it.state.isFinished }
            val currentPackId = autoWork?.progress?.getString(PackManager.KEY_PACK_ID)
            var installedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
            var storageBytes by remember { mutableStateOf(0L) }
            var failedCount by remember { mutableIntStateOf(0) }
            LaunchedEffect(finishedCount, refresh, currentPackId) {
                withContext(Dispatchers.IO) {
                    installedIds = PackManager.installedPacks(context).map { it.id }.toSet()
                    storageBytes = PackManager.storageUsedBytes(context)
                    failedCount = AutoDownloads.failedPackIds(context).size
                }
            }
            val activePackId = autoWork?.progress?.getString(PackManager.KEY_PACK_ID)
                ?.takeIf { autoWork?.state == WorkInfo.State.RUNNING }
            val installedOnly = AutoDownloadPlanner.progress(registry.entries, installedIds)
            // KEY_BYTES is overall done bytes; the in-flight pack's partial
            // is the remainder beyond installed packs' estimated sizes.
            val activePartial = ((autoWork?.progress?.getLong(PackManager.KEY_BYTES, 0L) ?: 0L) -
                installedOnly.doneBytes).coerceAtLeast(0L)
            val progress = AutoDownloadPlanner.progress(
                registry.entries, installedIds,
                activePackId = activePackId,
                activePackBytes = activePartial
            )
            val running = autoWork?.state == WorkInfo.State.RUNNING
            val waiting = autoWork?.state == WorkInfo.State.ENQUEUED ||
                autoWork?.state == WorkInfo.State.BLOCKED
            val percent = autoWork?.progress?.getInt(PackManager.KEY_PROGRESS, -1) ?: -1
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle(title = "Videos")
                Text(
                    text = when {
                        progress.complete -> "Ready"
                        failedCount > 0 && !running && !waiting ->
                            "Failed"
                        mode == AutoDownloadMode.OFF -> "Off"
                        paused -> "Paused"
                        running && percent in 0..100 -> "Downloading · $percent%"
                        running -> "Downloading"
                        waiting && mode == AutoDownloadMode.WIFI_ONLY -> "Wi-Fi"
                        waiting -> "Waiting"
                        else -> "Automatic"
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
                if ((running || waiting) && percent in 0..100) {
                    PawProgressBar(
                        progress = percent / 100f,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                AboutRow(
                    "Packs",
                    "${progress.installedPacks} of ${progress.totalPacks} · " +
                        "${formatBytes(progress.doneBytes)} of ${formatBytes(progress.totalBytes)}"
                )
                AboutRow("Storage", formatBytes(storageBytes))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ChipPill("Wi-Fi only", selected = mode == AutoDownloadMode.WIFI_ONLY) {
                        mode = AutoDownloadMode.WIFI_ONLY
                        scope.launch(Dispatchers.IO) {
                            AutoDownloads.setMode(context, AutoDownloadMode.WIFI_ONLY, path)
                            refresh++
                        }
                    }
                    ChipPill("Any", selected = mode == AutoDownloadMode.ANY_NETWORK) {
                        mode = AutoDownloadMode.ANY_NETWORK
                        scope.launch(Dispatchers.IO) {
                            AutoDownloads.setMode(context, AutoDownloadMode.ANY_NETWORK, path)
                            refresh++
                        }
                    }
                    ChipPill("Off", selected = mode == AutoDownloadMode.OFF) {
                        mode = AutoDownloadMode.OFF
                        scope.launch(Dispatchers.IO) {
                            AutoDownloads.setMode(context, AutoDownloadMode.OFF, path)
                            refresh++
                        }
                    }
                }
                if (!progress.complete && mode != AutoDownloadMode.OFF) {
                    SecondaryButton(
                        text = if (paused) "Resume" else "Pause",
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        paused = !paused
                        scope.launch(Dispatchers.IO) {
                            if (paused) AutoDownloads.pause(context)
                            else AutoDownloads.resume(context, path)
                            refresh++
                        }
                    }
                }
                if (failedCount > 0 && !running && !waiting) {
                    SecondaryButton(text = "Retry", modifier = Modifier.fillMaxWidth()) {
                        scope.launch(Dispatchers.IO) {
                            AutoDownloads.retryFailed(context, path)
                            refresh++
                        }
                    }
                }
            }
        }

        // ---- Premium ---------------------------------------------------------
        item {
            Column {
                SectionTitle(title = "Plan")
                Spacer(Modifier.height(8.dp))
                AboutRow("Current", if (user.premium) "Premium" else "Free")
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Premium (test)",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Switch(
                        checked = user.premium,
                        onCheckedChange = { vm.setPremium(it) },
                        modifier = Modifier.semantics {
                            contentDescription = "Prototype Premium toggle"
                        }
                    )
                }
            }
        }

        // ---- Appearance --------------------------------------------------------
        item {
            Column {
                SectionTitle(title = "Appearance")
                Spacer(Modifier.height(8.dp))
                AboutRow("Theme", "Biscuit & Berry")
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ChipPill("System", selected = user.darkMode == 0, onClick = { vm.setDarkMode(0) })
                    ChipPill("Light", selected = user.darkMode == 1, onClick = { vm.setDarkMode(1) })
                    ChipPill("Dark", selected = user.darkMode == 2, onClick = { vm.setDarkMode(2) })
                }
            }
        }

        // ---- Notifications ---------------------------------------------------------
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PawIcon(
                        name = PawIconName.Bell,
                        modifier = Modifier.size(26.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Reminders",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Switch(
                        checked = user.notifications,
                        onCheckedChange = { enabled ->
                            vm.setNotifications(enabled)
                            if (enabled &&
                                Build.VERSION.SDK_INT >= 33 &&
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) != PackageManager.PERMISSION_GRANTED
                            ) {
                                notificationPermission.launch(
                                    Manifest.permission.POST_NOTIFICATIONS
                                )
                            } else {
                                message = if (enabled) {
                                    "Reminders on."
                                } else {
                                    "Reminders off."
                                }
                            }
                        },
                        modifier = Modifier.semantics {
                            contentDescription = "Care reminder notifications"
                        }
                    )
                }
            }
        }

        // ---- Language ---------------------------------------------------------------
        item {
            Column {
                SectionTitle(title = "Language")
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ChipPill(
                        text = "English",
                        selected = user.language == "en",
                        onClick = { vm.setLanguage("en") }
                    )
                }
            }
        }

        // ---- Backup ---------------------------------------------------------------------
        item {
            Column {
                SectionTitle(title = "Backup")
                Spacer(Modifier.height(10.dp))
                SecondaryButton(
                    text = "Export",
                    modifier = Modifier.fillMaxWidth()
                ) { exportLauncher.launch("pawcoach-backup.json") }
                Spacer(Modifier.height(10.dp))
                SecondaryButton(
                    text = "Import",
                    modifier = Modifier.fillMaxWidth()
                ) { importLauncher.launch(arrayOf("*/*")) }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Replaces data.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // ---- Plan & data ------------------------------------------------------------------
        item {
            Column {
                SectionTitle(title = "Data")
                Spacer(Modifier.height(10.dp))
                SecondaryButton(
                    text = "Quiz",
                    modifier = Modifier.fillMaxWidth()
                ) { nav(Route.Onboarding) }
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = { showResetConfirm = true }) {
                    PawIcon(
                        name = PawIconName.Trash,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Reset", color = MaterialTheme.colorScheme.error)
                }
            }
        }

        // ---- About ---------------------------------------------------------------------------
        item {
            var showNote by remember { mutableStateOf(false) }
            Column {
                SectionTitle(title = "Privacy & about")
                Spacer(Modifier.height(8.dp))
                AboutRow("Version", "1.0.0-prototype")
                if (ui.content.meta.version.isNotBlank()) {
                    AboutRow("Content", ui.content.meta.version)
                }
                TextButton(onClick = { showNote = !showNote }) {
                    Text(if (showNote) "Less" else "Privacy & notes")
                }
                if (showNote) {
                    Text(
                        text = listOf(
                            "On this phone. Nothing uploaded.",
                            "Videos download automatically (Wi-Fi setting above).",
                            "Safety + check: always free.",
                            "Breed ratings: tendencies, not destiny.",
                            "Import replaces data. Export first.",
                            "Premium toggle: testing only.",
                            ui.content.meta.note.ifBlank {
                                "Placeholder seed content until the full pack."
                            }
                        ).joinToString("\n"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Reset?") },
            text = {
                Text(
                    "All data deleted. No undo."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showResetConfirm = false
                    vm.resetAll()
                    nav(Route.Onboarding)
                }) {
                    Text("Reset", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Keep")
                }
            }
        )
    }
}

@Composable
private fun AboutRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.width(110.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
    }
}
