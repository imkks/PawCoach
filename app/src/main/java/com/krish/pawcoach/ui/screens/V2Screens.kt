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
import androidx.compose.ui.graphics.Brush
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
import com.krish.pawcoach.ui.art.DogIllustration
import com.krish.pawcoach.ui.art.PawIcon
import com.krish.pawcoach.ui.art.PawIconName
import com.krish.pawcoach.ui.art.PawPrint
import com.krish.pawcoach.ui.components.ChipPill
import com.krish.pawcoach.ui.components.EmptyState
import com.krish.pawcoach.ui.components.LockBadge
import com.krish.pawcoach.ui.components.PawCard
import com.krish.pawcoach.ui.components.PawProgressBar
import com.krish.pawcoach.ui.components.PrimaryButton
import com.krish.pawcoach.ui.components.ProgressRing
import com.krish.pawcoach.ui.components.ScreenHeader
import com.krish.pawcoach.ui.components.SecondaryButton
import com.krish.pawcoach.ui.components.SectionTitle
import com.krish.pawcoach.ui.theme.PawColors
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * PawCoach v2 screens (Lane C).
 *
 * Self-contained composables: parameters + callbacks only, no ViewModel.
 * The coordinator wires navigation and real data. Every screen works with
 * its default arguments, which are clearly-labelled PLACEHOLDER content so
 * the UI can be reviewed before Krish's Woofz/GoDog exports land. Passing
 * an empty list shows the designed empty state instead.
 *
 * Design rules held throughout: deep teal heroes, amber for actions only,
 * cream background, one hero per screen, 48dp minimum targets, no emoji.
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
    val kind: String, // Programme | Lesson | Command | Article | Breed
    val title: String,
    val subtitle: String,
    val meta: String = "",
    val premium: Boolean = false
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
    val subtitle: String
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
    val size: String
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
    PackUi("core.en", "Core catalogue", "All programmes, commands and articles in English", 58, PackState.Bundled, version = "2.0"),
    PackUi("video.puppy-foundations", "Puppy Foundations video", "12 lesson videos, 720p with chapters", 142, PackState.Installed, version = "1.3"),
    PackUi("video.recall-mastery", "Recall Mastery video", "9 lesson videos, 720p with chapters", 118, PackState.UpdateAvailable, version = "1.1"),
    PackUi("video.loose-lead", "Loose-Lead Walking video", "8 lesson videos, 720p with chapters", 96, PackState.NotDownloaded, premium = true),
    PackUi("breeds.media", "Breed guide photos", "Photos for 786 breed guides", 210, PackState.NotDownloaded),
    PackUi("lang.ru", "Russian language pack", "Full interface, content and subtitles", 34, PackState.Error, error = "Download interrupted — check connection and retry."),
    PackUi("audio.trainer-tips", "Trainer-tips audio", "24 short audio lessons for walks", 47, PackState.NotDownloaded, premium = true)
)

fun v2PlaceholderSearchItems(): List<SearchItemUi> = listOf(
    SearchItemUi("prog-puppy", "Programme", "Puppy Foundations", "First 30 days at home", "12 lessons", false),
    SearchItemUi("prog-recall", "Programme", "Recall Mastery", "Come back, every time", "9 lessons", true),
    SearchItemUi("les-name", "Lesson", "Name recognition", "Puppy Foundations, Day 1", "4 min", false),
    SearchItemUi("les-settle", "Lesson", "Settle on a mat", "Calm at home and in cafes", "6 min", true),
    SearchItemUi("cmd-sit", "Command", "Sit", "Foundation command", "3 min", false),
    SearchItemUi("cmd-leave", "Command", "Leave it", "Impulse control essential", "5 min", false),
    SearchItemUi("art-barking", "Article", "Why dogs bark at the door", "Reading the trigger, then training it", "4 min read", false),
    SearchItemUi("art-puppy-sleep", "Article", "How much sleep puppies need", "The overtired-puppy trap", "3 min read", false),
    SearchItemUi("breed-lab", "Breed", "Labrador Retriever", "Friendly, eager, food-driven", "Large", false),
    SearchItemUi("breed-border", "Breed", "Border Collie", "Brilliant, intense, needs a job", "Medium", false)
)

fun v2PlaceholderCollections(): List<CollectionUi> = listOf(
    CollectionUi("col-first-week", "First week home", "Everything a new puppy needs", 14, 0),
    CollectionUi("col-calm", "Calm dog toolkit", "Settle, mat work and relaxation", 11, 1),
    CollectionUi("col-walks", "Better walks", "Loose lead, recall and focus", 16, 2),
    CollectionUi("col-tricks", "Trick school", "Crowd-pleasers, step by step", 22, 3),
    CollectionUi("col-rainy", "Rainy-day brain games", "Indoor enrichment that tires them out", 9, 4),
    CollectionUi("col-senior", "Senior dog care", "Gentle training for grey muzzles", 8, 5)
)

fun v2PlaceholderFavourites(): List<FavouriteUi> = listOf(
    FavouriteUi("prog-puppy", "Programme", "Puppy Foundations", "Day 4 of 12"),
    FavouriteUi("cmd-leave", "Command", "Leave it", "Foundation command"),
    FavouriteUi("art-barking", "Article", "Why dogs bark at the door", "4 min read")
)

