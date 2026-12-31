package com.krish.pawcoach.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.krish.pawcoach.PawViewModel
import com.krish.pawcoach.data.Exams
import com.krish.pawcoach.data.Logic
import com.krish.pawcoach.data.MediaWiring
import com.krish.pawcoach.data.WeightEntry
import com.krish.pawcoach.platform.ShareExport
import com.krish.pawcoach.ui.Route
import com.krish.pawcoach.ui.Tab
import com.krish.pawcoach.ui.art.DogAvatar
import com.krish.pawcoach.ui.art.PawIcon
import com.krish.pawcoach.ui.art.PawIconName
import com.krish.pawcoach.ui.art.PawPrint
import com.krish.pawcoach.ui.components.ArticlePackImage
import com.krish.pawcoach.ui.components.BreedPackImage
import com.krish.pawcoach.ui.components.ChipPill
import com.krish.pawcoach.ui.components.CommandPackImage
import com.krish.pawcoach.ui.components.OwnDogBreedAvatar
import com.krish.pawcoach.ui.components.ProgrammeCoverPackImage
import com.krish.pawcoach.ui.components.EmptyState
import com.krish.pawcoach.ui.components.PawProgressBar
import com.krish.pawcoach.ui.components.SecondaryButton
import com.krish.pawcoach.ui.components.SectionTitle
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.max
import kotlin.math.min


/** One Saved row; [lessonIds] feeds the programme cover lookup. */
private data class SavedRow(
    val id: String,
    val title: String,
    val kind: String,
    val route: Route?,
    val lessonIds: List<String> = emptyList()
)

