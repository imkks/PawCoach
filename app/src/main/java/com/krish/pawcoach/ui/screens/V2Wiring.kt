package com.krish.pawcoach.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.krish.pawcoach.PawViewModel
import com.krish.pawcoach.data.InsightsV2
import com.krish.pawcoach.data.PackRegistry
import com.krish.pawcoach.data.SearchV2
import com.krish.pawcoach.platform.FeatureFlags
import com.krish.pawcoach.platform.MediaEngine
import com.krish.pawcoach.platform.PackManager
import com.krish.pawcoach.platform.ShareExport
import com.krish.pawcoach.ui.Route
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter

// Coordinator wiring: real catalogue/state -> Lane C screens, Lane D engines.

@Composable
fun PackManagerRoute(vm: PawViewModel, back: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var installed by remember { mutableStateOf<Set<String>>(emptySet()) }
    var storageMb by remember { mutableStateOf(0) }
    var refresh by remember { mutableStateOf(0) }
    LaunchedEffect(refresh) {
        withContext(Dispatchers.IO) {
            installed = PackManager.installedPacks(context).map { it.id }.toSet()
            storageMb = (PackManager.storageUsedBytes(context) / 1_000_000L).toInt()
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { PackManager.importPackFromUri(context, uri) }.getOrNull() != null
            }
            Toast.makeText(context, if (ok) "Pack imported and verified" else "Pack import failed — check file/checksum", Toast.LENGTH_LONG).show()
            refresh++
        }
    }
    val packs = remember(installed) {
        PackRegistry.builtIn().entries.map { e ->
            PackUi(
                id = e.id, title = e.name,
                subtitle = "${e.contentType} • ${e.delivery} • PLACEHOLDER until content list lands",
                sizeMb = (e.estSizeMb ?: 0.0).toInt(),
                state = when {
                    e.delivery == "bundled" -> PackState.Bundled
                    e.id in installed -> PackState.Installed
                    else -> PackState.NotDownloaded
                },
                version = e.version,
                premium = e.freeOrPremium.contains("premium", true)
            )
        }
    }
    PackManagerScreen(
        packs = packs,
        onDownload = { pack ->
            if (FeatureFlags.isCdnConfigured()) {
                PackManager.enqueueDownload(context, pack.id)
                Toast.makeText(context, "Download started — one-time, then offline", Toast.LENGTH_SHORT).show()
            } else {
                // Placeholder mode: install a local dummy pack so the full
                // download/verify/install/delete flow is testable with no server.
                scope.launch {
                    withContext(Dispatchers.IO) { runCatching { PackManager.installPlaceholderPack(context, pack.id) } }
                    Toast.makeText(context, "PLACEHOLDER pack installed (CDN not configured yet)", Toast.LENGTH_LONG).show()
                    refresh++
                }
            }
        },
        onDelete = { pack ->
            scope.launch { withContext(Dispatchers.IO) { PackManager.deletePack(context, pack.id) }; refresh++ }
        },
        onImport = { importLauncher.launch(arrayOf("application/zip", "application/octet-stream")) },
        storageUsedMb = storageMb,
        onBack = back
    )
}

@Composable
fun CatalogueSearchRoute(vm: PawViewModel, nav: (Route) -> Unit, back: () -> Unit) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val items = remember(ui.content) {
        // Real catalogue via SearchV2 browse mode (blank query), capped for UI.
        SearchV2.searchCatalogue(ui.content, "", limit = 400).map { r ->
            SearchItemUi(r.id, r.type.name.lowercase().replaceFirstChar { it.uppercase() }, r.title, r.subtitle, r.category, r.premium)
        }
    }
    CatalogueSearchScreen(
        onOpenResult = { kind, id ->
            when (kind.lowercase()) {
                "programme" -> nav(Route.ProgrammeDetail(id))
                "lesson" -> nav(Route.Session(id))
                "article" -> nav(Route.ArticleDetail(id))
                "breed" -> nav(Route.BreedDetail(id))
                "solver" -> nav(Route.SolverDetail(id))
                else -> nav(Route.Search)
            }
        },
        onBack = back,
        sampleResults = items
    )
}

@Composable
fun CollectionsRoute(vm: PawViewModel, nav: (Route) -> Unit, back: () -> Unit) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val progress = ui.user.activeProgress()
    val collections = remember(ui.content) {
        SearchV2.collections().map { def ->
            CollectionUi(def.id, def.title, def.description, SearchV2.resolveCollection(ui.content, def, 50).size)
        }
    }
    val favourites = remember(ui.content, progress.favourites) {
        SearchV2.favouriteResults(ui.content, progress.favourites).map {
            FavouriteUi(it.id, it.type.name, it.title, it.subtitle)
        }
    }
    CollectionsScreen(
        collections = collections,
        favourites = favourites,
        onOpenCollection = { nav(Route.Search) },
        onOpenFavourite = { kind, id ->
            when (kind.lowercase()) {
                "programme" -> nav(Route.ProgrammeDetail(id))
                "lesson" -> nav(Route.Session(id))
                "article" -> nav(Route.ArticleDetail(id))
                "breed" -> nav(Route.BreedDetail(id))
                "solver" -> nav(Route.SolverDetail(id))
            }
        },
        onRemoveFavourite = { vm.toggleFavourite(it) },
        onBack = back
    )
}

@Composable
fun PuppyCalendarRoute(vm: PawViewModel, nav: (Route) -> Unit, back: () -> Unit) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val dog = ui.user.activeDog()
    PuppyCalendarScreen(
        currentWeek = 10,
        dogName = dog?.name ?: "Your puppy",
        onOpenLesson = { nav(Route.Main(com.krish.pawcoach.ui.Tab.Train)) },
        onBack = back
    )
}