fun v2PlaceholderDiary(): List<DiaryEntryUi> = listOf(
    DiaryEntryUi("d1", "Today, 07:40", "Barking", "Barked at the postman through the window, settled after two minutes.", 4),
    DiaryEntryUi("d2", "Yesterday, 18:15", "Pulling", "Pulled hard toward another dog at the park gate.", 3),
    DiaryEntryUi("d3", "Yesterday, 09:02", "Calm win", "Chose the mat while we ate breakfast. First time.", 1)
)

fun v2PlaceholderBreeds(): List<BreedQuizUi> = listOf(
    BreedQuizUi("Labrador Retriever", "Originally bred to retrieve fishing nets in icy water; famously food-driven.", "Friendly, outgoing, eager", "Large"),
    BreedQuizUi("Border Collie", "Bred to herd sheep with an intense stare; needs a job or invents one.", "Brilliant, intense, workaholic", "Medium"),
    BreedQuizUi("French Bulldog", "Bat ears, compact body, bred as a companion in 19th-century Paris.", "Playful, stubborn, cuddly", "Small"),
    BreedQuizUi("German Shepherd", "Herding breed turned police and service-dog standard.", "Loyal, confident, watchful", "Large"),
    BreedQuizUi("Beagle", "A scent hound with a musical bay, bred to hunt in packs.", "Merry, curious, nose-led", "Medium"),
    BreedQuizUi("Shiba Inu", "Ancient Japanese spitz, cat-like independence, famous side-eye.", "Bold, independent, clean", "Medium"),
    BreedQuizUi("Golden Retriever", "Scottish gundog, gentle mouth, everyone's best friend.", "Kind, patient, eager to please", "Large"),
    BreedQuizUi("Dachshund", "Long body, short legs, bred to hunt badgers underground.", "Brave, stubborn, comic", "Small")
)

fun v2PlaceholderMoments(): List<MomentUi> = listOf(
    MomentUi("m1", "Today", "First mat settle", "Stayed on the mat through breakfast.", hasPhoto = true),
    MomentUi("m2", "Yesterday", "Park gate focus", "Looked at me instead of lunging. Huge.", hasPhoto = true),
    MomentUi("m3", "Mon", "New harness day", "No drama putting it on this time."),
    MomentUi("m4", "Sun", "Beach recall", "Came back from the seagulls. Twice.", hasPhoto = true)
)

fun v2PlaceholderTracks(): List<AudioTrackUi> = listOf(
    AudioTrackUi("t1", "The 3-second rule", "Reward timing that actually teaches", 214),
    AudioTrackUi("t2", "Reading body language", "Stress signals owners miss", 326),
    AudioTrackUi("t3", "Loose-lead reset", "What to do when pulling starts", 268, premium = true),
    AudioTrackUi("t4", "Puppy biting, explained", "Why it happens and the calm fix", 301, premium = true),
    AudioTrackUi("t5", "Building a recall that holds", "From kitchen to open field", 389, premium = true)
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
            .clip(RoundedCornerShape(percent = 50))
            .background(PawColors.AmberSoft)
            .semantics { contentDescription = "Placeholder content" }
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(
            text = "PLACEHOLDER",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.ExtraBold,
            color = PawColors.AmberDeep
        )
    }
}

@Composable
private fun V2Pill(text: String, container: Color, content: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(container)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = content,
            maxLines = 1
        )
    }
}

@Composable
private fun IconBadge(icon: PawIconName, tintIndex: Int, size: Int = 52) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(PawColors.tintFor(tintIndex)),
        contentAlignment = Alignment.Center
    ) {
        PawIcon(
            name = icon,
            modifier = Modifier.size((size * 0.5f).dp),
            tint = PawColors.accentFor(tintIndex)
        )
    }
}

/** The one teal hero per screen. Amber appears inside only on actions. */
@Composable
private fun TealHero(
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(PawColors.heroGradient)
            .padding(22.dp)
    ) {
        Column(content = content)
    }
}

