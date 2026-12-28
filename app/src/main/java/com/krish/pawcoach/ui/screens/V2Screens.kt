package com.krish.pawcoach.ui.screens

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.krish.pawcoach.data.MediaWiring
import com.krish.pawcoach.data.SceneMedia
import com.krish.pawcoach.ui.art.DogAvatar
import com.krish.pawcoach.ui.art.PawIcon
import com.krish.pawcoach.ui.art.PawIconName
import com.krish.pawcoach.ui.art.PawPrint
import com.krish.pawcoach.ui.components.ArticlePackImage
import com.krish.pawcoach.ui.components.BreedPackImage
import com.krish.pawcoach.ui.components.CommandPackImage
import com.krish.pawcoach.ui.components.EmptyState
import com.krish.pawcoach.ui.components.LessonCoverPackImage
import com.krish.pawcoach.ui.components.PrimaryButton
import com.krish.pawcoach.ui.components.ProgrammeCoverPackImage
import com.krish.pawcoach.ui.components.ProgressRing
import com.krish.pawcoach.ui.components.ScreenHeader
import com.krish.pawcoach.ui.components.SecondaryButton
import com.krish.pawcoach.ui.components.ScenePackImage
import com.krish.pawcoach.ui.components.SolverPackImage
import com.krish.pawcoach.ui.components.SectionTitle
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * PawCoach v2 screens (Lane C).
 *
 * Self-contained composables: parameters + callbacks only, no ViewModel.
 * The coordinator wires navigation and real data. Every screen works with
 * its default arguments, which are clearly-labelled placeholder content so
 * the UI can be reviewed before Krish's Woofz/GoDog exports land. Passing
 * an empty list shows the designed empty state instead.
 *
 * Design rules held throughout (Lane C): field notebook, flat fills from
 * the theme only (Biscuit & Berry via Lane A), one hero per screen,
 * weights 400/500, sentence case, 48dp minimum targets, no emoji.
 * Search is grouped by type with counts and compact rows.
 */

// ---------------------------------------------------------------------------
// UI models (deliberately decoupled from data/ pack types; map at wiring)
// ---------------------------------------------------------------------------

enum class PackState { Bundled, NotDownloaded, Downloading, Installed, UpdateAvailable, Error }

data class PackUi(
    val id: String,
    val title: String,
    val subtitle: String,
    val sizeMb: Int,
    val state: PackState,
    val progress: Float = 0f,
    val version: String = "",
    val premium: Boolean = false,
    val error: String? = null,
    val readyOnCdn: Boolean = true,
    val stage: String = ""
)

data class SearchItemUi(
    val id: String,
    val kind: String, // Programme | Lesson | Command | Article | Breed | Solver
    val title: String,
    val subtitle: String,
    val meta: String = "",
    val premium: Boolean = false,
    /** PawCoach-added honesty label (e.g. "Not ready yet"); "" if none. */
    val note: String = "",
    /** Owning programme for lesson rows (cover pack lookup). */
    val programmeId: String = "",
    /** First lesson id for programme rows (cover reuse). */
    val coverLessonId: String = ""
)

data class CollectionUi(
    val id: String,
    val title: String,
    val subtitle: String,
    val count: Int,
    val tintIndex: Int = 0
)

data class FavouriteUi(
    val id: String,
    val kind: String,
    val title: String,
    val subtitle: String,
    val programmeId: String = "",
    val coverLessonId: String = ""
)

data class DiaryEntryUi(
    val id: String,
    val dateLabel: String,
    val tag: String,
    val note: String,
    val intensity: Int = 3 // 1 calm .. 5 intense
)

data class InsightUi(val title: String, val body: String)

data class BreedQuizUi(
    val name: String,
    val clue: String,
    val temperament: String,
    val size: String,
    /** Breed id for the photo question; blank for placeholder breeds. */
    val id: String = ""
)

data class MomentUi(
    val id: String,
    val dateLabel: String,
    val title: String,
    val note: String,
    val hasPhoto: Boolean = false
)

data class AudioTrackUi(
    val id: String,
    val title: String,
    val subtitle: String,
    val durationSec: Int,
    val premium: Boolean = false
)

data class TrendPointUi(val label: String, val value: Float)

// ---------------------------------------------------------------------------
// Placeholder sample data (replace with real packs; labelled in the UI)
// ---------------------------------------------------------------------------

fun v2PlaceholderPacks(): List<PackUi> = listOf(
    PackUi("core.en", "Core catalogue", "English", 58, PackState.Bundled, version = "2.0"),
    PackUi("video.puppy-foundations", "Puppy Foundations video", "12 videos", 142, PackState.Installed, version = "1.3"),
    PackUi("video.recall-mastery", "Recall Mastery video", "9 videos", 118, PackState.UpdateAvailable, version = "1.1"),
    PackUi("video.loose-lead", "Loose-Lead Walking video", "8 videos", 96, PackState.NotDownloaded),
    PackUi("breeds.media", "Breed guide photos", "815 breeds", 210, PackState.NotDownloaded),
    PackUi("lang.ru", "Russian language pack", "Russian", 34, PackState.Error, error = "Interrupted. Retry."),
    PackUi("audio.trainer-tips", "Trainer-tips audio", "24 lessons", 47, PackState.NotDownloaded)
)

fun v2PlaceholderSearchItems(): List<SearchItemUi> = listOf(
    SearchItemUi("prog-puppy", "Programme", "Puppy Foundations", "30 days", "12 lessons", false),
    SearchItemUi("prog-recall", "Programme", "Recall Mastery", "Recall", "9 lessons", true),
    SearchItemUi("les-name", "Lesson", "Name recognition", "Day 1", "4 min", false),
    SearchItemUi("les-settle", "Lesson", "Settle on a mat", "Settle", "6 min", true),
    SearchItemUi("cmd-sit", "Command", "Sit", "Core", "3 min", false),
    SearchItemUi("cmd-leave", "Command", "Leave it", "Impulse control", "5 min", false),
    SearchItemUi("art-barking", "Article", "Why dogs bark at the door", "Trigger, then training", "4 min read", false),
    SearchItemUi("art-puppy-sleep", "Article", "How much sleep puppies need", "Sleep", "3 min read", false),
    SearchItemUi("breed-lab", "Breed", "Labrador Retriever", "Friendly, eager", "Large", false),
    SearchItemUi("breed-border", "Breed", "Border Collie", "Brilliant, intense", "Medium", false)
)

fun v2PlaceholderCollections(): List<CollectionUi> = listOf(
    CollectionUi("col-first-week", "First week home", "Puppy", 14, 0),
    CollectionUi("col-calm", "Calm dog toolkit", "Settle", 11, 1),
    CollectionUi("col-walks", "Better walks", "Lead, recall", 16, 2),
    CollectionUi("col-tricks", "Trick school", "Tricks", 22, 3),
    CollectionUi("col-rainy", "Rainy-day brain games", "Indoors", 9, 4),
    CollectionUi("col-senior", "Senior dog care", "Senior", 8, 5)
)

fun v2PlaceholderFavourites(): List<FavouriteUi> = listOf(
    FavouriteUi("prog-puppy", "Programme", "Puppy Foundations", "Day 4 of 12"),
    FavouriteUi("cmd-leave", "Command", "Leave it", "Foundation command"),
    FavouriteUi("art-barking", "Article", "Why dogs bark at the door", "4 min read")
)

fun v2PlaceholderDiary(): List<DiaryEntryUi> = listOf(
    DiaryEntryUi("d1", "Today, 07:40", "Barking", "Postman. Settled, 2 min.", 4),
    DiaryEntryUi("d2", "Yesterday, 18:15", "Pulling", "Pulled to dog, park gate.", 3),
    DiaryEntryUi("d3", "Yesterday, 09:02", "Calm win", "Mat at breakfast. First.", 1)
)

fun v2PlaceholderBreeds(): List<BreedQuizUi> = listOf(
    BreedQuizUi("Labrador Retriever", "Retriever. Food-driven.", "Friendly, outgoing, eager", "Large"),
    BreedQuizUi("Border Collie", "Herding. Intense stare.", "Brilliant, intense, workaholic", "Medium"),
    BreedQuizUi("French Bulldog", "Bat ears. Compact.", "Playful, stubborn, cuddly", "Small"),
    BreedQuizUi("German Shepherd", "Herding, police work.", "Loyal, confident, watchful", "Large"),
    BreedQuizUi("Beagle", "Scent hound. Baying.", "Merry, curious, nose-led", "Medium"),
    BreedQuizUi("Shiba Inu", "Japanese spitz. Independent.", "Bold, independent, clean", "Medium"),
    BreedQuizUi("Golden Retriever", "Gundog. Gentle mouth.", "Kind, patient, eager to please", "Large"),
    BreedQuizUi("Dachshund", "Long body, short legs.", "Brave, stubborn, comic", "Small")
)

fun v2PlaceholderMoments(): List<MomentUi> = listOf(
    MomentUi("m1", "Today", "First mat settle", "Mat, breakfast.", hasPhoto = true),
    MomentUi("m2", "Yesterday", "Park gate focus", "Looked, no lunge.", hasPhoto = true),
    MomentUi("m3", "Mon", "New harness day", "Harness, calm."),
    MomentUi("m4", "Sun", "Beach recall", "Recall, seagulls. Twice.", hasPhoto = true)
)

