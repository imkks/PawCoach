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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.krish.pawcoach.data.CommandItem
import com.krish.pawcoach.data.MediaWiring
import com.krish.pawcoach.ui.components.CommandPackImage
import com.krish.pawcoach.data.InsightsV2
import com.krish.pawcoach.data.SearchFilters
import com.krish.pawcoach.data.SearchItemType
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

/**
 * Command how-to dialog: commands have no detail route, so search and
 * collection results open the same how-to Train shows instead of dead-ending.
 */
@Composable
internal fun CommandHowToDialog(
    command: CommandItem?,
    isFavourite: Boolean = false,
    onToggleFavourite: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    if (command == null) return
    // Save parity with the Train command dialog: a command found via
    // Search/Collections could not be saved from where it was found.
    val dismiss: (@Composable () -> Unit)? = onToggleFavourite?.let { toggle ->
        {
            TextButton(onClick = toggle) {
                Text(if (isFavourite) "Saved" else "Save")
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(command.name) },
        text = {
            Column {
                // The 512px command cover: 48 published in woofz-media,
                // the 22 screens-only commands from scene-media.all
                // (Canvas fallback until that pack uploads).
                // Boost: the owner opened this command now.
                if (MediaWiring.hasCommandMedia(command.id)) {
                    // Demo video slot (demo-video.all placeholder
                    // until upload): the command cover below is the
                    // fallback, the muted looping demo swaps in
                    // live once the pack lands.
                    val demo = MediaWiring.demoVideoForCommand(command.id)
                    if (demo != null) {
                        DemoVideoSlot(
                            kind = demo.kind,
                            id = demo.id,
                            title = command.name,
                            modifier = Modifier.fillMaxWidth().height(180.dp)
                                .clip(RoundedCornerShape(14.dp)),
                            fallback = { slotModifier ->
                                CommandPackImage(
                                    commandId = command.id,
                                    icon = false,
                                    contentDescription = command.name,
                                    title = command.name,
                                    modifier = slotModifier
                                )
                            }
                        )
                    } else {
                        CommandPackImage(
                            commandId = command.id,
                            icon = false,
                            contentDescription = command.name,
                            title = command.name,
                            modifier = Modifier.fillMaxWidth().height(180.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                }
                Text(
                    listOf(command.level, "${command.minutes} min")
                        .filter { it.isNotBlank() }.joinToString("  •  "),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(12.dp))
                Text(command.how, style = MaterialTheme.typography.bodyLarge)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Got it") }
        },
        dismissButton = dismiss
    )
}

/**
 * Open a search/collection result only if it still resolves in the
 * loaded pack. Unknown kinds used to push a second Search route on top
 * of Search (swallowed by the duplicate guard = dead tap) or do
 * nothing at all; a stale command id opened no dialog. Both now fail
 * visibly instead of silently.
 */
private fun openCatalogueResult(
    content: com.krish.pawcoach.data.ContentPack,
    kind: String,
    id: String,
    nav: (Route) -> Unit,
    onCommand: (CommandItem) -> Unit,
    onMissing: () -> Unit
) {
    when (kind.lowercase()) {
        "programme" ->
            if (content.programme(id) != null) nav(Route.ProgrammeDetail(id)) else onMissing()
        "lesson" ->
            if (content.lesson(id) != null) nav(Route.Session(id)) else onMissing()
        "command" ->
            content.commands.firstOrNull { it.id == id }?.let(onCommand) ?: onMissing()
        "article" ->
            if (content.article(id) != null) nav(Route.ArticleDetail(id)) else onMissing()
        "breed" ->
            if (content.breed(id) != null) nav(Route.BreedDetail(id)) else onMissing()
        "solver" ->
            if (content.solver(id) != null) nav(Route.SolverDetail(id)) else onMissing()
        else -> onMissing()
    }
}

@Composable
fun CatalogueSearchRoute(vm: PawViewModel, nav: (Route) -> Unit, back: () -> Unit) {
    val ui by vm.state.collectAsStateWithLifecycle()
    // Full-catalogue index built once per pack; every keystroke queries all
    // of it (no 400-row cap, bucket lessons included, empty/bucket
    // programmes excluded). See SearchV2.CatalogueIndex.
    val index = remember(ui.content) { SearchV2.index(ui.content) }
    var selectedCommand by remember { mutableStateOf<CommandItem?>(null) }
    val context = LocalContext.current
    CatalogueSearchScreen(
        onOpenResult = { kind, id ->
            openCatalogueResult(
                ui.content, kind, id, nav,
                onCommand = { selectedCommand = it },
                onMissing = {
                    Toast.makeText(context, "That item is no longer in the pack", Toast.LENGTH_SHORT).show()
                }
            )
        },
        onBack = back,
        sampleResults = emptyList(),
        resultsFor = { query, kind ->
            val type = kind?.let { name ->
                SearchItemType.entries.firstOrNull {
                    it.name.equals(name, ignoreCase = true)
                }
            }
            index.search(
                query,
                SearchFilters(types = if (type == null) emptySet() else setOf(type)),
                limit = Int.MAX_VALUE
            ).map { r ->
                SearchItemUi(
                    id = r.id,
                    kind = r.type.name.lowercase().replaceFirstChar { it.uppercase() },
                    title = r.title,
                    subtitle = r.subtitle,
                    meta = r.category,
                    premium = r.premium,
                    note = r.note,
                    programmeId = r.programmeId,
                    coverLessonId = r.coverLessonId
                )
            }
        }
    )
    CommandHowToDialog(
        selectedCommand,
        isFavourite = selectedCommand?.id in ui.user.activeProgress().favourites,
        onToggleFavourite = selectedCommand?.let { command ->
            { vm.toggleFavourite(command.id) }
        }
    ) { selectedCommand = null }
}

@Composable
fun CollectionsRoute(vm: PawViewModel, nav: (Route) -> Unit, back: () -> Unit) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val progress = ui.user.activeProgress()
    var selectedCommand by remember { mutableStateOf<CommandItem?>(null) }
    val context = LocalContext.current
    val collections = remember(ui.content) {
        SearchV2.collections().map { def ->
            CollectionUi(def.id, def.title, def.description, SearchV2.resolveCollection(ui.content, def, 50).size)
        }
    }
    val favourites = remember(ui.content, progress.favourites) {
        SearchV2.favouriteResults(ui.content, progress.favourites).map {
            FavouriteUi(
                it.id, it.type.name, it.title, it.subtitle,
                programmeId = it.programmeId, coverLessonId = it.coverLessonId
            )
        }
    }
    CollectionsScreen(
        collections = collections,
        favourites = favourites,
        // NOTE: a collection tap still lands on generic Search and loses
        // the collection (Route.Search carries no collection id, and
        // Collections itself currently has no entry door). Documented
        // for the coordinator in v5-lanes/1-navigation.md.
        onOpenCollection = { nav(Route.Search) },
        onOpenFavourite = { kind, id ->
            openCatalogueResult(
                ui.content, kind, id, nav,
                onCommand = { selectedCommand = it },
                onMissing = {
                    Toast.makeText(context, "That item is no longer in the pack", Toast.LENGTH_SHORT).show()
                }
            )
        },
        onRemoveFavourite = { vm.toggleFavourite(it) },
        onBack = back
    )
    CommandHowToDialog(
        selectedCommand,
        isFavourite = selectedCommand?.id in progress.favourites,
        onToggleFavourite = selectedCommand?.let { command ->
            { vm.toggleFavourite(command.id) }
        }
    ) { selectedCommand = null }
}

@Composable
fun PuppyCalendarRoute(vm: PawViewModel, nav: (Route) -> Unit, back: () -> Unit) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val dog = ui.user.activeDog()
    PuppyCalendarScreen(
        currentWeek = 10,
        dogName = dog?.name ?: "Your puppy",
        breedId = MediaWiring.breedIdForName(dog?.breed, ui.content.breeds),
        breedName = dog?.breed ?: "",
        // Was nav(Main(Train)): the calendar's fake "puppy-week-N" id was
        // ignored and the whole stack was cleared to the Train tab top,
        // losing the owner's place and never opening a lesson. Open the
        // real Puppy course instead; its Continue button is the lesson.
        // (No week->lesson mapping exists in the source content, so none
        // is invented here.)
        onOpenLesson = {
            if (ui.content.programme(com.krish.pawcoach.data.CurriculumPath.PUPPY) != null) {
                nav(Route.ProgrammeDetail(com.krish.pawcoach.data.CurriculumPath.PUPPY))
            } else {
                nav(Route.Main(com.krish.pawcoach.ui.Tab.Train))
            }
        },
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
                id = b.id,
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
        AudioTrackUi("trainer-2", "Trainer tip: calm greetings", "PLACEHOLDER track — real audio in audio pack", 210),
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
    // Auto-download only: opening this screen moves the lesson's pack to
    // the front of the background queue by itself. No download button,
    // no toast — the player shows one short line until the file lands,
    // then plays. (Boost no-ops when installed/off/paused/failed.)
    LaunchedEffect(lessonId, matchingPackId) {
        val packId = matchingPackId
        if (packId != null && packEntry != null && !packEntry.isPlaceholder &&
            FeatureFlags.isCdnConfigured(context)
        ) {
            withContext(Dispatchers.IO) {
                com.krish.pawcoach.platform.AutoDownloads.boost(context, packId)
            }
        }
    }

    LessonVideoPlayer(
        title = lesson?.title ?: "Lesson video",
        videoUri = videoFile?.let { android.net.Uri.fromFile(it).toString() },
        // No fabricated chapter timestamps: GoDog step seek keys
        // (animationStart/EndKey) were dropped in conversion, so there is
        // nothing truthful to seek with yet. Empty = no chapter list.
        chapters = emptyList(),
        videoExpected = matchingPackId != null || videoFile != null,
        onBack = back,
        // Mark-complete from the player: placeholder/unknown lessons
        // complete nothing (completeLesson also guards), and Back
        // returns to the Session (its reps/page are saveable state,
        // restored by MainActivity's per-route holder).
        onComplete = {
            if (lesson != null &&
                !com.krish.pawcoach.data.PlaceholderLessons.isPlaceholder(lesson)
            ) {
                vm.completeLesson(lessonId, "just right")
            }
            back()
        }
    )
}
