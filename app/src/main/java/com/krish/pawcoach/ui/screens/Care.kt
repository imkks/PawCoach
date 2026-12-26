package com.krish.pawcoach.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.krish.pawcoach.PawViewModel
import com.krish.pawcoach.data.Logic
import com.krish.pawcoach.data.Reminder
import com.krish.pawcoach.data.WeightEntry
import com.krish.pawcoach.platform.FeatureFlags
import com.krish.pawcoach.platform.PackManager
import com.krish.pawcoach.platform.cancelReminder
import com.krish.pawcoach.platform.scheduleReminder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.krish.pawcoach.ui.Route
import com.krish.pawcoach.ui.art.PawIcon
import com.krish.pawcoach.ui.art.PawIconName
import com.krish.pawcoach.ui.components.ChipPill
import com.krish.pawcoach.ui.components.EmptyState
import com.krish.pawcoach.ui.components.LockBadge
import com.krish.pawcoach.ui.components.PawCard
import com.krish.pawcoach.ui.components.PawProgressBar
import com.krish.pawcoach.ui.components.PrimaryButton
import com.krish.pawcoach.ui.components.ProgressRing
import com.krish.pawcoach.ui.components.SecondaryButton
import com.krish.pawcoach.ui.components.SectionTitle
import com.krish.pawcoach.ui.components.SelectableCard
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.max

private val Amber = Color(0xFFF59E0B)
private val Teal = Color(0xFF1B5E5A)
private val Coral = Color(0xFFE0654F)

private val WellnessQuestions = listOf(
    "Energy & playfulness" to "How keen is your dog to play and explore?",
    "Appetite" to "Eating meals with normal enthusiasm?",
    "Sleep & settling" to "Sleeping through and settling calmly?",
    "Coat & skin" to "Coat shiny, skin calm, no new itching?",
    "Mood & sociability" to "Relaxed and friendly with people and dogs?"
)
private val WellnessOptions = listOf("Not great", "Okay", "Good", "Great")

