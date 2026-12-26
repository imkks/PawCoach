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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.krish.pawcoach.platform.FeatureFlags
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import com.krish.pawcoach.ui.components.PawCard
import com.krish.pawcoach.ui.components.PrimaryButton
import com.krish.pawcoach.ui.components.ScreenHeader
import com.krish.pawcoach.ui.components.SecondaryButton
import com.krish.pawcoach.ui.components.SectionTitle

private val Amber = Color(0xFFF59E0B)
private val Coral = Color(0xFFE0654F)
private val Teal = Color(0xFF1B5E5A)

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
            "Notifications on — care reminders will nudge you on the day."
        } else {
            "Notifications stay off in Android settings. Reminders still " +
                "show in Care; you just won't get the nudge."
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri == null) {
            message = "Export cancelled — nothing was written."
        } else {
            message = try {
                val json = vm.exportBackup()
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(json.toByteArray(Charsets.UTF_8))
                } ?: throw IllegalStateException("Could not open the chosen file")
                "Backup saved. Keep it somewhere safe — it holds every dog, " +
                    "streak, reminder and walk."
            } catch (e: Exception) {
                "Export failed (${e.message ?: "unknown error"}). " +
                    "Try a different folder."
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) {
            message = "Import cancelled — your current data is untouched."
        } else {
            message = try {
                val json = context.contentResolver.openInputStream(uri)
                    ?.bufferedReader(Charsets.UTF_8)
                    ?.use { it.readText() }
                    ?: throw IllegalStateException("Could not open the chosen file")
                if (vm.importBackup(json)) {
                    "Backup imported. Welcome back — streaks, dogs and all."
                } else {
                    "That file isn't a PawCoach backup, so nothing was changed."
                }
            } catch (e: Exception) {
                "Import failed (${e.message ?: "unknown error"}). " +
                    "Your current data is untouched."
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            ScreenHeader(
                title = "Settings",
                subtitle = "Everything lives on this phone",
                onBack = back
            )
        }

        if (message != null) {
            item {
                PawCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PawIcon(
                            name = PawIconName.Check,
                            modifier = Modifier.size(24.dp),
                            tint = Teal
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
        }

        item {
            var cdnInput by remember { mutableStateOf(FeatureFlags.customCdnBaseUrl(context)) }
            val cdnActive = FeatureFlags.isCdnConfigured(context)
            PawCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Content packs & Cloudflare CDN", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        "Core catalogue (88 courses, 20 health guides, 229 enriched breeds) is bundled offline. " +
                            "HD lesson videos and illustrations download once from Cloudflare R2, then work offline forever.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    PrimaryButton(text = "Open pack manager", modifier = Modifier.fillMaxWidth()) { nav(Route.PackManager) }
                    OutlinedTextField(
                        value = cdnInput,
                        onValueChange = { cdnInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Cloudflare R2 base URL") },
                        placeholder = { Text("https://pub-xxxx.r2.dev/packs/") },
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton(
                            text = "Save CDN URL",
                            modifier = Modifier.weight(1f)
                        ) {
                            FeatureFlags.setCustomCdnBaseUrl(context, cdnInput)
                            message = if (FeatureFlags.isCdnConfigured(context)) {
                                "Cloudflare CDN saved: ${FeatureFlags.cdnBaseUrl(context)}"
                            } else {
                                "Custom CDN cleared — pack manager will use local test mode."
                            }
                        }
                        if (cdnInput.isNotBlank()) {
                            SecondaryButton(
                                text = "Clear",
                                modifier = Modifier.weight(0.6f)
                            ) {
                                cdnInput = ""
                                FeatureFlags.setCustomCdnBaseUrl(context, "")
                                message = "Custom CDN URL cleared."
                            }
                        }
                    }
                    Text(
                        "Content: ${FeatureFlags.CONTENT_VERSION} • CDN: ${if (cdnActive) "configured" else "not set"} • Paywall: ${if (FeatureFlags.PAYWALL_ENABLED) "on" else "off"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // ---- Premium ---------------------------------------------------------
        item {
            PawCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PawIcon(
                        name = PawIconName.Sparkle,
                        modifier = Modifier.size(28.dp),
                        tint = Amber
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (user.premium) {
                                "Premium is active"
                            } else {
                                "Free plan"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (user.premium) {
                                "Every programme, solver and guide is unlocked."
                            } else {
                                "Starter programme and tools are yours. " +
                                    "Premium opens the full library."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                if (!user.premium) {
                    PrimaryButton(
                        text = "See Premium",
                        modifier = Modifier.fillMaxWidth(),
                        icon = PawIconName.Sparkle
                    ) { nav(Route.Paywall) }
                    Spacer(Modifier.height(12.dp))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Prototype Premium toggle",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "For testing only — unlocks Premium locally, " +
                                "no purchase involved. Removed before release.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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

        // ---- Appearance ---------------------------------------------------------
        item {
            PawCard(modifier = Modifier.fillMaxWidth()) {
                SectionTitle(title = "Appearance")
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Dark mode is kind to eyes on late-night toilet trips.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(14.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ChipPill(
                        text = "System",
                        selected = user.darkMode == 0,
                        onClick = { vm.setDarkMode(0) }
                    )
                    ChipPill(
                        text = "Light",
                        selected = user.darkMode == 1,
                        onClick = { vm.setDarkMode(1) }
                    )
                    ChipPill(
                        text = "Dark",
                        selected = user.darkMode == 2,
                        onClick = { vm.setDarkMode(2) }
                    )
                }
            }
        }

        // ---- Notifications ---------------------------------------------------------
        item {
            PawCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PawIcon(
                        name = PawIconName.Bell,
                        modifier = Modifier.size(26.dp),
                        tint = Teal
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Care reminders",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "A gentle nudge on the day a vaccination, " +
                                "vet visit or groom is due. Local only — " +
                                "no push servers, no tracking.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                    "Reminders on. New reminders will nudge " +
                                        "you on the day."
                                } else {
                                    "Reminders off. Due dates still show in Care."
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
            PawCard(modifier = Modifier.fillMaxWidth()) {
                SectionTitle(title = "Language")
                Spacer(Modifier.height(12.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ChipPill(
                        text = "English",
                        selected = user.language == "en",
                        onClick = { vm.setLanguage("en") }
                    )
                    listOf("Hindi", "Spanish", "German", "Portuguese").forEach { name ->
                        ChipPill(
                            text = "$name · soon",
                            selected = false,
                            onClick = {
                                message = "$name arrives with its content pack — " +
                                    "lessons are translated properly, not " +
                                    "machine-dumped."
                            }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "More languages arrive with translated content " +
                        "packs, so training advice reads naturally in each one.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // ---- Backup ---------------------------------------------------------------------
        item {
            PawCard(modifier = Modifier.fillMaxWidth()) {
                SectionTitle(title = "Backup")
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "PawCoach has no account and no server, so your " +
                        "backup file is your safety net. Export before " +
                        "changing phones; import to pick up exactly where " +
                        "you left off.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(14.dp))
                PrimaryButton(
                    text = "Export backup",
                    modifier = Modifier.fillMaxWidth(),
                    icon = PawIconName.Download
                ) { exportLauncher.launch("pawcoach-backup.json") }
                Spacer(Modifier.height(10.dp))
                SecondaryButton(
                    text = "Import backup",
                    modifier = Modifier.fillMaxWidth()
                ) { importLauncher.launch(arrayOf("*/*")) }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Importing replaces the data currently in the app. " +
                        "Export first if you want to keep both.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // ---- Plan & data ------------------------------------------------------------------
        item {
            PawCard(modifier = Modifier.fillMaxWidth()) {
                SectionTitle(title = "Plan & data")
                Spacer(Modifier.height(14.dp))
                SecondaryButton(
                    text = "Re-run the quiz",
                    modifier = Modifier.fillMaxWidth()
                ) { nav(Route.Onboarding) }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Answer the questions again to rebuild the training " +
                        "plan — handy after a house move, a new puppy stage, " +
                        "or a change of goals.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PawIcon(
                        name = PawIconName.Trash,
                        modifier = Modifier.size(24.dp),
                        tint = Coral
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Reset everything",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Coral
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Deletes every dog, streak, reminder, diary note " +
                        "and walk from this phone. There is no undo and no " +
                        "server copy — export a backup first if in doubt.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                SecondaryButton(
                    text = "Reset all data",
                    modifier = Modifier.fillMaxWidth()
                ) { showResetConfirm = true }
            }
        }

        // ---- About ---------------------------------------------------------------------------
        item {
            PawCard(modifier = Modifier.fillMaxWidth()) {
                SectionTitle(title = "About PawCoach")
                Spacer(Modifier.height(10.dp))
                AboutRow("Version", "1.0.0-prototype")
                AboutRow("Works", "Fully offline · no account · no internet permission")
                AboutRow("Your data", "Stored only on this phone")
                Spacer(Modifier.height(10.dp))
                Text(
                    text = ui.content.meta.note.ifBlank {
                        "This build uses original placeholder seed content " +
                            "(sample dog: Milo) while the full content pack " +
                            "is prepared. Programmes, lessons, articles and " +
                            "breeds will be replaced with the real catalogue " +
                            "before release."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (ui.content.meta.version.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Content pack: ${ui.content.meta.version} (seed)",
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
            title = { Text("Reset everything?") },
            text = {
                Text(
                    "Every dog, streak, point, reminder, diary note and walk " +
                        "will be deleted from this phone. This cannot be " +
                        "undone. Export a backup first if you might want " +
                        "this data back."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showResetConfirm = false
                    vm.resetAll()
                    nav(Route.Onboarding)
                }) {
                    Text("Yes, reset everything", color = Coral)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Keep my data")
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
            fontWeight = FontWeight.SemiBold,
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
