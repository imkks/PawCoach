package com.krish.pawcoach.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.krish.pawcoach.PawViewModel
import com.krish.pawcoach.data.ContentPack
import com.krish.pawcoach.data.CourseGuide
import com.krish.pawcoach.data.CurriculumPath
import com.krish.pawcoach.data.Logic
import com.krish.pawcoach.data.MediaWiring
import com.krish.pawcoach.ui.Route
import com.krish.pawcoach.ui.Tab
import com.krish.pawcoach.ui.art.ArtContext
import com.krish.pawcoach.ui.art.DogMood
import com.krish.pawcoach.ui.art.PawIcon
import com.krish.pawcoach.ui.art.PawIconName
import com.krish.pawcoach.ui.art.StreakFlame
import com.krish.pawcoach.ui.components.EmptyState
import com.krish.pawcoach.ui.components.LessonOrProgrammeCoverPackImage
import com.krish.pawcoach.ui.components.OwnDogBreedAvatar
import com.krish.pawcoach.ui.components.ScenePackImage
import com.krish.pawcoach.ui.components.SolverPackImage
import com.krish.pawcoach.ui.components.PrimaryButton
import com.krish.pawcoach.ui.theme.LocalPawTokens
import java.time.LocalDate
import java.time.format.DateTimeFormatter

// Accent roles from the theme, never hardcoded: fixed Berry on a dark
// surface was 2.4:1 and fixed BerrySoft under dark ink ~1:1 (hero).
// heroAccent on paper/surface and ink/onHeroSurface on heroSurface
// are >=4.5:1 in every theme/mode (see PawTokens hero tokens).
private val Berry: Color
    @androidx.compose.runtime.Composable
    get() = com.krish.pawcoach.ui.theme.LocalPawTokens.current.heroAccent
private val BerrySoft: Color
    @androidx.compose.runtime.Composable
    get() = com.krish.pawcoach.ui.theme.LocalPawTokens.current.heroSurface
/** Text/icon on [Berry] / [BerrySoft]: white on dark accent is ~3:1. */
private val OnBerry: Color
    @androidx.compose.runtime.Composable
    get() = com.krish.pawcoach.ui.theme.LocalPawTokens.current.onSignal

/**
 * Today as a trainer's field notebook page, not a feed:
 * dog + date, one next session, the week on a lead line, one urgent row,
 * then care / walk / tip as single rows. Long copy (outcome, source
 * description, foundation reason, tip) is one tap deeper, never deleted.
 * Lesson notes stay visible: some carry safety context.
 */
