package com.krish.pawcoach.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.krish.pawcoach.PawViewModel
import com.krish.pawcoach.data.Article
import com.krish.pawcoach.data.Breed
import com.krish.pawcoach.data.CommandItem
import com.krish.pawcoach.data.CourseGuide
import com.krish.pawcoach.data.MediaWiring
import com.krish.pawcoach.data.Exams
import com.krish.pawcoach.data.CurriculumPath
import com.krish.pawcoach.data.PlaceholderLessons
import com.krish.pawcoach.data.Programme
import com.krish.pawcoach.data.SceneMedia
import com.krish.pawcoach.data.Solver
import com.krish.pawcoach.ui.Route
import com.krish.pawcoach.ui.art.DogAvatar
import com.krish.pawcoach.ui.art.DogIllustration
import com.krish.pawcoach.ui.art.PawIcon
import com.krish.pawcoach.ui.art.PawIconName
import com.krish.pawcoach.ui.components.EmptyState
import com.krish.pawcoach.ui.components.ArticlePackImage
import com.krish.pawcoach.ui.components.BreedPackImage
import com.krish.pawcoach.ui.components.CommandPackImage
import com.krish.pawcoach.ui.components.LessonCoverPackImage
import com.krish.pawcoach.ui.components.ProgrammeCoverPackImage
import com.krish.pawcoach.ui.components.SolverPackImage
import com.krish.pawcoach.ui.components.PawProgressBar
import com.krish.pawcoach.ui.components.PrimaryButton
import com.krish.pawcoach.ui.components.ScenePackImage
import com.krish.pawcoach.ui.components.ScreenHeader
import com.krish.pawcoach.ui.components.SectionTitle
import com.krish.pawcoach.ui.theme.PawSpacing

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
private val OnBerrySoft: Color
    @androidx.compose.runtime.Composable
    get() = com.krish.pawcoach.ui.theme.LocalPawTokens.current.onHeroSurface

/**
 * Train as four shelves, not a catalogue dump: Search first, then
 * Your path (numbered, on the lead line, puppy alongside; capped to
 * the current course ±1 with See all, so Fix it fast is one short
 * scroll away and the full reviewed order is one tap deeper), Fix it fast,
 * Commands, Library. Every header and row carries its count; capped
 * shelves end in See all. Library aggregates Saved, Puppy & new dog,
 * the go-deeper groups, Reading, Breeds and Games as counted rows that
 * open in place — nothing is deleted, it is one tap deeper. Counts are
 * real (done/total, days, minutes); no scores, points or percentages.
 * No paywall gates anywhere on this screen.
 */
