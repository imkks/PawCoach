package com.krish.pawcoach.ui.screens

import android.net.Uri
import android.widget.VideoView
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.krish.pawcoach.ui.art.DogIllustration
import com.krish.pawcoach.ui.art.PawIcon
import com.krish.pawcoach.ui.art.PawIconName
import com.krish.pawcoach.ui.components.PrimaryButton
import com.krish.pawcoach.ui.components.ScreenHeader
import com.krish.pawcoach.data.PackImagePaths
import com.krish.pawcoach.platform.AutoDownloads
import com.krish.pawcoach.platform.MediaEngine
import com.krish.pawcoach.platform.PackManager
import com.krish.pawcoach.platform.PackReady
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Lesson video player.
 *
 * Videos auto-download in the background; there is no download button
 * here, ever. Ready: it plays. Not ready: one short line. No PiP or
 * captions UI until those actually exist — dead controls are worse
 * than none.
 */

data class ChapterUi(val title: String, val startSec: Int)

@Composable
fun LessonVideoPlayer(
    title: String,
    videoUri: String? = null,
    chapters: List<ChapterUi> = emptyList(),
    onBack: () -> Unit,
    onComplete: () -> Unit = {},
    /**
     * False when no video pack exists for this lesson at all (Woofz):
     * the honest state is "No video for this lesson", never an
     * "Arriving" that cannot resolve. Session hides its row then;
     * this guards a restored/deep-linked route.
     */
    videoExpected: Boolean = true
) {
    val haptics = LocalHapticFeedback.current
    var playing by remember(videoUri) { mutableStateOf(false) }
    var prepared by remember(videoUri) { mutableStateOf(false) }
    var positionSec by rememberSaveable(videoUri) { mutableFloatStateOf(0f) }
    var durationSec by remember(videoUri) { mutableIntStateOf(0) }
    var speed by rememberSaveable { mutableFloatStateOf(1f) }
    var completed by remember { mutableStateOf(false) }
    var error by remember(videoUri) { mutableStateOf<String?>(null) }
    var retryKey by remember { mutableIntStateOf(0) }
    var scrubbing by remember { mutableStateOf(false) }
    var videoView by remember { mutableStateOf<VideoView?>(null) }
    var mediaPlayer by remember { mutableStateOf<android.media.MediaPlayer?>(null) }
    val speeds = listOf(0.75f, 1f, 1.25f, 1.5f)
    val hasVideo = !videoUri.isNullOrBlank()

    // Pause when the app leaves the foreground; never keep audio running
    // behind the user's back.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                videoView?.pause()
                playing = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            videoView?.stopPlayback()
        }
    }

    // Poll position while playing (VideoView has no position callback).
    LaunchedEffect(playing, prepared, retryKey) {
        while (playing && prepared) {
            videoView?.let { view ->
                if (!scrubbing) positionSec = view.currentPosition / 1000f
                if (durationSec <= 0 && view.duration > 0) {
                    durationSec = view.duration / 1000
                }
            }
            delay(250)
        }
    }

    // Playback speed via playbackParams (API 23+; minSdk is 26).
    LaunchedEffect(speed, prepared, retryKey) {
        if (prepared) {
            runCatching {
                mediaPlayer?.let { mp ->
                    val wasPlaying = mp.isPlaying
                    mp.playbackParams = mp.playbackParams.setSpeed(speed)
                    if (!wasPlaying) mp.pause()
                }
            }
        }
    }

    fun togglePlay() {
        val view = videoView ?: return
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (playing) {
            view.pause()
            playing = false
        } else {
            if (durationSec > 0 && positionSec >= durationSec - 0.5f) {
                view.seekTo(0)
                positionSec = 0f
                completed = false
            }
            view.start()
            playing = true
        }
    }

    fun seekTo(seconds: Float) {
        val target = seconds.coerceAtLeast(0f)
        positionSec = target
        videoView?.seekTo((target * 1000).roundToInt())
    }

    val activeChapter = chapters.lastOrNull { positionSec >= it.startSec }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        ScreenHeader(
            title = title,
            subtitle = when { hasVideo -> null; videoExpected -> "Arriving"; else -> null },
            onBack = onBack
        )
        LazyColumn(
            state = androidx.compose.foundation.lazy.rememberLazyListState(),
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "stage") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.scrim)
                        .semantics {
                            contentDescription = when {
                                error != null -> "Video failed to load"
                                hasVideo -> "Lesson video player"
                                else -> if (videoExpected) "Video arriving" else "No video for this lesson"
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        error != null -> Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(24.dp)
                        ) {
                            PawIcon(
                                PawIconName.Close,
                                modifier = Modifier.size(40.dp),
                                tint = MaterialTheme.colorScheme.secondaryContainer
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "This video would not play",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Medium,
                                color = Color.White,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = error ?: "",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.85f),
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(16.dp))
                            PrimaryButton(text = "Try again", icon = PawIconName.Play) {
                                error = null
                                prepared = false
                                playing = false
                                positionSec = 0f
                                retryKey++
                            }
                        }

                        hasVideo -> {
                            key(retryKey, videoUri) {
                            AndroidView(
                                factory = { context ->
                                    VideoView(context).also { view ->
                                        videoView = view
                                        view.setVideoURI(Uri.parse(videoUri))
                                        view.setOnPreparedListener { player ->
                                            mediaPlayer = player
                                            prepared = true
                                            durationSec =
                                                (player.duration / 1000).coerceAtLeast(0)
                                            runCatching {
                                                player.playbackParams =
                                                    player.playbackParams.setSpeed(speed)
                                            }
                                            // Rotation / process death:
                                            // resume where the owner was.
                                            if (positionSec > 1f) {
                                                view.seekTo(
                                                    (positionSec * 1000).roundToInt()
                                                )
                                            }
                                        }
                                        view.setOnCompletionListener {
                                            playing = false
                                            positionSec = durationSec.toFloat()
                                            if (!completed) {
                                                completed = true
                                                onComplete()
                                            }
                                        }
                                        view.setOnErrorListener { _, _, _ ->
                                            error = "Try again."
                                            playing = false
                                            true
                                        }
                                    }
                                },
                                update = { view ->
                                    videoView = view
                                    view.keepScreenOn = playing
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                            }
                            if (!playing) {
                                Box(
                                    modifier = Modifier
                                        .size(76.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                        .clickable(role = Role.Button) { togglePlay() }
                                        .semantics { contentDescription = "Play video" },
                                    contentAlignment = Alignment.Center
                                ) {
                                    PawIcon(
                                        PawIconName.Play,
                                        modifier = Modifier.size(36.dp),
                                        tint = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                            if (!prepared) {
                                Text(
                                    text = "Loading video…",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 14.dp)
                                )
                            }
                        }

                        else -> Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(24.dp)
                        ) {
                            DogIllustration(
                                seed = title.hashCode(),
                                happy = true,
                                modifier = Modifier.size(110.dp)
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = if (videoExpected) "Video arriving." else "No video for this lesson.",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Medium,
                                color = Color.White,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            item(key = "controls") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (hasVideo && error == null) {
                        Slider(
                            value = positionSec.coerceIn(
                                0f, durationSec.toFloat().coerceAtLeast(1f)
                            ),
                            onValueChange = {
                                scrubbing = true
                                positionSec = it
                            },
                            onValueChangeFinished = {
                                seekTo(positionSec)
                                scrubbing = false
                            },
                            valueRange = 0f..durationSec.toFloat().coerceAtLeast(1f),
                            enabled = prepared && durationSec > 0,
                            modifier = Modifier.semantics {
                                contentDescription =
                                    "Seek, ${fmtVideoClock(positionSec.roundToInt())} of ${fmtVideoClock(durationSec)}"
                            }
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MetaLine(fmtVideoClock(positionSec.roundToInt()))
                            MetaLine(
                                if (durationSec > 0) fmtVideoClock(durationSec) else "--:--"
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        PrimaryButton(
                            text = if (playing) "Pause" else "Play",
                            icon = if (playing) PawIconName.Pause else PawIconName.Play,
                            enabled = prepared,
                            modifier = Modifier.fillMaxWidth()
                        ) { togglePlay() }
                        Spacer(Modifier.height(16.dp))
                        MetaLine("Speed")
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            items(speeds, key = { it }) { option ->
                                FilterTab(text = "${option}x", selected = speed == option) {
                                    speed = option
                                }
                            }
                        }
                    }
                }
            }

            if (chapters.isNotEmpty()) {
                item(key = "chapters-title") { NotebookHead(title = "Chapters") }
                items(chapters, key = { "${it.startSec}-${it.title}" }) { chapter ->
                    val isActive = hasVideo && chapter == activeChapter
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clickable(
                                    enabled = hasVideo && error == null,
                                    role = Role.Button
                                ) {
                                    haptics.performHapticFeedback(
                                        HapticFeedbackType.TextHandleMove
                                    )
                                    seekTo(chapter.startSec.toFloat())
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PawIcon(
                                name = if (isActive && playing) {
                                    PawIconName.Pause
                                } else {
                                    PawIconName.Play
                                },
                                modifier = Modifier.size(20.dp),
                                tint = if (isActive) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = chapter.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                MetaLine(
                                    buildString {
                                        append(fmtVideoClock(chapter.startSec))
                                        if (isActive) append(" · playing now")
                                    }
                                )
                            }
                        }
                        NotebookRule()
                    }
                }
            }

            item(key = "complete") {
                Column {
                    PrimaryButton(
                        text = if (completed) "Lesson complete" else "Mark lesson complete",
                        icon = PawIconName.Check,
                        enabled = !completed,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        completed = true
                        onComplete()
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable(role = Role.Button, onClick = onBack)
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        PawIcon(
                            PawIconName.Back,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Back to lesson steps",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

/**
 * Demo-video slot (demo-video.all: 23 solvers + 70 commands,
 * `demo/<kind>-<id>.mp4`). Muted, autoplaying, looping, one tap
 * to pause/play — no seek/speed chrome for a short demo. While
 * the pack is absent (placeholder today: generating, not
 * uploaded) or a file fails to play, [fallback] — the slot's
 * existing cover art — shows instead, never a blank or an
 * "arriving" promise. Resolves off the main thread and
 * re-resolves when a pack lands, so the video swaps in live
 * over the cover; a missing file boosts the pack, which no-ops
 * while it is unpublished (AutoDownloads.boost refuses
 * placeholders) and fronts it once published.
 */
@Composable
fun DemoVideoSlot(
    kind: String,
    id: String,
    title: String,
    modifier: Modifier = Modifier,
    fallback: @Composable (Modifier) -> Unit
) {
    val context = LocalContext.current
    val packVersion by PackReady.version.collectAsState()
    var videoFile by remember(kind, id) { mutableStateOf<File?>(null) }
    var failed by remember(kind, id) { mutableStateOf(false) }
    var playing by remember(kind, id) { mutableStateOf(false) }
    var videoView by remember(kind, id) { mutableStateOf<VideoView?>(null) }

    LaunchedEffect(kind, id, packVersion) {
        val resolved = withContext(Dispatchers.IO) {
            PackReady.ensureRefreshed(context)
            val file = MediaEngine.resolveDemoVideo(context, kind, id)
            if (file == null &&
                !PackManager.isInstalled(
                    context, PackImagePaths.DEMO_VIDEO_PACK_ID
                )
            ) {
                AutoDownloads.boost(
                    context, PackImagePaths.DEMO_VIDEO_PACK_ID
                )
            }
            file
        }
        if (resolved != null) {
            videoFile = resolved
            failed = false
        }
    }

    // Never keep a demo running behind the owner's back.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, kind, id) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                videoView?.pause()
                playing = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            videoView?.stopPlayback()
        }
    }

    val file = videoFile
    if (file == null || failed) {
        fallback(modifier)
        return
    }

    Box(
        modifier = modifier
            .background(MaterialTheme.colorScheme.scrim)
            .clickable(role = Role.Button) {
                val view = videoView ?: return@clickable
                if (playing) {
                    view.pause()
                    playing = false
                } else {
                    view.start()
                    playing = true
                }
            }
            .semantics {
                contentDescription =
                    "Demo video: $title, tap to " +
                        if (playing) "pause" else "play"
            },
        contentAlignment = Alignment.Center
    ) {
        key(file.absolutePath) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).also { view ->
                        videoView = view
                        view.setVideoURI(Uri.fromFile(file))
                        view.setOnPreparedListener { player ->
                            player.isLooping = true
                            player.setVolume(0f, 0f)
                            view.start()
                            playing = true
                        }
                        view.setOnErrorListener { _, _, _ ->
                            failed = true
                            playing = false
                            true
                        }
                    }
                },
                update = { view -> videoView = view },
                modifier = Modifier.fillMaxSize()
            )
        }
        if (!playing) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                PawIcon(
                    PawIconName.Play,
                    modifier = Modifier.size(28.dp),
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    }
}

private fun fmtVideoClock(totalSec: Int): String {
    val s = totalSec.coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}