@Composable
fun TodayScreen(vm: PawViewModel, nav: (Route) -> Unit) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    var urgentOpen by remember { mutableStateOf(false) }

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
            ScenePackImage(
                sceneKey = "today_hero_golden",
                modifier = Modifier.size(144.dp),
                seed = 1, mood = DogMood.Joyful, context = ArtContext.Profile
            )
            Spacer(Modifier.height(16.dp))
            EmptyState(
                title = "Meet your dog",
                body = "7 questions.",
                actionText = "Start quiz",
                onAction = { nav(Route.Onboarding) }
            )
        }
        return
    }

    val progress = ui.user.progressOf(dog.id)
    val today = Logic.todayEpochDay()
    val goal = Logic.dailyGoalMinutes(dog).coerceAtLeast(1)
    val todayMinutes = if (progress.todayEpochDay == today) progress.todayMinutes else 0
    val nextLesson = Logic.nextLesson(ui.content, dog, progress)
    val nextProgramme = nextLesson?.let { ui.content.programme(it.programmeId) }
        ?: ui.content.programme(dog.programmeId)
    val dueReminders = ui.user.reminders
        .filter { !it.done && it.dueEpochDay <= today + 1 && (it.dogId == dog.id || it.dogId.isBlank()) }
        .sortedBy { it.dueEpochDay }
    val urgentEntries = remember(ui.content) { urgentEntries(ui.content) }
    val dateLabel = LocalDate.now().format(DateTimeFormatter.ofPattern("EEE d MMM"))

    LazyColumn(
        state = androidx.compose.foundation.lazy.rememberLazyListState(),
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "header") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OwnDogBreedAvatar(
                    breedId = MediaWiring.breedIdForName(dog.breed, ui.content.breeds),
                    dogName = dog.name,
                    breedName = dog.breed,
                    puppy = MediaWiring.breedPhotoPuppy(dog.ageGroup),
                    size = 44.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = dog.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = dateLabel,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                StreakFlame(streak = progress.streak)
            }
        }

        // No download status here (P2-6): it just arrives; Settings
        // owns status. (Also removes the phantom spacedBy slot, P2-2.)

        if (ui.user.dogs.size > 1) {
            item(key = "dog-switcher") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    items(ui.user.dogs, key = { it.id }) { eachDog ->
                        val selected = eachDog.id == dog.id
                        Column(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clickable(role = Role.Tab) {
                                    if (!selected) {
                                        haptics.performHapticFeedback(
                                            HapticFeedbackType.TextHandleMove
                                        )
                                        vm.switchDog(eachDog.id)
                                    }
                                }
                                .padding(top = 6.dp)
                                .semantics {
                                    contentDescription =
                                        if (selected) "${eachDog.name}, selected" else eachDog.name
                                }
                        ) {
                            OwnDogBreedAvatar(
                                breedId = MediaWiring.breedIdForName(
                                    eachDog.breed, ui.content.breeds
                                ),
                                dogName = eachDog.name,
                                breedName = eachDog.breed,
                                puppy = MediaWiring.breedPhotoPuppy(eachDog.ageGroup),
                                size = 28.dp,
                                boostOnMissing = false
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = eachDog.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (selected) FontWeight.Medium
                                else FontWeight.Normal,
                                color = if (selected) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .width(24.dp)
                                    .height(2.dp)
                                    .background(if (selected) Berry else Color.Transparent)
                            )
                        }
                    }
                }
            }
        }

        // The one next session.
        item(key = "next-session") {
            if (nextLesson == null) {
                EmptyState(
                    title = if (CurriculumPath.isPathCourse(dog.programmeId)) {
                        "Path complete"
                    } else "Course complete",
                    body = "Revisit in Train.",
                    actionText = "Open Train",
                    onAction = { nav(Route.Main(Tab.Train)) }
                )
            } else {
                NextSessionHero(
                    courseTitle = nextProgramme?.let {
                        plainProgrammeTitle(it.id, cleanProgrammeTitle(it.title))
                    } ?: nextLesson.category,
                    lessonTitle = plainLessonTitle(nextLesson.id, nextLesson.title),
                    minutes = nextLesson.minutes,
                    steps = nextLesson.steps.size,
                    day = nextLesson.day,
                    lessonId = nextLesson.id,
                    programmeId = nextLesson.programmeId,
                    lessonIds = nextProgramme?.lessonIds ?: emptyList(),
                    note = CourseGuide.lesson(nextLesson.id)?.note
                        ?.takeIf { it.isNotBlank() },
                    onStart = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        nav(Route.Session(nextLesson.id))
                    },
                    onOpenCourse = nextProgramme?.let { programme ->
                        { nav(Route.ProgrammeDetail(programme.id)) }
                    }
                )
            }
        }

        item(key = "week") {
            WeekLeadLine(
                today = today,
                lastActive = progress.lastActiveEpochDay,
                streak = progress.streak,
                todayMinutes = todayMinutes,
                goal = goal
            )
        }

        // Urgent door: one row; tap opens the six doors in place.
        item(key = "urgent") {
            Column {
                CompactRow(
                    icon = PawIconName.Target,
                    iconTint = Berry,
                    title = "Problem?",
                    meta = null,
                    trailing = if (urgentOpen) PawIconName.Close else PawIconName.ChevronRight,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        urgentOpen = !urgentOpen
                    }
                )
                if (urgentOpen) {
                    Spacer(Modifier.height(10.dp))
                    urgentEntries.chunked(3).forEach { rowEntries ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            rowEntries.forEach { entry ->
                                UrgentCell(
                                    entry = entry,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        haptics.performHapticFeedback(
                                            HapticFeedbackType.TextHandleMove
                                        )
                                        nav(entry.route)
                                    }
                                )
                            }
                            repeat(3 - rowEntries.size) { Spacer(Modifier.weight(1f)) }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                }
            }
        }

        // Gate the item, not just its content (P2-2): an empty item
        // still consumes a spacedBy slot and shifts the rhythm.
        if (dueReminders.isNotEmpty()) {
            item(key = "rows") {
                Column {
                    val firstDue = dueReminders.first()
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    CompactRow(
                        icon = PawIconName.Bell,
                        iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                        title = firstDue.title,
                        meta = when {
                            firstDue.dueEpochDay < today -> "Overdue" +
                                if (dueReminders.size > 1) {
                                    " · +${dueReminders.size - 1}"
                                } else {
                                    ""
                                }
                            firstDue.dueEpochDay == today -> "Due today" +
                                if (dueReminders.size > 1) {
                                    " · +${dueReminders.size - 1}"
                                } else {
                                    ""
                                }
                            else -> "Due tomorrow" +
                                if (dueReminders.size > 1) {
                                    " · +${dueReminders.size - 1}"
                                } else {
                                    ""
                                }
                        },
                        trailing = PawIconName.ChevronRight,
                        onClick = { nav(Route.Main(Tab.Care)) }
                    )
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun NextSessionHero(
    courseTitle: String,
    lessonTitle: String,
    minutes: Int,
    steps: Int,
    day: Int,
    lessonId: String,
    programmeId: String,
    lessonIds: List<String> = emptyList(),
    note: String?,
    onStart: () -> Unit,
    onOpenCourse: (() -> Unit)?
) {
    val tokens = LocalPawTokens.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = tokens.deepSurface,
        contentColor = tokens.onDeepSurface
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    // 48dp hit area, visual size unchanged: the course
                    // link is a primary path, one hand, leash in other.
                    Box(
                        modifier = if (onOpenCourse != null) {
                            Modifier
                                .widthIn(min = 48.dp)
                                .heightIn(min = 48.dp)
                                .clickable(role = Role.Button, onClick = onOpenCourse)
                                .semantics {
                                    contentDescription = "Open course: $courseTitle"
                                }
                        } else Modifier.heightIn(min = 48.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = courseTitle,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = tokens.onDeepSurface.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = lessonTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Medium,
                        color = tokens.onDeepSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = listOfNotNull(
                            "Day $day · $minutes min",
                            if (steps > 0) "$steps steps" else null
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Normal,
                        color = tokens.onDeepSurface.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(16.dp))
                // The lesson's own cover (GoDog) or its programme
                // cover (Woofz) when the pack has landed; a
                // mood/motif-matched illustration until then. Never a
                // generic happy dog standing in for this lesson.
                LessonOrProgrammeCoverPackImage(
                    lessonId = lessonId,
                    programmeId = programmeId,
                    lessonIds = lessonIds,
                    contentDescription = lessonTitle,
                    title = lessonTitle,
                    modifier = Modifier
                        .size(112.dp)
                        .clip(RoundedCornerShape(16.dp))
                )
            }
            // Lesson notes can carry safety context: always visible.
            if (!note.isNullOrBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Normal,
                    color = tokens.onDeepSurface.copy(alpha = 0.82f)
                )
            }
            Spacer(Modifier.height(16.dp))
            PrimaryButton(
                text = "Start",
                modifier = Modifier.fillMaxWidth(),
                icon = PawIconName.Play,
                onDeep = true,
                onClick = onStart
            )
        }
    }
}

/** The week at a glance: checked days, today ringed, goal as a count. */
@Composable
private fun WeekLeadLine(
    today: Long,
    lastActive: Long,
    streak: Int,
    todayMinutes: Int,
    goal: Int
) {
    val active = (0..6).map { i ->
        val date = today - (6 - i)
        streak > 0 && date <= lastActive && date > lastActive - streak
    }
    Column(
        modifier = Modifier.semantics {
            contentDescription = "$todayMinutes of $goal minutes today" +
                if (streak > 0) ", $streak day streak" else ""
        }
    ) {
        Text(
            text = "$todayMinutes of $goal min",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            active.forEachIndexed { index, isActive ->
                val date = LocalDate.ofEpochDay(today - (6 - index))
                val isToday = index == 6
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .then(
                                when {
                                    isActive -> Modifier.background(Berry)
                                    isToday -> Modifier.border(2.dp, Berry, CircleShape)
                                    else -> Modifier.border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant,
                                        CircleShape
                                    )
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            isActive -> PawIcon(
                                PawIconName.Check,
                                modifier = Modifier.size(16.dp),
                                tint = OnBerry
                            )
                            isToday -> Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Berry)
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = date.dayOfWeek.name.take(1),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (isToday) FontWeight.Medium else FontWeight.Normal,
                        color = if (isToday) Berry
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactRow(
    icon: PawIconName,
    iconTint: Color,
    title: String,
    meta: String?,
    metaMaxLines: Int = 1,
    trailing: PawIconName,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp)
    ) {
        PawIcon(icon, modifier = Modifier.size(22.dp), tint = iconTint)
        Spacer(Modifier.width(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = if (meta.isNullOrBlank()) Modifier.weight(1f) else Modifier
        )
        if (!meta.isNullOrBlank()) {
            Spacer(Modifier.width(10.dp))
            Text(
                text = meta,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = metaMaxLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        PawIcon(
            trailing,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// ---------------------------------------------------------------------------
// Urgent solver door. Solver ids in the pack are wz-solver-<uuid>, so entries
// resolve by title keywords at runtime — if a biting/toilet/jumping solver is
// added to the pack later it is picked up automatically, whatever its id.
// Fallbacks are the nearest real guided lesson/programme, then Search.
// The resolved title (hint) is the cell's spoken label; the cell itself
// shows only the owner's word for the problem.
// ---------------------------------------------------------------------------

private data class UrgentEntry(
    val label: String,
    val hint: String,
    val icon: PawIconName,
    val route: Route,
    /** Cover lesson/programme for the cell thumb, when published. */
    val coverLessonId: String? = null,
    val coverProgrammeId: String? = null,
    /** Solver behind this door, for its solver-media.all art. */
    val solverId: String? = null
)

private data class UrgentResolved(
    val route: Route,
    val hint: String,
    val coverLessonId: String? = null,
    val coverProgrammeId: String? = null,
    val solverId: String? = null
)

private fun urgentEntries(content: ContentPack): List<UrgentEntry> {
    fun solverResolved(solver: com.krish.pawcoach.data.Solver): UrgentResolved {
        // Thumb = the solver's own art (solver-media.all, upload
        // pending: Canvas solver dog until it lands); the linked
        // lesson cover stays as the non-solver-door fallback below.
        val linked = solver.protocol.firstNotNullOfOrNull {
            content.lesson(it.lessonId)
        }
        return UrgentResolved(
            Route.SolverDetail(solver.id),
            solver.title.replace("\n", " "),
            linked?.id,
            linked?.programmeId,
            solverId = solver.id
        )
    }

    fun solverById(id: String): UrgentResolved? =
        content.solver(id)?.let { solverResolved(it) }

    fun solverRoute(vararg titleKeywords: String): UrgentResolved? {
        for (keyword in titleKeywords) {
            val solver = content.solvers.firstOrNull {
                it.title.lowercase().contains(keyword)
            }
            if (solver != null) return solverResolved(solver)
        }
        return null
    }

    fun lessonRoute(lessonId: String): UrgentResolved? =
        content.lesson(lessonId)?.let {
            UrgentResolved(
                Route.Session(it.id), "Guided lesson: ${it.title}",
                it.id, it.programmeId
            )
        }

    fun programmeRoute(programmeId: String): UrgentResolved? =
        content.programme(programmeId)?.let {
            UrgentResolved(
                Route.ProgrammeDetail(it.id), cleanProgrammeTitle(it.title),
                it.lessonIds.firstOrNull(), it.id
            )
        }

    fun entry(
        label: String,
        icon: PawIconName,
        vararg candidates: UrgentResolved?
    ): UrgentEntry {
        val resolved = candidates.firstOrNull { it != null }
        return if (resolved != null) {
            // Thumb cover: the resolved door's own, else the next
            // candidate with a published cover (biting/toilet/jumping
            // solvers link orphan-bucket lessons with no cover; their
            // GoDog fallback lesson cover still pictures the problem).
            val cover = candidates.filterNotNull().firstOrNull {
                it.coverLessonId != null &&
                    MediaWiring.coverForLesson(
                        it.coverLessonId, it.coverProgrammeId
                    ) != null
            }
            UrgentEntry(
                label, resolved.hint, icon, resolved.route,
                cover?.coverLessonId, cover?.coverProgrammeId,
                solverId = resolved.solverId
            )
        } else {
            UrgentEntry(label, "Search training", icon, Route.Search)
        }
    }

    return listOf(
        entry(
            "Barking", PawIconName.Sound,
            solverRoute("doorbell barking", "attention barking", "barking"),
            lessonRoute("gd-lesson-lesson_stop_barking")
        ),
        entry(
            "Biting", PawIconName.Target,
            solverById("solver-biting"),
            solverRoute("biting", "bite", "nips", "nipping"),
            lessonRoute("gd-lesson-lesson_dont_bite")
        ),
        entry(
            "Pulling", PawIconName.Walk,
            solverRoute("no more pulling: start at home", "pulling", "leash reactivity"),
            lessonRoute("gd-lesson-lesson_pulls_the_leash")
        ),
        entry(
            "Toilet", PawIconName.Check,
            solverById("solver-toilet"),
            solverRoute("toilet", "potty", "accident-free"),
            lessonRoute("gd-lesson-lesson_toilet_advanced"),
            programmeRoute("gd-prog-puppy")
        ),
        entry(
            "Jumping", PawIconName.Star,
            solverById("solver-jumping"),
            solverRoute("jumping", "jump"),
            lessonRoute("gd-lesson-lesson_dont_jump"),
            programmeRoute("gd-prog-behavior")
        ),
        // Lane D: Other goes to Search (all problems), not Train top.
        UrgentEntry(
            label = "Other",
            hint = "Search all problems",
            icon = PawIconName.Search,
            route = Route.Search
        )
    )
}

@Composable
private fun UrgentCell(entry: UrgentEntry, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .heightIn(min = 72.dp)
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 6.dp)
            .semantics { contentDescription = "${entry.label}: ${entry.hint}" }
    ) {
        val solverId = entry.solverId
        val coverLessonId = entry.coverLessonId
        if (solverId != null) {
            // Solver door: its own illustration (Canvas fallback
            // until solver-media.all publishes). Rows never boost.
            SolverPackImage(
                solverId = solverId,
                title = entry.hint,
                boostOnMissing = false,
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp))
            )
        } else if (coverLessonId != null &&
            MediaWiring.coverForLesson(coverLessonId, entry.coverProgrammeId) != null
        ) {
            LessonOrProgrammeCoverPackImage(
                lessonId = coverLessonId,
                programmeId = entry.coverProgrammeId,
                contentDescription = null,
                title = entry.hint,
                boostOnMissing = false,
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp))
            )
        } else {
            PawIcon(entry.icon, modifier = Modifier.size(22.dp), tint = Berry)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            entry.label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Display-only fix for the pack's "Puppy Course Course" title bug. */
private fun cleanProgrammeTitle(title: String): String =
    title.replace("Course Course", "Course").trim()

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
        ScenePackImage(
            sceneKey = "today_hero_border_collie",
            modifier = Modifier.size(144.dp),
            seed = 1, mood = DogMood.Joyful, context = ArtContext.Profile,
            boostOnMissing = false
        )
        Spacer(Modifier.height(16.dp))
        CircularProgressIndicator()
    }
}