/**
 * Dog tab: profile hero, lifetime counts, path, passport stamps,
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
        state = androidx.compose.foundation.lazy.rememberLazyListState(),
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
                Text(
                    text = "Dog",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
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
                    body = "7 questions.",
                    actionText = "Start",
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

        // ---- passport: identity, then numbers ------------------------------
        item {
            val latestWeight = dogWeights.lastOrNull()
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OwnDogBreedAvatar(
                        breedId = MediaWiring.breedIdForName(
                            dog.breed, ui.content.breeds
                        ),
                        dogName = dog.name,
                        breedName = dog.breed,
                        puppy = MediaWiring.breedPhotoPuppy(dog.ageGroup),
                        size = 84.dp
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = dog.name,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = listOfNotNull(
                                dog.breed.ifBlank { null },
                                dog.ageGroup.ifBlank { null },
                                dog.size.ifBlank { null },
                                latestWeight?.let { String.format("%.1f kg", it.kg) }
                            ).joinToString("  ·  "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (programme != null) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = programme.title,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    DogStat("${progress.completedLessons.size}", "lessons", Modifier.weight(1f))
                    DogStat("${dogWalks.size}", "walks", Modifier.weight(1f))
                    DogStat("${progress.streak}", "days", Modifier.weight(1f))
                }
                Spacer(Modifier.height(16.dp))
                com.krish.pawcoach.ui.components.PrimaryButton(
                    text = "Train",
                    modifier = Modifier.fillMaxWidth(),
                    icon = PawIconName.Play
                ) { nav(Route.Main(Tab.Today)) }
            }
        }

        // ---- switch / add dog ----------------------------------------------
        item {
            Column {
                if (ui.user.dogs.size > 1) {
                    SectionTitle(title = "Dogs")
                    Spacer(Modifier.height(8.dp))
                }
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

        // ---- path: course progress, tappable (replaces 21 raw category bars)
        item {
            val pathIds = buildList {
                addAll(com.krish.pawcoach.data.CurriculumPath.MAIN_PATH)
                if (dog.ageGroup == "Puppy") add(1, com.krish.pawcoach.data.CurriculumPath.PUPPY)
            }
            val courses = pathIds.mapNotNull { ui.content.programme(it) }
            val doneCourses = courses.count { c ->
                c.lessonIds.isNotEmpty() && c.lessonIds.all { it in progress.completedLessons }
            }
            Column {
                SectionTitle(title = "Path · $doneCourses/${courses.size}")
                Spacer(Modifier.height(6.dp))
                courses.forEachIndexed { index, course ->
                    val done = course.lessonIds.count { it in progress.completedLessons }
                    val complete = course.lessonIds.isNotEmpty() && done == course.lessonIds.size
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                nav(Route.ProgrammeDetail(course.id))
                            }
                            .padding(vertical = 7.dp)
                    ) {
                        if (complete) {
                            PawIcon(
                                PawIconName.Check,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Text(
                                text = "${index + 1}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium,
                                color = if (course.id == dog.programmeId) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.width(20.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        ProgrammeCoverPackImage(
                            programmeId = course.id,
                            lessonIds = course.lessonIds,
                            contentDescription = null,
                            title = course.title,
                            boostOnMissing = false,
                            modifier = Modifier.size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = com.krish.pawcoach.data.CourseGuide.programme(course.id)
                                    ?.ownerTitle?.ifBlank { null } ?: course.title,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (course.id == dog.programmeId) {
                                    FontWeight.Medium
                                } else {
                                    FontWeight.Normal
                                }
                            )
                            PawProgressBar(
                                progress = if (course.lessonIds.isEmpty()) 0f
                                else done.toFloat() / course.lessonIds.size
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "$done/${course.lessonIds.size}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // ---- saved: every favourite type, one home --------------------------
        if (progress.favourites.isNotEmpty()) {
            item {
                var showAllSaved by remember { mutableStateOf(false) }
                val saved = progress.favourites.mapNotNull { id ->
                    ui.content.programme(id)?.let {
                        SavedRow(it.id, it.title, "Course",
                            Route.ProgrammeDetail(it.id), it.lessonIds)
                    }
                        ?: ui.content.solver(id)?.let {
                            SavedRow(it.id, it.title, "Solver",
                                Route.SolverDetail(it.id))
                        }
                        ?: ui.content.article(id)?.let {
                            SavedRow(it.id, it.title, "Article",
                                Route.ArticleDetail(it.id))
                        }
                        ?: ui.content.breed(id)?.let {
                            SavedRow(it.id, it.name, "Breed",
                                Route.BreedDetail(it.id))
                        }
                        ?: ui.content.commands.firstOrNull { it.id == id }
                            ?.let { SavedRow(it.id, it.name, "Command", null) }
                }
                if (saved.isNotEmpty()) {
                    Column {
                        SectionTitle(title = "Saved · ${saved.size}")
                        Spacer(Modifier.height(4.dp))
                        (if (showAllSaved) saved else saved.take(6)).forEach { row ->
                            val title = row.title
                            val route = row.route
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (route != null) {
                                            Modifier.clickable { nav(route) }
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .padding(vertical = 7.dp)
                            ) {
                                // Cover/thumb where published media
                                // exists; heart otherwise.
                                when {
                                    row.kind == "Course" &&
                                        (MediaWiring.programmeCoverLessonId(
                                            row.id, row.lessonIds
                                        ) != null ||
                                            MediaWiring
                                                .hasPublishedWoofzProgrammeCover(
                                                    row.id
                                                )) -> ProgrammeCoverPackImage(
                                        programmeId = row.id,
                                        lessonIds = row.lessonIds,
                                        contentDescription = null,
                                        title = title,
                                        boostOnMissing = false,
                                        modifier = Modifier.size(40.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                    row.kind == "Article" &&
                                        MediaWiring.hasPublishedArticleMedia(
                                            row.id
                                        ) -> ArticlePackImage(
                                        articleId = row.id,
                                        contentDescription = null,
                                        thumb = true,
                                        title = title,
                                        boostOnMissing = false,
                                        modifier = Modifier.size(40.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                    row.kind == "Breed" -> BreedPackImage(
                                        breedId = row.id,
                                        breedName = title,
                                        boostOnMissing = false,
                                        contentDescription = null,
                                        modifier = Modifier.size(40.dp)
                                            .clip(RoundedCornerShape(10.dp)),
                                        fallback = {
                                            DogAvatar(name = title, size = 40.dp)
                                        }
                                    )
                                    row.kind == "Command" &&
                                        MediaWiring.hasPublishedCommandMedia(
                                            row.id
                                        ) -> CommandPackImage(
                                        commandId = row.id,
                                        icon = true,
                                        contentDescription = null,
                                        title = title,
                                        boostOnMissing = false,
                                        modifier = Modifier.size(40.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                    else -> PawIcon(
                                        PawIconName.Heart,
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        if (saved.size > 6) {
                            TextButton(onClick = { showAllSaved = !showAllSaved }) {
                                Text(if (showAllSaved) "Less" else "All ${saved.size}")
                            }
                        }
                    }
                }
            }
        }

        // ---- passport stamps ---------------------------------------------------
        item {
            val context = LocalContext.current
            val earned = remember(progress, ui.content) {
                // Points stamps are not shown: counts, not currency.
                (Logic.stampsFor(progress, ui.content) + progress.stamps)
                    .filterNot { it.startsWith("points-") }.sorted()
            }
            Column {
                SectionTitle(title = "Stamps · ${earned.size}")
                if (earned.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        earned.forEach { stamp -> EarnedStamp(stamp) }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Next",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(4.dp))
                MilestoneRow("7-day streak", min(progress.streak, 7), 7)
                MilestoneRow("10 lessons", min(progress.completedLessons.size, 10), 10)
                MilestoneRow("10 walks", min(dogWalks.size, 10), 10)
                if (earned.isNotEmpty()) {
                    TextButton(onClick = {
                        ShareExport.sharePassport(
                            context, dog, progress, earned.map { prettyStamp(it) }
                        )
                    }) { Text("Share") }
                }
            }
        }

        // ---- certificates -------------------------------------------------------
        // P0-5: certificates only where Woofz had one (28 programmes),
        // earned by completing that programme. A short-quiz pass and
        // finishing any other programme are achievements, not certificates.
        item {
            val certificated = ui.content.programmes.filter { prog ->
                Exams.certificateEarned(prog, progress.completedLessons)
            }
            val completedOther = ui.content.programmes.count { prog ->
                prog.lessonIds.isNotEmpty() &&
                    prog.lessonIds.all { it in progress.completedLessons } &&
                    !Exams.hasSourceCertificate(prog)
            }
            // Nearest unearned certificate, by lessons done (real count).
            val nextCert = ui.content.programmes
                .filter { prog ->
                    Exams.hasSourceCertificate(prog) && prog.lessonIds.isNotEmpty() &&
                        !Exams.certificateEarned(prog, progress.completedLessons)
                }
                .maxByOrNull { prog ->
                    prog.lessonIds.count { it in progress.completedLessons }
                        .toFloat() / prog.lessonIds.size
                }
            Column {
                SectionTitle(title = "Certificates · ${certificated.size}")
                Spacer(Modifier.height(8.dp))
                certificated.forEach { prog ->
                    CertificateRow(
                        title = Exams.certificateTitle(prog) ?: prog.title,
                        body = "Finished"
                    )
                }
                if (nextCert != null) {
                    val done = nextCert.lessonIds.count { it in progress.completedLessons }
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = Exams.certificateTitle(nextCert) ?: nextCert.title,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "$done/${nextCert.lessonIds.size}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(5.dp))
                    PawProgressBar(progress = done.toFloat() / nextCert.lessonIds.size)
                }
                TextButton(onClick = { nav(Route.Exam()) }) {
                    Text(
                        if (progress.examPassed) "Quizzes · passed" else "Quizzes"
                    )
                }
            }
        }

        // ---- weight + walks: one line each; charts live in Care / Walk ----
        item {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { nav(Route.Main(Tab.Care)) }
                        .padding(vertical = 8.dp)
                ) {
                    Text(
                        text = "Weight",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = dogWeights.lastOrNull()
                            ?.let { String.format("%.1f kg · %s", it.kg, shortDate(it.epochDay)) }
                            ?: "—",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(6.dp))
                    PawIcon(
                        PawIconName.ChevronRight,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { nav(Route.Walk) }
                        .padding(vertical = 8.dp)
                ) {
                    Text(
                        text = "Walks · ${dogWalks.size}",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = if (dogWalks.isEmpty()) {
                            "—"
                        } else {
                            formatDistance(dogWalks.sumOf { it.distanceMeters })
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(6.dp))
                    PawIcon(
                        PawIconName.ChevronRight,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
private fun DogStat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Medium)
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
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
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(52.dp)
                .border(
                    2.dp, MaterialTheme.colorScheme.primary,
                    androidx.compose.foundation.shape.CircleShape
                )
        ) {
            PawIcon(
                name = PawIconName.Check,
                modifier = Modifier.size(22.dp),
                tint = MaterialTheme.colorScheme.primary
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
            tint = if (done) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (done) FontWeight.Medium else FontWeight.Normal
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
            tint = MaterialTheme.colorScheme.secondary
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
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
    val dotColor = MaterialTheme.colorScheme.secondary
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
                    label = { Text("Breed") },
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
                Text("Min a day", style = MaterialTheme.typography.titleSmall)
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
    val countMatch = Regex("(lessons|streak)-(\\d+)").matchEntire(id)
    if (countMatch != null) {
        val (kind, n) = countMatch.destructured
        return when (kind) {
            "lessons" -> "$n lessons"
            else -> "$n-day streak"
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
