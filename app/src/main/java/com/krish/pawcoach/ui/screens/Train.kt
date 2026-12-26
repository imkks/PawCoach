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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.krish.pawcoach.PawViewModel
import com.krish.pawcoach.data.Article
import com.krish.pawcoach.data.Breed
import com.krish.pawcoach.data.CommandItem
import com.krish.pawcoach.data.Programme
import com.krish.pawcoach.data.Solver
import com.krish.pawcoach.platform.FeatureFlags
import com.krish.pawcoach.platform.PackManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import com.krish.pawcoach.ui.Route
import com.krish.pawcoach.ui.art.DogAvatar
import com.krish.pawcoach.ui.art.DogIllustration
import com.krish.pawcoach.ui.art.PawIcon
import com.krish.pawcoach.ui.art.PawIconName
import com.krish.pawcoach.ui.components.ChipPill
import com.krish.pawcoach.ui.components.EmptyState
import com.krish.pawcoach.ui.components.LockBadge
import com.krish.pawcoach.ui.components.PawCard
import com.krish.pawcoach.ui.components.PawProgressBar
import com.krish.pawcoach.ui.components.PrimaryButton
import com.krish.pawcoach.ui.components.ScreenHeader
import com.krish.pawcoach.ui.components.SectionTitle

@Composable
fun TrainScreen(vm: PawViewModel, nav: (Route) -> Unit) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("All") }
    var selectedCommand by remember { mutableStateOf<CommandItem?>(null) }

    if (!ui.loaded) {
        LoadingState()
        return
    }

    val dog = ui.user.activeDog()
    val progress = ui.user.activeProgress()
    val favourites = progress.favourites
    val categories = listOf("All") + ui.content.programmes.map { it.category }.distinct() + listOf("Favourites")
    val q = query.trim().lowercase()
    fun matches(text: String): Boolean = q.isEmpty() || text.lowercase().contains(q)

    val programmes = ui.content.programmes.filter { programme ->
        matches("${programme.title} ${programme.category} ${programme.description} ${programme.level}") &&
            when (category) {
                "All" -> true
                "Favourites" -> programme.id in favourites
                else -> programme.category == category
            }
    }
    val commands = ui.content.commands.filter { matches("${it.name} ${it.level} ${it.how}") }
    val solvers = ui.content.solvers.filter {
        matches(it.title) && (category != "Favourites" || it.id in favourites)
    }
    val articles = ui.content.articles.filter {
        matches("${it.title} ${it.category}") && (category != "Favourites" || it.id in favourites)
    }
    val breeds = ui.content.breeds.filter {
        matches("${it.name} ${it.temperament} ${it.size}") && (category != "Favourites" || it.id in favourites)
    }
    val nothingFound = programmes.isEmpty() && commands.isEmpty() && solvers.isEmpty() &&
        articles.isEmpty() && breeds.isEmpty()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item(key = "header") {
            Column {
                Text(
                    text = "Train",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (dog != null) {
                        "Programmes, commands and solvers for ${dog.name}."
                    } else {
                        "Programmes, commands and solvers for your dog."
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item(key = "v2hub") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Explore PawCoach v2", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("88 courses, 20 health guides & 229 enriched breeds bundled offline. Download HD video packs on demand via Content packs.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    item { ChipPill("Search all", false) { nav(Route.Search) } }
                    item { ChipPill("Collections", false) { nav(Route.Collections) } }
                    item { ChipPill("Puppy calendar", false) { nav(Route.PuppyCalendar) } }
                    item { ChipPill("Games", false) { nav(Route.Games) } }
                    item { ChipPill("Breed-ID quiz", false) { nav(Route.BreedId) } }
                    item { ChipPill("Trainer audio", false) { nav(Route.TrainerAudio) } }
                    item { ChipPill("Content packs", false) { nav(Route.PackManager) } }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    item { ChipPill("Behaviour diary", false) { nav(Route.BehaviourDiary) } }
                    item { ChipPill("Moments", false) { nav(Route.Moments) } }
                    item { ChipPill("Wellness trends", false) { nav(Route.WellnessTrends) } }
                    item { ChipPill("Family share", false) { nav(Route.FamilyShare) } }
                }
            }
        }

        item(key = "search") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search recall, barking, breeds…") },
                leadingIcon = { PawIcon(PawIconName.Search, modifier = Modifier.size(22.dp)) },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(
                            onClick = { query = "" },
                            modifier = Modifier.semantics { contentDescription = "Clear search" }
                        ) {
                            PawIcon(PawIconName.Close, modifier = Modifier.size(22.dp))
                        }
                    }
                } else {
                    null
                },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search)
            )
        }

        item(key = "categories") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(categories, key = { it }) { item ->
                    ChipPill(
                        text = item,
                        selected = category == item,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            category = item
                        }
                    )
                }
            }
        }

        if (nothingFound) {
            item(key = "empty") {
                EmptyState(
                    title = if (category == "Favourites" && q.isEmpty()) {
                        "No favourites yet"
                    } else {
                        "Nothing matches that search"
                    },
                    body = if (category == "Favourites" && q.isEmpty()) {
                        "Tap the heart on any programme, solver or article and it will live here for quick access."
                    } else {
                        "Try a shorter word — for example recall, settle, barking or puppy."
                    },
                    actionText = if (q.isNotEmpty()) "Clear search" else "Browse all",
                    onAction = {
                        query = ""
                        category = "All"
                    }
                )
            }
        }

        if (programmes.isNotEmpty()) {
            item(key = "programmes-title") {
                SectionTitle(title = "Programmes")
            }
            items(programmes, key = { "programme-${it.id}" }) { programme ->
                val completed = programme.lessonIds.count { it in progress.completedLessons }
                ProgrammeCard(
                    programme = programme,
                    completed = completed,
                    total = programme.lessonIds.size,
                    locked = programme.premium && !com.krish.pawcoach.platform.FeatureFlags.isPremiumUnlocked(ui.user.premium),
                    isFavourite = programme.id in favourites,
                    modifier = Modifier.animateItem(),
                    onFavourite = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        vm.toggleFavourite(programme.id)
                    },
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (programme.premium && !com.krish.pawcoach.platform.FeatureFlags.isPremiumUnlocked(ui.user.premium)) {
                            nav(Route.Paywall)
                        } else {
                            nav(Route.ProgrammeDetail(programme.id))
                        }
                    }
                )
            }
        }

        if (commands.isNotEmpty()) {
            item(key = "commands-title") {
                SectionTitle(title = "Commands")
            }
            item(key = "commands") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(commands, key = { "command-${it.id}" }) { command ->
                        val locked = command.premium && !com.krish.pawcoach.platform.FeatureFlags.isPremiumUnlocked(ui.user.premium)
                        PawCard(
                            modifier = Modifier.width(168.dp),
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (locked) nav(Route.Paywall) else selectedCommand = command
                            }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    PawIcon(
                                        if (locked) PawIconName.Lock else PawIconName.Sound,
                                        modifier = Modifier.size(22.dp),
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                LockBadge(command.premium)
                            }
                            Spacer(Modifier.height(12.dp))
                            Text(
                                command.name,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${command.level}  •  ${command.minutes} min",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                if (locked) "Premium command" else "Tap for how-to",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        if (solvers.isNotEmpty()) {
            item(key = "solvers-title") {
                SectionTitle(title = "Problem solvers")
            }
            items(solvers, key = { "solver-${it.id}" }) { solver ->
                SolverRow(
                    solver = solver,
                    checkedDays = progress.solverDays[solver.id]?.size ?: 0,
                    locked = solver.premium && !com.krish.pawcoach.platform.FeatureFlags.isPremiumUnlocked(ui.user.premium),
                    isFavourite = solver.id in favourites,
                    modifier = Modifier.animateItem(),
                    onFavourite = { vm.toggleFavourite(solver.id) },
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (solver.premium && !com.krish.pawcoach.platform.FeatureFlags.isPremiumUnlocked(ui.user.premium)) {
                            nav(Route.Paywall)
                        } else {
                            nav(Route.SolverDetail(solver.id))
                        }
                    }
                )
            }
        }

        item(key = "exam-banner") {
            PawCard(modifier = Modifier.fillMaxWidth(), onClick = { nav(Route.Exam) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        PawIcon(
                            PawIconName.Trophy,
                            modifier = Modifier.size(28.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    Spacer(Modifier.size(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Trainer exam",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = when {
                                progress.examPassed -> "Passed with ${progress.examBest}% — certificate earned. Retake any time."
                                progress.examBest > 0 -> "Best score ${progress.examBest}%. Score 80% to earn the certificate."
                                else -> "${ui.content.examQuestions.size} questions with instant feedback. Score 80% for your certificate."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    PawIcon(PawIconName.ChevronRight, modifier = Modifier.size(24.dp))
                }
            }
        }

        if (articles.isNotEmpty()) {
            item(key = "articles-title") {
                SectionTitle(title = "Learn")
            }
            items(articles, key = { "article-${it.id}" }) { article ->
                ArticleRow(
                    article = article,
                    locked = article.premium && !com.krish.pawcoach.platform.FeatureFlags.isPremiumUnlocked(ui.user.premium),
                    isFavourite = article.id in favourites,
                    modifier = Modifier.animateItem(),
                    onFavourite = { vm.toggleFavourite(article.id) },
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (article.premium && !com.krish.pawcoach.platform.FeatureFlags.isPremiumUnlocked(ui.user.premium)) {
                            nav(Route.Paywall)
                        } else {
                            nav(Route.ArticleDetail(article.id))
                        }
                    }
                )
            }
        }

        if (breeds.isNotEmpty()) {
            item(key = "breeds-title") {
                SectionTitle(title = "Breed guides")
            }
            item(key = "breeds") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(breeds, key = { "breed-${it.id}" }) { breed ->
                        BreedCard(
                            breed = breed,
                            isFavourite = breed.id in favourites,
                            onFavourite = { vm.toggleFavourite(breed.id) },
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                nav(Route.BreedDetail(breed.id))
                            }
                        )
                    }
                }
            }
        }
    }

    selectedCommand?.let { command ->
        AlertDialog(
            onDismissRequest = { selectedCommand = null },
            title = { Text(command.name) },
            text = {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MetaPill(command.level)
                        Spacer(Modifier.size(8.dp))
                        MetaPill("${command.minutes} min")
                        Spacer(Modifier.size(8.dp))
                        LockBadge(command.premium)
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(command.how, style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "Practise in short, successful reps. Mark the exact moment your dog gets it right, reward, then reset.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedCommand = null }) { Text("Got it") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        vm.toggleFavourite(command.id)
                    }
                ) {
                    Text(if (command.id in favourites) "Remove favourite" else "Favourite")
                }
            }
        )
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
    var lockedMessage by remember { mutableStateOf<String?>(null) }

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
                .padding(20.dp)
        ) {
            ScreenHeader(title = "Programme", onBack = back)
            Spacer(Modifier.height(24.dp))
            EmptyState(
                title = "Programme not found",
                body = "This programme may have been removed from the content pack.",
                actionText = "Back to training",
                onAction = back
            )
        }
        return
    }

    val dog = ui.user.activeDog()
    val progress = ui.user.activeProgress()
    val lessons = ui.content.lessonsOf(programme)
    val completedCount = lessons.count { it.id in progress.completedLessons }
    val currentIndex = lessons.indexOfFirst { it.id !in progress.completedLessons }
    val programmeLocked = programme.premium && !com.krish.pawcoach.platform.FeatureFlags.isPremiumUnlocked(ui.user.premium)
    val tint = parseColour(programme.colour, MaterialTheme.colorScheme.primary)
    val isFavourite = programme.id in progress.favourites
    val packId = remember(programme.id) { PackManager.packIdForProgramme(programme.id) }
    val packEntry = remember(packId) { packId?.let { PackManager.loadManifest(context).byId(it) } }
    val packWorks by remember(context, packId) {
        WorkManager.getInstance(context.applicationContext)
            .getWorkInfosByTagFlow(packId?.let { "pack-$it" } ?: "pack-none")
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val finishedWorkCount = packWorks.count { it.state.isFinished }
    var packInstalled by remember(packId) { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(packId, finishedWorkCount) {
        if (packId != null) {
            packInstalled = withContext(Dispatchers.IO) { PackManager.isInstalled(context, packId) }
        }
    }
    val activePackWork = packWorks.firstOrNull {
        it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED
    }
    val failedPackWork = if (!packInstalled && activePackWork == null) {
        packWorks.lastOrNull { it.state == WorkInfo.State.FAILED }
    } else null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item(key = "header") {
                ScreenHeader(
                    title = programme.category,
                    subtitle = programme.level,
                    onBack = back,
                    trailing = {
                        FavouriteButton(
                            isFavourite = isFavourite,
                            label = if (isFavourite) "Remove programme from favourites" else "Add programme to favourites",
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                vm.toggleFavourite(programme.id)
                            }
                        )
                    }
                )
            }

            item(key = "hero") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(28.dp))
                        .background(tint.copy(alpha = 0.18f))
                        .padding(22.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        DogIllustration(
                            modifier = Modifier
                                .size(150.dp)
                                .alpha(if (programmeLocked) 0.55f else 1f),
                            seed = programme.id.hashCode(),
                            happy = true
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            MetaPill("${programme.days} days")
                            Spacer(Modifier.size(8.dp))
                            MetaPill(programme.level)
                            Spacer(Modifier.size(8.dp))
                            LockBadge(programme.premium)
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            programme.title,
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            programme.description,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.alpha(if (programmeLocked) 0.6f else 1f)
                        )
                        if (programmeLocked) {
                            Spacer(Modifier.height(14.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                PawIcon(
                                    PawIconName.Lock,
                                    modifier = Modifier.size(22.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.size(8.dp))
                                Text(
                                    "Premium programme — unlock to start",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            if (packEntry != null && !packEntry.isPlaceholder) {
                item(key = "media-pack") {
                    val sizeMb = (packEntry.estSizeMb ?: 0.0).roundToInt().coerceAtLeast(1)
                    val pct = activePackWork?.progress?.getInt(PackManager.KEY_PROGRESS, -1) ?: -1
                    val stage = activePackWork?.progress?.getString(PackManager.KEY_STAGE).orEmpty()
                    PawCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PawIcon(
                                if (packInstalled) PawIconName.Check else PawIconName.Download,
                                modifier = Modifier.size(26.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.size(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = when {
                                        packInstalled -> "HD videos & step photos ready offline"
                                        activePackWork != null && stage == "verifying" -> "Verifying download…"
                                        activePackWork != null && stage == "installing" -> "Installing media pack…"
                                        activePackWork != null -> "Downloading videos (${if (pct in 0..100) "$pct%" else "starting…"})"
                                        else -> "Offline HD videos & step photos ($sizeMb MB)"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = when {
                                        packInstalled -> "${packEntry.itemCount} stored on this phone."
                                        failedPackWork != null -> failedPackWork.outputData.getString(PackManager.KEY_ERROR)
                                            ?: "Download failed — tap to retry."
                                        else -> "Download once from Cloudflare CDN — plays offline anytime."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (activePackWork != null) {
                            Spacer(Modifier.height(12.dp))
                            PawProgressBar(
                                progress = if (pct in 0..100) pct / 100f else 0.05f,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(10.dp))
                            com.krish.pawcoach.ui.components.SecondaryButton(
                                text = "Cancel download",
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                PackManager.cancel(context, packEntry.id)
                            }
                        } else if (!packInstalled) {
                            Spacer(Modifier.height(12.dp))
                            PrimaryButton(
                                text = if (failedPackWork != null) "Retry download ($sizeMb MB)" else "Download videos ($sizeMb MB)",
                                modifier = Modifier.fillMaxWidth(),
                                icon = PawIconName.Download
                            ) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (FeatureFlags.isCdnConfigured(context)) {
                                    PackManager.enqueuePack(context, packEntry)
                                } else {
                                    nav(Route.PackManager)
                                }
                            }
                        }
                    }
                }
            }

            item(key = "progress") {
                PawCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (lessons.isEmpty()) {
                                    "Sessions coming with the full content pack"
                                } else {
                                    "$completedCount of ${lessons.size} sessions complete"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = when {
                                    lessons.isNotEmpty() && completedCount == lessons.size ->
                                        "Finished — ${dog?.name ?: "your dog"} earned the programme certificate."
                                    completedCount > 0 -> "Keep going, one day at a time."
                                    else -> "Day 1 takes just a few minutes."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (lessons.isNotEmpty()) {
                            Text(
                                text = "${(completedCount * 100) / lessons.size}%",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (lessons.isNotEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        PawProgressBar(
                            progress = completedCount.toFloat() / lessons.size.toFloat(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            if (programme.outcomes.isNotEmpty()) {
                item(key = "outcomes-title") {
                    SectionTitle(title = "What you'll achieve")
                }
                item(key = "outcomes") {
                    PawCard(modifier = Modifier.fillMaxWidth()) {
                        programme.outcomes.forEachIndexed { index, outcome ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    PawIcon(
                                        PawIconName.Check,
                                        modifier = Modifier.size(20.dp),
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Spacer(Modifier.size(12.dp))
                                Text(outcome, style = MaterialTheme.typography.bodyLarge)
                            }
                            if (index < programme.outcomes.lastIndex) {
                                Spacer(Modifier.height(14.dp))
                            }
                        }
                    }
                }
            }

            item(key = "days-title") {
                SectionTitle(title = "Day by day")
            }

            if (lessons.isEmpty()) {
                item(key = "days-empty") {
                    EmptyState(
                        title = "No sessions in this pack yet",
                        body = "This programme's sessions will appear here when the full content pack is added."
                    )
                }
            } else {
                itemsIndexed(lessons, key = { _, lesson -> "lesson-${lesson.id}" }) { index, lesson ->
                    val done = lesson.id in progress.completedLessons
                    val isCurrent = index == currentIndex
                    val lessonLocked = lesson.premium && !com.krish.pawcoach.platform.FeatureFlags.isPremiumUnlocked(ui.user.premium)
                    val sequenceLocked = !done && !isCurrent
                    PawCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(),
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            when {
                                programmeLocked || lessonLocked -> nav(Route.Paywall)
                                sequenceLocked -> lockedMessage =
                                    "Finish \"${lessons[currentIndex].title}\" first. Each day builds on the last, so ${dog?.name ?: "your dog"} is never asked for too much, too soon."
                                else -> nav(Route.Session(lesson.id))
                            }
                        }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            done -> MaterialTheme.colorScheme.primary
                                            isCurrent -> MaterialTheme.colorScheme.secondaryContainer
                                            else -> MaterialTheme.colorScheme.surfaceVariant
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                when {
                                    done -> PawIcon(
                                        PawIconName.Check,
                                        modifier = Modifier.size(26.dp),
                                        tint = MaterialTheme.colorScheme.onPrimary
                                    )
                                    lessonLocked || programmeLocked -> PawIcon(
                                        PawIconName.Lock,
                                        modifier = Modifier.size(24.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    sequenceLocked -> PawIcon(
                                        PawIconName.Lock,
                                        modifier = Modifier.size(24.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    else -> Text(
                                        text = "${lesson.day}",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                            Spacer(Modifier.size(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        lesson.title,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(Modifier.size(8.dp))
                                    LockBadge(lesson.premium)
                                }
                                Text(
                                    text = "Day ${lesson.day}  •  ${lesson.minutes} min  •  +${lesson.points} points",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = when {
                                        done -> "Complete — tap to practise again"
                                        programmeLocked || lessonLocked -> "Premium session"
                                        isCurrent -> "Up next"
                                        else -> "Unlocks after the previous session"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isCurrent && !lessonLocked) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.alpha(if (sequenceLocked) 0.65f else 1f)
                                )
                            }
                            PawIcon(
                                if (done) PawIconName.Check else PawIconName.ChevronRight,
                                modifier = Modifier.size(24.dp),
                                tint = if (done) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }

            item(key = "certificate") {
                PawCard(modifier = Modifier.fillMaxWidth(), onClick = { nav(Route.Exam) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            PawIcon(
                                PawIconName.Trophy,
                                modifier = Modifier.size(28.dp),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        Spacer(Modifier.size(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Certificate preview",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (lessons.isNotEmpty() && completedCount == lessons.size) {
                                    "${dog?.name ?: "Your dog"} completed ${programme.title}. Take the trainer exam to add the final stamp."
                                } else {
                                    "Finish every session, then pass the trainer exam to earn ${dog?.name ?: "your dog"}'s certificate stamp."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        PawIcon(PawIconName.ChevronRight, modifier = Modifier.size(24.dp))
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
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                val currentLesson = lessons.getOrNull(currentIndex)
                PrimaryButton(
                    text = when {
                        programmeLocked -> "Unlock programme"
                        lessons.isEmpty() -> "Back to training"
                        currentLesson == null -> "Take the trainer exam"
                        completedCount == 0 -> "Start Day ${currentLesson.day}"
                        else -> "Continue Day ${currentLesson.day}"
                    },
                    modifier = Modifier.fillMaxWidth(),
                    icon = when {
                        programmeLocked -> PawIconName.Lock
                        currentLesson == null && lessons.isNotEmpty() -> PawIconName.Trophy
                        else -> PawIconName.Play
                    }
                ) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    when {
                        programmeLocked -> nav(Route.Paywall)
                        lessons.isEmpty() -> back()
                        currentLesson == null -> nav(Route.Exam)
                        currentLesson.premium && !com.krish.pawcoach.platform.FeatureFlags.isPremiumUnlocked(ui.user.premium) -> nav(Route.Paywall)
                        else -> nav(Route.Session(currentLesson.id))
                    }
                }
            }
        }
    }

    lockedMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { lockedMessage = null },
            title = { Text("One step at a time") },
            text = { Text(message, style = MaterialTheme.typography.bodyLarge) },
            confirmButton = {
                TextButton(onClick = { lockedMessage = null }) { Text("Got it") }
            }
        )
    }
}

@Composable
private fun ProgrammeCard(
    programme: Programme,
    completed: Int,
    total: Int,
    locked: Boolean,
    isFavourite: Boolean,
    modifier: Modifier = Modifier,
    onFavourite: () -> Unit,
    onClick: () -> Unit
) {
    val tint = parseColour(programme.colour, MaterialTheme.colorScheme.primary)
    PawCard(modifier = modifier.fillMaxWidth(), onClick = onClick) {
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
                        .size(88.dp)
                        .alpha(if (locked) 0.55f else 1f),
                    seed = programme.id.hashCode(),
                    happy = true
                )
                Spacer(Modifier.size(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MetaPill(programme.category)
                        Spacer(Modifier.size(8.dp))
                        LockBadge(programme.premium)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        programme.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "${programme.days} days  •  ${programme.level}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FavouriteButton(
                    isFavourite = isFavourite,
                    label = if (isFavourite) {
                        "Remove ${programme.title} from favourites"
                    } else {
                        "Add ${programme.title} to favourites"
                    },
                    onClick = onFavourite
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            programme.description,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.alpha(if (locked) 0.55f else 1f)
        )
        Spacer(Modifier.height(14.dp))
        if (total > 0) {
            PawProgressBar(
                progress = completed.toFloat() / total.toFloat(),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = when {
                    locked -> "Premium — tap to unlock"
                    total == 0 -> "Sessions coming soon"
                    completed == total -> "Complete"
                    completed > 0 -> "$completed of $total sessions done"
                    else -> "$total sessions  •  start Day 1"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            PawIcon(PawIconName.ChevronRight, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun SolverRow(
    solver: Solver,
    checkedDays: Int,
    locked: Boolean,
    isFavourite: Boolean,
    modifier: Modifier = Modifier,
    onFavourite: () -> Unit,
    onClick: () -> Unit
) {
    PawCard(modifier = modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                PawIcon(
                    if (locked) PawIconName.Lock else PawIconName.Target,
                    modifier = Modifier.size(26.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(Modifier.size(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        solver.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.size(8.dp))
                    LockBadge(solver.premium)
                }
                Text(
                    text = when {
                        locked -> "Premium solver  •  ${solver.protocol.size}-day protocol"
                        checkedDays > 0 -> "$checkedDays of ${solver.protocol.size} protocol days done"
                        else -> "${solver.assessment.size}-question assessment  •  ${solver.protocol.size}-day protocol"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.alpha(if (locked) 0.6f else 1f)
                )
                if (solver.protocol.isNotEmpty() && checkedDays > 0) {
                    Spacer(Modifier.height(8.dp))
                    PawProgressBar(
                        progress = checkedDays.toFloat() / solver.protocol.size.toFloat(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            FavouriteButton(
                isFavourite = isFavourite,
                label = if (isFavourite) "Remove ${solver.title} from favourites" else "Add ${solver.title} to favourites",
                onClick = onFavourite
            )
        }
    }
}

@Composable
private fun ArticleRow(
    article: Article,
    locked: Boolean,
    isFavourite: Boolean,
    modifier: Modifier = Modifier,
    onFavourite: () -> Unit,
    onClick: () -> Unit
) {
    PawCard(modifier = modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                PawIcon(
                    if (locked) PawIconName.Lock else PawIconName.Book,
                    modifier = Modifier.size(26.dp),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            Spacer(Modifier.size(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        article.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.size(8.dp))
                    LockBadge(article.premium)
                }
                Text(
                    "${article.category}  •  ${article.minutes} min read",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                article.takeaways.firstOrNull()?.let { takeaway ->
                    Spacer(Modifier.height(4.dp))
                    Text(
                        takeaway,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.alpha(if (locked) 0.55f else 1f)
                    )
                }
            }
            FavouriteButton(
                isFavourite = isFavourite,
                label = if (isFavourite) "Remove article from favourites" else "Add article to favourites",
                onClick = onFavourite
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
    PawCard(modifier = Modifier.width(190.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.Top) {
            DogAvatar(name = breed.name, size = 60.dp)
            Spacer(Modifier.weight(1f))
            FavouriteButton(
                isFavourite = isFavourite,
                label = if (isFavourite) "Remove ${breed.name} from favourites" else "Add ${breed.name} to favourites",
                onClick = onFavourite
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            breed.name,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            "${breed.size}  •  ${breed.weight}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        Text(
            breed.temperament,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 3,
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
        DogIllustration(modifier = Modifier.size(150.dp), seed = 3, happy = true)
        Spacer(Modifier.height(20.dp))
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text(
            "Fetching training…",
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
