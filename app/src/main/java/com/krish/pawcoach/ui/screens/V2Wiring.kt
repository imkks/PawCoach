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
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.krish.pawcoach.PawViewModel
import com.krish.pawcoach.data.InsightsV2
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
import kotlin.math.roundToInt

// Coordinator wiring: real catalogue/state -> Lane C screens, Lane D engines.

@Composable
fun PackManagerRoute(vm: PawViewModel, back: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val registry = remember(context) { PackManager.loadManifest(context) }
    var installed by remember { mutableStateOf<Map<String, com.krish.pawcoach.platform.InstalledPack>>(emptyMap()) }
    var storageMb by remember { mutableStateOf(0) }
    var refresh by remember { mutableStateOf(0) }
    val workInfos by remember(context) {
        WorkManager.getInstance(context.applicationContext)
            .getWorkInfosByTagFlow("pack-download")
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    // Refresh installed pack list whenever a download finishes or user deletes/imports.
    val finishedCount = workInfos.count { it.state.isFinished }
    LaunchedEffect(refresh, finishedCount) {
        withContext(Dispatchers.IO) {
            installed = PackManager.installedPacks(context).associateBy { it.id }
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
    val activeWorkByPack = remember(workInfos, registry) {
        val map = mutableMapOf<String, WorkInfo>()
        registry.entries.forEach { e ->
            val matches = workInfos.filter { wi ->
                wi.tags.contains("pack-${e.id}") ||
                    wi.outputData.getString(PackManager.KEY_PACK_ID) == e.id ||
                    wi.progress.getString(PackManager.KEY_PACK_ID) == e.id
            }
            // Prefer an active (RUNNING/ENQUEUED) work item, otherwise the latest non-cancelled one.
            val best = matches.firstOrNull {
                it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED
            } ?: matches.lastOrNull { it.state != WorkInfo.State.CANCELLED }
            if (best != null) map[e.id] = best
        }
        map
    }
    val packs = remember(installed, workInfos, registry) {
        registry.entries.map { e ->
            val inst = installed[e.id]
            val wi = activeWorkByPack[e.id]
            val isRunning = wi?.state == WorkInfo.State.RUNNING || wi?.state == WorkInfo.State.ENQUEUED
            val isFailed = inst == null && wi?.state == WorkInfo.State.FAILED
            val progressPct = wi?.progress?.getInt(PackManager.KEY_PROGRESS, -1) ?: -1
            val stage = wi?.progress?.getString(PackManager.KEY_STAGE).orEmpty()
            val subtitle = when {
                e.isBundled -> e.itemCount.ifBlank { "Bundled in app" }
                !e.isPlaceholder -> "${e.itemCount.ifBlank { e.contentType }} • Cloudflare R2"
                else -> "${e.contentType} • Planned pack"
            }
            PackUi(
                id = e.id,
                title = e.name,
                subtitle = subtitle,
                sizeMb = (e.estSizeMb ?: 0.0).roundToInt(),
                state = when {
                    e.isBundled -> PackState.Bundled
                    isRunning -> PackState.Downloading
                    inst != null -> PackState.Installed
                    isFailed -> PackState.Error
                    else -> PackState.NotDownloaded
                },
                progress = if (progressPct in 0..100) progressPct / 100f else 0f,
                version = e.version,
                premium = e.isPremium,
                error = if (isFailed) wi?.outputData?.getString(PackManager.KEY_ERROR) ?: "Download failed" else null,
                readyOnCdn = !e.isPlaceholder,
                stage = stage
            )
        }
    }
    PackManagerScreen(
        packs = packs,
        onDownload = { pack ->
            val entry = registry.byId(pack.id)
            if (FeatureFlags.isCdnConfigured(context) && entry != null && !entry.isPlaceholder) {
                PackManager.enqueuePack(context, entry)
                Toast.makeText(context, "Downloading ${entry.name} from Cloudflare R2…", Toast.LENGTH_SHORT).show()
            } else if (!FeatureFlags.isCdnConfigured(context)) {
                scope.launch {
                    withContext(Dispatchers.IO) { runCatching { PackManager.installPlaceholderPack(context, pack.id) } }
                    Toast.makeText(context, "Test pack installed locally (set Cloudflare R2 URL in Settings for real downloads)", Toast.LENGTH_LONG).show()
                    refresh++
                }
            } else {
                Toast.makeText(context, "This pack is planned and not uploaded to CDN yet", Toast.LENGTH_LONG).show()
            }
        },
        onCancel = { pack ->
            PackManager.cancel(context, pack.id)
            Toast.makeText(context, "Cancelled ${pack.title}", Toast.LENGTH_SHORT).show()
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
        val enriched = ui.content.breeds.filter { it.size.isNotBlank() && it.temperament.isNotBlank() }
        val pool = if (enriched.size >= 10) enriched else ui.content.breeds
        pool.take(120).map { b ->
            val energyWord = when {
                b.energy >= 4 -> "high energy"
                b.energy <= 2 -> "calm energy"
                else -> "moderate energy"
            }
            val barkWord = when {
                b.barking >= 4 -> "vocal"
                b.barking <= 2 -> "quiet"
                else -> "moderate barker"
            }
            val clue = "${b.size.ifBlank { "Medium" }} breed · $energyWord (${b.energy}/5) · " +
                "trainability ${b.trainability}/5 · $barkWord"
            BreedQuizUi(
                name = b.name,
                clue = clue,
                temperament = b.temperament.ifBlank { "Companion dog" },
                size = b.size.ifBlank { "Medium" }
            )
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
    val matchingPackId = remember(lesson?.programmeId) {
        lesson?.programmeId?.let { PackManager.packIdForProgramme(it) }
    }
    val packEntry = remember(matchingPackId) {
        matchingPackId?.let { PackManager.loadManifest(context).byId(it) }
    }
    val workInfos by remember(context, matchingPackId) {
        WorkManager.getInstance(context.applicationContext)
            .getWorkInfosByTagFlow(matchingPackId?.let { "pack-$it" } ?: "pack-download")
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val finishedCount = workInfos.count { it.state.isFinished }
    var videoFile by remember(lessonId) { mutableStateOf(MediaEngine.resolveLessonVideo(context, lessonId)) }
    LaunchedEffect(lessonId, finishedCount) {
        videoFile = withContext(Dispatchers.IO) { MediaEngine.resolveLessonVideo(context, lessonId) }
    }
    val activeWork = workInfos.firstOrNull {
        it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED
    }
    val downloadProgress = activeWork?.progress?.getInt(PackManager.KEY_PROGRESS, -1) ?: -1

    LessonVideoPlayer(
        title = lesson?.title ?: "Lesson video",
        videoUri = videoFile?.let { android.net.Uri.fromFile(it).toString() },
        chapters = (lesson?.steps?.mapIndexed { i, s -> ChapterUi(s.title.ifBlank { "Step ${i + 1}" }, i * 20) }
            ?: v2PlaceholderChapters()),
        captionsAvailable = false,
        onBack = back,
        onComplete = { vm.completeLesson(lessonId, "just right"); back() },
        onDownloadPack = {
            if (packEntry != null && !packEntry.isPlaceholder && FeatureFlags.isCdnConfigured(context)) {
                if (activeWork == null) {
                    PackManager.enqueuePack(context, packEntry)
                    Toast.makeText(
                        context,
                        "Downloading ${packEntry.name} (${packEntry.estSizeMb?.roundToInt() ?: 0} MB)… video will appear automatically when ready",
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    val pctText = if (downloadProgress in 0..100) "$downloadProgress%" else "in progress"
                    Toast.makeText(context, "Download already $pctText…", Toast.LENGTH_SHORT).show()
                }
            } else {
                nav(Route.PackManager)
            }
        },
        onPip = { }
    )
}