@Composable
private fun HeroEyebrow(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.ExtraBold,
        color = PawColors.AmberBright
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
        title = "Content packs",
        subtitle = "Download once from Cloudflare CDN. Works offline forever.",
        onBack = onBack
    ) {
        item(key = "storage-hero") {
            TealHero {
                HeroEyebrow("On this device")
                Spacer(Modifier.height(8.dp))
                Text(
                    text = fmtMb(storageUsedMb),
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
                Text(
                    text = "$installedCount of $readyCount live packs installed. SHA-256 verified, no account, works offline forever.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f)
                )
                Spacer(Modifier.height(14.dp))
                PawProgressBar(
                    progress = if (readyCount == 0) 0f
                    else (installedCount.toFloat() / readyCount.toFloat()).coerceIn(0f, 1f)
                )
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PrimaryButton(
                        text = "Import a pack zip",
                        icon = PawIconName.Upload,
                        modifier = Modifier.weight(1f)
                    ) {
                        onImport()
                    }
                }
            }
        }

        item(key = "filters") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(filters, key = { it }) { item ->
                    ChipPill(text = item, selected = filter == item) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        filter = item
                    }
                }
            }
        }

        if (packs.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    title = "No packs yet",
                    body = "Your catalogue will appear here. Import a pack file or check for downloads.",
                    actionText = "Import a pack zip",
                    onAction = onImport
                )
            }
        } else if (visible.isEmpty()) {
            item(key = "filter-empty") {
                EmptyState(
                    title = "Nothing in $filter",
                    body = "Try another filter — your packs are still here.",
                    actionText = "Show ready packs",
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
                text = "HD lesson videos and health illustrations download once over HTTPS, verify SHA-256 checksums, and stay available completely offline.",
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
                    "Frees ${fmtMb(pack.sizeMb)}. Your progress stays on this device, " +
                        "and you can download the pack again any time."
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
    PawCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(
                icon = when (pack.state) {
                    PackState.Installed, PackState.Bundled -> PawIconName.Check
                    PackState.Error -> PawIconName.Close
                    else -> PawIconName.Download
                },
                tintIndex = pack.id.hashCode()
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = pack.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.width(8.dp))
                    LockBadge(pack.premium)
                }
                Text(
                    text = pack.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    V2Pill(
                        text = when {
                            pack.state == PackState.Bundled -> "Bundled"
                            pack.state == PackState.Installed -> "Installed"
                            pack.state == PackState.Downloading && pack.stage == "verifying" -> "Verifying SHA-256…"
                            pack.state == PackState.Downloading && pack.stage == "installing" -> "Installing…"
                            pack.state == PackState.Downloading -> "Downloading ${(pack.progress * 100).roundToInt()}%"
                            pack.state == PackState.UpdateAvailable -> "Update ready"
                            pack.state == PackState.Error -> "Needs retry"
                            !pack.readyOnCdn -> "Coming soon"
                            else -> "Ready to download"
                        },
                        container = when {
                            pack.state == PackState.Installed || pack.state == PackState.Bundled -> PawColors.SageSoft
                            pack.state == PackState.Error -> PawColors.CoralSoft
                            pack.state == PackState.UpdateAvailable || pack.state == PackState.Downloading -> PawColors.AmberSoft
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        },
                        content = when {
                            pack.state == PackState.Installed || pack.state == PackState.Bundled -> PawColors.Success
                            pack.state == PackState.Error -> PawColors.Error
                            pack.state == PackState.UpdateAvailable || pack.state == PackState.Downloading -> PawColors.AmberDeep
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Text(
                        text = buildString {
                            if (pack.sizeMb > 0) append(fmtMb(pack.sizeMb))
                            else if (pack.readyOnCdn) append("<1 MB")
                            else append("Size TBD")
                            if (pack.version.isNotBlank() && !pack.version.contains("placeholder")) {
                                append("  •  v${pack.version}")
                            }
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (pack.state == PackState.Downloading) {
            Spacer(Modifier.height(14.dp))
            PawProgressBar(progress = pack.progress)
            Spacer(Modifier.height(6.dp))
            Text(
                text = when (pack.stage) {
                    "verifying" -> "Verifying integrity…"
                    "installing" -> "Unpacking for offline playback…"
                    else -> "${fmtMb((pack.sizeMb * pack.progress).roundToInt())} of ${if (pack.sizeMb > 0) fmtMb(pack.sizeMb) else "<1 MB"} — safe to leave this screen."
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
                color = PawColors.Error
            )
        }

        Spacer(Modifier.height(14.dp))
        when (pack.state) {
            PackState.NotDownloaded, PackState.Error -> if (pack.readyOnCdn) {
                val sizeLabel = if (pack.sizeMb > 0) fmtMb(pack.sizeMb) else "<1 MB"
                PrimaryButton(
                    text = if (pack.state == PackState.Error) "Retry download" else "Download ($sizeLabel)",
                    icon = PawIconName.Download,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onDownload
                )
            } else {
                Text(
                    text = "Planned pack — media not uploaded to CDN yet.",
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
                text = "Delete to free ${if (pack.sizeMb > 0) fmtMb(pack.sizeMb) else "<1 MB"}",
                modifier = Modifier.fillMaxWidth(),
                onClick = onDelete
            )
            PackState.Bundled -> Text(
                text = "Included with the app — always available offline.",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            PackState.Downloading -> SecondaryButton(
                text = "Cancel download",
                modifier = Modifier.fillMaxWidth(),
                onClick = onCancel
            )
        }
    }
}

// ---------------------------------------------------------------------------
// 2. Catalogue search — the whole library, one field
// ---------------------------------------------------------------------------

@Composable
fun CatalogueSearchScreen(
    onOpenResult: (kind: String, id: String) -> Unit = { _, _ -> },
    onBack: () -> Unit,
    sampleResults: List<SearchItemUi> = v2PlaceholderSearchItems()
) {
    val haptics = LocalHapticFeedback.current
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("All") }
    val filters = listOf("All", "Programmes", "Lessons", "Commands", "Articles", "Breeds")
    val kindFor = mapOf(
        "Programmes" to "Programme", "Lessons" to "Lesson", "Commands" to "Command",
        "Articles" to "Article", "Breeds" to "Breed"
    )
    val q = query.trim().lowercase()
    val results = sampleResults.filter { item ->
        (filter == "All" || item.kind == kindFor[filter]) &&
            (q.isEmpty() || "${item.title} ${item.subtitle} ${item.kind}".lowercase().contains(q))
    }
    val suggestions = listOf("recall", "barking", "puppy", "settle", "leave it")

    V2Screen(
        title = "Search",
        subtitle = "Programmes, lessons, commands, articles and breeds.",
        onBack = onBack
    ) {
        item(key = "field") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "Search the catalogue" },
                placeholder = { Text("Try recall, barking, border collie…") },
                leadingIcon = { PawIcon(PawIconName.Search, modifier = Modifier.size(22.dp)) },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(
                            onClick = { query = "" },
                            modifier = Modifier.semantics { contentDescription = "Clear search" }
                        ) { PawIcon(PawIconName.Close, modifier = Modifier.size(22.dp)) }
                    }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search)
            )
        }

        item(key = "filters") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(filters, key = { it }) { item ->
                    ChipPill(text = item, selected = filter == item) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        filter = item
                    }
                }
            }
        }

        if (q.isEmpty() && filter == "All") {
            item(key = "suggestions") {
                Column {
                    SectionTitle(title = "Popular right now")
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(suggestions, key = { it }) { term ->
                            ChipPill(text = term, selected = false) { query = term }
                        }
                    }
                }
            }
        }

        item(key = "count") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = when {
                        results.isEmpty() -> "No results"
                        results.size == 1 -> "1 result"
                        else -> "${results.size} results"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                PlaceholderTag()
            }
        }

        if (results.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    title = "Nothing matches \"$query\"",
                    body = "Try a shorter word, or browse a category above. " +
                        "The full catalogue search arrives with the content packs.",
                    actionText = "Clear search",
                    onAction = { query = ""; filter = "All" }
                )
            }
        }

        items(results, key = { "${it.kind}-${it.id}" }) { item ->
            PawCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onOpenResult(item.kind, item.id)
                }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(
                        icon = when (item.kind) {
                            "Programme" -> PawIconName.Train
                            "Lesson" -> PawIconName.Play
                            "Command" -> PawIconName.Sound
                            "Article" -> PawIconName.Book
                            "Breed" -> PawIconName.Dog
                            else -> PawIconName.Search
                        },
                        tintIndex = item.kind.hashCode()
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            V2Pill(
                                text = item.kind,
                                container = MaterialTheme.colorScheme.primaryContainer,
                                content = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(Modifier.width(8.dp))
                            LockBadge(item.premium)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = listOf(item.subtitle, item.meta)
                                .filter { it.isNotBlank() }.joinToString("  •  "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    PawIcon(
                        PawIconName.ChevronRight,
                        modifier = Modifier.size(24.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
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
        subtitle = "Curated paths and the things you saved.",
        onBack = onBack
    ) {
        item(key = "hero") {
            TealHero {
                HeroEyebrow("Your library")
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "${collections.size} collections,\n${visibleFavourites.size} favourites",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Collections sequence the catalogue into a path, so you never wonder what comes next.",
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
                    title = "Collections are on their way",
                    body = "Curated paths arrive with the content packs. Favourites below work today."
                )
            }
        }

        items(collections.chunked(2), key = { row -> row.joinToString("-") { it.id } }) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                row.forEach { collection ->
                    PawCard(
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
                                .clip(RoundedCornerShape(18.dp))
                                .background(PawColors.tintFor(collection.tintIndex)),
                            contentAlignment = Alignment.Center
                        ) {
                            DogIllustration(
                                seed = collection.id.hashCode(),
                                happy = true,
                                modifier = Modifier.size(84.dp)
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = collection.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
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
                            fontWeight = FontWeight.Bold,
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
                    title = "No favourites yet",
                    body = "Tap the heart on any programme, command or article and it will live here."
                )
            }
        }

        items(visibleFavourites, key = { "fav-${it.id}" }) { favourite ->
            PawCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = { onOpenFavourite(favourite.kind, favourite.id) }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(icon = PawIconName.Heart, tintIndex = favourite.kind.hashCode())
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = favourite.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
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

/** PLACEHOLDER generator — replace with the sequenced, vet-reviewed calendar. */
private fun puppyPlanFor(week: Int): PuppyWeekPlan = when {
    week <= 12 -> PuppyWeekPlan(
        phase = "Settling in",
        focus = "Safety, sleep and your bond. Everything is new; keep the world small and kind.",
        socialisation = listOf(
            "Hear household sounds at low volume",
            "Meet two calm adults at home",
            "Walk on grass, tile and carpet",
            "Ride in the car for five minutes"
        ),
        training = "Name recognition and hand-target games. Thirty seconds at a time, always ending on a win.",
        health = "First vet visit and vaccination schedule. Weigh weekly; ribs should be easy to feel."
    )
    week <= 16 -> PuppyWeekPlan(
        phase = "Socialisation window",
        focus = "The widest learning window of their life. Novelty now prevents fear later.",
        socialisation = listOf(
            "Watch traffic from a quiet distance",
            "Meet a vaccinated, gentle adult dog",
            "Hear a doorbell, then get a treat",
            "Stand on a wobble board or cushion"
        ),
        training = "Sit, hand target and the first recall games indoors. Reward check-ins on walks.",
        health = "Second vaccinations and parasite prevention. Ask the vet about socialisation-safe outings."
    )
    week <= 24 -> PuppyWeekPlan(
        phase = "Confident explorer",
        focus = "Teething, testing and growing independence. Routines carry you both.",
        socialisation = listOf(
            "Cafe visit: settle under the table",
            "Meet people in hats and uniforms",
            "Hear fireworks recording, very quietly",
            "Walk past a playground at a distance"
        ),
        training = "Loose-lead foundations and leave-it. Short sessions, high-value rewards, real-world reps.",
        health = "Teething checks and chew rotation. Discuss neutering timing with your vet."
    )
    week <= 36 -> PuppyWeekPlan(
        phase = "Adolescence begins",
        focus = "Recall gets selective and energy spikes. This is normal, not naughty.",
        socialisation = listOf(
            "Neutral dog-passing on lead",
            "New walking routes twice a week",
            "Grooming and nail handling practice",
            "Calm greetings: four paws down"
        ),
        training = "Recall with a long line, impulse-control games, and settle practice in busier places.",
        health = "Growth-plate aware exercise: avoid repetitive jumping. Keep weight lean."
    )
    else -> PuppyWeekPlan(
        phase = "Young adult",
        focus = "Skills consolidate into habits. Proof behaviours in new places, one variable at a time.",
        socialisation = listOf(
            "Busy park settle at a distance",
            "Travel practice: station or bus stop",
            "Meet novel surfaces and obstacles",
            "Relaxed vet-visit rehearsal"
        ),
        training = "Distance, duration and distraction — raise one at a time. Add a trick for joy.",
        health = "Annual health check planning. Transition to adult food when your vet advises."
    )
}

@Composable
fun PuppyCalendarScreen(
    currentWeek: Int = 10,
    dogName: String = "Your puppy",
    onOpenLesson: (String) -> Unit = {},
    onBack: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var week by remember { mutableIntStateOf(currentWeek.coerceIn(8, 52)) }
    val plan = puppyPlanFor(week)
    val checked = remember(week) { mutableStateMapOf<Int, Boolean>() }
    val doneCount = plan.socialisation.indices.count { checked[it] == true }

    V2Screen(
        title = "Puppy calendar",
        subtitle = "Week by week, from 8 to 52.",
        onBack = onBack
    ) {
        item(key = "hero") {
            TealHero {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        HeroEyebrow(plan.phase)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Week $week",
                            style = MaterialTheme.typography.displayMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Text(
                            text = if (week == currentWeek.coerceIn(8, 52)) {
                                "$dogName is here now."
                            } else {
                                "Previewing week $week."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                    DogIllustration(seed = week, happy = true, modifier = Modifier.size(104.dp))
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
                        text = "Previous week",
                        enabled = week > 8,
                        modifier = Modifier.weight(1f)
                    ) { week = (week - 1).coerceAtLeast(8) }
                    PrimaryButton(
                        text = "Next week",
                        enabled = week < 52,
                        modifier = Modifier.weight(1f)
                    ) { week = (week + 1).coerceAtMost(52) }
                }
            }
        }

        item(key = "focus") {
            PawCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(icon = PawIconName.Target, tintIndex = 0)
                    Spacer(Modifier.width(14.dp))
                    Text(
                        text = "This week's focus",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.weight(1f)
                    )
                    PlaceholderTag()
                }
                Spacer(Modifier.height(12.dp))
                Text(plan.focus, style = MaterialTheme.typography.bodyLarge)
            }
        }

        item(key = "socialisation") {
            PawCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(icon = PawIconName.Dog, tintIndex = 2)
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Socialisation checklist",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "$doneCount of ${plan.socialisation.size} done this week",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                PawProgressBar(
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
                            .clip(RoundedCornerShape(14.dp))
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
            PawCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(icon = PawIconName.Train, tintIndex = 1)
                    Spacer(Modifier.width(14.dp))
                    Text(
                        text = "Training",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(plan.training, style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(16.dp))
                PrimaryButton(
                    text = "Open this week's lesson",
                    icon = PawIconName.Play,
                    modifier = Modifier.fillMaxWidth()
                ) { onOpenLesson("puppy-week-$week") }
            }
        }

        item(key = "health") {
            PawCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(icon = PawIconName.Heart, tintIndex = 4)
                    Spacer(Modifier.width(14.dp))
                    Text(
                        text = "Health",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(plan.health, style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "General guidance only — your vet knows your puppy. PLACEHOLDER content pending vet review.",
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
                        "Most logged: ${it.key}",
                        "${it.value} of ${allEntries.size} entries. Patterns get clearer after a week of logging — keep going."
                    )
                },
                InsightUi(
                    "Average intensity ${"%.1f".format(avg)} of 5",
                    if (avg >= 3.5) "A lively stretch. Shorter, easier reps and more sleep usually help."
                    else "A fairly settled stretch. Note what is working so you can repeat it."
                ),
                if (calmWins > 0) InsightUi(
                    "$calmWins calm win${if (calmWins == 1) "" else "s"} logged",
                    "Logging wins matters — they show the behaviour you are building, not just problems."
                ) else null
            )
        }
    }

    V2Screen(
        title = "Behaviour diary",
        subtitle = "Log it in ten seconds. Patterns appear over time.",
        onBack = onBack
    ) {
        item(key = "add") {
            PawCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "What just happened?",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.weight(1f)
                    )
                    PlaceholderTag()
                }
                Spacer(Modifier.height(14.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(tags, key = { it }) { item ->
                        ChipPill(text = item, selected = tag == item) {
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
                    fontWeight = FontWeight.Bold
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
                                    if (filled) PawColors.AmberSoft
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
                                color = if (filled) PawColors.AmberDeep
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = when (intensity) {
                            1 -> "Barely a blip"
                            2 -> "Mild"
                            3 -> "Noticeable"
                            4 -> "Strong"
                            else -> "Full meltdown"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it; justAdded = false },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("What triggered it? What helped?") },
                    minLines = 2,
                    shape = RoundedCornerShape(18.dp)
                )
                Spacer(Modifier.height(16.dp))
                PrimaryButton(
                    text = if (justAdded) "Logged — nice work" else "Log entry",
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
            item(key = "insights-title") { SectionTitle(title = "Pattern insights") }
            items(shownInsights, key = { it.title }) { insight ->
                PawCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.Top) {
                        IconBadge(icon = PawIconName.Sparkle, tintIndex = insight.title.hashCode())
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = insight.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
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

        item(key = "entries-title") { SectionTitle(title = "Recent entries") }

        if (allEntries.isEmpty()) {
            item(key = "entries-empty") {
                EmptyState(
                    title = "No entries yet",
                    body = "Log the next bark, pull or calm win above. A week of entries reveals the pattern."
                )
            }
        }

        items(allEntries, key = { it.id }) { entry ->
            PawCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    V2Pill(
                        text = entry.tag,
                        container = if (entry.tag == "Calm win") PawColors.SageSoft
                        else MaterialTheme.colorScheme.primaryContainer,
                        content = if (entry.tag == "Calm win") PawColors.Success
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
                                color = if (level <= entry.intensity) PawColors.Amber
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
        subtitle = "Two minutes of play that secretly trains.",
        onBack = onBack
    ) {
        item(key = "hero") {
            TealHero {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        HeroEyebrow("Session score")
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "$totalScore pts",
                            style = MaterialTheme.typography.displayMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Text(
                            text = "Play with $dogName. Treats ready, sessions short.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                    DogIllustration(seed = 7, happy = true, modifier = Modifier.size(104.dp))
                }
            }
        }

        item(key = "picker") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(games, key = { it }) { item ->
                    ChipPill(text = item, selected = game == item) { game = item }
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

    PawCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Name Game",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.ExtraBold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Wait for the signal, say $dogName's name once, and tap the pad the instant they look at you. Faster look, more points.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(18.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 190.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(
                    when (phase) {
                        "ready" -> PawColors.amberGradient
                        "waiting" -> Brush.linearGradient(
                            listOf(PawColors.TealBright, PawColors.Teal)
                        )
                        else -> Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.surfaceVariant,
                                MaterialTheme.colorScheme.surfaceVariant
                            )
                        )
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
                        "ready" -> "Say the name now and tap when your dog looks"
                        "waiting" -> "Wait for the signal"
                        else -> "Tap to start the Name Game"
                    }
                }
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                PawPrint(
                    modifier = Modifier.size(44.dp),
                    color = if (phase == "ready") PawColors.Ink else Color.White.copy(alpha = 0.9f)
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = when (phase) {
                        "waiting" -> "Wait for it…"
                        "ready" -> "Say the name — tap on the look!"
                        "early" -> "Too soon. Tap to retry."
                        "done" -> "${lastMs}ms — tap to go again"
                        else -> "Tap to start"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (phase == "ready") PawColors.Ink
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

    PawCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Find It",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.ExtraBold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Hide a treat under one cup while $dogName watches, shuffle, then let them nose-tap a cup. Tap the cup they choose.",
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
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                when {
                                    revealed && hasTreat -> PawColors.AmberSoft
                                    phase == "revealed" && isPicked -> PawColors.CoralSoft
                                    else -> PawColors.tintFor(cupId + 1)
                                }
                            )
                            .border(
                                width = if (isPicked && phase == "revealed") 2.dp else 1.dp,
                                color = when {
                                    revealed && hasTreat -> PawColors.Amber
                                    phase == "revealed" && isPicked -> PawColors.Coral
                                    else -> MaterialTheme.colorScheme.outlineVariant
                                },
                                shape = RoundedCornerShape(22.dp)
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
                                tint = PawColors.AmberDeep
                            )
                        } else {
                            PawPrint(
                                modifier = Modifier.size(38.dp),
                                color = PawColors.accentFor(cupId + 1)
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
                "show" -> "Watch the treat… shuffling now."
                "guess" -> "Which cup? Let $dogName choose."
                "revealed" -> if (picked == treatCup) {
                    "Found it. Streak of $streak — reward big."
                } else {
                    "Not that one. Show them the treat and reset, no fuss."
                }
                else -> "Streak: $streak"
            },
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(14.dp))
        PrimaryButton(
            text = when (phase) {
                "idle" -> "Hide the treat"
                "show", "guess" -> "Round in play…"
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
    PawCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Calm Down",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.ExtraBold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Ask $dogName to settle. Every 5 seconds a calm-check window opens — tap the pad while they are still settled to score.",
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
                    "Still settled? Tap now."
                } else {
                    "Breathe slow. Next calm-check soon."
                }
                else -> "Scored $hits of 6 calm-checks${if (misses > 0) ", $misses early taps" else ""}. " +
                    if (hits >= 5) "Beautiful settle." else "Calm is a skill — it builds."
            },
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(14.dp))
        if (phase == "running") {
            PrimaryButton(
                text = if (inWindow) "Still calm — score it" else "Wait for the window…",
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
        title = "Breed ID quiz",
        subtitle = "Five clues. How well do you know dogs?",
        onBack = onBack
    ) {
        if (!finished && current != null) {
            val (answer, options) = current
            item(key = "progress") {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Question ${index + 1} of ${questions.size}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        V2Pill(
                            text = "Score $score",
                            container = PawColors.AmberSoft,
                            content = PawColors.AmberDeep
                        )
                        Spacer(Modifier.width(8.dp))
                        PlaceholderTag()
                    }
                    Spacer(Modifier.height(10.dp))
                    PawProgressBar(progress = index.toFloat() / questions.size.toFloat())
                }
            }

            item(key = "clue") {
                TealHero {
                    HeroEyebrow("Which breed is this?")
                    Spacer(Modifier.height(10.dp))
                    DogIllustration(
                        seed = answer.name.hashCode(),
                        happy = true,
                        modifier = Modifier
                            .size(120.dp)
                            .align(Alignment.CenterHorizontally)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = answer.clue,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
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
                PawCard(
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
                                        revealed && isAnswer -> PawColors.Success
                                        revealed && isPicked -> PawColors.Error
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
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        if (revealed && isAnswer) {
                            Text(
                                text = "Correct",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = PawColors.Success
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
                                "Exactly right — ${answer.name}."
                            } else {
                                "That was the ${answer.name}. ${answer.temperament}."
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            SecondaryButton(
                                text = "Breed guide",
                                modifier = Modifier.weight(1f)
                            ) { onOpenBreed(answer.name) }
                            PrimaryButton(
                                text = if (index == questions.lastIndex) "See result" else "Next clue",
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
                TealHero {
                    HeroEyebrow("Quiz complete")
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
                                "Flawless. The dog park fears your knowledge."
                            score >= questions.size - 1 -> "Sharp eye — nearly perfect."
                            score >= 3 -> "Solid. A few breeds still fool you."
                            else -> "Every expert started somewhere. The guides help."
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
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
                        text = "Breed clues are PLACEHOLDER until the 786-breed guide pack lands.",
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
            cleaned.isEmpty() -> "Paste a code first."
            cleaned.length < 8 -> "That code looks too short — check for missing characters."
            !cleaned.all { it.isLetterOrDigit() || it == '-' } ->
                "Codes use letters, numbers and dashes only."
            cleaned == shareCode.uppercase() -> "That is this device's own code."
            else -> null
        }
    }

    V2Screen(
        title = "Family share",
        subtitle = "Same dog, every phone in the house. No account needed.",
        onBack = onBack
    ) {
        item(key = "code-hero") {
            TealHero {
                HeroEyebrow("This device's code")
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.White.copy(alpha = 0.12f))
                        .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                        .semantics { contentDescription = "Share code $shareCode" }
                        .padding(vertical = 20.dp, horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = shareCode,
                        style = MaterialTheme.typography.headlineLarge,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Share this code with family. It carries your dogs, progress, favourites and reminders — nothing leaves the device until you send it.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f)
                )
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PrimaryButton(
                        text = if (copied) "Copied" else "Copy code",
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
            PawCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "What travels with the code",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(Modifier.height(12.dp))
                listOf(
                    "Dog profiles and photos",
                    "Programme progress, streaks and points",
                    "Favourites, diary and moments",
                    "Reminders and wellness history"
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
                                .background(PawColors.SageSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            PawIcon(
                                PawIconName.Check,
                                modifier = Modifier.size(16.dp),
                                tint = PawColors.Success
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(line, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }

        item(key = "import") {
            PawCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Join with a code",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Enter the code from another phone. Importing merges progress and keeps the higher streak.",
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
                            importDone -> Text("Family linked. Welcome aboard.")
                            else -> Text("Codes are not case-sensitive.")
                        }
                    },
                    shape = RoundedCornerShape(18.dp),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        imeAction = ImeAction.Done
                    )
                )
                Spacer(Modifier.height(8.dp))
                PrimaryButton(
                    text = if (importDone) "Linked" else "Import and link",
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
                        importError = "That code could not be read. Ask for a fresh one."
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
        subtitle = "The small wins, kept.",
        onBack = onBack
    ) {
        item(key = "hero") {
            TealHero {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        HeroEyebrow("Journal")
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "${all.size} moments\nand counting",
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Training is a story. This is where it gets told.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                    DogIllustration(seed = 11, happy = true, modifier = Modifier.size(104.dp))
                }
            }
        }

        item(key = "add") {
            PawCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Add a moment",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.weight(1f)
                    )
                    PlaceholderTag()
                }
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Title — first beach recall") },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp)
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("What happened? How did it feel?") },
                    minLines = 2,
                    shape = RoundedCornerShape(18.dp)
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SecondaryButton(text = "Add photo", modifier = Modifier.weight(1f)) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onPickPhoto()
                        photoNote =
                            "Photo picker is a PLACEHOLDER — wiring lands with the media lane."
                    }
                    PrimaryButton(
                        text = "Save moment",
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
                    title = "Your story starts here",
                    body = "Save the first small win above — a look, a settle, a brave step."
                )
            }
        }

        items(all.chunked(2), key = { row -> row.joinToString("-") { it.id } }) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                row.forEach { moment ->
                    PawCard(modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.15f)
                                .clip(RoundedCornerShape(18.dp))
                                .background(PawColors.tintFor(moment.id.hashCode()))
                                .semantics {
                                    contentDescription = if (moment.hasPhoto) {
                                        "Photo placeholder for ${moment.title}"
                                    } else {
                                        "Illustration for ${moment.title}"
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            DogIllustration(
                                seed = moment.id.hashCode(),
                                happy = true,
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
                            text = moment.dateLabel.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = moment.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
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
        title = "Trainer tips",
        subtitle = "Short audio lessons for walks and commutes.",
        onBack = onBack
    ) {
        item(key = "now-playing") {
            TealHero {
                HeroEyebrow(if (playing) "Now playing" else "Trainer audio")
                Spacer(Modifier.height(10.dp))
                Text(
                    text = current?.title ?: "Pick a tip to start",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = current?.subtitle
                        ?: "Three to six minutes each. Listen while you walk — eyes on your dog.",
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
                            ChipPill(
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
                    text = "Playback is simulated in this build — the real audio engine lands with the media lane. PLACEHOLDER",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.75f)
                )
            }
        }

        item(key = "tracks-title") { SectionTitle(title = "All tips") }

        if (tracks.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    title = "No audio yet",
                    body = "Trainer tips arrive with the audio pack. Download it from Content packs."
                )
            }
        }

        items(tracks, key = { it.id }) { track ->
            val isCurrent = track.id == currentId
            PawCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = { toggle(track) }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(
                                if (isCurrent) PawColors.amberGradient
                                else Brush.linearGradient(
                                    listOf(PawColors.TealSoft, PawColors.TealSoft)
                                )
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
                            tint = if (isCurrent) PawColors.Ink else PawColors.Teal
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(Modifier.width(8.dp))
                            LockBadge(track.premium)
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
                            fontWeight = FontWeight.Bold,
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
                    PawProgressBar(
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
        title = "Wellness trends",
        subtitle = "How $dogName is doing, over time.",
        onBack = onBack
    ) {
        item(key = "hero") {
            TealHero {
                HeroEyebrow("Wellness score")
                Spacer(Modifier.height(8.dp))
                if (latest != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = latest.value.roundToInt().toString(),
                            style = MaterialTheme.typography.displayMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Spacer(Modifier.width(14.dp))
                        Column {
                            V2Pill(
                                text = when {
                                    delta > 0.5f -> "Up ${delta.roundToInt()} since ${first?.label}"
                                    delta < -0.5f -> "Down ${(-delta).roundToInt()} since ${first?.label}"
                                    else -> "Steady since ${first?.label}"
                                },
                                container = PawColors.AmberSoft,
                                content = PawColors.AmberDeep
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Average ${average.roundToInt()} across ${points.size} checks.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }
                } else {
                    Text(
                        text = "No checks yet",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Your first wellness check starts the trend line.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
                Spacer(Modifier.height(12.dp))
                PlaceholderTag()
            }
        }

        item(key = "wellness-chart") {
            PawCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(icon = PawIconName.Chart, tintIndex = 0)
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Wellness score",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Higher is better, 0-100",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                if (points.size >= 2) {
                    TrendChart(
                        points = points,
                        lineColor = PawColors.Teal,
                        fillColor = PawColors.TealSoft,
                        unit = ""
                    )
                } else {
                    EmptyState(
                        title = "Not enough data yet",
                        body = "Two or more wellness checks draw the trend. The first one takes a minute."
                    )
                }
            }
        }

        item(key = "weight-chart") {
            PawCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(icon = PawIconName.Target, tintIndex = 1)
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Weight",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = if (latestWeight != null) {
                                "Latest ${"%.1f".format(latestWeight.value)} kg" +
                                    if (weightPoints.size >= 2) {
                                        "  •  ${if (weightDelta >= 0) "+" else ""}${"%.1f".format(weightDelta)} kg overall"
                                    } else ""
                            } else {
                                "Log a weight to start the line"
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
                        lineColor = PawColors.AmberDeep,
                        fillColor = PawColors.AmberSoft,
                        unit = " kg"
                    )
                } else {
                    EmptyState(
                        title = "No weight trend yet",
                        body = "Weigh-ins from vet visits or home scales will chart here."
                    )
                }
            }
        }

        item(key = "reading") {
            PawCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Reading the trend",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = when {
                        points.size < 2 ->
                            "Once checks accumulate, this space explains what moved the score and what to do next."
                        delta > 0.5f ->
                            "The score is climbing. Whatever changed in routine, sleep or training load — keep it."
                        delta < -0.5f ->
                            "The score dipped. Look for changes in appetite, sleep or exercise, and mention it at the next vet visit if it continues."
                        else ->
                            "Holding steady is a good sign. Consistency in routine is doing its job."
                    },
                    style = MaterialTheme.typography.bodyLarge
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Trends support, never replace, veterinary advice. PLACEHOLDER scoring until wellness rules are confirmed.",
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
                    if (isLatest) PawColors.Amber else lineColor,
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
                fontWeight = FontWeight.Bold,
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
