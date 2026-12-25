package com.krish.pawcoach.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.krish.pawcoach.PawViewModel
import com.krish.pawcoach.data.Logic
import com.krish.pawcoach.ui.Route
import com.krish.pawcoach.ui.Tab
import com.krish.pawcoach.ui.art.DogAvatar
import com.krish.pawcoach.ui.art.DogIllustration
import com.krish.pawcoach.ui.art.PawIcon
import com.krish.pawcoach.ui.art.PawIconName
import com.krish.pawcoach.ui.art.StreakFlame
import com.krish.pawcoach.ui.components.AnimatedCount
import com.krish.pawcoach.ui.components.ChipPill
import com.krish.pawcoach.ui.components.EmptyState
import com.krish.pawcoach.ui.components.LockBadge
import com.krish.pawcoach.ui.components.PawCard
import com.krish.pawcoach.ui.components.PrimaryButton
import com.krish.pawcoach.ui.components.ProgressRing
import com.krish.pawcoach.ui.components.SectionTitle
import com.krish.pawcoach.ui.components.StatPill
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
fun TodayScreen(vm: PawViewModel, nav: (Route) -> Unit) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    var showAddDog by remember { mutableStateOf(false) }

    if (!ui.loaded) {
        LoadingState()
        return
    }

    val dog = ui.user.activeDog()
    if (dog == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .padding(20.dp),
            verticalArrangement = Arrangement.Center
        ) {
            DogIllustration(modifier = Modifier.size(160.dp), seed = 1, happy = true)
            Spacer(Modifier.height(20.dp))
            EmptyState(
                title = "Let's meet your dog",
                body = "A one-minute quiz builds a personal daily plan — or explore first with demo dog Milo.",
                actionText = "Start the quiz",
                onAction = { nav(Route.Onboarding) }
            )
            Spacer(Modifier.height(12.dp))
            TextButton(
                onClick = {
                    vm.useDemo()
                    nav(Route.Main(Tab.Today))
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Explore with Milo")
            }
        }
        return
    }

    val progress = ui.user.progressOf(dog.id)
    val today = Logic.todayEpochDay()
    val goal = Logic.dailyGoalMinutes(dog).coerceAtLeast(1)
    val todayMinutes = if (progress.todayEpochDay == today) progress.todayMinutes else 0
    val goalProgress = (todayMinutes.toFloat() / goal.toFloat()).coerceIn(0f, 1f)
    val nextLesson = Logic.nextLesson(ui.content, dog, progress)
    val nextProgramme = nextLesson?.let { ui.content.programme(it.programmeId) }
        ?: ui.content.programme(dog.programmeId)
    val insight = Logic.insightForDay(ui.content, today, dog.name)
        .ifBlank { "Short, successful sessions build ${dog.name}'s focus fastest. End on a win." }
    val dueReminders = ui.user.reminders
        .filter { !it.done && it.dueEpochDay <= today + 1 && (it.dogId == dog.id || it.dogId.isBlank()) }
        .sortedBy { it.dueEpochDay }
    val walksForDog = ui.user.walks.count { it.dogId == dog.id }

    val hour = LocalTime.now().hour
    val greeting = when {
        hour < 12 -> "Good morning"
        hour < 18 -> "Good afternoon"
        else -> "Good evening"
    }
    val dateLabel = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE d MMMM"))

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item(key = "header") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$greeting  •  $dateLabel",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${dog.name}'s day",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = listOf(dog.breed, dog.ageGroup).filter { it.isNotBlank() }.joinToString("  •  "),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DogAvatar(name = dog.name, size = 64.dp)
            }
        }

        item(key = "dog-switcher") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(ui.user.dogs, key = { it.id }) { eachDog ->
                    ChipPill(
                        text = eachDog.name,
                        selected = eachDog.id == dog.id,
                        onClick = {
                            if (eachDog.id != dog.id) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                vm.switchDog(eachDog.id)
                            }
                        }
                    )
                }
                item(key = "add-dog") {
                    ChipPill(
                        text = "+ Add dog",
                        selected = false,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showAddDog = true
                        }
                    )
                }
            }
        }

        item(key = "goal") {
            PawCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProgressRing(
                        progress = goalProgress,
                        size = 118.dp,
                        stroke = 12.dp,
                        centerTop = "$todayMinutes/$goal",
                        centerBottom = "min today"
                    )
                    Spacer(Modifier.size(18.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        StreakFlame(streak = progress.streak)
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            AnimatedCount(value = progress.points)
                            Spacer(Modifier.size(6.dp))
                            Text(
                                text = "points",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = when {
                                goalProgress >= 1f -> "Daily goal smashed. ${dog.name} earned a proper rest."
                                todayMinutes > 0 -> "Lovely start — ${goal - todayMinutes} more minutes hits today's goal."
                                progress.streak > 0 -> "Keep the ${progress.streak}-day streak alive with one short session."
                                else -> "One short session starts the streak. You've got this."
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item(key = "next-session-title") {
            SectionTitle(
                title = "Next session",
                actionText = "All training",
                onAction = { nav(Route.Main(Tab.Train)) }
            )
        }

        item(key = "next-session") {
            if (nextLesson == null) {
                EmptyState(
                    title = "Programme complete",
                    body = "${dog.name} has finished every session in this plan. Explore a new programme, a solver, or take the trainer exam.",
                    actionText = "Explore training",
                    onAction = { nav(Route.Main(Tab.Train)) }
                )
            } else {
                val locked = nextLesson.premium && !com.krish.pawcoach.platform.FeatureFlags.isPremiumUnlocked(ui.user.premium)
                val tint = parseColour(nextProgramme?.colour, MaterialTheme.colorScheme.primary)
                PawCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (locked) nav(Route.Paywall) else nav(Route.Session(nextLesson.id))
                    }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(tint.copy(alpha = 0.16f))
                            .padding(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            DogIllustration(
                                modifier = Modifier
                                    .size(96.dp)
                                    .alpha(if (locked) 0.55f else 1f),
                                seed = nextLesson.id.hashCode(),
                                happy = true
                            )
                            Spacer(Modifier.size(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    MetaPill(nextProgramme?.title ?: nextLesson.category)
                                    Spacer(Modifier.size(8.dp))
                                    LockBadge(nextLesson.premium)
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = nextLesson.title,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Day ${nextLesson.day}  •  ${nextLesson.minutes} min  •  +${nextLesson.points} points",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    nextLesson.steps.firstOrNull()?.let { firstStep ->
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = firstStep.instruction,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.alpha(if (locked) 0.55f else 1f)
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    PrimaryButton(
                        text = if (locked) "Unlock this session" else "Start session",
                        modifier = Modifier.fillMaxWidth(),
                        icon = if (locked) PawIconName.Lock else PawIconName.Play
                    ) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (locked) nav(Route.Paywall) else nav(Route.Session(nextLesson.id))
                    }
                }
            }
        }

        item(key = "insight") {
            PawCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.Top) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        PawIcon(
                            PawIconName.Sparkle,
                            modifier = Modifier.size(24.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    Spacer(Modifier.size(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Today's insight",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            insight,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item(key = "walk-shortcut") {
            PawCard(modifier = Modifier.fillMaxWidth(), onClick = { nav(Route.Walk) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        PawIcon(
                            PawIconName.Walk,
                            modifier = Modifier.size(28.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Spacer(Modifier.size(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Walk with ${dog.name}",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            if (walksForDog == 0) {
                                "Track time, distance, pee and poo — and earn points."
                            } else {
                                "$walksForDog walk${if (walksForDog == 1) "" else "s"} logged. Ready for the next one?"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    PawIcon(PawIconName.ChevronRight, modifier = Modifier.size(24.dp))
                }
            }
        }

        item(key = "reminders-title") {
            SectionTitle(
                title = "Care reminders",
                actionText = "Open Care",
                onAction = { nav(Route.Main(Tab.Care)) }
            )
        }

        item(key = "reminders") {
            if (dueReminders.isEmpty()) {
                PawCard(modifier = Modifier.fillMaxWidth(), onClick = { nav(Route.Main(Tab.Care)) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PawIcon(
                            PawIconName.Check,
                            modifier = Modifier.size(28.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.size(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "All clear",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Nothing due today or tomorrow. Add vet, grooming and training reminders in Care.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        PawIcon(PawIconName.ChevronRight, modifier = Modifier.size(24.dp))
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    dueReminders.take(3).forEach { reminder ->
                        PawCard(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { nav(Route.Main(Tab.Care)) }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (reminder.dueEpochDay < today) {
                                                MaterialTheme.colorScheme.errorContainer
                                            } else {
                                                MaterialTheme.colorScheme.secondaryContainer
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    PawIcon(
                                        PawIconName.Bell,
                                        modifier = Modifier.size(24.dp),
                                        tint = if (reminder.dueEpochDay < today) {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        }
                                    )
                                }
                                Spacer(Modifier.size(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        reminder.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = when {
                                            reminder.dueEpochDay < today -> "Overdue — tap to open Care"
                                            reminder.dueEpochDay == today -> "Due today"
                                            else -> "Due tomorrow"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                PawIcon(PawIconName.ChevronRight, modifier = Modifier.size(24.dp))
                            }
                        }
                    }
                    if (dueReminders.size > 3) {
                        Text(
                            text = "+${dueReminders.size - 3} more in Care",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        item(key = "quick-tools-title") {
            SectionTitle(title = "Quick tools")
        }

        item(key = "quick-tools") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    QuickTool(
                        icon = PawIconName.Clicker,
                        label = "Clicker",
                        modifier = Modifier.weight(1f),
                        onClick = { nav(Route.Main(Tab.Tools)) }
                    )
                    QuickTool(
                        icon = PawIconName.Whistle,
                        label = "Whistle",
                        modifier = Modifier.weight(1f),
                        onClick = { nav(Route.Main(Tab.Tools)) }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    QuickTool(
                        icon = PawIconName.Trophy,
                        label = "Exam",
                        modifier = Modifier.weight(1f),
                        onClick = { nav(Route.Exam) }
                    )
                    QuickTool(
                        icon = PawIconName.Book,
                        label = "Learn",
                        modifier = Modifier.weight(1f),
                        onClick = { nav(Route.Main(Tab.Train)) }
                    )
                }
            }
        }

        item(key = "stats") {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatPill(
                    icon = PawIconName.Check,
                    value = "${progress.completedLessons.size}",
                    label = "Sessions done",
                    modifier = Modifier.weight(1f)
                )
                StatPill(
                    icon = PawIconName.Walk,
                    value = "$walksForDog",
                    label = "Walks",
                    modifier = Modifier.weight(1f)
                )
                StatPill(
                    icon = PawIconName.Trophy,
                    value = if (progress.examBest > 0) "${progress.examBest}%" else "—",
                    label = "Exam best",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showAddDog) {
        AddDogDialog(
            breedSuggestions = ui.content.breeds.map { it.name },
            onDismiss = { showAddDog = false },
            onAdd = { name, breed, ageGroup, size, minutes ->
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                vm.addDog(name, breed, ageGroup, size, minutes)
                showAddDog = false
            }
        )
    }
}

@Composable
private fun QuickTool(
    icon: PawIconName,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    PawCard(
        modifier = modifier.semantics { contentDescription = label },
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                PawIcon(icon, modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Spacer(Modifier.height(8.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun AddDogDialog(
    breedSuggestions: List<String>,
    onDismiss: () -> Unit,
    onAdd: (name: String, breed: String, ageGroup: String, size: String, minutes: Int) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var breed by remember { mutableStateOf("") }
    var ageGroup by remember { mutableStateOf("Adult") }
    var size by remember { mutableStateOf("Medium") }
    var minutes by remember { mutableIntStateOf(10) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a dog") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    "Each dog gets their own plan, streak and progress.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 24) name = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Name") },
                    placeholder = { Text("e.g. Bella") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next
                    )
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = breed,
                    onValueChange = { if (it.length <= 40) breed = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Breed or mix") },
                    placeholder = { Text("e.g. Mixed breed") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done
                    )
                )
                if (breedSuggestions.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(breedSuggestions, key = { it }) { suggestion ->
                            ChipPill(
                                text = suggestion,
                                selected = breed == suggestion,
                                onClick = { breed = suggestion }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                Text("Age", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("Puppy", "Young", "Adult", "Senior"), key = { it }) { option ->
                        ChipPill(text = option, selected = ageGroup == option, onClick = { ageGroup = option })
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text("Size", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Small", "Medium", "Large").forEach { option ->
                        ChipPill(text = option, selected = size == option, onClick = { size = option })
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text("Minutes a day", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 10, 20, 30).forEach { option ->
                        ChipPill(
                            text = "$option min",
                            selected = minutes == option,
                            onClick = { minutes = option }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onAdd(name.trim(), breed.trim(), ageGroup, size, minutes) },
                enabled = name.isNotBlank() && breed.isNotBlank()
            ) {
                Text("Add dog")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun LoadingState() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        DogIllustration(modifier = Modifier.size(150.dp), seed = 1, happy = true)
        Spacer(Modifier.height(20.dp))
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text(
            "Fetching your plan…",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MetaPill(text: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

private fun parseColour(hex: String?, fallback: Color): Color {
    if (hex.isNullOrBlank()) return fallback
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (e: IllegalArgumentException) {
        fallback
    }
}