/**
 * Care tab: weekly wellness check-up, reminders with local notifications,
 * health diary, weight log, puppy schedule and care reading.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CareScreen(vm: PawViewModel, nav: (Route) -> Unit) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val dog = ui.user.activeDog()
    val today = remember { Logic.todayEpochDay() }

    var showAddReminder by remember { mutableStateOf(false) }
    var showAddDiary by remember { mutableStateOf(false) }
    var showAddWeight by remember { mutableStateOf(false) }
    var reminderNote by remember { mutableStateOf<String?>(null) }

    // Notification permission is requested when the user actually adds a
    // reminder, not cold on first open.
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        reminderNote = if (granted) {
            "Reminder saved — we'll nudge you on the day."
        } else {
            "Reminder saved. Notifications are off, so check Care for due dates."
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Care",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = dog?.let { "Health, reminders and little check-ins for ${it.name}" }
                        ?: "Health, reminders and little check-ins",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (dog == null) {
            item {
                EmptyState(
                    title = "No dog yet",
                    body = "Add your dog first and Care will track reminders, " +
                        "weight and wellness for them.",
                    actionText = "Start the quiz",
                    onAction = { nav(Route.Onboarding) }
                )
            }
            return@LazyColumn
        }

        val dogWellness = ui.user.wellness
            .filter { it.dogId == dog.id }
            .sortedByDescending { it.epochDay }
        val dogReminders = ui.user.reminders.filter { it.dogId == dog.id }
        val dogDiary = ui.user.diary
            .filter { it.dogId == dog.id }
            .sortedByDescending { it.epochDay }
        val dogWeights = ui.user.weights
            .filter { it.dogId == dog.id }
            .sortedBy { it.epochDay }

        // ---- wellness check-up -------------------------------------------
        item {
            WellnessCard(
                dogName = dog.name,
                historyScores = dogWellness.map { it.score },
                lastScore = dogWellness.firstOrNull()?.score,
                lastDate = dogWellness.firstOrNull()?.epochDay,
                onComplete = { answers -> vm.addWellness(answers) }
            )
        }

        // ---- reminders -----------------------------------------------------
        item {
            PawCard(modifier = Modifier.fillMaxWidth()) {
                SectionTitle(
                    title = "Reminders",
                    actionText = "Add",
                    onAction = { showAddReminder = true }
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Vaccinations, vet visits, grooming — saved on this " +
                        "phone, with a local nudge on the day.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (reminderNote != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = reminderNote!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(Modifier.height(12.dp))

                val open = dogReminders.filter { !it.done }
                    .sortedBy { it.dueEpochDay }
                val done = dogReminders.filter { it.done }
                    .sortedByDescending { it.dueEpochDay }
                val dueNow = open.filter { it.dueEpochDay <= today }
                val upcoming = open.filter { it.dueEpochDay > today }

                if (open.isEmpty() && done.isEmpty()) {
                    Text(
                        text = "Nothing scheduled. Add the next vaccination, " +
                            "groom or vet check so it never sneaks up on you.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (dueNow.isNotEmpty()) {
                    Text(
                        text = "Due now",
                        style = MaterialTheme.typography.titleSmall,
                        color = Coral,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    dueNow.forEach { reminder ->
                        ReminderRow(
                            reminder = reminder,
                            today = today,
                            onToggle = {
                                cancelReminder(context, reminder.id)
                                cancelReminder(context, scheduleKey(reminder))
                                vm.toggleReminder(reminder.id)
                            },
                            onDelete = {
                                cancelReminder(context, reminder.id)
                                cancelReminder(context, scheduleKey(reminder))
                                vm.deleteReminder(reminder.id)
                            }
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }
                if (upcoming.isNotEmpty()) {
                    Text(
                        text = "Coming up",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    upcoming.forEach { reminder ->
                        ReminderRow(
                            reminder = reminder,
                            today = today,
                            onToggle = {
                                cancelReminder(context, reminder.id)
                                cancelReminder(context, scheduleKey(reminder))
                                vm.toggleReminder(reminder.id)
                            },
                            onDelete = {
                                cancelReminder(context, reminder.id)
                                cancelReminder(context, scheduleKey(reminder))
                                vm.deleteReminder(reminder.id)
                            }
                        )
                    }
                }
                if (done.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Done",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    done.take(5).forEach { reminder ->
                        ReminderRow(
                            reminder = reminder,
                            today = today,
                            onToggle = { vm.toggleReminder(reminder.id) },
                            onDelete = { vm.deleteReminder(reminder.id) }
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                PrimaryButton(
                    text = "Add a reminder",
                    modifier = Modifier.fillMaxWidth(),
                    icon = PawIconName.Bell
                ) { showAddReminder = true }
            }
        }

        // ---- health diary -----------------------------------------------------
        item {
            PawCard(modifier = Modifier.fillMaxWidth()) {
                SectionTitle(
                    title = "Health diary",
                    actionText = "Add note",
                    onAction = { showAddDiary = true }
                )
                Spacer(Modifier.height(10.dp))
                if (dogDiary.isEmpty()) {
                    Text(
                        text = "A two-line note after vet visits, tummy upsets or " +
                            "new foods makes patterns obvious later. " +
                            "Start with today's note.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    dogDiary.take(6).forEachIndexed { index, entry ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            PawIcon(
                                name = PawIconName.Book,
                                modifier = Modifier.size(24.dp),
                                tint = Teal
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = shortDate(entry.epochDay),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (entry.note.isNotBlank()) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = entry.note,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                        }
                        if (index < minOf(5, dogDiary.lastIndex)) {
                            Spacer(Modifier.height(14.dp))
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                SecondaryButton(
                    text = "Add a diary note",
                    modifier = Modifier.fillMaxWidth()
                ) { showAddDiary = true }
            }
        }

        // ---- weight log ----------------------------------------------------------
        item {
            PawCard(modifier = Modifier.fillMaxWidth()) {
                SectionTitle(
                    title = "Weight log",
                    actionText = "Add",
                    onAction = { showAddWeight = true }
                )
                Spacer(Modifier.height(10.dp))
                if (dogWeights.isEmpty()) {
                    Text(
                        text = "Weigh ${dog.name} monthly — ribs you can feel but " +
                            "not see, and a visible waist from above, is the goal " +
                            "for most dogs.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val latest = dogWeights.last()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = String.format("%.1f kg", latest.kg),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "on ${shortDate(latest.epochDay)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (dogWeights.size >= 2) {
                        Spacer(Modifier.height(12.dp))
                        WeightChart(
                            entries = dogWeights,
                            modifier = Modifier.fillMaxWidth().height(120.dp)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    dogWeights.asReversed().take(4).forEach { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Text(
                                text = shortDate(entry.epochDay),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = String.format("%.1f kg", entry.kg),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                PrimaryButton(
                    text = "Log today's weight",
                    modifier = Modifier.fillMaxWidth(),
                    icon = PawIconName.Chart
                ) { showAddWeight = true }
            }
        }

        // ---- puppy schedule ---------------------------------------------------------
        if (ui.content.puppySchedule.isNotEmpty()) {
            item {
                var selectedBand by remember(dog.id) { mutableStateOf(0) }
                val bands = ui.content.puppySchedule
                val band = bands[selectedBand.coerceIn(0, bands.lastIndex)]
                PawCard(modifier = Modifier.fillMaxWidth()) {
                    SectionTitle(title = "Puppy schedule")
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "What good weeks look like at each age. " +
                            "Useful for puppies — and a handy checklist for " +
                            "filling gaps with older dogs too.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        bands.forEachIndexed { index, each ->
                            ChipPill(
                                text = each.ageBand,
                                selected = index == selectedBand,
                                onClick = { selectedBand = index }
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    band.items.forEach { itemText ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 5.dp)
                        ) {
                            PawIcon(
                                name = PawIconName.Check,
                                modifier = Modifier.size(22.dp),
                                tint = Teal
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = itemText,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // ---- care reading --------------------------------------------------------------
        item {
            val healthPackId = "health-media.all"
            val healthPackEntry = remember(context) { PackManager.loadManifest(context).byId(healthPackId) }
            val healthWorks by remember(context) {
                WorkManager.getInstance(context.applicationContext)
                    .getWorkInfosByTagFlow("pack-$healthPackId")
            }.collectAsStateWithLifecycle(initialValue = emptyList())
            val healthFinished = healthWorks.count { it.state.isFinished }
            var healthPackInstalled by remember { mutableStateOf(false) }
            androidx.compose.runtime.LaunchedEffect(healthFinished) {
                healthPackInstalled = withContext(Dispatchers.IO) { PackManager.isInstalled(context, healthPackId) }
            }
            val healthDownloading = healthWorks.any {
                it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED
            }

            var healthTopic by remember { mutableStateOf("All") }
            val careArticles = ui.content.articles.filter { article ->
                val cat = article.category.lowercase()
                "care" in cat || "health" in cat || "puppy" in cat
            }.ifEmpty { ui.content.articles }
            val topicOptions = listOf("All", "Vaccination", "Ticks & Fleas", "Deworming")
            val filteredCare = remember(careArticles, healthTopic) {
                if (healthTopic == "All") careArticles
                else careArticles.filter { it.category.contains(healthTopic, ignoreCase = true) }
            }
            Column {
                SectionTitle(title = "Health & care guides")
                if (healthPackEntry != null && !healthPackEntry.isPlaceholder && !healthPackInstalled) {
                    Spacer(Modifier.height(8.dp))
                    PawCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PawIcon(
                                name = PawIconName.Download,
                                modifier = Modifier.size(22.dp),
                                tint = Teal
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (healthDownloading) "Downloading health illustrations…" else "Health guide illustrations (0.5 MB)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "One-time WebP pack from Cloudflare CDN for all 20 health guides.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!healthDownloading) {
                                Spacer(Modifier.width(8.dp))
                                ChipPill(
                                    text = "Download",
                                    selected = true,
                                    onClick = {
                                        if (FeatureFlags.isCdnConfigured(context)) {
                                            PackManager.enqueuePack(context, healthPackEntry)
                                        } else {
                                            nav(Route.PackManager)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    topicOptions.forEach { label ->
                        ChipPill(
                            text = label,
                            selected = healthTopic == label,
                            onClick = { healthTopic = label }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (filteredCare.isEmpty()) {
                    Text(
                        text = "No health guides match this filter yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    filteredCare.forEach { article ->
                        PawCard(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                if (article.premium && !com.krish.pawcoach.platform.FeatureFlags.isPremiumUnlocked(ui.user.premium)) {
                                    nav(Route.Paywall)
                                } else {
                                    nav(Route.ArticleDetail(article.id))
                                }
                            }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = article.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = "${article.category}  •  ${article.minutes} min read",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                LockBadge(premium = article.premium && !com.krish.pawcoach.platform.FeatureFlags.isPremiumUnlocked(ui.user.premium))
                                Spacer(Modifier.width(6.dp))
                                PawIcon(
                                    name = PawIconName.ChevronRight,
                                    modifier = Modifier.size(24.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
        }
    }

    if (showAddReminder) {
        AddReminderDialog(
            dogName = dog?.name ?: "your dog",
            onDismiss = { showAddReminder = false },
            onAdd = { title, type, dueInDays ->
                vm.addReminder(title, type, dueInDays)
                if (ui.user.notifications) {
                    // The ViewModel owns the stored id; schedule under a
                    // deterministic key so toggle/delete can cancel it too.
                    val scheduled = Reminder(
                        id = scheduleKey(title, today + dueInDays),
                        dogId = dog?.id ?: "",
                        title = title,
                        type = type,
                        dueEpochDay = today + dueInDays
                    )
                    scheduleReminder(context, scheduled)
                    val needsPermission = Build.VERSION.SDK_INT >= 33 &&
                        ContextCompat.checkSelfPermission(
                            context, Manifest.permission.POST_NOTIFICATIONS
                        ) != PackageManager.PERMISSION_GRANTED
                    if (needsPermission) {
                        notificationPermission.launch(
                            Manifest.permission.POST_NOTIFICATIONS
                        )
                    } else {
                        reminderNote = "Reminder saved — we'll nudge you on the day."
                    }
                } else {
                    reminderNote =
                        "Reminder saved. Turn notifications on in Settings for a nudge."
                }
                showAddReminder = false
            }
        )
    }
    if (showAddDiary) {
        AddDiaryDialog(
            onDismiss = { showAddDiary = false },
            onAdd = { title, note ->
                vm.addDiary(title, note)
                showAddDiary = false
            }
        )
    }
    if (showAddWeight) {
        AddWeightDialog(
            dogName = dog?.name ?: "your dog",
            onDismiss = { showAddWeight = false },
            onAdd = { kg ->
                vm.addWeight(kg)
                showAddWeight = false
            }
        )
    }
}

/** Deterministic WorkManager key for a reminder scheduled from this screen. */
private fun scheduleKey(title: String, dueEpochDay: Long): String =
    "care_${title.trim().lowercase().hashCode()}_$dueEpochDay"