@Composable
fun TrainScreen(vm: PawViewModel, nav: (Route) -> Unit) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    var selectedCommand by remember { mutableStateOf<CommandItem?>(null) }
    var showAllPath by remember { mutableStateOf(false) }
    var showAllProblems by remember { mutableStateOf(false) }
    var commandFilter by remember { mutableStateOf("Core") }
    var showAllCommands by remember { mutableStateOf(false) }
    var showAllTricks by remember { mutableStateOf(false) }
    var selectedTrick by remember { mutableStateOf<String?>(null) }
    var openLibrary by remember { mutableStateOf<String?>(null) }
    var showAllInLibrary by remember { mutableStateOf(false) }

    if (!ui.loaded) {
        LoadingState()
        return
    }

    val dog = ui.user.activeDog()
    val progress = ui.user.activeProgress()
    val favourites = progress.favourites
    val content = ui.content

    val curated = remember(
        content, progress.completedLessons, dog?.programmeId, dog?.ageGroup, favourites
    ) {
        curateTrain(
            content, progress.completedLessons, dog?.programmeId, favourites,
            dog?.ageGroup ?: ""
        )
    }

    fun openProgramme(programme: Programme) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        nav(Route.ProgrammeDetail(programme.id))
    }

    fun openSolver(solver: Solver) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        nav(Route.SolverDetail(solver.id))
    }

    // Command filters scope exactly what they name.
    val commandGroups: List<Pair<String, List<CommandItem>>> = listOf(
        "Core" to curated.commands.filter { it.id in curated.coreCommandIds },
        "Beginner" to curated.commands.filter { it.level.equals("Beginner", true) },
        "Intermediate" to curated.commands.filter { it.level.equals("Intermediate", true) },
        "Advanced" to curated.commands.filter { it.level.equals("Advanced", true) },
        "All" to curated.commands
    )
    val shownCommands = commandGroups.firstOrNull { it.first == commandFilter }?.second
        ?: curated.commands

    val pathDone = curated.startHere.count { entry ->
        entry.programme.lessonIds.isNotEmpty() &&
            entry.programme.lessonIds.all { it in progress.completedLessons }
    }
    val savedCount = curated.favouriteProgrammes.size + curated.favouriteSolvers.size
    // Next = first unfinished course after the current one (or the first
    // unfinished course when no anchor is set). Real state, no estimate.
    val currentPathIndex = curated.startHere.indexOfFirst {
        it.statusLabel?.startsWith("You're here") == true
    }
    val nextPathId = curated.startHere
        .drop(currentPathIndex + 1)
        .firstOrNull { entry ->
            entry.programme.lessonIds.isEmpty() ||
                entry.programme.lessonIds.any { it !in progress.completedLessons }
        }?.programme?.id

    LazyColumn(
        state = androidx.compose.foundation.lazy.rememberLazyListState(),
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = PawSpacing.gutter, end = PawSpacing.gutter,
            top = PawSpacing.lg, bottom = 28.dp
        ),
        verticalArrangement = Arrangement.spacedBy(PawSpacing.section)
    ) {
        item(key = "header") {
            Column {
                Text(
                    text = "Train",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        item(key = "search") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                        RoundedCornerShape(28.dp)
                    )
                    .clickable(role = Role.Button) { nav(Route.Search) }
                    .padding(horizontal = PawSpacing.lg, vertical = PawSpacing.md)
                    .semantics {
                        contentDescription =
                            "Search lessons, commands, guides and breeds"
                    }
            ) {
                PawIcon(
                    PawIconName.Search,
                    modifier = Modifier.size(24.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(PawSpacing.md))
                Text(
                    "Search",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Path: the reviewed course sequence on the lead line, capped
        // to the current course ±1 (window shifted at the ends so
        // three always show). Chosen over moving Fix it fast above the
        // path: capping is the only option that shortens Train, and it
        // keeps the reviewed order intact — header count + See all
        // name the whole path, one tap shows it. Puppy stays visible:
        // it runs alongside, it is not a step to cap away.
        item(key = "path") {
            Column {
                ShelfHeader(
                    title = "Your path",
                    meta = "$pathDone/${curated.startHere.size} done"
                )
                Spacer(Modifier.height(PawSpacing.sm))
                val focusIndex = when {
                    currentPathIndex >= 0 -> currentPathIndex
                    else -> curated.startHere.indexOfFirst { entry ->
                        entry.programme.lessonIds.isEmpty() ||
                            entry.programme.lessonIds.any {
                                it !in progress.completedLessons
                            }
                    }.takeIf { it >= 0 } ?: curated.startHere.lastIndex
                }
                val windowStart = (focusIndex - 1).coerceIn(
                    0, (curated.startHere.size - PATH_CAP).coerceAtLeast(0)
                )
                val shownPath = if (showAllPath) {
                    curated.startHere.withIndex().toList()
                } else {
                    curated.startHere.withIndex()
                        .filter { it.index in windowStart until windowStart + PATH_CAP }
                }
                shownPath.forEach { (index, entry) ->
                    PathCourseRow(
                        entry = entry,
                        completed = entry.programme.lessonIds.count {
                            it in progress.completedLessons
                        },
                        totalMinutes = curated.programmeMinutes[entry.programme.id],
                        placeholderCount =
                            curated.programmePlaceholderCounts[entry.programme.id] ?: 0,
                        // Lead line runs off the cap: a cut window still
                        // shows line above/below, never a false start/end.
                        isFirst = index == 0,
                        isLast = index == curated.startHere.lastIndex &&
                            curated.puppyTrack == null &&
                            (showAllPath || curated.startHere.size <= PATH_CAP),
                        isNext = entry.programme.id == nextPathId,
                        isFavourite = entry.programme.id in favourites,
                        onFavourite = { vm.toggleFavourite(entry.programme.id) },
                        onClick = { openProgramme(entry.programme) }
                    )
                }
                // Puppy runs alongside the path, unnumbered — not a step.
                curated.puppyTrack?.let { entry ->
                    PathCourseRow(
                        entry = entry,
                        completed = entry.programme.lessonIds.count {
                            it in progress.completedLessons
                        },
                        totalMinutes = curated.programmeMinutes[entry.programme.id],
                        placeholderCount =
                            curated.programmePlaceholderCounts[entry.programme.id] ?: 0,
                        isFirst = false,
                        isLast = true,
                        parallelLabel = "Puppy",
                        isFavourite = entry.programme.id in favourites,
                        onFavourite = { vm.toggleFavourite(entry.programme.id) },
                        onClick = { openProgramme(entry.programme) }
                    )
                }
                if (curated.startHere.size > PATH_CAP) {
                    ExpandToggle(
                        expanded = showAllPath,
                        moreLabel = "See all ${curated.startHere.size}",
                        onToggle = { showAllPath = !showAllPath }
                    )
                }
            }
        }

        // Fix it fast: one door per problem, icon + name + days.
        item(key = "problems") {
            Column {
                ShelfHeader(
                    title = "Fix it fast",
                    meta = "${curated.solvers.size}"
                )
                Spacer(Modifier.height(PawSpacing.sm))
                val shown = if (showAllProblems) curated.solvers
                else curated.solvers.take(PROBLEM_CAP)
                shown.chunked(2).forEach { rowSolvers ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(PawSpacing.sm),
                        modifier = Modifier.height(IntrinsicSize.Min)
                    ) {
                        rowSolvers.forEach { solver ->
                            ProblemCell(
                                solver = solver,
                                checkedDays = progress.solverDays[solver.id]?.size ?: 0,
                                isFavourite = solver.id in favourites,
                                modifier = Modifier.weight(1f),
                                onFavourite = { vm.toggleFavourite(solver.id) },
                                onClick = { openSolver(solver) }
                            )
                        }
                        if (rowSolvers.size == 1) Spacer(Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(PawSpacing.sm))
                }
                if (curated.solvers.size > PROBLEM_CAP) {
                    ExpandToggle(
                        expanded = showAllProblems,
                        moreLabel = "See all ${curated.solvers.size}",
                        onToggle = { showAllProblems = !showAllProblems }
                    )
                }
            }
        }

        // Commands: grouped by level, core cues first. The filter row
        // scopes the grid below it — nothing else on the screen moves.
        item(key = "commands") {
            Column {
                ShelfHeader(
                    title = "Commands",
                    meta = "${curated.commands.size}"
                )
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(PawSpacing.lg)) {
                    items(commandGroups, key = { it.first }) { (label, group) ->
                        val selected = label == commandFilter
                        Column(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clickable(role = Role.Tab) {
                                    commandFilter = label
                                    showAllCommands = false
                                }
                                .padding(top = PawSpacing.sm)
                                .semantics {
                                    contentDescription =
                                        "$label commands, ${group.size}" +
                                            if (selected) ", selected" else ""
                                }
                        ) {
                            Text(
                                text = "$label ${group.size}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (selected) FontWeight.Medium
                                else FontWeight.Normal,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onSurface
                                } else MaterialTheme.colorScheme.onSurfaceVariant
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
                Spacer(Modifier.height(PawSpacing.sm))
                val shown = if (showAllCommands) shownCommands
                else shownCommands.take(COMMAND_CAP)
                shown.chunked(2).forEach { rowCommands ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(PawSpacing.sm),
                        modifier = Modifier.height(IntrinsicSize.Min)
                    ) {
                        rowCommands.forEach { command ->
                            CommandCell(
                                command = command,
                                isFavourite = command.id in favourites,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    haptics.performHapticFeedback(
                                        HapticFeedbackType.TextHandleMove
                                    )
                                    selectedCommand = command
                                }
                            )
                        }
                        if (rowCommands.size == 1) Spacer(Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(PawSpacing.sm))
                }
                if (shownCommands.size > COMMAND_CAP) {
                    ExpandToggle(
                        expanded = showAllCommands,
                        moreLabel = "See all ${shownCommands.size}",
                        onToggle = { showAllCommands = !showAllCommands }
                    )
                }
            }
        }


        // Tricks: every own demo clip (88) in one grid; tap plays loop.
        item(key = "tricks") {
            Column {
                ShelfHeader(title = "Tricks", meta = "${MediaWiring.allDemoClips.size}")
                Spacer(Modifier.height(PawSpacing.sm))
                val shownTricks = if (showAllTricks) MediaWiring.allDemoClips
                    else MediaWiring.allDemoClips.take(6)
                shownTricks.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(PawSpacing.sm)) {
                        row.forEach { clip ->
                            Column(
                                modifier = Modifier.weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                                    .clickable(role = Role.Button) { selectedTrick = clip }
                                    .padding(12.dp)
                                    .semantics { contentDescription = "${MediaWiring.demoTitle(clip)} demo video" }
                            ) {
                                Box {
                                    ScenePackImage(
                                        sceneKey = MediaWiring.commandSceneKey(clip, MediaWiring.demoTitle(clip)) ?: "tricks-fetch",
                                        contentDescription = null,
                                        title = MediaWiring.demoTitle(clip),
                                        boostOnMissing = false,
                                        modifier = Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(10.dp))
                                    )
                                    Box(
                                        modifier = Modifier.align(Alignment.BottomEnd).size(24.dp)
                                            .clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        PawIcon(PawIconName.Play, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onPrimary)
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(MediaWiring.demoTitle(clip), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(PawSpacing.sm))
                }
                ExpandToggle(expanded = showAllTricks, moreLabel = "See all ${MediaWiring.allDemoClips.size}", onToggle = { showAllTricks = !showAllTricks })
            }
        }

        // Library: everything else, aggregated. Each row is a counted
        // door that opens in place, capped, with See all. Saved lives
        // here too (Dog tab keeps the full saved list); the puppy track
        // itself stays on the path above, unrepeated.
        item(key = "library") {
            fun toggleLibrary(key: String) {
                openLibrary = if (openLibrary == key) null else key
                showAllInLibrary = false
            }
            Column {
                ShelfHeader(title = "Library", meta = "")

                if (savedCount > 0) {
                    CategoryRow(
                        title = "Saved",
                        count = savedCount,
                        open = openLibrary == "saved",
                        onClick = { toggleLibrary("saved") }
                    )
                    if (openLibrary == "saved") {
                        Column(modifier = Modifier.padding(start = PawSpacing.lg)) {
                            val programmes = if (showAllInLibrary) {
                                curated.favouriteProgrammes
                            } else curated.favouriteProgrammes.take(GROUP_CAP)
                            programmes.forEach { programme ->
                                ProgrammeRow(
                                    programme = programme,
                                    completed = programme.lessonIds.count {
                                        it in progress.completedLessons
                                    },
                                    subtitle = null,
                                    totalMinutes = curated.programmeMinutes[programme.id],
                                    placeholderCount =
                                        curated.programmePlaceholderCounts[programme.id] ?: 0,
                                    isFavourite = true,
                                    onFavourite = { vm.toggleFavourite(programme.id) },
                                    onClick = { openProgramme(programme) }
                                )
                            }
                            val solvers = if (showAllInLibrary) {
                                curated.favouriteSolvers
                            } else curated.favouriteSolvers.take(
                                (GROUP_CAP - programmes.size).coerceAtLeast(0)
                            )
                            solvers.forEach { solver ->
                                SolverRow(
                                    solver = solver,
                                    checkedDays = progress.solverDays[solver.id]?.size ?: 0,
                                    isFavourite = true,
                                    onFavourite = { vm.toggleFavourite(solver.id) },
                                    onClick = { openSolver(solver) }
                                )
                            }
                            if (savedCount > GROUP_CAP) {
                                ExpandToggle(
                                    expanded = showAllInLibrary,
                                    moreLabel = "See all $savedCount",
                                    onToggle = { showAllInLibrary = !showAllInLibrary }
                                )
                            }
                        }
                    }
                }

                CategoryRow(
                    title = "Puppy & new dog",
                    count = curated.puppy.size + 1,
                    open = openLibrary == "puppy",
                    sceneKey = "puppy_training_aussie",
                    onClick = { toggleLibrary("puppy") }
                )
                if (openLibrary == "puppy") {
                    Column(modifier = Modifier.padding(start = PawSpacing.lg)) {
                        LinkRow(
                            icon = PawIconName.Calendar,
                            title = "Puppy calendar",
                            meta = "",
                            sceneKey = "puppy_chihuahua",
                            onClick = { nav(Route.PuppyCalendar) }
                        )
                        val shown = if (showAllInLibrary) curated.puppy
                        else curated.puppy.take(GROUP_CAP)
                        shown.forEach { programme ->
                            ProgrammeRow(
                                programme = programme,
                                completed = programme.lessonIds.count {
                                    it in progress.completedLessons
                                },
                                subtitle = null,
                                totalMinutes = curated.programmeMinutes[programme.id],
                                placeholderCount =
                                    curated.programmePlaceholderCounts[programme.id] ?: 0,
                                isFavourite = programme.id in favourites,
                                onFavourite = { vm.toggleFavourite(programme.id) },
                                onClick = { openProgramme(programme) }
                            )
                        }
                        if (curated.puppy.size > GROUP_CAP) {
                            ExpandToggle(
                                expanded = showAllInLibrary,
                                moreLabel = "See all ${curated.puppy.size}",
                                onToggle = { showAllInLibrary = !showAllInLibrary }
                            )
                        }
                    }
                }

                curated.deeperGroups.forEach { (group, programmes) ->
                    val key = "deeper:$group"
                    CategoryRow(
                        title = group,
                        count = programmes.size,
                        open = openLibrary == key,
                        sceneKey = SceneMedia.deeperKey(group),
                        onClick = { toggleLibrary(key) }
                    )
                    if (openLibrary == key) {
                        val shown = if (showAllInLibrary) programmes
                        else programmes.take(GROUP_CAP)
                        Column(modifier = Modifier.padding(start = PawSpacing.lg)) {
                            shown.forEach { programme ->
                                ProgrammeRow(
                                    programme = programme,
                                    completed = programme.lessonIds.count {
                                        it in progress.completedLessons
                                    },
                                    subtitle = null,
                                    totalMinutes = curated.programmeMinutes[programme.id],
                                    placeholderCount =
                                        curated.programmePlaceholderCounts[programme.id] ?: 0,
                                    isFavourite = programme.id in favourites,
                                    onFavourite = { vm.toggleFavourite(programme.id) },
                                    onClick = { openProgramme(programme) }
                                )
                            }
                            if (programmes.size > GROUP_CAP) {
                                ExpandToggle(
                                    expanded = showAllInLibrary,
                                    moreLabel = "See all ${programmes.size}",
                                    onToggle = { showAllInLibrary = !showAllInLibrary }
                                )
                            }
                        }
                    }
                }

                CategoryRow(
                    title = "Reading",
                    count = curated.reading.size,
                    open = openLibrary == "reading",
                    sceneKey = "reading-essential",
                    onClick = { toggleLibrary("reading") }
                )
                if (openLibrary == "reading") {
                    val shown = if (showAllInLibrary) curated.reading
                    else curated.reading.take(GROUP_CAP)
                    Column(modifier = Modifier.padding(start = PawSpacing.lg)) {
                        shown.forEachIndexed { index, article ->
                            // Reading category header (scene art per
                            // category); list is category-sorted.
                            if (index == 0 ||
                                shown[index - 1].category != article.category
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(
                                        top = PawSpacing.sm, bottom = 4.dp
                                    )
                                ) {
                                    SceneMedia.readingKey(article.category)
                                        ?.let { key ->
                                            ScenePackImage(
                                                sceneKey = key,
                                                contentDescription = null,
                                                modifier = Modifier.size(36.dp)
                                                    .clip(RoundedCornerShape(9.dp)),
                                                boostOnMissing = false,
                                                quietFallback = true
                                            )
                                            Spacer(Modifier.width(10.dp))
                                        }
                                    Text(
                                        text = article.category,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme
                                            .onSurfaceVariant
                                    )
                                }
                            }
                            ArticleRow(
                                article = article,
                                isFavourite = article.id in favourites,
                                onFavourite = { vm.toggleFavourite(article.id) },
                                onClick = {
                                    haptics.performHapticFeedback(
                                        HapticFeedbackType.TextHandleMove
                                    )
                                    nav(Route.ArticleDetail(article.id))
                                }
                            )
                        }
                        if (curated.reading.size > GROUP_CAP) {
                            ExpandToggle(
                                expanded = showAllInLibrary,
                                moreLabel = "See all ${curated.reading.size}",
                                onToggle = { showAllInLibrary = !showAllInLibrary }
                            )
                        }
                    }
                }

                // Breeds: full guides only; Search covers every breed.
                CategoryRow(
                    title = "Breeds",
                    count = curated.breeds.size,
                    open = openLibrary == "breeds",
                    sceneKey = "breed_samoyed",
                    onClick = { toggleLibrary("breeds") }
                )
                if (openLibrary == "breeds") {
                    Spacer(Modifier.height(PawSpacing.sm))
                    val shown = if (showAllInLibrary) curated.breeds
                    else curated.breeds.take(BREED_CAP)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(PawSpacing.sm)) {
                        items(shown, key = { "breed-${it.id}" }) { breed ->
                            BreedCard(
                                breed = breed,
                                isFavourite = breed.id in favourites,
                                onFavourite = { vm.toggleFavourite(breed.id) },
                                onClick = {
                                    haptics.performHapticFeedback(
                                        HapticFeedbackType.TextHandleMove
                                    )
                                    nav(Route.BreedDetail(breed.id))
                                }
                            )
                        }
                    }
                    if (curated.breeds.size > BREED_CAP) {
                        ExpandToggle(
                            expanded = showAllInLibrary,
                            moreLabel = "See all ${curated.breeds.size}",
                            onToggle = { showAllInLibrary = !showAllInLibrary }
                        )
                    }
                }

                LinkRow(
                    icon = PawIconName.Star,
                    title = "Games",
                    meta = "3",
                    sceneKey = "reading-games",
                    onClick = { nav(Route.Games) }
                )
            }
        }
    }

    // Shared how-to dialog (command cover + Save), same as Search.
    CommandHowToDialog(
        command = selectedCommand,
        isFavourite = selectedCommand?.id in favourites,
        onToggleFavourite = {
            selectedCommand?.let { command ->
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                vm.toggleFavourite(command.id)
            }
        },
        onDismiss = { selectedCommand = null }
    )

    selectedTrick?.let { clip ->
        AlertDialog(
            onDismissRequest = { selectedTrick = null },
            title = { Text(MediaWiring.demoTitle(clip)) },
            text = {
                DemoVideoSlot(
                    kind = "trick", id = clip, title = MediaWiring.demoTitle(clip),
                    modifier = Modifier.fillMaxWidth().height(280.dp).clip(RoundedCornerShape(16.dp)),
                    fallback = { m -> ScenePackImage(sceneKey = "tricks-fetch", contentDescription = null, title = MediaWiring.demoTitle(clip), modifier = m) }
                )
            },
            confirmButton = { TextButton(onClick = { selectedTrick = null }) { Text("Done") } }
        )
    }
}

// ---------------------------------------------------------------------------
// Curation. Pure arrangement over the bundled pack: no content is invented,
// empty/bucket programmes are quarantined, duplicate titles keep the richest.
// ---------------------------------------------------------------------------

private const val PATH_CAP = 3
private const val PROBLEM_CAP = 4
private const val COMMAND_CAP = 6
private const val GROUP_CAP = 5
private const val BREED_CAP = 8

private val BUCKET_PROGRAMME_IDS = PlaceholderLessons.BUCKET_PROGRAMME_IDS

/**
 * GoDog guided path in owner order. Titles/subtitles come from
 * CourseGuide (the single owner-language source); the old inline copy
 * table that duplicated it — with overpromises the guide had fixed —
 * is deleted. Original pack titles stay as secondary text in the row.
 */
private data class StartCourse(val id: String, val ownerTitle: String, val subtitle: String)

private val START_HERE_PATH_INLINE: List<StartCourse> = listOf(
    StartCourse(
        "gd-prog-essential", "Understand your dog first",
        "Rewards, timing"
    ),
    StartCourse(
        "gd-prog-basic", "First commands",
        "Name, sit, down, stay"
    ),
    StartCourse(
        "gd-prog-behavior", "Everyday manners",
        "Come, heel, greet, quiet"
    ),
    StartCourse(
        "gd-prog-behavior-2", "Harder problems",
        "Biting, chewing, muzzle"
    ),
    StartCourse(
        "gd-prog-socialization", "Calm in the world",
        "Alone, grooming, pulling"
    ),
    StartCourse(
        "gd-prog-safety", "Road safety & off-leash",
        "Roads, leash fading"
    ),
    StartCourse(
        "gd-prog-games", "Fun tricks & games",
        "Fetch, tug, tricks"
    ),
    StartCourse(
        "gd-prog-games-2", "Advanced tricks",
        "Patience tricks"
    )
)

// Parallel puppy track copy (fallback; CourseGuide wins when present).
private val PUPPY_TRACK_INLINE = StartCourse(
    "gd-prog-puppy", "Puppy basics",
    "Toilet, feeding, collar, leash"
)

private fun guidedCourse(inline: StartCourse): StartCourse {
    val guide = CourseGuide.programme(inline.id)
    return if (guide == null) inline else StartCourse(
        id = inline.id,
        ownerTitle = guide.ownerTitle.ifBlank { inline.ownerTitle },
        subtitle = inline.subtitle
    )
}

// CourseGuide (Lane D) is the source of plain-English course titles/outcomes;
// inline table above is fallback only. Order comes from CurriculumPath so
// Train, onboarding and Today always agree on the one curriculum (P0):
// main path numbered, Puppy parallel and unnumbered.
private val START_HERE_PATH: List<StartCourse> =
    CurriculumPath.MAIN_PATH.mapNotNull { id ->
        START_HERE_PATH_INLINE.firstOrNull { it.id == id }?.let { guidedCourse(it) }
    }

private val PUPPY_TRACK: StartCourse = guidedCourse(PUPPY_TRACK_INLINE)

private data class StartEntry(
    val programme: Programme,
    val step: Int,
    val ownerTitle: String,
    val subtitle: String,
    /** ADDED (PawCoach): plan-queue status, e.g. "You're here". */
    val statusLabel: String? = null
)

private data class TrainCuration(
    val startHere: List<StartEntry>,
    val puppyTrack: StartEntry?,
    val solvers: List<Solver>,
    val commands: List<CommandItem>,
    val puppy: List<Programme>,
    val deeperGroups: List<Pair<String, List<Programme>>>,
    val deeperCount: Int,
    val reading: List<Article>,
    val breeds: List<Breed>,
    val libraryLessonCount: Int,
    val programmeMinutes: Map<String, Int>,
    val favouriteProgrammes: List<Programme>,
    val favouriteSolvers: List<Solver>,
    val programmePlaceholderCounts: Map<String, Int>,
    val coreCommandIds: Set<String>
)

private fun normTitle(title: String): String =
    // Cyrillic lookalikes appear in some pack titles ("Anxiеty"); fold them so
    // solver/programme duplicate detection still matches.
    title.lowercase()
        .replace('е', 'e').replace('а', 'a').replace('о', 'o')
        .replace('р', 'p').replace('с', 'c').replace('х', 'x')
        .replace("\n", " ").replace(Regex("\\s+"), " ").trim()

/** Display-only fix for the pack's "Puppy Course Course" title bug. */
private fun cleanTitle(title: String): String =
    title.replace("\n", " ").replace("Course Course", "Course").trim()

private fun <T> dedupeByTitle(items: List<T>, title: (T) -> String, richness: (T) -> Int): List<T> {
    val best = LinkedHashMap<String, T>()
    for (item in items) {
        val key = normTitle(title(item))
        val existing = best[key]
        if (existing == null || richness(item) > richness(existing)) best[key] = item
    }
    return best.values.toList()
}

private fun curateTrain(
    content: com.krish.pawcoach.data.ContentPack,
    completedLessons: Set<String>,
    currentProgrammeId: String?,
    favouriteIds: Set<String> = emptySet(),
    ageGroup: String = ""
): TrainCuration {
    val usable = content.programmes.filter { programme ->
        programme.lessonIds.isNotEmpty() && programme.id !in BUCKET_PROGRAMME_IDS &&
            PlaceholderLessons.realLessons(content.lessonsOf(programme)).isNotEmpty()
    }
    val libraryLessonCount = content.programmes
        .filter { it.id in BUCKET_PROGRAMME_IDS }
        .sumOf { it.lessonIds.size }
    val lessonById = content.lessons.associateBy { it.id }
    fun lessonsOf(programme: Programme) =
        programme.lessonIds.mapNotNull { lessonById[it] }
    fun placeholderCount(programme: Programme) =
        PlaceholderLessons.placeholderCount(lessonsOf(programme))
    fun realLessonCount(programme: Programme) =
        programme.lessonIds.size - placeholderCount(programme)
    val programmePlaceholderCounts = content.programmes.associate {
        it.id to placeholderCount(it)
    }
    val lessonMinutes = content.lessons.associate { it.id to it.minutes }
    val programmeMinutes = content.programmes.associate { programme ->
        programme.id to programme.lessonIds.sumOf { lessonMinutes[it] ?: 0 }
    }

    // Start here: reviewed path order, never re-sorted. The dog's place in
    // the queue is labelled in place (P0) instead of hoisting a later
    // course above Course 1.
    val band = CurriculumPath.bandOf(ageGroup)
    val anchorId = currentProgrammeId ?: ""
    val queue = if (CurriculumPath.isPathCourse(anchorId)) {
        CurriculumPath.queueForAnchor(anchorId, band)
    } else emptyList()
    val foundations = if (CurriculumPath.isPathCourse(anchorId)) {
        CurriculumPath.foundationIdsFor(anchorId, band)
    } else emptyList()
    val servingId = if (queue.isNotEmpty()) {
        CurriculumPath.currentCourseId(anchorId, band, content, completedLessons)
    } else null
    fun statusFor(courseId: String): String? {
        val programme = content.programme(courseId) ?: return null
        val done = programme.lessonIds.count { it in completedLessons }
        return when {
            programme.lessonIds.isNotEmpty() && done >= programme.lessonIds.size ->
                "Done"
            courseId == servingId -> "You're here"
            else -> null
        }
    }
    val startHere = START_HERE_PATH.mapIndexedNotNull { index, course ->
        content.programme(course.id)?.takeIf { it.lessonIds.isNotEmpty() }
            ?.let {
                StartEntry(
                    it, index + 1, course.ownerTitle, course.subtitle,
                    statusFor(course.id)
                )
            }
    }
    val puppyTrack = content.programme(PUPPY_TRACK.id)
        ?.takeIf { it.lessonIds.isNotEmpty() }
        ?.let {
            StartEntry(
                it, 0, PUPPY_TRACK.ownerTitle, PUPPY_TRACK.subtitle,
                statusFor(PUPPY_TRACK.id)
            )
        }
    val startIds = startHere.map { it.programme.id }.toSet()

    // Problems: urgent owner moments first. A future biting/jumping/toilet
    // solver (any id) is boosted into the capped list automatically.
    val solverPriority = listOf(
        "doorbell barking", "no more puppy nips", "no more pulling: start at home",
        "accident-free puppy", "keep chewing", "separation anxiety",
        "fix reactive barking", "no more pulling: take it outdoors",
        "attention barking", "territorial barking", "leash reactivity",
        "step-by-step reactivity", "home alone", "humping", "food-stealing"
    )
    fun solverRank(solver: Solver): Int {
        val title = normTitle(solver.title)
        return when {
            "biting" in title -> -3
            "jumping" in title -> -2
            "toilet" in title -> -1
            else -> solverPriority.indexOfFirst { it in title }
                .let { if (it < 0) solverPriority.size else it }
        }
    }
    val solvers = content.solvers.sortedWith(
        compareBy<Solver> { solverRank(it) }.thenBy { normTitle(it.title) }
    )
    val solverTitles = solvers.map { normTitle(it.title) }.toSet()

    // Puppy & new dog: curated order, then the rest by richness.
    val puppyKeywords = listOf(
        "puppy", "pup ", "new dog", "first days", "home preparation",
        "adopting", "accident-free", "house rules", "crate", "potty"
    )
    val puppyPriority = listOf(
        "gd-prog-puppy", // Puppy Course — parallel track alongside Start here
        "first days at home", "accident-free puppy", "no more puppy nips",
        "potty training made easy", "pup's first house rules",
        "stress-free crate training", "home preparation", "adopting a furry pal",
        "happy pup", "puppy nutrition", "puppy treat"
    )
    fun puppyRank(programme: Programme): Int {
        if (programme.id == "gd-prog-puppy") return 0
        val title = normTitle(programme.title)
        val index = puppyPriority.indexOfFirst { it in title }
        return if (index < 0) puppyPriority.size else index
    }
    val puppy = dedupeByTitle(
        usable.filter { programme ->
            // The parallel-track course already sits on the path above.
            programme.id != PUPPY_TRACK.id &&
            run {
                val haystack = normTitle("${programme.title} ${programme.category}")
                puppyKeywords.any { it in haystack }
            }
        },
        title = { it.title },
        richness = { it.lessonIds.size }
    ).sortedWith(
        compareBy<Programme> {
            PlaceholderLessons.isMostlyPlaceholder(lessonsOf(it))
        }.thenBy { puppyRank(it) }
            .thenByDescending { realLessonCount(it) }
            .thenBy { normTitle(it.title) }
    )
    val puppyTitles = puppy.map { normTitle(it.title) }.toSet()

    // Go deeper: everything else usable, minus solver duplicates (one door
    // per problem) and minus puppy/start-here titles already shown.
    val deeper = dedupeByTitle(
        usable.filter { programme ->
            programme.id !in startIds &&
                normTitle(programme.title) !in puppyTitles &&
                normTitle(programme.title) !in solverTitles
        },
        title = { it.title },
        richness = { it.lessonIds.size }
    )
    val groupOrder = listOf(
        "Walks & leash manners", "Manners & behaviour", "Reactivity & calm",
        "Home alone", "Food & nutrition", "Teen dog", "Bonding & fun",
        "Plan steps", "More guides"
    )
    val deeperGroups = deeper.groupBy { intentGroup(it) }
        .entries
        .sortedBy { groupOrder.indexOf(it.key).let { i -> if (i < 0) groupOrder.size else i } }
        .map { (group, programmes) ->
            group to programmes.sortedWith(
                compareBy<Programme> {
                    PlaceholderLessons.isMostlyPlaceholder(lessonsOf(it))
                }.thenByDescending { realLessonCount(it) }
                    .thenBy { normTitle(it.title) }
            )
        }

    // Commands: core cues in teaching order, then level, fragments last.
    val coreCommands = listOf(
        "name", "sit", "down", "stay", "come", "the \"easy heel\" game",
        "leave it", "drop it", "off", "place", "touch (the hand target)",
        "stand", "take it", "fetch"
    )
    val fragmentCommands = setOf(
        "commands intro", "check yourself", "a quick intro", "stage 1",
        "predictability beats anxiety", "why teach \"leave it\"",
        "how \"drop it\" helps", "why is it important?", "what are leaving cues?",
        "what's a \"call-to-front?\"", "what's a \"u-turn?\"", "what's an \"arc-by?\"",
        "close the door briefly", "stop all movements", "prepare for calm",
        "explore the crate", "pick a potty spot"
    )
    fun commandRank(command: CommandItem): Int {
        val name = normTitle(command.name)
        val core = coreCommands.indexOf(name)
        if (core >= 0) return core
        if (name in fragmentCommands) return 200
        return 100 + when (command.level.lowercase()) {
            "beginner" -> 0
            "intermediate" -> 1
            "advanced" -> 2
            else -> 3
        }
    }
    val commands = dedupeByTitle(content.commands, { it.name }, { it.how.length })
        .sortedWith(compareBy<CommandItem> { commandRank(it) }.thenBy { normTitle(it.name) })

    // Reading: no certificates, no exams, health belongs to Care.
    val readingCategoryOrder = listOf(
        "Essential", "Socialization", "Safety", "Nutrition Basics",
        "Nutrition Advanced", "Grooming", "Games", "Relaxation"
    )
    val reading = dedupeByTitle(
        content.readingArticles().filter {
            it.category != "Exams" && !it.category.startsWith("Health")
        },
        title = { it.title },
        richness = { it.body.sumOf { paragraph -> paragraph.length } }
    ).sortedWith(
        compareBy<Article> {
            readingCategoryOrder.indexOf(it.category)
                .let { i -> if (i < 0) readingCategoryOrder.size else i }
        }.thenBy { normTitle(it.title) }
    )

    // Breeds: only guides with real traits/care up front.
    val breeds = content.breeds
        .filter { it.size.isNotBlank() && !it.care.contains("PLACEHOLDER") }
        .sortedBy { it.name.lowercase() }

    return TrainCuration(
        startHere = startHere,
        puppyTrack = puppyTrack,
        solvers = solvers,
        commands = commands,
        puppy = puppy,
        deeperGroups = deeperGroups,
        deeperCount = deeper.size,
        reading = reading,
        breeds = breeds,
        libraryLessonCount = libraryLessonCount,
        programmeMinutes = programmeMinutes,
        favouriteProgrammes = usable.filter { it.id in favouriteIds },
        favouriteSolvers = solvers.filter { it.id in favouriteIds },
        programmePlaceholderCounts = programmePlaceholderCounts,
        coreCommandIds = commands.filter { normTitle(it.name) in coreCommands }.map { it.id }.toSet()
    )
}

private fun intentGroup(programme: Programme): String {
    val title = normTitle(programme.title)
    val category = normTitle(programme.category)
    return when {
        "nutrition" in category || "food" in title || "feeding" in title ->
            "Food & nutrition"
        "reactivity" in category || "reactive" in title || "muzzle" in title ->
            "Reactivity & calm"
        "home alone" in category || "following around" in title ->
            "Home alone"
        "teen" in category || "teenager" in title -> "Teen dog"
        "bonding" in category || "love" in title || "licking" in title ->
            "Bonding & fun"
        "leash" in title || "walking" in title || "walk" in title ||
            "heel" in title || "loose leash" in category ->
            "Walks & leash manners"
        "personal plan" in category -> "Plan steps"
        "manners" in category || "behaviour" in category || "behavior" in title ||
            "discipline" in title || "hand signals" in title || "socialization" in title ||
            "resource guarding" in title || "stress" in title || "transportation" in title ->
            "Manners & behaviour"
        else -> "More guides"
    }
}

// ---------------------------------------------------------------------------
// Shelf rows. Title + one line + meta; hairlines instead of card-everything.
// The lead line (thin berry) carries the path sequence.
// ---------------------------------------------------------------------------

@Composable
private fun ShelfHeader(title: String, meta: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        // Category shelf art (scene-media.all); quiet paw until upload.
        SceneMedia.shelfKey(title)?.let { key ->
            ScenePackImage(
                sceneKey = key,
                contentDescription = null,
                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)),
                boostOnMissing = false,
                quietFallback = true
            )
            Spacer(Modifier.width(12.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (meta.isNotBlank()) Text(
            text = meta,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun ExpandToggle(expanded: Boolean, moreLabel: String, onToggle: () -> Unit) {
    TextButton(
        onClick = onToggle,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    ) {
        Text(
            if (expanded) "Show less" else moreLabel,
            fontWeight = FontWeight.Medium,
            color = Berry
        )
    }
}

/** Category shelf row: name + count, opens in place. */
@Composable
private fun CategoryRow(
    title: String,
    count: Int,
    open: Boolean,
    sceneKey: String? = null,
    onClick: () -> Unit
) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(vertical = 8.dp)
                .semantics {
                    contentDescription = "$title, $count" + if (open) ", open" else ""
                }
        ) {
            if (sceneKey != null) {
                ScenePackImage(
                    sceneKey = sceneKey,
                    contentDescription = null,
                    modifier = Modifier.size(40.dp)
                        .clip(RoundedCornerShape(10.dp)),
                    boostOnMissing = false,
                    quietFallback = true
                )
                Spacer(Modifier.width(12.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "$count",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(8.dp))
            PawIcon(
                if (open) PawIconName.Close else PawIconName.ChevronRight,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun LinkRow(
    icon: PawIconName,
    title: String,
    meta: String,
    sceneKey: String? = null,
    onClick: () -> Unit
) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(vertical = 8.dp)
        ) {
            if (sceneKey != null) {
                ScenePackImage(
                    sceneKey = sceneKey,
                    contentDescription = null,
                    modifier = Modifier.size(40.dp)
                        .clip(RoundedCornerShape(10.dp)),
                    boostOnMissing = false,
                    quietFallback = true
                )
            } else {
                PawIcon(
                    icon,
                    modifier = Modifier.size(22.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (meta.isNotBlank()) Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Spacer(Modifier.width(PawSpacing.sm))
            PawIcon(
                PawIconName.ChevronRight,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/**
 * One course on the lead line. Done = filled check, current = berry
 * number, next = quiet number. The full status sentence (foundation /
 * target wording) stays as the spoken label; the visible label is short.
 */
@Composable
private fun PathCourseRow(
    entry: StartEntry,
    completed: Int,
    totalMinutes: Int?,
    placeholderCount: Int,
    isFirst: Boolean,
    isLast: Boolean,
    parallelLabel: String? = null,
    isNext: Boolean = false,
    isFavourite: Boolean,
    onFavourite: () -> Unit,
    onClick: () -> Unit
) {
    val programme = entry.programme
    val total = programme.lessonIds.size
    val done = total > 0 && completed >= total
    val current = entry.statusLabel?.startsWith("You're here") == true
    val shortStatus = when {
        parallelLabel != null -> parallelLabel
        done -> "Done"
        current -> "You're here"
        isNext -> "Next"
        else -> null
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = buildString {
                    append(entry.ownerTitle)
                    entry.statusLabel?.let { append(". $it") }
                    append(". $completed of $total lessons done.")
                }
            }
    ) {
        // Lead-line rail: segment, node, segment.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(36.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height(PawSpacing.sm)
                    .background(
                        if (isFirst) Color.Transparent else Berry.copy(alpha = 0.45f)
                    )
            )
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .then(
                        when {
                            done || current -> Modifier.background(Berry)
                            parallelLabel != null -> Modifier.background(BerrySoft)
                            else -> Modifier.border(
                                1.5.dp,
                                MaterialTheme.colorScheme.outline,
                                CircleShape
                            )
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                when {
                    done -> PawIcon(
                        PawIconName.Check,
                        modifier = Modifier.size(16.dp),
                        tint = OnBerry
                    )
                    parallelLabel != null -> PawIcon(
                        PawIconName.Dog,
                        modifier = Modifier.size(16.dp),
                        tint = OnBerrySoft
                    )
                    else -> Text(
                        text = "${entry.step}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = if (current) OnBerry
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .weight(1f)
                    .background(
                        if (isLast) Color.Transparent else Berry.copy(alpha = 0.45f)
                    )
            )
        }
        Spacer(Modifier.width(PawSpacing.sm))
        // First-lesson cover (9 GoDog courses; animated dog until the
        // course pack lands). No boost: three visible rows must not
        // jump the queue ahead of health + the current course.
        ProgrammeCoverPackImage(
            programmeId = programme.id,
            lessonIds = programme.lessonIds,
            contentDescription = null,
            title = entry.ownerTitle,
            boostOnMissing = false,
            modifier = Modifier
                .align(Alignment.CenterVertically)
                .padding(vertical = PawSpacing.sm)
                .size(56.dp)
                .clip(RoundedCornerShape(12.dp))
        )
        Spacer(Modifier.width(PawSpacing.md))
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = PawSpacing.sm)
        ) {
            if (shortStatus != null) {
                Text(
                    text = shortStatus,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = if (shortStatus == "Next") {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else Berry,
                    maxLines = 1
                )
            }
            Text(
                text = entry.ownerTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = programmeMeta(
                    total, totalMinutes, completed, placeholderCount,
                    originalTitle = cleanTitle(programme.title)
                        .takeIf { it != entry.ownerTitle }
                ),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (completed in 1 until total) {
                Spacer(Modifier.height(PawSpacing.sm))
                PawProgressBar(
                    progress = completed.toFloat() / total.toFloat(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

private fun programmeMeta(
    total: Int,
    totalMinutes: Int?,
    completed: Int,
    placeholderCount: Int,
    originalTitle: String? = null,
    level: String? = null
): String = buildList {
    if (completed > 0) add("$completed/$total lessons")
    else add("$total lesson${if (total == 1) "" else "s"}")
    if (totalMinutes != null && totalMinutes > 0) add("$totalMinutes min")
    if (placeholderCount > 0) add("$placeholderCount not ready")
    level?.takeIf { it.isNotBlank() }?.let { add(it) }
}.joinToString(" · ")

@Composable
private fun ProgrammeRow(
    programme: Programme,
    completed: Int,
    subtitle: String?,
    totalMinutes: Int? = null,
    placeholderCount: Int = 0,
    isFavourite: Boolean,
    onFavourite: () -> Unit,
    onClick: () -> Unit
) {
    val total = programme.lessonIds.size
    // CourseGuide is the owner-language source for every row. Full
    // subtitle/outcome/content note render in ProgrammeDetail.
    val guide = CourseGuide.programme(programme.id)
    val rowTitle = guide?.ownerTitle ?: cleanTitle(programme.title)
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(vertical = PawSpacing.sm)
        ) {
            // Cover where published (GoDog first lesson or Woofz programme/plan).
            if (MediaWiring.programmeCoverLessonId(
                    programme.id, programme.lessonIds
                ) != null || MediaWiring.hasPublishedWoofzProgrammeCover(programme.id)
            ) {
                ProgrammeCoverPackImage(
                    programmeId = programme.id,
                    lessonIds = programme.lessonIds,
                    contentDescription = null,
                    title = rowTitle,
                    boostOnMissing = false,
                    modifier = Modifier.size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
                Spacer(Modifier.width(PawSpacing.md))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    rowTitle,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = programmeMeta(
                        total, totalMinutes, completed, placeholderCount,
                        originalTitle = cleanTitle(programme.title)
                            .takeIf { it != rowTitle },
                        level = programme.level.takeIf {
                            cleanTitle(programme.title) == rowTitle
                        }
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (completed in 1 until total) {
                    Spacer(Modifier.height(PawSpacing.sm))
                    PawProgressBar(
                        progress = completed.toFloat() / total.toFloat(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun ProblemCell(
    solver: Solver,
    checkedDays: Int,
    isFavourite: Boolean,
    modifier: Modifier = Modifier,
    onFavourite: () -> Unit,
    onClick: () -> Unit
) {
    val days = solver.protocol.size
    Column(
        modifier = modifier
            .fillMaxHeight()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(12.dp)
            .semantics {
                contentDescription = cleanTitle(solver.title) +
                    if (days > 0) ", $checkedDays of $days days done" else ""
            }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Solver art (solver-media.all, upload pending: Canvas
            // solver dog until it lands). Rows never boost.
            SolverPackImage(
                solverId = solver.id,
                title = solver.title,
                boostOnMissing = false,
                modifier = Modifier.size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
            Spacer(Modifier.weight(1f))
        }
        Spacer(Modifier.height(PawSpacing.sm))
        Text(
            cleanTitle(solver.title),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(PawSpacing.xs))
        Text(
            text = when {
                days == 0 -> "Assessment"
                checkedDays > 0 -> "$checkedDays/$days days"
                else -> "$days days"
            },
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun CommandCell(
    command: CommandItem,
    isFavourite: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .heightIn(min = 72.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(12.dp)
            .semantics {
                contentDescription = "${command.name}, ${command.level}, " +
                    "${command.minutes} minutes. How-to."
            }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (true) {
                CommandPackImage(
                    commandId = command.id,
                    icon = true,
                    contentDescription = null,
                    title = command.name,
                    boostOnMissing = false,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
                Spacer(Modifier.width(PawSpacing.sm))
            }
            Text(
                command.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (isFavourite) {
                PawIcon(
                    PawIconName.Heart,
                    modifier = Modifier.size(16.dp),
                    tint = Berry
                )
            }
        }
        Spacer(Modifier.height(PawSpacing.xs))
        Text(
            text = listOf(command.level, "${command.minutes} min")
                .filter { it.isNotBlank() }.joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun SolverRow(
    solver: Solver,
    checkedDays: Int,
    isFavourite: Boolean,
    modifier: Modifier = Modifier,
    onFavourite: () -> Unit,
    onClick: () -> Unit
) {
    Column(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(vertical = PawSpacing.sm)
        ) {
            SolverPackImage(
                solverId = solver.id,
                title = solver.title,
                boostOnMissing = false,
                modifier = Modifier.size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    cleanTitle(solver.title),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when {
                        solver.protocol.isEmpty() -> "Assessment"
                        checkedDays > 0 -> "$checkedDays/${solver.protocol.size} days"
                        else -> "${solver.protocol.size} days"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun ArticleRow(
    article: Article,
    isFavourite: Boolean,
    modifier: Modifier = Modifier,
    onFavourite: () -> Unit,
    onClick: () -> Unit
) {
    Column(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(vertical = PawSpacing.sm)
        ) {
            if (MediaWiring.hasPublishedArticleMedia(article.id)) {
                ArticlePackImage(
                    articleId = article.id,
                    contentDescription = null,
                    thumb = true,
                    title = article.title,
                    boostOnMissing = false,
                    modifier = Modifier.size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
                Spacer(Modifier.width(PawSpacing.md))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    article.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    listOf(article.category, "${article.minutes} min")
                        .filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}


@Composable
fun ProgrammeDetailScreen(
    vm: PawViewModel,
    id: String,
    nav: (Route) -> Unit,
    back: () -> Unit
) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current

    if (!ui.loaded) {
        LoadingState()
        return
    }

    val programme = ui.content.programme(id)
    if (programme == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(PawSpacing.gutter)
        ) {
            ScreenHeader(title = "Programme", onBack = back)
            Spacer(Modifier.height(PawSpacing.xl))
            EmptyState(
                title = "Programme not found",
                body = "Removed from pack.",
                actionText = "Back",
                onAction = back
            )
        }
        return
    }

    val dog = ui.user.activeDog()
    val progress = ui.user.activeProgress()
    val lessons = ui.content.lessonsOf(programme)
    // Progress and sequencing count real lessons only: placeholder lessons
    // are labelled, never gate real lessons, and never block completion.
    val realLessons = PlaceholderLessons.realLessons(lessons)
    val placeholderCount = lessons.size - realLessons.size
    val completedCount = realLessons.count { it.id in progress.completedLessons }
    val currentIndex =
        PlaceholderLessons.currentLessonIndex(lessons, progress.completedLessons)
    val guide = CourseGuide.programme(programme.id)
    // P0-5: only programmes Woofz linked an exam / certificate to get
    // either. No unconditional trainer-exam gate for every programme.
    val programmeExam = remember(programme.id, ui.content) {
        Exams.examForProgramme(ui.content, programme)
    }
    val certificateTitle = Exams.certificateTitle(programme)
    val programmeComplete = CurriculumPath.isCourseComplete(ui.content, programme.id, progress.completedLessons)
    // P0 hand-off: a finished course points at the next queued course in
    // reviewed order (gap-fill/foundation catch-up included), never only
    // at the exam. ADDED (PawCoach) copy below.
    val courseComplete = programmeComplete
    val nextCourse = if (courseComplete) {
        CurriculumPath.nextCourseAfterCompletion(
            programme.id, dog?.programmeId ?: "",
            CurriculumPath.bandOf(dog?.ageGroup ?: ""),
            ui.content, progress.completedLessons
        )?.let { ui.content.programme(it) }
    } else null
    val nextCourseTitle = nextCourse?.let {
        CourseGuide.programme(it.id)?.ownerTitle?.ifBlank { null } ?: cleanTitle(it.title)
    }
    val isFavourite = programme.id in progress.favourites
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        LazyColumn(
            state = androidx.compose.foundation.lazy.rememberLazyListState(),
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(
                start = PawSpacing.gutter, end = PawSpacing.gutter,
                top = PawSpacing.lg, bottom = PawSpacing.xl
            )
        ) {
            item(key = "header") {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = back,
                            modifier = Modifier
                                .size(48.dp)
                                .semantics { contentDescription = "Back" }
                        ) {
                            PawIcon(PawIconName.Back, modifier = Modifier.size(24.dp))
                        }
                        Spacer(Modifier.weight(1f))
                        FavouriteButton(
                            isFavourite = isFavourite,
                            label = if (isFavourite) "Remove programme from favourites" else "Add programme to favourites",
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                vm.toggleFavourite(programme.id)
                            }
                        )
                    }
                    Spacer(Modifier.height(PawSpacing.lg))
                }
            }

            item(key = "hero") {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(BerrySoft)
                            .padding(PawSpacing.gutter)
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.Top) {
                                Text(
                                    guide?.ownerTitle ?: programme.title,
                                    style = MaterialTheme.typography.headlineLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = OnBerrySoft,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(PawSpacing.md))
                                // GoDog: first-lesson cover from its
                                // course pack (boosts — owner is here).
                                // Woofz: animated course dog, as before.
                                ProgrammeCoverPackImage(
                                    programmeId = programme.id,
                                    lessonIds = programme.lessonIds,
                                    contentDescription = null,
                                    title = programme.title + " " +
                                        programme.category,
                                    modifier = Modifier
                                        .size(88.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                )
                            }
                            Spacer(Modifier.height(PawSpacing.md))
                            Text(
                                // Outcome whole, never ellipsised: the longest
                                // reviewed outcome is 138 chars and its tail
                                // is the safety caveat ("vet + behaviourist"),
                                // so no line cap — it wraps as far as it needs.
                                // Guide copy, never the pack's template
                                // description, when guided.
                                guide?.outcome?.takeIf { it.isNotBlank() }
                                    ?: guide?.subtitle?.takeIf { it.isNotBlank() }
                                    ?: programme.description,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Normal,
                                color = OnBerrySoft
                            )
                            Spacer(Modifier.height(PawSpacing.md))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "${lessons.size} lessons · " +
                                        "${lessons.sumOf { it.minutes }} min",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = OnBerrySoft,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(PawSpacing.lg))
                }
            }

            item(key = "owner-summary") {
                Column {
                    ProgrammeOwnerSummary(
                        content = ui.content, programme = programme,
                        showLessons = false
                    )
                    Spacer(Modifier.height(PawSpacing.lg))
                }
            }

            if (realLessons.isNotEmpty() || placeholderCount > 0) {
                item(key = "progress") {
                Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "$completedCount/${realLessons.size}",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Medium,
                                color = Berry
                            )
                            Spacer(Modifier.weight(1f))
                            if (placeholderCount > 0) {
                                Text(
                                    text = "$placeholderCount not ready",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.height(PawSpacing.sm))
                        LeadLine(
                            progress = if (realLessons.isEmpty()) 0f
                            else completedCount.toFloat() / realLessons.size.toFloat()
                        )
                        Spacer(Modifier.height(PawSpacing.xl))
                    }
                }
            }

            item(key = "days-title") {
                Column {
                    SectionTitle(title = "Lessons")
                    Spacer(Modifier.height(PawSpacing.sm))
                }
            }

            if (lessons.isEmpty()) {
                item(key = "days-empty") {
                Column {
                        EmptyState(
                            title = "No sessions yet",
                            body = "Full pack only."
                        )
                        Spacer(Modifier.height(PawSpacing.lg))
                    }
                }
            } else {
                itemsIndexed(lessons, key = { _, lesson -> "lesson-${lesson.id}" }) { index, lesson ->
                    val isPlaceholder = PlaceholderLessons.isPlaceholder(lesson)
                    val done = !isPlaceholder && lesson.id in progress.completedLessons
                    val isCurrent = index == currentIndex
                    // Unlock-all: no premium or sequence-locked days —
                    // every lesson opens in any order.
                    LessonLeadRow(
                        title = plainLessonTitle(lesson.id, lesson.title),
                        note = CourseGuide.lesson(lesson.id)?.note
                            ?.takeIf { it.isNotBlank() },
                        meta = when {
                            isPlaceholder ->
                                "Day ${lesson.day} · ${PlaceholderLessons.NOT_READY_LABEL}"
                            isCurrent && !done ->
                                "Next · Day ${lesson.day} · ${lesson.minutes} min"
                            else -> "Day ${lesson.day} · ${lesson.minutes} min"
                        },
                        day = lesson.day,
                        lessonId = lesson.id,
                        programmeId = programme.id,
                        done = done,
                        current = isCurrent && !done,
                        placeholder = isPlaceholder,
                        isFirst = index == 0,
                        isLast = index == lessons.lastIndex,
                        modifier = Modifier.animateItem(),
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            nav(Route.Session(lesson.id))
                        }
                    )
                }
            }

            item(key = "go-deeper") {
                Column {
                    Spacer(Modifier.height(PawSpacing.lg))
                    GoDeeperSection(content = ui.content, programme = programme, nav = nav)
                }
            }

            // P0-5: shown only when Woofz actually linked a short exam
            // and/or a certificate to this programme (25 / 28 of 88).
            // The quiz is an option, never the gate to completion.
            if (programmeExam != null || certificateTitle != null) {
                item(key = "certificate") {
                    // Notebook row like the lessons above it, not a card
                    // with a number circle: hairline, trophy, title, meta.
                    val certTitle = when {
                        programmeComplete && certificateTitle != null ->
                            "\"$certificateTitle\""
                        programmeExam != null -> "Quiz"
                        else -> certificateTitle ?: ""
                    }
                    val certMeta = when {
                        programmeExam != null ->
                            "${programmeExam.questions.size} questions"
                        else -> "Certificate"
                    }
                    Column {
                        Spacer(Modifier.height(PawSpacing.lg))
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .then(
                                    if (programmeExam != null) {
                                        Modifier.clickable(role = Role.Button) {
                                            nav(Route.Exam(programmeId = programme.id))
                                        }
                                    } else Modifier
                                )
                                .padding(vertical = PawSpacing.md)
                                .semantics {
                                    contentDescription = "$certTitle. $certMeta."
                                }
                        ) {
                            PawIcon(
                                PawIconName.Trophy,
                                modifier = Modifier.size(24.dp),
                                tint = Berry
                            )
                            Spacer(Modifier.width(PawSpacing.md))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = certTitle,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = certMeta,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Normal,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                            if (programmeExam != null) {
                                PawIcon(
                                    PawIconName.ChevronRight,
                                    modifier = Modifier.size(24.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                    }
                }
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = PawSpacing.gutter, vertical = PawSpacing.lg)
            ) {
                val currentLesson = lessons.getOrNull(currentIndex)
                PrimaryButton(
                    text = when {
                        lessons.isEmpty() -> "Back"
                        currentLesson == null && realLessons.isEmpty() -> "Back"
                        // ADDED (PawCoach): next-course hand-off is primary.
                        currentLesson == null && nextCourseTitle != null ->
                            "Next course: $nextCourseTitle"
                        currentLesson == null -> "Back"
                        completedCount == 0 -> "Start Day ${currentLesson.day}"
                        else -> "Continue Day ${currentLesson.day}"
                    },
                    modifier = Modifier.fillMaxWidth(),
                    icon = when {
                        currentLesson == null && nextCourse != null -> PawIconName.Play
                        currentLesson == null && realLessons.isNotEmpty() -> PawIconName.Train
                        else -> PawIconName.Play
                    }
                ) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    when {
                        lessons.isEmpty() -> back()
                        currentLesson == null && nextCourse != null ->
                            nav(Route.ProgrammeDetail(nextCourse.id))
                        currentLesson == null -> back()
                        else -> nav(Route.Session(currentLesson.id))
                    }
                }
            }
        }
    }

}


/**
 * One lesson on the lead line: rail node (done / next / day),
 * cover thumb, title, one-line note, meta. Notebook row, not a card —
 * the rail runs unbroken down the programme. Whole row is the target.
 */
@Composable
private fun LessonLeadRow(
    title: String,
    note: String?,
    meta: String,
    day: Int,
    lessonId: String,
    programmeId: String,
    done: Boolean,
    current: Boolean,
    placeholder: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val state = when {
        done -> "Done"
        placeholder -> "Not ready"
        current -> "Next"
        else -> "Day $day"
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .heightIn(min = 72.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "$title. $meta. $state." }
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(32.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height(PawSpacing.sm)
                    .background(
                        if (isFirst) Color.Transparent else Berry.copy(alpha = 0.45f)
                    )
            )
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .then(
                        when {
                            done || current -> Modifier.background(Berry)
                            else -> Modifier.border(
                                1.5.dp,
                                MaterialTheme.colorScheme.outline,
                                CircleShape
                            )
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                when {
                    done -> PawIcon(
                        PawIconName.Check,
                        modifier = Modifier.size(16.dp),
                        tint = OnBerry
                    )
                    else -> Text(
                        text = "$day",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = if (current) OnBerry
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .weight(1f)
                    .background(
                        if (isLast) Color.Transparent else Berry.copy(alpha = 0.45f)
                    )
            )
        }
        Spacer(Modifier.width(PawSpacing.sm))
        Box(
            modifier = Modifier
                .align(Alignment.CenterVertically)
                .padding(vertical = PawSpacing.sm)
        ) {
            LessonCoverPackImage(
                lessonId = lessonId,
                programmeId = programmeId,
                contentDescription = null,
                title = title,
                boostOnMissing = false,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .alpha(if (placeholder) 0.55f else 1f)
            )
        }
        Spacer(Modifier.width(PawSpacing.md))
        Column(
            modifier = Modifier
                .weight(1f)
                .align(Alignment.CenterVertically)
                .padding(vertical = PawSpacing.sm)
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (note != null) {
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (current) FontWeight.Medium else FontWeight.Normal,
                color = if (current) Berry
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun BreedCard(
    breed: Breed,
    isFavourite: Boolean,
    onFavourite: () -> Unit,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(168.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            // Breed photo (breed-media.all); avatar while it downloads.
            BreedPackImage(
                breedId = breed.id,
                breedName = breed.name,
                boostOnMissing = false,
                contentDescription = null,
                modifier = Modifier.size(44.dp)
                    .clip(RoundedCornerShape(12.dp)),
                fallback = { DogAvatar(name = breed.name, size = 44.dp) }
            )
            Spacer(Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            breed.name,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            listOf(breed.size, breed.weight).filter { it.isNotBlank() }
                .joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FavouriteButton(isFavourite: Boolean, label: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .semantics { contentDescription = label }
    ) {
        PawIcon(
            PawIconName.Heart,
            modifier = Modifier.size(24.dp),
            tint = if (isFavourite) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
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
        DogIllustration(modifier = Modifier.size(144.dp), seed = 3, happy = true)
        Spacer(Modifier.height(20.dp))
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text(
            "…",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