fun v2PlaceholderTracks(): List<AudioTrackUi> = listOf(
    AudioTrackUi("t1", "The 3-second rule", "Timing", 214),
    AudioTrackUi("t2", "Reading body language", "Stress signals", 326),
    AudioTrackUi("t3", "Loose-lead reset", "Pulling", 268),
    AudioTrackUi("t4", "Puppy biting, explained", "Calm fix", 301),
    AudioTrackUi("t5", "Building a recall that holds", "Recall", 389)
)

fun v2PlaceholderWellness(): List<TrendPointUi> = listOf(
    TrendPointUi("W1", 62f), TrendPointUi("W2", 65f), TrendPointUi("W3", 61f),
    TrendPointUi("W4", 70f), TrendPointUi("W5", 74f), TrendPointUi("W6", 78f),
    TrendPointUi("W7", 76f), TrendPointUi("W8", 82f)
)

fun v2PlaceholderWeights(): List<TrendPointUi> = listOf(
    TrendPointUi("W1", 8.2f), TrendPointUi("W2", 8.6f), TrendPointUi("W3", 9.1f),
    TrendPointUi("W4", 9.4f), TrendPointUi("W5", 10.0f), TrendPointUi("W6", 10.5f),
    TrendPointUi("W7", 10.9f), TrendPointUi("W8", 11.4f)
)

// ---------------------------------------------------------------------------
// Shared private building blocks
// ---------------------------------------------------------------------------

@Composable
private fun PlaceholderTag() {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .semantics { contentDescription = "Placeholder content" }
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(
            text = "Placeholder",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSecondaryContainer
        )
    }
}

@Composable
private fun V2Pill(text: String, container: Color, content: Color) {
    // Meta text, not a pill. [container] is unused since the notebook pass.
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = content,
        maxLines = 1
    )
}

@Composable
private fun IconBadge(icon: PawIconName, tintIndex: Int, size: Int = 44) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        PawIcon(
            name = icon,
            modifier = Modifier.size((size * 0.5f).dp),
            tint = MaterialTheme.colorScheme.primary
        )
    }
}

/** The one flat hero per screen, on the theme primary. */
/**
 * Notebook block replacing PawCard in this file: content on the paper,
 * one hairline under it. No surface, shadow, border or radius chrome.
 */
@Composable
private fun NotebookBlock(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .then(
                if (onClick != null) {
                    Modifier.clickable(role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                }
            )
            .padding(vertical = 8.dp)
    ) {
        content()
        Spacer(Modifier.height(16.dp))
        NotebookRule()
    }
}

@Composable
private fun NotebookHero(
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.primary)
            .padding(20.dp)
    ) {
        Column(content = content)
    }
}

@Composable
private fun HeroEyebrow(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.secondaryContainer
    )
}

@Composable
private fun V2Screen(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        ScreenHeader(title = title, subtitle = subtitle, onBack = onBack)
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content
        )
    }
}

private fun fmtClock(totalSec: Int): String {
    val s = totalSec.coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

private fun fmtMb(mb: Int): String =
    if (mb >= 1024) "%.1f GB".format(mb / 1024f) else "$mb MB"

// ---------------------------------------------------------------------------
// 1. Pack manager — download once, offline forever
// ---------------------------------------------------------------------------

@Composable
fun PackManagerScreen(
    packs: List<PackUi> = v2PlaceholderPacks(),
    onDownload: (PackUi) -> Unit = {},
    onCancel: (PackUi) -> Unit = {},
    onDelete: (PackUi) -> Unit = {},
    onImport: () -> Unit = {},
    storageUsedMb: Int = 200,
    onBack: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val hasReadyPacks = remember(packs) { packs.any { it.readyOnCdn && it.state != PackState.Bundled } }
    var filter by remember { mutableStateOf(if (hasReadyPacks) "Ready" else "All") }
    var pendingDelete by remember { mutableStateOf<PackUi?>(null) }

    val installedCount = packs.count {
        it.state == PackState.Installed || it.state == PackState.Bundled ||
            it.state == PackState.UpdateAvailable
    }
    val readyCount = packs.count { it.readyOnCdn || it.state == PackState.Bundled }
    val filters = listOf("Ready", "Installed", "Available", "All")
    val visible = packs.filter { pack ->
        when (filter) {
            "Ready" -> pack.readyOnCdn || pack.state == PackState.Bundled || pack.state == PackState.Installed
            "Installed" -> pack.state == PackState.Installed ||
                pack.state == PackState.Bundled || pack.state == PackState.Downloading
            "Available" -> pack.readyOnCdn && (pack.state == PackState.NotDownloaded || pack.state == PackState.Error)
            else -> true
        }
    }

    V2Screen(
        title = "Packs",
        onBack = onBack
    ) {
        item(key = "storage-hero") {
            NotebookHero {
                HeroEyebrow("Device")
                Spacer(Modifier.height(8.dp))
                Text(
                    text = fmtMb(storageUsedMb),
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
                Text(
                    text = "$installedCount of $readyCount packs installed · verified · offline",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f)
                )
                Spacer(Modifier.height(14.dp))
                LeadLine(
                    progress = if (readyCount == 0) 0f
                    else (installedCount.toFloat() / readyCount.toFloat()).coerceIn(0f, 1f),
                    fill = MaterialTheme.colorScheme.secondaryContainer
                )
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PrimaryButton(
                        text = "Import",
                        icon = PawIconName.Upload,
                        modifier = Modifier.weight(1f)
                    ) {
                        onImport()
                    }
                }
            }
        }

        item(key = "filters") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                items(filters, key = { it }) { item ->
                    FilterTab(text = item, selected = filter == item) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        filter = item
                    }
                }
            }
        }

        if (packs.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    title = "No packs",
                    body = "Import a pack.",
                    actionText = "Import",
                    onAction = onImport
                )
            }
        } else if (visible.isEmpty()) {
            item(key = "filter-empty") {
                EmptyState(
                    title = "Nothing in $filter",
                    body = "Try another.",
                    actionText = "Ready",
                    onAction = { filter = "Ready" }
                )
            }
        }

        items(visible, key = { it.id }) { pack ->
            PackRow(
                pack = pack,
                onDownload = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onDownload(pack)
                },
                onCancel = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCancel(pack)
                },
                onDelete = { pendingDelete = pack }
            )
        }

        item(key = "footnote") {
            Text(
                text = "Verified. Offline.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    pendingDelete?.let { pack ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete ${pack.title}?") },
            text = {
                Text(
                    "Frees ${fmtMb(pack.sizeMb)}. Progress stays."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(pack)
                    pendingDelete = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Keep") }
            }
        )
    }
}

@Composable
private fun PackRow(
    pack: PackUi,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    // One compact row: title, subtitle, size + download state, one action.
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PawIcon(
                name = when (pack.state) {
                    PackState.Installed, PackState.Bundled -> PawIconName.Check
                    PackState.Error -> PawIconName.Close
                    else -> PawIconName.Download
                },
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = pack.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = pack.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                MetaLine(
                    buildString {
                        append(
                            when {
                                pack.state == PackState.Bundled -> "Bundled"
                                pack.state == PackState.Installed -> "Installed"
                                pack.state == PackState.Downloading && pack.stage == "verifying" -> "Verifying…"
                                pack.state == PackState.Downloading && pack.stage == "installing" -> "Installing…"
                                pack.state == PackState.Downloading -> "Downloading ${(pack.progress * 100).roundToInt()}%"
                                pack.state == PackState.UpdateAvailable -> "Update"
                                pack.state == PackState.Error -> "Retry"
                                !pack.readyOnCdn -> "Soon"
                                else -> "Ready"
                            }
                        )
                        append(" · ")
                        if (pack.sizeMb > 0) append(fmtMb(pack.sizeMb))
                        else if (pack.readyOnCdn) append("<1 MB")
                        else append("Size TBD")
                        if (pack.version.isNotBlank() && !pack.version.contains("placeholder")) {
                            append(" · v${pack.version}")
                        }
                    }
                )
            }
        }

        if (pack.state == PackState.Downloading) {
            Spacer(Modifier.height(12.dp))
            LeadLine(progress = pack.progress)
            Spacer(Modifier.height(8.dp))
            Text(
                text = when (pack.stage) {
                    "verifying" -> "Verifying…"
                    "installing" -> "Unpacking…"
                    else -> "${fmtMb((pack.sizeMb * pack.progress).roundToInt())} of ${if (pack.sizeMb > 0) fmtMb(pack.sizeMb) else "<1 MB"}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (pack.state == PackState.Error && !pack.error.isNullOrBlank()) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = pack.error,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error
            )
        }

        Spacer(Modifier.height(12.dp))
        when (pack.state) {
            PackState.NotDownloaded, PackState.Error -> if (pack.readyOnCdn) {
                val sizeLabel = if (pack.sizeMb > 0) fmtMb(pack.sizeMb) else "<1 MB"
                PrimaryButton(
                    text = if (pack.state == PackState.Error) "Retry" else "Download ($sizeLabel)",
                    icon = PawIconName.Download,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onDownload
                )
            } else {
                Text(
                    text = "Not uploaded yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            PackState.UpdateAvailable -> Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PrimaryButton(
                    text = "Update",
                    icon = PawIconName.Download,
                    modifier = Modifier.weight(1f),
                    onClick = onDownload
                )
                SecondaryButton(text = "Delete", modifier = Modifier.weight(1f), onClick = onDelete)
            }
            PackState.Installed -> SecondaryButton(
                text = "Free ${fmtMb(pack.sizeMb)}",
                modifier = Modifier.fillMaxWidth(),
                onClick = onDelete
            )
            PackState.Bundled -> Text(
                text = "Included. Offline.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
            PackState.Downloading -> SecondaryButton(
                text = "Cancel",
                modifier = Modifier.fillMaxWidth(),
                onClick = onCancel
            )
        }
        Spacer(Modifier.height(16.dp))
        NotebookRule()
    }
}

