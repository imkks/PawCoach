package com.krish.pawcoach.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.text.style.TextOverflow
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
import com.krish.pawcoach.data.AutoDownloadMode
import com.krish.pawcoach.platform.AutoDownloads
import com.krish.pawcoach.platform.PackManager
import com.krish.pawcoach.platform.cancelReminder
import com.krish.pawcoach.platform.scheduleReminder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.krish.pawcoach.ui.Route
import com.krish.pawcoach.ui.art.PawIcon
import com.krish.pawcoach.ui.art.PawIconName
import com.krish.pawcoach.ui.components.ArticlePackImage
import com.krish.pawcoach.ui.components.ChipPill
import com.krish.pawcoach.ui.components.EmptyState
import com.krish.pawcoach.ui.components.LockBadge
import com.krish.pawcoach.ui.components.PawProgressBar
import com.krish.pawcoach.ui.components.PrimaryButton
import com.krish.pawcoach.ui.components.ProgressRing
import com.krish.pawcoach.ui.components.SecondaryButton
import com.krish.pawcoach.ui.components.SectionTitle
import com.krish.pawcoach.ui.components.SelectableCard
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.max


private val WellnessQuestions = listOf(
    "Energy" to "Energy?",
    "Appetite" to "Appetite?",
    "Sleep" to "Sleep?",
    "Coat" to "Coat?",
    "Mood" to "Mood?"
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
            "Saved."
        } else {
            "Saved."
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
                    fontWeight = FontWeight.Medium
                )
            }
        }

        if (dog == null) {
            item {
                EmptyState(
                    title = "No dog yet",
                    body = "7 questions.",
                    actionText = "Start",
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

        // ---- reminders: due today first, then upcoming ----------------------
        item {
            val open = dogReminders.filter { !it.done }.sortedBy { it.dueEpochDay }
            val done = dogReminders.filter { it.done }.sortedByDescending { it.dueEpochDay }
            val dueNow = open.filter { it.dueEpochDay <= today }
            val upcoming = open.filter { it.dueEpochDay > today }
            Column {
                SectionTitle(
                    title = "Reminders",
                    actionText = "Add",
                    onAction = { showAddReminder = true }
                )
                if (reminderNote != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = reminderNote!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }
                if (open.isEmpty() && done.isEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "—",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (dueNow.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Due today · ${dueNow.size}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Medium
                    )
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
                }
                if (upcoming.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Upcoming · ${upcoming.size}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium
                    )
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
                    var showDone by remember { mutableStateOf(false) }
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { showDone = !showDone }) {
                        Text(if (showDone) "Less" else "Done · ${done.size}")
                    }
                    if (showDone) {
                        done.forEach { reminder ->
                            ReminderRow(
                                reminder = reminder,
                                today = today,
                                onToggle = { vm.toggleReminder(reminder.id) },
                                onDelete = { vm.deleteReminder(reminder.id) }
                            )
                        }
                    }
                }
            }
        }

        // ---- weight: number + small chart -------------------------------------
        item {
            Column {
                SectionTitle(
                    title = "Weight",
                    actionText = "Add",
                    onAction = { showAddWeight = true }
                )
                Spacer(Modifier.height(8.dp))
                if (dogWeights.isEmpty()) {
                    Text(
                        text = "—",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val latest = dogWeights.last()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = String.format("%.1f kg", latest.kg),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = shortDate(latest.epochDay),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (dogWeights.size >= 2) {
                        Spacer(Modifier.height(8.dp))
                        WeightChart(
                            entries = dogWeights,
                            modifier = Modifier.fillMaxWidth().height(72.dp)
                        )
                    }
                    if (dogWeights.size > 1) {
                        var showHistory by remember { mutableStateOf(false) }
                        TextButton(onClick = { showHistory = !showHistory }) {
                            Text(
                                if (showHistory) "Less"
                                else "History · ${dogWeights.size}"
                            )
                        }
                        if (showHistory) {
                            dogWeights.asReversed().forEach { entry ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 3.dp)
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
                    }
                }
            }
        }

        // ---- diary: compact rows, full note on tap ----------------------------
        item {
            var expandedId by remember(dog.id) { mutableStateOf<String?>(null) }
            var showAllDiary by remember(dog.id) { mutableStateOf(false) }
            Column {
                SectionTitle(
                    title = "Diary · ${dogDiary.size}",
                    actionText = "Add",
                    onAction = { showAddDiary = true }
                )
                Spacer(Modifier.height(6.dp))
                if (dogDiary.isEmpty()) {
                    Text(
                        text = "—",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    (if (showAllDiary) dogDiary else dogDiary.take(6)).forEach { entry ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    expandedId = if (expandedId == entry.id) null else entry.id
                                }
                                .padding(vertical = 7.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = entry.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = shortDate(entry.epochDay),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (entry.note.isNotBlank()) {
                                Text(
                                    text = entry.note,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = if (expandedId == entry.id) Int.MAX_VALUE else 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    if (dogDiary.size > 6) {
                        TextButton(onClick = { showAllDiary = !showAllDiary }) {
                            Text(
                                if (showAllDiary) "Less"
                                else "All ${dogDiary.size}"
                            )
                        }
                    }
                }
            }
        }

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

        // ---- puppy schedule ---------------------------------------------------------
        if (dog.ageGroup == "Puppy" && ui.content.puppySchedule.isNotEmpty()) {
            item {
                var selectedBand by remember(dog.id) { mutableStateOf(0) }
                val bands = ui.content.puppySchedule
                val band = bands[selectedBand.coerceIn(0, bands.lastIndex)]
                Column {
                    SectionTitle(title = "Puppy")
                    Spacer(Modifier.height(10.dp))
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
                                tint = MaterialTheme.colorScheme.primary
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
            // Illustrations auto-download; no button, one quiet line.
            val healthPackId = "health-media.all"
            val autoWorks by remember(context) {
                WorkManager.getInstance(context.applicationContext)
                    .getWorkInfosForUniqueWorkFlow(AutoDownloads.UNIQUE_WORK_NAME)
            }.collectAsStateWithLifecycle(initialValue = emptyList())
            val healthFinished = autoWorks.count { it.state.isFinished }
            var healthPackInstalled by remember { mutableStateOf(false) }
            androidx.compose.runtime.LaunchedEffect(healthFinished) {
                healthPackInstalled = withContext(Dispatchers.IO) { PackManager.isInstalled(context, healthPackId) }
            }
            val healthDownloading = autoWorks.any {
                it.state == WorkInfo.State.RUNNING &&
                    it.progress.getString(PackManager.KEY_PACK_ID) == healthPackId
            }
            val downloadMode = remember(healthFinished) { AutoDownloads.mode(context) }
            val downloadsPaused = remember(healthFinished) { AutoDownloads.isPaused(context) }

            var healthTopic by remember { mutableStateOf("All") }
            // Reading list: certificate templates are never articles to read.
            // Health guides stay prominent (first); other care reading follows.
            val careArticles = ui.content.readingArticles()
                .filter { article ->
                    val cat = article.category.lowercase()
                    "care" in cat || "health" in cat || "puppy" in cat
                }
                .sortedByDescending { it.category.lowercase().startsWith("health") }
                .ifEmpty { ui.content.readingArticles() }
            val topicOptions = listOf("All", "Vaccination", "Ticks & Fleas", "Deworming")
            val filteredCare = remember(careArticles, healthTopic) {
                if (healthTopic == "All") careArticles
                else careArticles.filter { it.category.contains(healthTopic, ignoreCase = true) }
            }
            var showAllGuides by remember { mutableStateOf(false) }
            Column {
                SectionTitle(title = "Guides · ${filteredCare.size}")
                if (!healthPackInstalled) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = when {
                            healthDownloading -> "Downloading"
                            downloadMode == AutoDownloadMode.OFF ->
                                "Off · Settings"
                            downloadsPaused -> "Paused"
                            downloadMode == AutoDownloadMode.WIFI_ONLY ->
                                "On Wi-Fi"
                            else -> "Downloading"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    topicOptions.forEach { label ->
                        val count = if (label == "All") careArticles.size
                        else careArticles.count { it.category.contains(label, ignoreCase = true) }
                        ChipPill(
                            text = "$label · $count",
                            selected = healthTopic == label,
                            onClick = { healthTopic = label }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (filteredCare.isEmpty()) {
                    Text(
                        text = "—",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    (if (showAllGuides) filteredCare else filteredCare.take(6)).forEach { article ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (article.premium && !com.krish.pawcoach.platform.FeatureFlags.isPremiumUnlocked(ui.user.premium)) {
                                        nav(Route.Paywall)
                                    } else {
                                        nav(Route.ArticleDetail(article.id))
                                    }
                                }
                                .padding(vertical = 9.dp)
                        ) {
                            ArticlePackImage(
                                articleId = article.id,
                                contentDescription = null,
                                thumb = true,
                                modifier = Modifier.size(56.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = article.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "${article.category}  •  ${article.minutes} min",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            LockBadge(premium = article.premium && !com.krish.pawcoach.platform.FeatureFlags.isPremiumUnlocked(ui.user.premium))
                            Spacer(Modifier.width(6.dp))
                            PawIcon(
                                name = PawIconName.ChevronRight,
                                modifier = Modifier.size(22.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (filteredCare.size > 6) {
                        TextButton(onClick = { showAllGuides = !showAllGuides }) {
                            Text(
                                if (showAllGuides) "Less"
                                else "All ${filteredCare.size}"
                            )
                        }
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
                        reminderNote = "Saved."
                    }
                } else {
                    reminderNote =
                        "Saved."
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

    Column(modifier = Modifier.fillMaxWidth()) {
        SectionTitle(title = "Wellness")
        Spacer(Modifier.height(6.dp))
        when {
            step == -1 -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (lastScore != null) {
                        ProgressRing(
                            progress = lastScore / 100f,
                            size = 76.dp,
                            stroke = 9.dp,
                            centerTop = "$lastScore",
                            centerBottom = "score"
                        )
                        Spacer(Modifier.width(16.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (lastScore == null) {
                                "5 questions"
                            } else {
                                wellnessHeadline(lastScore, dogName)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium
                        )
                        if (lastScore != null && lastDate != null) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = shortDate(lastDate),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (historyScores.size >= 2) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        historyScores.take(6).reversed().forEach { score ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    modifier = Modifier
                                        .width(14.dp)
                                        .height((12 + score / 4).dp)
                                        .background(
                                            MaterialTheme.colorScheme.primary,
                                            androidx.compose.foundation.shape.RoundedCornerShape(4.dp)
                                        )
                                )
                                Text(
                                    text = "$score",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                SecondaryButton(
                    text = "Check in",
                    modifier = Modifier.fillMaxWidth()
                ) {
                    answers = List(WellnessQuestions.size) { null }
                    resultScore = null
                    step = 0
                }
            }

            step in WellnessQuestions.indices -> {
                val prompt = WellnessQuestions[step].second
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(WellnessQuestions.size) { i ->
                        Box(
                            modifier = Modifier
                                .size(if (i == step) 10.dp else 7.dp)
                                .background(
                                    if (i <= step) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant,
                                    androidx.compose.foundation.shape.CircleShape
                                )
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = prompt,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(16.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WellnessOptions.forEachIndexed { index, label ->
                        ChipPill(
                            text = label,
                            selected = answers[step] == index,
                            onClick = {
                                answers = answers.toMutableList().also { it[step] = index }
                            }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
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
                        size = 104.dp,
                        stroke = 11.dp,
                        centerTop = "$score",
                        centerBottom = "score"
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = wellnessHeadline(score, dogName),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = wellnessAdvice(score),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Not a diagnosis. Sudden change or worry: vet.",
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
    score >= 85 -> "Thriving"
    score >= 65 -> "Doing well"
    score >= 45 -> "Watch"
    else -> "Extra care"
}

private fun wellnessAdvice(score: Int): String = when {
    score >= 85 -> "Keep routine."
    score >= 65 -> "Same routine."
    score >= 45 -> "Vet if it lingers."
    else -> "Vet soon."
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
                    reminder.done -> MaterialTheme.colorScheme.primary
                    overdue -> MaterialTheme.colorScheme.error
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
                text = dueLabel(reminder.dueEpochDay, today, reminder.done),
                style = MaterialTheme.typography.bodyMedium,
                color = if (overdue) MaterialTheme.colorScheme.error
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
    val dotColor = MaterialTheme.colorScheme.secondary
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
            drawCircle(dotColor, radius = 7f, center = point)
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
    val type = "care"
    var dueInDays by remember { mutableIntStateOf(7) }
    val dueOptions = listOf(
        0 to "Today", 1 to "Tomorrow", 3 to "In 3 days",
        7 to "In a week", 14 to "In 2 weeks", 30 to "In a month"
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reminder") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("What") },
                    placeholder = { Text("Vaccination") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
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
            ) { Text("Save") }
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
        title = { Text("Note") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    placeholder = { Text("Vet visit") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note") },
                    placeholder = {
                        Text("What happened?")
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
            ) { Text("Save") }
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
                    label = { Text("kg") },
                    placeholder = { Text("12.4") },
                    singleLine = true,
                    isError = text.isNotBlank() && !valid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = if (text.isNotBlank() && !valid) {
                        "0.1–120 kg."
                    } else {
                        "Hold, weigh, subtract."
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
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun dueLabel(dueEpochDay: Long, today: Long, done: Boolean): String {
    val diff = dueEpochDay - today
    return when {
        done -> shortDate(dueEpochDay)
        diff < -1 -> "${-diff}d overdue"
        diff == -1L -> "1d overdue"
        diff == 0L -> "today"
        diff == 1L -> "tomorrow"
        diff in 2..13 -> "in ${diff}d"
        else -> shortDate(dueEpochDay)
    }
}


private fun shortDate(epochDay: Long): String =
    LocalDate.ofEpochDay(epochDay)
        .format(DateTimeFormatter.ofPattern("d MMM"))