@Composable
fun BehaviourDiaryRoute(vm: PawViewModel, back: () -> Unit) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val dog = ui.user.activeDog()
    val fmt = DateTimeFormatter.ofPattern("d MMM")
    val entries = ui.user.diary.filter { dog == null || it.dogId == dog.id }.map {
        DiaryEntryUi(it.id, LocalDate.ofEpochDay(it.epochDay).format(fmt), it.title, it.note, 3)
    }
    val insights = remember(ui.user.diary) {
        val v2 = ui.user.diary.map { InsightsV2.fromDiaryEntry(it) }
        InsightsV2.diaryInsights(v2, dog?.name ?: "Your dog").insights.map { InsightUi("Pattern", it) }
    }
    BehaviourDiaryScreen(
        entries = entries,
        onAdd = { tag, note, intensity -> vm.addDiary(tag, "$note (intensity $intensity/5)") },
        insights = insights,
        onBack = back
    )
}

@Composable
fun GamesRoute(vm: PawViewModel, back: () -> Unit) {
    val ui by vm.state.collectAsStateWithLifecycle()
    GamesScreen(dogName = ui.user.activeDog()?.name ?: "your dog", onBack = back)
}

@Composable
fun BreedIdRoute(vm: PawViewModel, nav: (Route) -> Unit, back: () -> Unit) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val breeds = remember(ui.content) {
        ui.content.breeds.take(60).map {
            BreedQuizUi(it.name, "PLACEHOLDER clue — size ${it.size.ifBlank { "varies" }}, energy ${it.energy}/5", it.temperament.ifBlank { "PLACEHOLDER temperament" }, it.size)
        }
    }
    BreedIdQuizScreen(breeds = breeds, onOpenBreed = { name ->
        ui.content.breeds.firstOrNull { it.name == name }?.let { nav(Route.BreedDetail(it.id)) }
    }, onBack = back)
}

@Composable
fun FamilyShareRoute(vm: PawViewModel, back: () -> Unit) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val dog = ui.user.activeDog()
    val code = if (dog != null) ShareExport.familyShareCode(dog, ui.user.activeProgress()) else "PAW-PLACEHOLDER"
    FamilyShareScreen(
        shareCode = code,
        onCopyCode = { },
        onShareCode = { ShareExport.shareText(context, it, "PawCoach family code") },
        onImportCode = { input -> input.trim().length >= 8 },
        onBack = back
    )
}

@Composable
fun MomentsRoute(vm: PawViewModel, back: () -> Unit) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val fmt = DateTimeFormatter.ofPattern("d MMM")
    val moments = ui.user.diary.map { MomentUi(it.id, LocalDate.ofEpochDay(it.epochDay).format(fmt), it.title, it.note, false) }
    MomentsScreen(
        moments = moments,
        onAddNote = { title, note -> vm.addDiary(title, note) },
        onPickPhoto = { },
        onBack = back
    )
}

@Composable
fun TrainerAudioRoute(vm: PawViewModel, back: () -> Unit) {
    val context = LocalContext.current
    val engine = remember { MediaEngine() }
    DisposableEffect(engine) { onDispose { engine.release() } }
    val tracks = listOf(
        AudioTrackUi("trainer-1", "Trainer tip: reward timing", "PLACEHOLDER track — real audio in audio pack", 180),
        AudioTrackUi("trainer-2", "Trainer tip: calm greetings", "PLACEHOLDER track — real audio in audio pack", 210, premium = true),
        AudioTrackUi("soothe-1", "Soothing sounds: rain", "PLACEHOLDER generated tone until sounds pack", 600),
        AudioTrackUi("soothe-2", "Soothing sounds: heartbeat", "PLACEHOLDER generated tone until sounds pack", 600)
    )
    TrainerAudioScreen(
        tracks = tracks,
        onPlayToggle = { trackId, playing ->
            if (playing) engine.playTrack(context, trackId) else engine.pause()
        },
        onBack = back
    )
}

@Composable
fun WellnessTrendsRoute(vm: PawViewModel, back: () -> Unit) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val dog = ui.user.activeDog()
    val fmt = DateTimeFormatter.ofPattern("d MMM")
    val wellness = ui.user.wellness.filter { dog == null || it.dogId == dog.id }
        .map { TrendPointUi(LocalDate.ofEpochDay(it.epochDay).format(fmt), it.score.toFloat()) }
    val weights = ui.user.weights.filter { dog == null || it.dogId == dog.id }
        .map { TrendPointUi(LocalDate.ofEpochDay(it.epochDay).format(fmt), it.kg.toFloat()) }
    WellnessTrendsScreen(points = wellness, weightPoints = weights, dogName = dog?.name ?: "Your dog", onBack = back)
}

@Composable
fun LessonVideoRoute(vm: PawViewModel, lessonId: String, nav: (Route) -> Unit, back: () -> Unit) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lesson = ui.content.lesson(lessonId)
    val videoFile = remember(lessonId) { MediaEngine.resolveLessonVideo(context, lessonId) }
    LessonVideoPlayer(
        title = lesson?.title ?: "Lesson video",
        videoUri = videoFile?.let { android.net.Uri.fromFile(it).toString() },
        chapters = (lesson?.steps?.mapIndexed { i, s -> ChapterUi(s.title.ifBlank { "Step ${i + 1}" }, i * 60) }
            ?: v2PlaceholderChapters()),
        captionsAvailable = false,
        onBack = back,
        onComplete = { vm.completeLesson(lessonId, "just right"); back() },
        onDownloadPack = { nav(Route.PackManager) },
        onPip = { }
    )
}