// ---------------------------------------------------------------------------
// 2. Catalogue search — grouped by type, counts, compact rows
// ---------------------------------------------------------------------------

@Composable
fun CatalogueSearchScreen(
    onOpenResult: (kind: String, id: String) -> Unit = { _, _ -> },
    onBack: () -> Unit,
    sampleResults: List<SearchItemUi> = v2PlaceholderSearchItems(),
    /**
     * Full-catalogue search supplied by wiring: (query, kind filter) ->
     * ranked rows, no row cap. Null keeps the preview/sample behaviour.
     */
    resultsFor: ((query: String, kind: String?) -> List<SearchItemUi>)? = null
) {
    val haptics = LocalHapticFeedback.current
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("All") }
    val filters = listOf(
        "All", "Programmes", "Lessons", "Commands", "Articles", "Breeds", "Solvers"
    )
    val kindFor = mapOf(
        "Programmes" to "Programme", "Lessons" to "Lesson", "Commands" to "Command",
        "Articles" to "Article", "Breeds" to "Breed", "Solvers" to "Solver"
    )
    val q = query.trim().lowercase()
    val results = remember(query, filter, sampleResults) {
        if (resultsFor != null) {
            resultsFor(query.trim(), kindFor[filter])
        } else {
            sampleResults.filter { item ->
                (filter == "All" || item.kind == kindFor[filter]) &&
                    (q.isEmpty() ||
                        "${item.title} ${item.subtitle} ${item.kind}".lowercase().contains(q))
            }
        }
    }
    // Grouped by type in catalogue order, source order kept inside a group.
    val kindOrder = listOf("Programme", "Lesson", "Command", "Article", "Breed", "Solver")
    val kindLabel = mapOf(
        "Programme" to "Programmes", "Lesson" to "Lessons",
        "Command" to "Commands", "Article" to "Articles",
        "Breed" to "Breeds", "Solver" to "Solvers"
    )
    val grouped = kindOrder.mapNotNull { kind ->
        val rows = results.filter { it.kind == kind }
        if (rows.isEmpty()) null else kind to rows
    } + results.filter { it.kind !in kindOrder }
        .groupBy { it.kind }.entries.map { it.key to it.value }
    val suggestions = listOf("recall", "barking", "puppy", "settle", "leave it")

    V2Screen(title = "Search", onBack = onBack) {
        item(key = "field") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "Search the catalogue" },
                placeholder = { Text("Recall, barking, collie…") },
                leadingIcon = { PawIcon(PawIconName.Search, modifier = Modifier.size(20.dp)) },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(
                            onClick = { query = "" },
                            modifier = Modifier.semantics { contentDescription = "Clear search" }
                        ) { PawIcon(PawIconName.Close, modifier = Modifier.size(20.dp)) }
                    }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search)
            )
        }

        item(key = "filters") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                items(filters, key = { it }) { item ->
                    FilterTab(text = item, selected = filter == item) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        filter = item
                    }
                }
            }
        }

        if (q.isEmpty() && filter == "All") {
            item(key = "suggestions") {
                Column {
                    MetaLine("Try")
                    Spacer(Modifier.height(4.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        items(suggestions, key = { it }) { term ->
                            FilterTab(text = term, selected = false) { query = term }
                        }
                    }
                }
            }
        }

        if (results.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    title = "Nothing matches \"$query\"",
                    body = "Shorter word.",
                    actionText = "Clear search",
                    onAction = { query = ""; filter = "All" }
                )
            }
        }

        val showGroups = q.isNotEmpty() || filter != "All"
        if (showGroups) grouped.forEach { (kind, rows) ->
            item(key = "group-$kind") {
                NotebookHead(
                    title = kindLabel[kind] ?: kind,
                    meta = "${rows.size}"
                )
            }
            items(rows, key = { "${it.kind}-${it.id}" }) { item ->
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clickable(role = Role.Button) {
                                haptics.performHapticFeedback(
                                    HapticFeedbackType.TextHandleMove
                                )
                                onOpenResult(item.kind, item.id)
                            }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SearchThumb(item)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            val meta = listOf(item.subtitle, item.meta, item.note)
                                .filter { it.isNotBlank() }.joinToString(" · ")
                            if (meta.isNotBlank()) {
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        PawIcon(
                            PawIconName.ChevronRight,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    NotebookRule()
                }
            }
        }
    }
}

/**
 * Search row thumbnail: real CDN cover/thumb where a pack carries one
 * (40 GoDog lesson covers, Woofz programme covers for Woofz lessons,
 * programmes, 20 health articles, 48 commands, 815 breed photos),
 * a quiet kind icon otherwise. No boost — a list of results must not
 * thrash the queue; image packs are already fronted.
 */
@Composable
private fun SearchThumb(item: SearchItemUi) = MediaThumb(
    kind = item.kind, id = item.id, title = item.title,
    programmeId = item.programmeId, coverLessonId = item.coverLessonId
)

/** True when [MediaThumb] would show a real/future pack image. */
private fun hasMediaThumb(
    kind: String, id: String, programmeId: String, coverLessonId: String
): Boolean = MediaWiring.searchMedia(
    kind = kind, id = id,
    programmeId = programmeId.takeIf { it.isNotBlank() },
    coverLessonId = coverLessonId.takeIf { it.isNotBlank() }
) != null

