package com.krish.pawcoach.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.krish.pawcoach.PawViewModel
import com.krish.pawcoach.data.Logic
import com.krish.pawcoach.data.WeightEntry
import com.krish.pawcoach.ui.Route
import com.krish.pawcoach.ui.Tab
import com.krish.pawcoach.ui.art.DogAvatar
import com.krish.pawcoach.ui.art.DogIllustration
import com.krish.pawcoach.ui.art.PawIcon
import com.krish.pawcoach.ui.art.PawIconName
import com.krish.pawcoach.ui.art.PawPrint
import com.krish.pawcoach.ui.art.StreakFlame
import com.krish.pawcoach.ui.components.AnimatedCount
import com.krish.pawcoach.ui.components.ChipPill
import com.krish.pawcoach.ui.components.EmptyState
import com.krish.pawcoach.ui.components.PawCard
import com.krish.pawcoach.ui.components.PawProgressBar
import com.krish.pawcoach.ui.components.PrimaryButton
import com.krish.pawcoach.ui.components.SecondaryButton
import com.krish.pawcoach.ui.components.SectionTitle
import com.krish.pawcoach.ui.components.StatPill
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.max
import kotlin.math.min

private val Amber = Color(0xFFF59E0B)
private val Teal = Color(0xFF1B5E5A)