private fun scheduleKey(reminder: Reminder): String =
    scheduleKey(reminder.title, reminder.dueEpochDay)

// ---------------------------------------------------------------------------
// Wellness check-up
// ---------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WellnessCard(
    dogName: String,
    historyScores: List<Int>,
    lastScore: Int?,
    lastDate: Long?,
    onComplete: (List<Int>) -> Unit
) {
    // step: -1 idle, 0..4 answering, 5 result
    var step by remember(dogName) { mutableIntStateOf(-1) }
    var answers by remember(dogName) {
        mutableStateOf<List<Int?>>(List(WellnessQuestions.size) { null })
    }
    var resultScore by remember(dogName) { mutableStateOf<Int?>(null) }

    PawCard(modifier = Modifier.fillMaxWidth()) {
        SectionTitle(title = "Wellness check-up")
        Spacer(Modifier.height(6.dp))
        when {
            step == -1 -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (lastScore != null) {
                        ProgressRing(
                            progress = lastScore / 100f,
                            size = 104.dp,
                            stroke = 11.dp,
                            centerTop = "$lastScore",
                            centerBottom = "of 100"
                        )
                        Spacer(Modifier.width(16.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (lastScore == null) {
                                "Five quick questions, once a week"
                            } else {
                                wellnessHeadline(lastScore, dogName)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (lastScore == null) {
                                "Energy, appetite, sleep, coat and mood — " +
                                    "spotting small changes early is the whole point."
                            } else {
                                "Last checked ${lastDate?.let { shortDate(it) } ?: ""}. " +
                                    "A weekly rhythm makes trends easy to see."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (historyScores.size >= 2) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Recent scores: " +
                            historyScores.take(6).reversed().joinToString("  →  "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(14.dp))
                PrimaryButton(
                    text = if (lastScore == null) "Start check-up" else "Check in again",
                    modifier = Modifier.fillMaxWidth(),
                    icon = PawIconName.Heart
                ) {
                    answers = List(WellnessQuestions.size) { null }
                    resultScore = null
                    step = 0
                }
            }

            step in WellnessQuestions.indices -> {
                val (title, prompt) = WellnessQuestions[step]
                Text(
                    text = "Question ${step + 1} of ${WellnessQuestions.size}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                PawProgressBar(
                    progress = (step + 1).toFloat() / WellnessQuestions.size
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = prompt,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
                WellnessOptions.forEachIndexed { index, label ->
                    SelectableCard(
                        title = label,
                        selected = answers[step] == index,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            answers = answers.toMutableList().also { it[step] = index }
                        }
                    )
                    Spacer(Modifier.height(10.dp))
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SecondaryButton(
                        text = if (step == 0) "Cancel" else "Back",
                        modifier = Modifier.weight(1f)
                    ) { step = if (step == 0) -1 else step - 1 }
                    PrimaryButton(
                        text = if (step == WellnessQuestions.lastIndex) {
                            "See score"
                        } else {
                            "Next"
                        },
                        modifier = Modifier.weight(1f),
                        enabled = answers[step] != null
                    ) {
                        if (step == WellnessQuestions.lastIndex) {
                            val finalAnswers = answers.map { it ?: 1 }
                            resultScore = Logic.wellnessScore(finalAnswers)
                            onComplete(finalAnswers)
                            step = WellnessQuestions.size
                        } else {
                            step++
                        }
                    }
                }
            }

            else -> {
                val score = resultScore ?: lastScore ?: 0
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ProgressRing(
                        progress = score / 100f,
                        size = 132.dp,
                        stroke = 13.dp,
                        centerTop = "$score",
                        centerBottom = "of 100"
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = wellnessHeadline(score, dogName),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = wellnessAdvice(score),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "This is a home check-in, not a diagnosis. " +
                            "Anything that worries you, or a sudden change, " +
                            "is always worth a vet call.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(16.dp))
                    PrimaryButton(
                        text = "Done",
                        modifier = Modifier.fillMaxWidth()
                    ) { step = -1 }
                }
            }
        }
    }
}

private fun wellnessHeadline(score: Int, dogName: String): String = when {
    score >= 85 -> "$dogName is thriving"
    score >= 65 -> "$dogName is doing well"
    score >= 45 -> "A few things to watch"
    else -> "$dogName needs some extra care"
}

private fun wellnessAdvice(score: Int): String = when {
    score >= 85 -> "Whatever you're doing, keep doing it. Same food, same " +
        "rhythm, same training games."
    score >= 65 -> "Solid week. Keep the routine steady and check in again " +
        "next week to confirm the trend."
    score >= 45 -> "Note what scored lowest, watch it for a few days, and " +
        "mention it at the next vet visit if it lingers."
    else -> "Several areas scored low. Rest, gentle days, and a vet check " +
        "soon is the kindest next step."
}

// ---------------------------------------------------------------------------
// Rows, chart, dialogs
// ---------------------------------------------------------------------------

@Composable
private fun ReminderRow(
    reminder: Reminder,
    today: Long,
    onToggle: () -> Unit,
    onDelete: () -> Unit
) {
    val overdue = !reminder.done && reminder.dueEpochDay < today
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onToggle,
            modifier = Modifier
                .size(48.dp)
                .semantics {
                    contentDescription = if (reminder.done) {
                        "Mark ${reminder.title} not done"
                    } else {
                        "Mark ${reminder.title} done"
                    }
                }
        ) {
            PawIcon(
                name = PawIconName.Check,
                modifier = Modifier.size(26.dp),
                tint = when {
                    reminder.done -> Teal
                    overdue -> Coral
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = reminder.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = if (reminder.done) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
            Text(
                text = "${prettyType(reminder.type)}  •  ${dueLabel(reminder.dueEpochDay, today, reminder.done)}",
                style = MaterialTheme.typography.bodyMedium,
                color = if (overdue) Coral
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconButton(
            onClick = onDelete,
            modifier = Modifier
                .size(48.dp)
                .semantics { contentDescription = "Delete ${reminder.title}" }
        ) {
            PawIcon(
                name = PawIconName.Trash,
                modifier = Modifier.size(22.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun WeightChart(entries: List<WeightEntry>, modifier: Modifier = Modifier) {
    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    Canvas(
        modifier = modifier.semantics {
            contentDescription = "Weight chart, ${entries.size} entries"
        }
    ) {
        if (entries.size < 2) return@Canvas
        val minKg = entries.minOf { it.kg }
        val maxKg = entries.maxOf { it.kg }
        val range = max(maxKg - minKg, 0.5)
        val pad = range * 0.15
        val low = minKg - pad
        val high = maxKg + pad
        val w = size.width
        val h = size.height
        for (i in 0..2) {
            val y = h * i / 2f
            drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1.5f)
        }
        val points = entries.mapIndexed { index, entry ->
            val x = w * index / (entries.size - 1).toFloat()
            val y = h - ((entry.kg - low) / (high - low)).toFloat() * h
            Offset(x, y)
        }
        val path = Path().apply {
            moveTo(points.first().x, points.first().y)
            points.drop(1).forEach { lineTo(it.x, it.y) }
        }
        drawPath(path, lineColor, style = Stroke(width = 5f))
        points.forEach { point ->
            drawCircle(Amber, radius = 7f, center = point)
            drawCircle(Color.White, radius = 3f, center = point)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddReminderDialog(
    dogName: String,
    onDismiss: () -> Unit,
    onAdd: (title: String, type: String, dueInDays: Int) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("vet") }
    var dueInDays by remember { mutableIntStateOf(7) }
    val types = listOf(
        "vet" to "Vet", "vaccine" to "Vaccine", "grooming" to "Grooming",
        "medication" to "Medication", "training" to "Training", "care" to "Care"
    )
    val dueOptions = listOf(
        0 to "Today", 1 to "Tomorrow", 3 to "In 3 days",
        7 to "In a week", 14 to "In 2 weeks", 30 to "In a month"
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reminder for $dogName") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("What needs doing?") },
                    placeholder = { Text("e.g. Booster vaccination") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Type", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    types.forEach { (value, label) ->
                        ChipPill(
                            text = label,
                            selected = type == value,
                            onClick = { type = value }
                        )
                    }
                }
                Text("Due", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    dueOptions.forEach { (days, label) ->
                        ChipPill(
                            text = label,
                            selected = dueInDays == days,
                            onClick = { dueInDays = days }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onAdd(title.trim(), type, dueInDays) },
                enabled = title.isNotBlank()
            ) { Text("Save reminder") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun AddDiaryDialog(
    onDismiss: () -> Unit,
    onAdd: (title: String, note: String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Health diary note") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    placeholder = { Text("e.g. Vet visit — all clear") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note") },
                    placeholder = {
                        Text("What happened, what changed, what to watch…")
                    },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onAdd(title.trim(), note.trim()) },
                enabled = title.isNotBlank()
            ) { Text("Save note") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun AddWeightDialog(
    dogName: String,
    onDismiss: () -> Unit,
    onAdd: (Double) -> Unit
) {
    var text by remember { mutableStateOf("") }
    val kg = text.replace(',', '.').toDoubleOrNull()
    val valid = kg != null && kg in 0.1..120.0
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Weigh $dogName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Weight in kg") },
                    placeholder = { Text("e.g. 12.4") },
                    singleLine = true,
                    isError = text.isNotBlank() && !valid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = if (text.isNotBlank() && !valid) {
                        "Enter a weight between 0.1 and 120 kg."
                    } else {
                        "Tip: weigh yourself holding your dog, then subtract " +
                            "your own weight."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (text.isNotBlank() && !valid) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (kg != null) onAdd(kg) },
                enabled = valid
            ) { Text("Save weight") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun dueLabel(dueEpochDay: Long, today: Long, done: Boolean): String {
    val diff = dueEpochDay - today
    return when {
        done -> "done · ${shortDate(dueEpochDay)}"
        diff < -1 -> "overdue by ${-diff} days · ${shortDate(dueEpochDay)}"
        diff == -1L -> "overdue by 1 day"
        diff == 0L -> "due today"
        diff == 1L -> "due tomorrow"
        diff in 2..13 -> "in $diff days · ${shortDate(dueEpochDay)}"
        else -> shortDate(dueEpochDay)
    }
}

private fun prettyType(type: String): String =
    type.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }

private fun shortDate(epochDay: Long): String =
    LocalDate.ofEpochDay(epochDay)
        .format(DateTimeFormatter.ofPattern("d MMM"))