@Composable
private fun MediaThumb(
    kind: String,
    id: String,
    title: String,
    programmeId: String = "",
    coverLessonId: String = ""
) {
    val item = SearchItemUi(id, kind, title, "", programmeId = programmeId,
        coverLessonId = coverLessonId)
    val media = MediaWiring.searchMedia(
        kind = kind,
        id = id,
        programmeId = programmeId.takeIf { it.isNotBlank() },
        coverLessonId = coverLessonId.takeIf { it.isNotBlank() }
    )
    val slot = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp))
    when (media?.kind) {
        MediaWiring.SearchMediaKind.SCENE_COVER,
        MediaWiring.SearchMediaKind.LESSON_COVER -> LessonCoverPackImage(
            lessonId = media.mediaId,
            programmeId = media.programmeId,
            contentDescription = null,
            title = item.title,
            boostOnMissing = false,
            modifier = slot
        )
        MediaWiring.SearchMediaKind.PROGRAMME_COVER ->
            ProgrammeCoverPackImage(
                programmeId = media.mediaId,
                lessonIds = listOfNotNull(item.coverLessonId.takeIf { it.isNotBlank() }),
                contentDescription = null,
                title = item.title,
                boostOnMissing = false,
                modifier = slot
            )
        MediaWiring.SearchMediaKind.COMMAND_ICON -> CommandPackImage(
            commandId = media.mediaId,
            contentDescription = null,
            icon = true,
            title = item.title,
            boostOnMissing = false,
            modifier = slot
        )
        MediaWiring.SearchMediaKind.BREED_PHOTO -> BreedPackImage(
            breedId = media.mediaId,
            breedName = item.title,
            contentDescription = null,
            boostOnMissing = false,
            modifier = slot,
            fallback = { DogAvatar(name = item.title, size = 48.dp) }
        )
        MediaWiring.SearchMediaKind.SOLVER_IMAGE -> SolverPackImage(
            solverId = media.mediaId,
            contentDescription = null,
            title = item.title,
            boostOnMissing = false,
            modifier = slot
        )
        MediaWiring.SearchMediaKind.ARTICLE_THUMB -> ArticlePackImage(
            articleId = media.mediaId,
            contentDescription = null,
            thumb = true,
            title = item.title,
            boostOnMissing = false,
            modifier = slot
        )
        null -> Box(
            modifier = slot.background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            PawIcon(
                name = when (item.kind.lowercase()) {
                    "programme" -> PawIconName.Train
                    "lesson" -> PawIconName.Play
                    "command" -> PawIconName.Target
                    "article" -> PawIconName.Book
                    "solver" -> PawIconName.Heart
                    "breed" -> PawIconName.Dog
                    else -> PawIconName.Star
                },
                modifier = Modifier.size(22.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// ---------------------------------------------------------------------------
// 3. Collections + favourites
// ---------------------------------------------------------------------------

@Composable
fun CollectionsScreen(
    collections: List<CollectionUi> = v2PlaceholderCollections(),
    favourites: List<FavouriteUi> = v2PlaceholderFavourites(),
    onOpenCollection: (String) -> Unit = {},
    onOpenFavourite: (kind: String, id: String) -> Unit = { _, _ -> },
    onRemoveFavourite: (String) -> Unit = {},
    onBack: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val removed = remember { mutableStateMapOf<String, Boolean>() }
    val visibleFavourites = favourites.filter { removed[it.id] != true }

    V2Screen(
        title = "Collections",
        subtitle = null,
        onBack = onBack
    ) {
        item(key = "hero") {
            NotebookHero {
                HeroEyebrow("Library")
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "${collections.size} collections,\n${visibleFavourites.size} favourites",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Paths, in order.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f)
                )
                Spacer(Modifier.height(12.dp))
                PlaceholderTag()
            }
        }

        item(key = "collections-title") { SectionTitle(title = "Collections") }

        if (collections.isEmpty()) {
            item(key = "collections-empty") {
                EmptyState(
                    title = "No collections",
                    body = "With packs."
                )
            }
        }

        items(collections.chunked(2), key = { row -> row.joinToString("-") { it.id } }) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                row.forEach { collection ->
                    NotebookBlock(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenCollection(collection.id)
                        }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.5f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            ScenePackImage(
                                sceneKey = SceneMedia.breedSpotKey(
                                    collection.id.hashCode()
                                ),
                                seed = collection.id.hashCode(),
                                happy = true,
                                boostOnMissing = false,
                                modifier = Modifier.size(84.dp)
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = collection.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = collection.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "${collection.count} items",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        item(key = "favourites-title") { SectionTitle(title = "Favourites") }

        if (visibleFavourites.isEmpty()) {
            item(key = "favourites-empty") {
                EmptyState(
                    title = "No favourites",
                    body = "Tap a heart."
                )
            }
        }

        items(visibleFavourites, key = { "fav-${it.id}" }) { favourite ->
            NotebookBlock(
                modifier = Modifier.fillMaxWidth(),
                onClick = { onOpenFavourite(favourite.kind, favourite.id) }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (hasMediaThumb(
                            favourite.kind, favourite.id,
                            favourite.programmeId, favourite.coverLessonId
                        )
                    ) {
                        MediaThumb(
                            kind = favourite.kind, id = favourite.id,
                            title = favourite.title,
                            programmeId = favourite.programmeId,
                            coverLessonId = favourite.coverLessonId
                        )
                    } else {
                        IconBadge(
                            icon = PawIconName.Heart,
                            tintIndex = favourite.kind.hashCode()
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = favourite.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${favourite.kind}  •  ${favourite.subtitle}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = {
                            removed[favourite.id] = true
                            onRemoveFavourite(favourite.id)
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .semantics {
                                contentDescription = "Remove ${favourite.title} from favourites"
                            }
                    ) {
                        PawIcon(
                            PawIconName.Heart,
                            modifier = Modifier.size(24.dp),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 4. Puppy calendar, week 8-52
// ---------------------------------------------------------------------------

private data class PuppyWeekPlan(
    val phase: String,
    val focus: String,
    val socialisation: List<String>,
    val training: String,
    val health: String
)

/** placeholder generator — replace with the sequenced, vet-reviewed calendar. */
private fun puppyPlanFor(week: Int): PuppyWeekPlan = when {
    week <= 12 -> PuppyWeekPlan(
        phase = "Settling in",
        focus = "Safety, sleep, bond.",
        socialisation = listOf(
            "House sounds, quiet",
            "Two calm adults",
            "Grass, tile, carpet",
            "Car, 5 min"
        ),
        training = "Name, hand target. 30 sec.",
        health = "Vet, vaccines. Weigh weekly."
    )
    week <= 16 -> PuppyWeekPlan(
        phase = "Socialisation",
        focus = "New things, gently.",
        socialisation = listOf(
            "Traffic, far",
            "Calm adult dog",
            "Doorbell, treat",
            "Wobble board"
        ),
        training = "Sit, target, recall indoors.",
        health = "Vaccines, parasites. Ask vet."
    )
    week <= 24 -> PuppyWeekPlan(
        phase = "Explorer",
        focus = "Teething. Routine.",
        socialisation = listOf(
            "Cafe settle",
            "Hats, uniforms",
            "Fireworks, quiet",
            "Playground, far"
        ),
        training = "Loose lead, leave it.",
        health = "Teeth, chews. Neutering: vet."
    )
    week <= 36 -> PuppyWeekPlan(
        phase = "Teen",
        focus = "Selective recall. Normal.",
        socialisation = listOf(
            "Pass dogs calmly",
            "New routes",
            "Grooming, nails",
            "Greet, paws down"
        ),
        training = "Long-line recall, settle.",
        health = "No repetitive jumping. Lean."
    )
    else -> PuppyWeekPlan(
        phase = "Young adult",
        focus = "Proof skills, new places.",
        socialisation = listOf(
            "Park settle",
            "Station, bus stop",
            "New surfaces",
            "Vet rehearsal"
        ),
        training = "One variable at a time.",
        health = "Annual check. Adult food: vet."
    )
}

@Composable
fun PuppyCalendarScreen(
    currentWeek: Int = 10,
    dogName: String = "Your puppy",
    breedId: String? = null,
    breedName: String = "",
    onOpenLesson: (String) -> Unit = {},
    onBack: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var week by remember { mutableIntStateOf(currentWeek.coerceIn(8, 52)) }
    val plan = puppyPlanFor(week)
    val checked = remember(week) { mutableStateMapOf<Int, Boolean>() }
    val doneCount = plan.socialisation.indices.count { checked[it] == true }

    V2Screen(
        title = "Puppy",
        subtitle = "8–52 weeks",
        onBack = onBack
    ) {
        item(key = "hero") {
            NotebookHero {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        HeroEyebrow(plan.phase)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Week $week",
                            style = MaterialTheme.typography.displayMedium,
                            fontWeight = FontWeight.Medium,
                            color = Color.White
                        )
                        Text(
                            text = if (week == currentWeek.coerceIn(8, 52)) {
                                "$dogName is here now."
                            } else {
                                "Week $week"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                    // Own breed's puppy photo when known (adult
                    // fallback inside the resolver); Canvas otherwise.
                    if (breedId != null) {
                        BreedPackImage(
                            breedId = breedId,
                            breedName = breedName,
                            puppy = true,
                            contentDescription = null,
                            modifier = Modifier.size(104.dp)
                                .clip(RoundedCornerShape(16.dp))
                        )
                    } else {
                        ScenePackImage(
                            sceneKey = "puppy_chihuahua",
                            seed = week, happy = true,
                            modifier = Modifier.size(104.dp)
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Slider(
                    value = week.toFloat(),
                    onValueChange = { week = it.roundToInt().coerceIn(8, 52) },
                    valueRange = 8f..52f,
                    steps = 43,
                    modifier = Modifier.semantics {
                        contentDescription = "Puppy age in weeks, currently week $week"
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Week 8", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f))
                    Text("Week 52", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f))
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SecondaryButton(
                        text = "Prev",
                        enabled = week > 8,
                        modifier = Modifier.weight(1f)
                    ) { week = (week - 1).coerceAtLeast(8) }
                    PrimaryButton(
                        text = "Next",
                        enabled = week < 52,
                        modifier = Modifier.weight(1f)
                    ) { week = (week + 1).coerceAtMost(52) }
                }
            }
        }

        item(key = "focus") {
            NotebookBlock(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(icon = PawIconName.Target, tintIndex = 0)
                    Spacer(Modifier.width(14.dp))
                    Text(
                        text = "Focus",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    PlaceholderTag()
                }
                Spacer(Modifier.height(12.dp))
                Text(plan.focus, style = MaterialTheme.typography.bodyLarge)
            }
        }

        item(key = "socialisation") {
            NotebookBlock(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(icon = PawIconName.Dog, tintIndex = 2)
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Meet",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "$doneCount of ${plan.socialisation.size} done this week",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                LeadLine(
                    progress = if (plan.socialisation.isEmpty()) 0f
                    else doneCount.toFloat() / plan.socialisation.size.toFloat()
                )
                Spacer(Modifier.height(8.dp))
                plan.socialisation.forEachIndexed { index, item ->
                    val isChecked = checked[index] == true
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(role = Role.Checkbox) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                checked[index] = !isChecked
                            }
                            .semantics {
                                contentDescription =
                                    if (isChecked) "$item, done" else "$item, not done"
                            }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isChecked) MaterialTheme.colorScheme.primary
                                    else Color.Transparent
                                )
                                .border(
                                    1.5.dp,
                                    if (isChecked) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outline,
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isChecked) {
                                PawIcon(
                                    PawIconName.Check,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = item,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (isChecked) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }
            }
        }

        item(key = "training") {
            NotebookBlock(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(icon = PawIconName.Train, tintIndex = 1)
                    Spacer(Modifier.width(14.dp))
                    Text(
                        text = "Training",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(plan.training, style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(16.dp))
                PrimaryButton(
                    text = "Lesson",
                    icon = PawIconName.Play,
                    modifier = Modifier.fillMaxWidth()
                ) { onOpenLesson("puppy-week-$week") }
            }
        }

        item(key = "health") {
            NotebookBlock(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(icon = PawIconName.Heart, tintIndex = 4)
                    Spacer(Modifier.width(14.dp))
                    Text(
                        text = "Health",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(plan.health, style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "General only. Vet knows best.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 5. Behaviour diary + pattern insights
// ---------------------------------------------------------------------------

@Composable
fun BehaviourDiaryScreen(
    entries: List<DiaryEntryUi> = v2PlaceholderDiary(),
    onAdd: (tag: String, note: String, intensity: Int) -> Unit = { _, _, _ -> },
    insights: List<InsightUi> = emptyList(),
    onBack: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val tags = listOf("Barking", "Jumping", "Anxiety", "Pulling", "Chewing", "Toileting", "Calm win")
    var tag by remember { mutableStateOf(tags.first()) }
    var note by remember { mutableStateOf("") }
    var intensity by remember { mutableIntStateOf(3) }
    var localEntries by remember { mutableStateOf<List<DiaryEntryUi>>(emptyList()) }
    var justAdded by remember { mutableStateOf(false) }
    val allEntries = localEntries + entries

    // Insights: caller's if supplied, otherwise derived from the entries so
    // the section is never dead. Derived copy is honest about its basis.
    val shownInsights = insights.ifEmpty {
        if (allEntries.isEmpty()) emptyList() else {
            val topTag = allEntries.groupingBy { it.tag }.eachCount()
                .maxByOrNull { it.value }
            val calmWins = allEntries.count { it.tag == "Calm win" }
            val avg = allEntries.map { it.intensity }.average()
            listOfNotNull(
                topTag?.let {
                    InsightUi(
                        "Most: ${it.key}",
                        "${it.value} of ${allEntries.size} entries. Patterns get clearer after a week of logging — keep going."
                    )
                },
                InsightUi(
                    "Avg ${"%.1f".format(avg)}/5",
                    if (avg >= 3.5) "Easier reps. More sleep."
                    else "Settled. Repeat what works."
                ),
                if (calmWins > 0) InsightUi(
                    "$calmWins calm win${if (calmWins == 1) "" else "s"} logged",
                    "Log wins too."
                ) else null
            )
        }
    }

    V2Screen(
        title = "Diary",
        subtitle = null,
        onBack = onBack
    ) {
        item(key = "add") {
            NotebookBlock(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "What happened?",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    PlaceholderTag()
                }
                Spacer(Modifier.height(14.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(tags, key = { it }) { item ->
                        FilterTab(text = item, selected = tag == item) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            tag = item
                            justAdded = false
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Intensity",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (level in 1..5) {
                        val filled = level <= intensity
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (filled) MaterialTheme.colorScheme.secondaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable(role = Role.Button) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    intensity = level
                                }
                                .semantics {
                                    contentDescription =
                                        "Intensity $level of 5${if (level == intensity) ", selected" else ""}"
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            PawPrint(
                                modifier = Modifier.size(24.dp),
                                color = if (filled) MaterialTheme.colorScheme.onSecondaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = when (intensity) {
                            1 -> "Mild"
                            2 -> "Mild"
                            3 -> "Noticeable"
                            4 -> "Strong"
                            else -> "Intense"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it; justAdded = false },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Trigger? Helped?") },
                    minLines = 2,
                    shape = RoundedCornerShape(10.dp)
                )
                Spacer(Modifier.height(16.dp))
                PrimaryButton(
                    text = if (justAdded) "Logged" else "Log",
                    icon = if (justAdded) PawIconName.Check else PawIconName.Plus,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val entry = DiaryEntryUi(
                        id = "local-${System.currentTimeMillis()}",
                        dateLabel = "Just now",
                        tag = tag,
                        note = note.trim().ifBlank { tag },
                        intensity = intensity
                    )
                    localEntries = listOf(entry) + localEntries
                    onAdd(tag, entry.note, intensity)
                    note = ""
                    justAdded = true
                }
            }
        }

        if (shownInsights.isNotEmpty()) {
            item(key = "insights-title") { SectionTitle(title = "Patterns") }
            items(shownInsights, key = { it.title }) { insight ->
                NotebookBlock(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.Top) {
                        IconBadge(icon = PawIconName.Sparkle, tintIndex = insight.title.hashCode())
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = insight.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = insight.body,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item(key = "entries-title") { SectionTitle(title = "Entries") }

        if (allEntries.isEmpty()) {
            item(key = "entries-empty") {
                EmptyState(
                    title = "No entries",
                    body = "Log above.",
                )
            }
        }

        items(allEntries, key = { it.id }) { entry ->
            NotebookBlock(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    V2Pill(
                        text = entry.tag,
                        container = if (entry.tag == "Calm win") MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.primaryContainer,
                        content = if (entry.tag == "Calm win") MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = entry.dateLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        for (level in 1..5) {
                            PawPrint(
                                modifier = Modifier.size(15.dp),
                                color = if (level <= entry.intensity) MaterialTheme.colorScheme.secondary
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(text = entry.note, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 6. Games — three playable mini-games, real score state
// ---------------------------------------------------------------------------

@Composable
fun GamesScreen(
    dogName: String = "your dog",
    onBack: () -> Unit
) {
    var game by remember { mutableStateOf("Name Game") }
    var totalScore by remember { mutableIntStateOf(0) }
    val games = listOf("Name Game", "Find It", "Calm Down")

    V2Screen(
        title = "Games",
        subtitle = null,
        onBack = onBack
    ) {
        item(key = "hero") {
            NotebookHero {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        HeroEyebrow("Score")
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "$totalScore pts",
                            style = MaterialTheme.typography.displayMedium,
                            fontWeight = FontWeight.Medium,
                            color = Color.White
                        )
                        Text(
                            text = "Treats ready.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                    ScenePackImage(sceneKey = "games-enrichment", seed = 7, happy = true, modifier = Modifier.size(104.dp))
                }
            }
        }

        item(key = "picker") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(games, key = { it }) { item ->
                    FilterTab(text = item, selected = game == item) { game = item }
                }
            }
        }

        item(key = "game-$game") {
            when (game) {
                "Find It" -> FindItGame(dogName = dogName) { points -> totalScore += points }
                "Calm Down" -> CalmDownGame(dogName = dogName) { points -> totalScore += points }
                else -> NameGame(dogName = dogName) { points -> totalScore += points }
            }
        }
    }
}

@Composable
private fun NameGame(dogName: String, onScore: (Int) -> Unit) {
    val haptics = LocalHapticFeedback.current
    var phase by remember { mutableStateOf("idle") } // idle|waiting|ready|done|early
    var round by remember { mutableIntStateOf(0) }
    var bestMs by remember { mutableIntStateOf(0) }
    var lastMs by remember { mutableIntStateOf(0) }
    var readyAt by remember { mutableStateOf(0L) }

    LaunchedEffect(phase, round) {
        if (phase == "waiting") {
            delay(Random.nextLong(1200, 3400))
            readyAt = System.currentTimeMillis()
            phase = "ready"
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    NotebookBlock(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Name Game",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Signal → name once → tap on look.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(18.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 190.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    when (phase) {
                        "ready" -> MaterialTheme.colorScheme.secondary
                        "waiting" -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    }
                )
                .clickable(role = Role.Button) {
                    when (phase) {
                        "waiting" -> phase = "early"
                        "ready" -> {
                            val ms = (System.currentTimeMillis() - readyAt).toInt()
                            lastMs = ms
                            if (bestMs == 0 || ms < bestMs) bestMs = ms
                            onScore(when {
                                ms < 600 -> 30
                                ms < 1200 -> 20
                                ms < 2500 -> 10
                                else -> 5
                            })
                            phase = "done"
                        }
                        else -> { round++; phase = "waiting" }
                    }
                }
                .semantics {
                    contentDescription = when (phase) {
                        "ready" -> "Name now. Tap on look."
                        "waiting" -> "Wait…"
                        else -> "Tap to start"
                    }
                }
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                PawPrint(
                    modifier = Modifier.size(44.dp),
                    color = if (phase == "ready") MaterialTheme.colorScheme.onSecondary else Color.White.copy(alpha = 0.9f)
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = when (phase) {
                        "waiting" -> "Wait for it…"
                        "ready" -> "Name — tap!"
                        "early" -> "Too soon. Retry."
                        "done" -> "${lastMs}ms — tap to go again"
                        else -> "Tap to start"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Medium,
                    color = if (phase == "ready") MaterialTheme.colorScheme.onSecondary
                    else if (phase == "waiting") Color.White
                    else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = buildString {
                append("Round $round")
                if (bestMs > 0) append("  •  Best ${bestMs}ms")
                append("  •  Reward every look, even slow ones.")
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun FindItGame(dogName: String, onScore: (Int) -> Unit) {
    var phase by remember { mutableStateOf("idle") } // idle|show|guess|revealed
    var cups by remember { mutableStateOf(listOf(0, 1, 2)) }
    var treatCup by remember { mutableIntStateOf(0) }
    var picked by remember { mutableIntStateOf(-1) }
    var streak by remember { mutableIntStateOf(0) }
    var round by remember { mutableIntStateOf(0) }

    LaunchedEffect(phase, round) {
        if (phase == "show") {
            delay(1600)
            cups = cups.shuffled()
            delay(500)
            cups = cups.shuffled()
            phase = "guess"
        }
    }

    NotebookBlock(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Find It",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Hide, shuffle, tap their cup.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            cups.forEachIndexed { slot, cupId ->
                val revealed = phase == "show" || phase == "revealed"
                val hasTreat = cupId == treatCup
                val isPicked = cupId == picked
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.85f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                when {
                                    revealed && hasTreat -> MaterialTheme.colorScheme.secondaryContainer
                                    phase == "revealed" && isPicked -> MaterialTheme.colorScheme.errorContainer
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                }
                            )
                            .border(
                                width = if (isPicked && phase == "revealed") 2.dp else 1.dp,
                                color = when {
                                    revealed && hasTreat -> MaterialTheme.colorScheme.secondary
                                    phase == "revealed" && isPicked -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.outlineVariant
                                },
                                shape = RoundedCornerShape(16.dp)
                            )
                            .clickable(enabled = phase == "guess", role = Role.Button) {
                                picked = cupId
                                phase = "revealed"
                                if (hasTreat) {
                                    streak++
                                    onScore(10 + (streak - 1).coerceAtMost(4) * 5)
                                } else {
                                    streak = 0
                                }
                            }
                            .semantics {
                                contentDescription = "Cup ${slot + 1}" +
                                    if (revealed && hasTreat) ", treat is here" else ""
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (revealed && hasTreat) {
                            PawIcon(
                                PawIconName.Star,
                                modifier = Modifier.size(40.dp),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        } else {
                            PawPrint(
                                modifier = Modifier.size(38.dp),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Cup ${slot + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = when (phase) {
                "show" -> "Shuffling…"
                "guess" -> "Which cup?"
                "revealed" -> if (picked == treatCup) {
                    "Found. Streak $streak."
                } else {
                    "No. Show, reset."
                }
                else -> "Streak: $streak"
            },
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(14.dp))
        PrimaryButton(
            text = when (phase) {
                "idle" -> "Hide the treat"
                "show", "guess" -> "Playing…"
                else -> "Play again"
            },
            enabled = phase == "idle" || phase == "revealed",
            modifier = Modifier.fillMaxWidth()
        ) {
            treatCup = Random.nextInt(3)
            picked = -1
            cups = listOf(0, 1, 2)
            round++
            phase = "show"
        }
    }
}

@Composable
private fun CalmDownGame(dogName: String, onScore: (Int) -> Unit) {
    val totalSec = 30
    var phase by remember { mutableStateOf("idle") } // idle|running|done
    var elapsed by remember { mutableFloatStateOf(0f) }
    var hits by remember { mutableIntStateOf(0) }
    var misses by remember { mutableIntStateOf(0) }
    var scoredCheckpoint by remember { mutableIntStateOf(0) }

    LaunchedEffect(phase) {
        if (phase == "running") {
            while (elapsed < totalSec) {
                delay(100)
                elapsed = (elapsed + 0.1f).coerceAtMost(totalSec.toFloat())
            }
            phase = "done"
        }
    }

    val checkpoint = (elapsed / 5f).toInt() // a checkpoint every 5s
    val inWindow = phase == "running" && checkpoint >= 1 &&
        (elapsed - checkpoint * 5f) <= 2f && scoredCheckpoint < checkpoint
    NotebookBlock(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Calm Down",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Settle. Tap while calm.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(18.dp))
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            ProgressRing(
                progress = elapsed / totalSec.toFloat(),
                size = 168.dp,
                stroke = 14.dp,
                centerTop = "${(totalSec - elapsed).roundToInt()}s",
                centerBottom = when (phase) {
                    "running" -> if (inWindow) "calm-check open" else "settling…"
                    "done" -> "complete"
                    else -> "ready"
                }
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = when (phase) {
                "idle" -> "30 seconds of calm. Mat down, treats ready."
                "running" -> if (inWindow) {
                    "Tap now."
                } else {
                    "Breathe…"
                }
                else -> "Scored $hits of 6 calm-checks${if (misses > 0) ", $misses early taps" else ""}. " +
                    if (hits >= 5) "Beautiful." else "Building."
            },
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(14.dp))
        if (phase == "running") {
            PrimaryButton(
                text = if (inWindow) "Tap" else "Wait…",
                icon = PawIconName.Heart,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (inWindow) {
                    hits++
                    scoredCheckpoint = checkpoint
                    onScore(10)
                } else {
                    misses++
                }
            }
        } else {
            PrimaryButton(
                text = if (phase == "done") "Play again" else "Start settle",
                icon = PawIconName.Play,
                modifier = Modifier.fillMaxWidth()
            ) {
                elapsed = 0f
                hits = 0
                misses = 0
                scoredCheckpoint = 0
                phase = "running"
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 7. Breed-ID quiz
// ---------------------------------------------------------------------------

@Composable
fun BreedIdQuizScreen(
    breeds: List<BreedQuizUi> = v2PlaceholderBreeds(),
    onOpenBreed: (String) -> Unit = {},
    onBack: () -> Unit
) {
    val pool = if (breeds.size >= 4) breeds else v2PlaceholderBreeds()
    var seed by remember { mutableIntStateOf(1) }
    val questions = remember(pool, seed) {
        val rng = Random(seed * 7919)
        pool.shuffled(rng).take(minOf(5, pool.size)).map { answer ->
            val options = (listOf(answer) +
                pool.filter { it.name != answer.name }.shuffled(rng).take(3))
                .shuffled(rng)
            answer to options
        }
    }
    var index by remember(seed) { mutableIntStateOf(0) }
    var picked by remember(seed) { mutableStateOf<String?>(null) }
    var score by remember(seed) { mutableIntStateOf(0) }
    val finished = index >= questions.size
    val current = questions.getOrNull(index)

    V2Screen(
        title = "Breed quiz",
        subtitle = "5 clues",
        onBack = onBack
    ) {
        if (!finished && current != null) {
            val (answer, options) = current
            item(key = "progress") {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${index + 1}/${questions.size}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        V2Pill(
                            text = "Score $score",
                            container = MaterialTheme.colorScheme.secondaryContainer,
                            content = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(Modifier.width(8.dp))
                        PlaceholderTag()
                    }
                    Spacer(Modifier.height(10.dp))
                    LeadLine(progress = index.toFloat() / questions.size.toFloat())
                }
            }

            item(key = "clue") {
                NotebookHero {
                    HeroEyebrow("Breed?")
                    Spacer(Modifier.height(10.dp))
                    // Photo-ID question: the breed's own photo
                    // (breed-media.all), clue text as the hint.
                    // Placeholder breeds have no id and keep the dog.
                    if (answer.id.isNotBlank()) {
                        BreedPackImage(
                            breedId = answer.id,
                            breedName = answer.name,
                            contentDescription = "Which breed is this?",
                            modifier = Modifier
                                .size(160.dp)
                                .align(Alignment.CenterHorizontally)
                                .clip(RoundedCornerShape(16.dp))
                        )
                    } else {
                        ScenePackImage(
                            sceneKey = SceneMedia.breedSpotKey(
                                answer.name.hashCode()
                            ),
                            seed = answer.name.hashCode(),
                            happy = true,
                            modifier = Modifier
                                .size(120.dp)
                                .align(Alignment.CenterHorizontally)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = answer.clue,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "${answer.size}  •  ${answer.temperament}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            items(options, key = { it.name }) { option ->
                val isPicked = picked == option.name
                val isAnswer = option.name == answer.name
                val revealed = picked != null
                NotebookBlock(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = if (revealed) null else {
                        {
                            picked = option.name
                            if (isAnswer) score++
                        }
                    }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        revealed && isAnswer -> MaterialTheme.colorScheme.primary
                                        revealed && isPicked -> MaterialTheme.colorScheme.error
                                        else -> MaterialTheme.colorScheme.primaryContainer
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            PawIcon(
                                name = when {
                                    revealed && isAnswer -> PawIconName.Check
                                    revealed && isPicked -> PawIconName.Close
                                    else -> PawIconName.Dog
                                },
                                modifier = Modifier.size(22.dp),
                                tint = if (revealed && (isAnswer || isPicked)) Color.White
                                else MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = option.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        if (revealed && isAnswer) {
                            ScenePackImage(
                                sceneKey = "quiz_correct_corgi",
                                contentDescription = null,
                                modifier = Modifier.size(36.dp)
                                    .clip(RoundedCornerShape(9.dp)),
                                boostOnMissing = false,
                                quietFallback = true
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Correct",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            if (picked != null) {
                item(key = "next") {
                    Column {
                        Text(
                            text = if (picked == answer.name) {
                                "Right — ${answer.name}."
                            } else {
                                "${answer.name}. ${answer.temperament}."
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            SecondaryButton(
                                text = "Breed guide",
                                modifier = Modifier.weight(1f)
                            ) { onOpenBreed(answer.name) }
                            PrimaryButton(
                                text = if (index == questions.lastIndex) "Result" else "Next",
                                modifier = Modifier.weight(1f)
                            ) {
                                index++
                                picked = null
                            }
                        }
                    }
                }
            }
        } else {
            item(key = "result") {
                NotebookHero {
                    HeroEyebrow("Done")
                    Spacer(Modifier.height(10.dp))
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        ProgressRing(
                            progress = if (questions.isEmpty()) 0f
                            else score.toFloat() / questions.size.toFloat(),
                            size = 150.dp,
                            stroke = 13.dp,
                            centerTop = "$score/${questions.size}",
                            centerBottom = "correct"
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = when {
                            score == questions.size && questions.isNotEmpty() ->
                                "Flawless."
                            score >= questions.size - 1 -> "Nearly perfect."
                            score >= 3 -> "Solid."
                            else -> "Guides help."
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(18.dp))
                    PrimaryButton(
                        text = "Play again",
                        icon = PawIconName.Sparkle,
                        modifier = Modifier.fillMaxWidth()
                    ) { seed++ }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Placeholder clues.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 8. Family share — export/import code, no account
// ---------------------------------------------------------------------------

@Composable
fun FamilyShareScreen(
    shareCode: String = "PAW-7K2Q-9M4X",
    onCopyCode: (String) -> Unit = {},
    onShareCode: (String) -> Unit = {},
    onImportCode: (String) -> Boolean = { true },
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var importText by remember { mutableStateOf("") }
    var importError by remember { mutableStateOf<String?>(null) }
    var importDone by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }

    fun validate(code: String): String? {
        val cleaned = code.trim().uppercase()
        return when {
            cleaned.isEmpty() -> "Paste code."
            cleaned.length < 8 -> "Too short."
            !cleaned.all { it.isLetterOrDigit() || it == '-' } ->
                "Letters, numbers, dashes."
            cleaned == shareCode.uppercase() -> "Own code."
            else -> null
        }
    }

    V2Screen(
        title = "Family",
        subtitle = null,
        onBack = onBack
    ) {
        item(key = "code-hero") {
            NotebookHero {
                HeroEyebrow("Code")
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.12f))
                        .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        .semantics { contentDescription = "Share code $shareCode" }
                        .padding(vertical = 20.dp, horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = shareCode,
                        style = MaterialTheme.typography.headlineLarge,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Share with family.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f)
                )
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PrimaryButton(
                        text = if (copied) "Copied" else "Copy",
                        icon = if (copied) PawIconName.Check else PawIconName.Book,
                        modifier = Modifier.weight(1f)
                    ) {
                        clipboard.setText(AnnotatedString(shareCode))
                        copied = true
                        onCopyCode(shareCode)
                    }
                    SecondaryButton(text = "Share…", modifier = Modifier.weight(1f)) {
                        onShareCode(shareCode)
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "Join our dog's PawCoach family with code $shareCode"
                            )
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(intent, "Share code"))
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                PlaceholderTag()
            }
        }

        item(key = "what-transfers") {
            NotebookBlock(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Includes",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(12.dp))
                listOf(
                    "Dogs, photos",
                    "Progress, streaks",
                    "Favourites, diary",
                    "Reminders, wellness"
                ).forEach { line ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 40.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            PawIcon(
                                PawIconName.Check,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(line, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }

        item(key = "import") {
            NotebookBlock(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Join",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Code from other phone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = importText,
                    onValueChange = {
                        importText = it.uppercase()
                        importError = null
                        importDone = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("PAW-XXXX-XXXX") },
                    singleLine = true,
                    isError = importError != null,
                    supportingText = {
                        when {
                            importError != null -> Text(importError!!)
                            importDone -> Text("Linked.")
                            else -> Text("Any case.")
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        imeAction = ImeAction.Done
                    )
                )
                Spacer(Modifier.height(8.dp))
                PrimaryButton(
                    text = if (importDone) "Linked" else "Link",
                    icon = if (importDone) PawIconName.Check else PawIconName.Download,
                    enabled = !importDone,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val error = validate(importText)
                    if (error != null) {
                        importError = error
                    } else if (onImportCode(importText.trim().uppercase())) {
                        importDone = true
                    } else {
                        importError = "Unreadable. Fresh code?"
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 9. Moments journal
// ---------------------------------------------------------------------------

@Composable
fun MomentsScreen(
    moments: List<MomentUi> = v2PlaceholderMoments(),
    onAddNote: (title: String, note: String) -> Unit = { _, _ -> },
    onPickPhoto: () -> Unit = {},
    onBack: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var localMoments by remember { mutableStateOf<List<MomentUi>>(emptyList()) }
    var title by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var photoNote by remember { mutableStateOf<String?>(null) }
    val all = localMoments + moments

    V2Screen(
        title = "Moments",
        subtitle = null,
        onBack = onBack
    ) {
        item(key = "hero") {
            NotebookHero {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        HeroEyebrow("Wins")
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "${all.size} moments\nand counting",
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Medium,
                            color = Color.White
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Wins, kept.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                    ScenePackImage(sceneKey = "celebration_graduation_collie", seed = 11, happy = true, modifier = Modifier.size(104.dp))
                }
            }
        }

        item(key = "add") {
            NotebookBlock(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Add",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    PlaceholderTag()
                }
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Title") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp)
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Note") },
                    minLines = 2,
                    shape = RoundedCornerShape(10.dp)
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SecondaryButton(text = "Add photo", modifier = Modifier.weight(1f)) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onPickPhoto()
                        photoNote =
                            "Photo: placeholder."
                    }
                    PrimaryButton(
                        text = "Save",
                        icon = PawIconName.Heart,
                        enabled = title.isNotBlank() || note.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    ) {
                        val moment = MomentUi(
                            id = "local-${System.currentTimeMillis()}",
                            dateLabel = "Just now",
                            title = title.trim().ifBlank { "A moment" },
                            note = note.trim()
                        )
                        localMoments = listOf(moment) + localMoments
                        onAddNote(moment.title, moment.note)
                        title = ""
                        note = ""
                        photoNote = null
                    }
                }
                photoNote?.let { message ->
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (all.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    title = "No moments",
                    body = "Add above.",
                )
            }
        }

        items(all.chunked(2), key = { row -> row.joinToString("-") { it.id } }) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                row.forEach { moment ->
                    NotebookBlock(modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.15f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .semantics {
                                    contentDescription = if (moment.hasPhoto) {
                                        "Photo placeholder for ${moment.title}"
                                    } else {
                                        "Illustration for ${moment.title}"
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            ScenePackImage(
                                sceneKey = SceneMedia.breedSpotKey(
                                    moment.id.hashCode()
                                ),
                                seed = moment.id.hashCode(),
                                happy = true,
                                boostOnMissing = false,
                                modifier = Modifier.size(92.dp)
                            )
                            if (moment.hasPhoto) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(8.dp)
                                ) { PlaceholderTag() }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = moment.dateLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = moment.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (moment.note.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = moment.note,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 10. Trainer-tips audio (UI + progress simulation; engine is Lane D)
// ---------------------------------------------------------------------------

@Composable
fun TrainerAudioScreen(
    tracks: List<AudioTrackUi> = v2PlaceholderTracks(),
    onPlayToggle: (trackId: String, playing: Boolean) -> Unit = { _, _ -> },
    onBack: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var currentId by remember { mutableStateOf<String?>(null) }
    var playing by remember { mutableStateOf(false) }
    var positionSec by remember { mutableFloatStateOf(0f) }
    var speed by remember { mutableFloatStateOf(1f) }
    val current = tracks.firstOrNull { it.id == currentId }
    val speeds = listOf(0.75f, 1f, 1.25f, 1.5f)

    // TODO(Lane D): replace this ticker with the real audio engine position.
    LaunchedEffect(playing, currentId, speed) {
        while (playing && current != null) {
            delay(250)
            positionSec += 0.25f * speed
            if (positionSec >= current.durationSec) {
                val next = tracks.getOrNull(tracks.indexOf(current) + 1)
                if (next != null) {
                    currentId = next.id
                    positionSec = 0f
                    onPlayToggle(next.id, true)
                } else {
                    playing = false
                    positionSec = current.durationSec.toFloat()
                    onPlayToggle(current.id, false)
                }
            }
        }
    }

    fun toggle(track: AudioTrackUi) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (currentId == track.id) {
            playing = !playing
            if (playing && positionSec >= track.durationSec) positionSec = 0f
            onPlayToggle(track.id, playing)
        } else {
            currentId = track.id
            positionSec = 0f
            playing = true
            onPlayToggle(track.id, true)
        }
    }

    V2Screen(
        title = "Audio",
        subtitle = null,
        onBack = onBack
    ) {
        item(key = "now-playing") {
            NotebookHero {
                HeroEyebrow(if (playing) "Playing" else "Audio")
                Spacer(Modifier.height(10.dp))
                Text(
                    text = current?.title ?: "Pick one",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = current?.subtitle
                        ?: "3–6 min each.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f)
                )
                Spacer(Modifier.height(16.dp))
                if (current != null) {
                    Slider(
                        value = positionSec.coerceIn(0f, current.durationSec.toFloat()),
                        onValueChange = { positionSec = it },
                        valueRange = 0f..current.durationSec.toFloat(),
                        modifier = Modifier.semantics {
                            contentDescription =
                                "Seek, ${fmtClock(positionSec.roundToInt())} of ${fmtClock(current.durationSec)}"
                        }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            fmtClock(positionSec.roundToInt()),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                        Text(
                            fmtClock(current.durationSec),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PrimaryButton(
                            text = if (playing) "Pause" else "Play",
                            icon = if (playing) PawIconName.Pause else PawIconName.Play,
                            modifier = Modifier.weight(1f)
                        ) { toggle(current) }
                        SecondaryButton(text = "Next", modifier = Modifier.weight(1f)) {
                            val next = tracks.getOrNull(tracks.indexOf(current) + 1)
                                ?: tracks.firstOrNull()
                            if (next != null && next.id != current.id) toggle(next)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(speeds, key = { it }) { option ->
                            FilterTab(
                                text = "${option}x",
                                selected = speed == option
                            ) { speed = option }
                        }
                    }
                } else {
                    PlaceholderTag()
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Simulated playback.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.75f)
                )
            }
        }

        item(key = "tracks-title") { SectionTitle(title = "Tips") }

        if (tracks.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    title = "No audio",
                    body = "With pack.",
                )
            }
        }

        items(tracks, key = { it.id }) { track ->
            val isCurrent = track.id == currentId
            NotebookBlock(
                modifier = Modifier.fillMaxWidth(),
                onClick = { toggle(track) }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(
                                if (isCurrent) MaterialTheme.colorScheme.secondary
                                else MaterialTheme.colorScheme.primaryContainer
                            )
                            .semantics {
                                contentDescription = when {
                                    isCurrent && playing -> "Pause ${track.title}"
                                    isCurrent -> "Resume ${track.title}"
                                    else -> "Play ${track.title}"
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        PawIcon(
                            name = if (isCurrent && playing) PawIconName.Pause else PawIconName.Play,
                            modifier = Modifier.size(26.dp),
                            tint = if (isCurrent) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            text = track.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append(fmtClock(track.durationSec))
                                if (isCurrent) {
                                    append("  •  ${fmtClock(positionSec.roundToInt())} played")
                                    append(if (playing) "  •  Playing" else "  •  Paused")
                                }
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    PawIcon(
                        PawIconName.Sound,
                        modifier = Modifier.size(24.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isCurrent) {
                    Spacer(Modifier.height(12.dp))
                    LeadLine(
                        progress = if (track.durationSec == 0) 0f
                        else positionSec / track.durationSec.toFloat()
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 11. Wellness trends — Canvas line charts
// ---------------------------------------------------------------------------

@Composable
fun WellnessTrendsScreen(
    points: List<TrendPointUi> = v2PlaceholderWellness(),
    weightPoints: List<TrendPointUi> = v2PlaceholderWeights(),
    dogName: String = "Your dog",
    onBack: () -> Unit
) {
    val latest = points.lastOrNull()
    val first = points.firstOrNull()
    val delta = if (latest != null && first != null) latest.value - first.value else 0f
    val average = if (points.isEmpty()) 0f else points.map { it.value }.average().toFloat()
    val latestWeight = weightPoints.lastOrNull()
    val weightDelta = if (weightPoints.size >= 2) {
        weightPoints.last().value - weightPoints.first().value
    } else 0f

    V2Screen(
        title = "Wellness",
        subtitle = null,
        onBack = onBack
    ) {
        item(key = "hero") {
            NotebookHero {
                HeroEyebrow("Score")
                Spacer(Modifier.height(8.dp))
                if (latest != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = latest.value.roundToInt().toString(),
                            style = MaterialTheme.typography.displayMedium,
                            fontWeight = FontWeight.Medium,
                            color = Color.White
                        )
                        Spacer(Modifier.width(14.dp))
                        Column {
                            V2Pill(
                                text = when {
                                    delta > 0.5f -> "+${delta.roundToInt()}"
                                    delta < -0.5f -> "-${(-delta).roundToInt()}"
                                    else -> "Steady"
                                },
                                container = MaterialTheme.colorScheme.secondaryContainer,
                                content = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Avg ${average.roundToInt()} · ${points.size}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }
                } else {
                    Text(
                        text = "No checks",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Check in, in Care.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
                Spacer(Modifier.height(12.dp))
                PlaceholderTag()
            }
        }

        item(key = "wellness-chart") {
            NotebookBlock(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(icon = PawIconName.Chart, tintIndex = 0)
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Score",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "0–100",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                if (points.size >= 2) {
                    TrendChart(
                        points = points,
                        lineColor = MaterialTheme.colorScheme.primary,
                        fillColor = MaterialTheme.colorScheme.primaryContainer,
                        unit = ""
                    )
                } else {
                    EmptyState(
                        title = "No trend",
                        body = "2 checks needed.",
                    )
                }
            }
        }

        item(key = "weight-chart") {
            NotebookBlock(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(icon = PawIconName.Target, tintIndex = 1)
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Weight",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (latestWeight != null) {
                                "Latest ${"%.1f".format(latestWeight.value)} kg" +
                                    if (weightPoints.size >= 2) {
                                        "  •  ${if (weightDelta >= 0) "+" else ""}${"%.1f".format(weightDelta)} kg overall"
                                    } else ""
                            } else {
                                "Add in Care"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                if (weightPoints.size >= 2) {
                    TrendChart(
                        points = weightPoints,
                        lineColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        fillColor = MaterialTheme.colorScheme.secondaryContainer,
                        unit = " kg"
                    )
                } else {
                    EmptyState(
                        title = "No weights",
                        body = "Add in Care.",
                    )
                }
            }
        }

        item(key = "reading") {
            NotebookBlock(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Trend",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = when {
                        points.size < 2 ->
                            "More checks, clearer trend."
                        delta > 0.5f ->
                            "Climbing. Keep routine."
                        delta < -0.5f ->
                            "Dipped. Vet if it continues."
                        else ->
                            "Steady."
                    },
                    style = MaterialTheme.typography.bodyLarge
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Not vet advice.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TrendChart(
    points: List<TrendPointUi>,
    lineColor: Color,
    fillColor: Color,
    unit: String
) {
    val min = points.minOf { it.value }
    val max = points.maxOf { it.value }
    val span = (max - min).takeIf { it > 0.01f } ?: 1f
    val paddedMin = min - span * 0.15f
    val paddedMax = max + span * 0.15f
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val dotRing = MaterialTheme.colorScheme.surface
    val latestDot = MaterialTheme.colorScheme.secondary

    Column {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .semantics {
                    contentDescription = buildString {
                        append("Trend chart. ")
                        points.forEach { append("${it.label}: ${formatTrendValue(it.value)}$unit. ") }
                    }
                }
        ) {
            val leftPad = 8.dp.toPx()
            val rightPad = 8.dp.toPx()
            val topPad = 14.dp.toPx()
            val bottomPad = 14.dp.toPx()
            val chartW = size.width - leftPad - rightPad
            val chartH = size.height - topPad - bottomPad

            fun xFor(i: Int): Float =
                leftPad + if (points.size == 1) chartW / 2f
                else chartW * i / (points.size - 1).toFloat()

            fun yFor(v: Float): Float =
                topPad + chartH * (1f - (v - paddedMin) / (paddedMax - paddedMin))

            // Horizontal gridlines at min / mid / max of the padded range.
            listOf(0f, 0.5f, 1f).forEach { fraction ->
                val y = topPad + chartH * fraction
                drawLine(
                    color = gridColor,
                    start = Offset(leftPad, y),
                    end = Offset(size.width - rightPad, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            val coords = points.mapIndexed { i, point -> Offset(xFor(i), yFor(point.value)) }

            // Soft area fill under the line.
            val area = Path().apply {
                moveTo(coords.first().x, size.height - bottomPad)
                coords.forEach { lineTo(it.x, it.y) }
                lineTo(coords.last().x, size.height - bottomPad)
                close()
            }
            drawPath(area, fillColor.copy(alpha = 0.55f))

            // The line itself.
            val line = Path().apply {
                moveTo(coords.first().x, coords.first().y)
                coords.drop(1).forEach { lineTo(it.x, it.y) }
            }
            drawPath(
                line,
                lineColor,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )

            // Points, with the latest emphasised.
            coords.forEachIndexed { i, offset ->
                val isLatest = i == coords.lastIndex
                drawCircle(dotRing, radius = if (isLatest) 7.dp.toPx() else 5.dp.toPx(), center = offset)
                drawCircle(
                    if (isLatest) latestDot else lineColor,
                    radius = if (isLatest) 5.dp.toPx() else 3.5.dp.toPx(),
                    center = offset
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = points.first().label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Low ${formatTrendValue(min)}$unit  •  High ${formatTrendValue(max)}$unit",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = points.last().label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatTrendValue(value: Float): String =
    if (value % 1f == 0f) value.roundToInt().toString() else "%.1f".format(value)