/**
 * Dog tab: profile hero, lifetime stats, skill map, passport stamps,
 * certificates, weight trend and recent walks — the "look how far we've
 * come" screen that keeps owners training.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DogScreen(vm: PawViewModel, nav: (Route) -> Unit) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val dog = ui.user.activeDog()
    var showAddDog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Dog",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = dog?.let { "${it.name}'s profile, skills and passport" }
                            ?: "Your dog's profile and progress",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { nav(Route.Settings) },
                    modifier = Modifier
                        .size(48.dp)
                        .semantics { contentDescription = "Settings" }
                ) {
                    PawIcon(
                        name = PawIconName.Settings,
                        modifier = Modifier.size(26.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (dog == null) {
            item {
                EmptyState(
                    title = "No dog yet",
                    body = "Answer a few questions and PawCoach will build a " +
                        "training plan that fits your dog.",
                    actionText = "Start the quiz",
                    onAction = { nav(Route.Onboarding) }
                )
            }
            return@LazyColumn
        }

        val progress = ui.user.progressOf(dog.id)
        val programme = ui.content.programme(dog.programmeId)
        val dogWalks = ui.user.walks.filter { it.dogId == dog.id }
        val dogWeights = ui.user.weights
            .filter { it.dogId == dog.id }
            .sortedBy { it.epochDay }

        // ---- profile hero -------------------------------------------------
        item {
            PawCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DogAvatar(name = dog.name, size = 84.dp)
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = dog.name,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = listOf(dog.breed, dog.ageGroup, dog.size)
                                .filter { it.isNotBlank() }
                                .joinToString("  •  "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (programme != null) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = programme.title,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    StreakFlame(streak = progress.streak)
                }
                if (dog.goals.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        dog.goals.forEach { goal ->
                            ChipPill(text = goal, selected = true, onClick = {})
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PawIcon(
                        name = PawIconName.Star,
                        modifier = Modifier.size(22.dp),
                        tint = Amber
                    )
                    Spacer(Modifier.width(6.dp))
                    AnimatedCount(value = progress.points)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "points earned",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // ---- switch / add dog ----------------------------------------------
        item {
            Column {
                SectionTitle(title = "Your dogs")
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ui.user.dogs.forEach { each ->
                        ChipPill(
                            text = each.name,
                            selected = each.id == dog.id,
                            onClick = { vm.switchDog(each.id) }
                        )
                    }
                    ChipPill(
                        text = "+ Add dog",
                        selected = false,
                        onClick = { showAddDog = true }
                    )
                }
            }
        }

        // ---- lifetime stats --------------------------------------------------
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatPill(
                        icon = PawIconName.Flame,
                        value = "${progress.streak}",
                        label = "day streak",
                        modifier = Modifier.weight(1f)
                    )
                    StatPill(
                        icon = PawIconName.Check,
                        value = "${progress.completedLessons.size}",
                        label = "lessons done",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatPill(
                        icon = PawIconName.Walk,
                        value = "${dogWalks.size}",
                        label = "walks logged",
                        modifier = Modifier.weight(1f)
                    )
                    StatPill(
                        icon = PawIconName.Timer,
                        value = "${progress.todayMinutes} min",
                        label = "trained today",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // ---- skill map --------------------------------------------------------
        item {
            PawCard(modifier = Modifier.fillMaxWidth()) {
                SectionTitle(title = "Skill map")
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Lessons completed in each area of training.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(14.dp))
                val categories = ui.content.lessons
                    .map { it.category }
                    .filter { it.isNotBlank() }
                    .distinct()
                if (categories.isEmpty()) {
                    Text(
                        text = "Skills will appear here as lessons load.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    categories.forEachIndexed { index, category ->
                        val inCategory = ui.content.lessons.filter {
                            it.category == category
                        }
                        val done = inCategory.count {
                            it.id in progress.completedLessons
                        }
                        val fraction = if (inCategory.isEmpty()) 0f
                        else done.toFloat() / inCategory.size
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = category,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "$done/${inCategory.size}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        PawProgressBar(progress = fraction)
                        if (index < categories.lastIndex) Spacer(Modifier.height(14.dp))
                    }
                }
                Spacer(Modifier.height(16.dp))
                SecondaryButton(
                    text = "Keep training",
                    modifier = Modifier.fillMaxWidth()
                ) { nav(Route.Main(Tab.Train)) }
            }
        }

        // ---- passport stamps ---------------------------------------------------
        item {
            val earned = remember(progress, ui.content) {
                (Logic.stampsFor(progress, ui.content) + progress.stamps).sorted()
            }
            PawCard(modifier = Modifier.fillMaxWidth()) {
                SectionTitle(title = "${dog.name}'s passport")
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (earned.isEmpty()) {
                        "Finish lessons, walks and streaks to collect stamps."
                    } else {
                        "${earned.size} stamp${if (earned.size == 1) "" else "s"} collected. " +
                            "Every one is a real day of training."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (earned.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        earned.forEach { stamp -> EarnedStamp(stamp) }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Still to earn",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                MilestoneRow(
                    label = "7-day streak",
                    current = min(progress.streak, 7),
                    target = 7
                )
                MilestoneRow(
                    label = "10 lessons completed",
                    current = min(progress.completedLessons.size, 10),
                    target = 10
                )
                MilestoneRow(
                    label = "10 walks logged",
                    current = min(dogWalks.size, 10),
                    target = 10
                )
                MilestoneRow(
                    label = "500 points",
                    current = min(progress.points, 500),
                    target = 500
                )
            }
        }

        // ---- certificates -------------------------------------------------------
        item {
            val completedProgrammes = ui.content.programmes.filter { prog ->
                prog.lessonIds.isNotEmpty() &&
                    prog.lessonIds.all { it in progress.completedLessons }
            }
            PawCard(modifier = Modifier.fillMaxWidth()) {
                SectionTitle(title = "Certificates")
                Spacer(Modifier.height(10.dp))
                if (progress.examPassed) {
                    CertificateRow(
                        title = "Good Dog Exam — passed",
                        body = "Best score ${progress.examBest}%. " +
                            "${dog.name} and you earned this together."
                    )
                }
                completedProgrammes.forEach { prog ->
                    CertificateRow(
                        title = "${prog.title} — complete",
                        body = "Every lesson in the programme finished. " +
                            "Frame-worthy work."
                    )
                }
                if (!progress.examPassed && completedProgrammes.isEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DogIllustration(
                            modifier = Modifier.size(72.dp),
                            seed = dog.name.hashCode(),
                            happy = true
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Your first certificate is close",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (progress.examBest > 0) {
                                    "Best exam score so far: ${progress.examBest}%. " +
                                        "80% passes — one more try?"
                                } else {
                                    "Pass the Good Dog Exam (80%+) or finish a " +
                                        "programme to earn a certificate."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    PrimaryButton(
                        text = "Take the Good Dog Exam",
                        modifier = Modifier.fillMaxWidth(),
                        icon = PawIconName.Trophy
                    ) { nav(Route.Exam) }
                } else if (!progress.examPassed) {
                    Spacer(Modifier.height(6.dp))
                    SecondaryButton(
                        text = "Take the Good Dog Exam",
                        modifier = Modifier.fillMaxWidth()
                    ) { nav(Route.Exam) }
                }
            }
        }

        // ---- weight trend ---------------------------------------------------------
        item {
            PawCard(modifier = Modifier.fillMaxWidth()) {
                SectionTitle(
                    title = "Weight trend",
                    actionText = "Care",
                    onAction = { nav(Route.Main(Tab.Care)) }
                )
                Spacer(Modifier.height(10.dp))
                if (dogWeights.isEmpty()) {
                    Text(
                        text = "No weigh-ins yet. A monthly weight check is one of " +
                            "the simplest ways to keep ${dog.name} healthy — " +
                            "add the first one in Care.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val latest = dogWeights.last()
                    val first = dogWeights.first()
                    val change = latest.kg - first.kg
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = String.format("%.1f kg", latest.kg),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = when {
                                dogWeights.size < 2 -> "first weigh-in"
                                change > 0.05 -> String.format("+%.1f kg since %s", change, shortDate(first.epochDay))
                                change < -0.05 -> String.format("%.1f kg since %s", change, shortDate(first.epochDay))
                                else -> "steady since ${shortDate(first.epochDay)}"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (dogWeights.size >= 2) {
                        Spacer(Modifier.height(12.dp))
                        WeightChart(
                            entries = dogWeights,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp)
                        )
                    }
                }
            }
        }

        // ---- recent walks ------------------------------------------------------------
        item {
            PawCard(modifier = Modifier.fillMaxWidth()) {
                SectionTitle(
                    title = "Recent walks",
                    actionText = "Walk now",
                    onAction = { nav(Route.Walk) }
                )
                Spacer(Modifier.height(10.dp))
                if (dogWalks.isEmpty()) {
                    Text(
                        text = "No walks logged yet. Sniffy, unhurried walks are " +
                            "training too — start one from Tools whenever you're ready.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    dogWalks.sortedByDescending { it.epochDay }
                        .take(3)
                        .forEachIndexed { index, walk ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PawIcon(
                                    name = PawIconName.Walk,
                                    modifier = Modifier.size(24.dp),
                                    tint = Teal
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${formatDistance(walk.distanceMeters)}  •  " +
                                            "${walk.seconds / 60} min",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = shortDate(walk.epochDay) +
                                            if (walk.simulated) "  •  distance estimated" else "",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "+${walk.points} pts",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            if (index < 2 && index < dogWalks.lastIndex) {
                                Spacer(Modifier.height(12.dp))
                            }
                        }
                }
            }
        }
    }

    if (showAddDog) {
        AddDogDialog(
            onDismiss = { showAddDog = false },
            onAdd = { name, breed, ageGroup, size, minutes ->
                vm.addDog(name, breed, ageGroup, size, minutes)
                showAddDog = false
            }
        )
    }
}

@Composable
private fun EarnedStamp(stampId: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(92.dp)
            .semantics { contentDescription = "Earned stamp: ${prettyStamp(stampId)}" }
    ) {
        Box(contentAlignment = Alignment.Center) {
            PawPrint(modifier = Modifier.size(52.dp), color = Amber)
            PawIcon(
                name = PawIconName.Check,
                modifier = Modifier.size(20.dp),
                tint = Color.White
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = prettyStamp(stampId),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun MilestoneRow(label: String, current: Int, target: Int) {
    val done = current >= target
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PawIcon(
            name = if (done) PawIconName.Check else PawIconName.Target,
            modifier = Modifier.size(22.dp),
            tint = if (done) Teal
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (done) FontWeight.SemiBold else FontWeight.Normal
            )
            Spacer(Modifier.height(4.dp))
            PawProgressBar(
                progress = if (target == 0) 0f else current.toFloat() / target
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = "$current/$target",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CertificateRow(title: String, body: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PawIcon(
            name = PawIconName.Trophy,
            modifier = Modifier.size(32.dp),
            tint = Amber
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun WeightChart(entries: List<WeightEntry>, modifier: Modifier = Modifier) {
    val lineColor = MaterialTheme.colorScheme.primary
    val dotColor = Amber
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    Canvas(
        modifier = modifier.semantics {
            contentDescription = "Weight chart with ${entries.size} entries, " +
                "latest ${entries.lastOrNull()?.kg} kilograms"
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
        // Grid lines.
        for (i in 0..2) {
            val y = h * i / 2f
            drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1.5f)
        }
        val points = entries.mapIndexed { index, entry ->
            val x = if (entries.size == 1) w / 2f
            else w * index / (entries.size - 1).toFloat()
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
private fun AddDogDialog(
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
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = breed,
                    onValueChange = { breed = it },
                    label = { Text("Breed (or Mixed)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Age", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Puppy", "Young", "Adult", "Senior").forEach { option ->
                        ChipPill(
                            text = option,
                            selected = ageGroup == option,
                            onClick = { ageGroup = option }
                        )
                    }
                }
                Text("Size", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Small", "Medium", "Large").forEach { option ->
                        ChipPill(
                            text = option,
                            selected = size == option,
                            onClick = { size = option }
                        )
                    }
                }
                Text("Training minutes a day", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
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
                onClick = {
                    onAdd(
                        name.trim(),
                        breed.trim().ifBlank { "Mixed" },
                        ageGroup,
                        size,
                        minutes
                    )
                },
                enabled = name.isNotBlank()
            ) { Text("Add dog") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun prettyStamp(id: String): String {
    // Known stamp ids from Logic; anything else is shown generically.
    val known = mapOf(
        "first-lesson" to "First lesson",
        "exam-passed" to "Exam passed",
        "exam-perfect" to "Perfect exam"
    )
    known[id]?.let { return it }
    val countMatch = Regex("(lessons|streak|points)-(\\d+)").matchEntire(id)
    if (countMatch != null) {
        val (kind, n) = countMatch.destructured
        return when (kind) {
            "lessons" -> "$n lessons"
            "streak" -> "$n-day streak"
            else -> "$n points"
        }
    }
    if (':' in id) {
        val (kind, subject) = id.split(':', limit = 2)
        val label = when (kind) {
            "programme-complete" -> "Programme complete"
            "solver-complete" -> "Solver complete"
            else -> prettyWords(kind)
        }
        return "$label · ${prettyWords(subject)}"
    }
    return prettyWords(id).ifBlank { "Stamp" }
}

private fun prettyWords(raw: String): String =
    raw.replace('-', ' ').replace('_', ' ')
        .split(' ')
        .filter { it.isNotBlank() }
        .joinToString(" ") { word ->
            word.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        }

private fun shortDate(epochDay: Long): String =
    LocalDate.ofEpochDay(epochDay)
        .format(DateTimeFormatter.ofPattern("d MMM"))

private fun formatDistance(meters: Int): String =
    if (meters >= 1_000) String.format("%.2f km", meters / 1_000.0) else "$meters m"
