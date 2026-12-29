package com.krish.pawcoach.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.ToneGenerator
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Audio playback for trainer-tip / soothing tracks + lesson-video resolution.
 *
 * Real tracks arrive inside downloaded content packs (audio files (mp3/wav)).
 * Until Krish's content drop, [playPlaceholder] generates a real tone WAV on
 * device and plays it through the same MediaPlayer path, so play/pause/
 * seek/speed/sleep-timer UI is fully exercisable with zero assets; a
 * ToneGenerator beep is the last-resort fallback if file playback fails.
 * (Clicker/whistle/soothing-noise synthesis stays in PawAudio.)
 *
 * One engine instance per screen; call [release] when it leaves composition.
 * All methods are main-thread safe.
 */
class MediaEngine {

    data class MediaState(
        val title: String = "",
        val isPlaying: Boolean = false,
        val positionMs: Int = 0,
        val durationMs: Int = 0,
        val speed: Float = 1.0f,
        val isPlaceholder: Boolean = false,
        /** Epoch ms when the sleep timer will pause playback; 0 = no timer. */
        val sleepTimerEndsAtMs: Long = 0L,
        val error: String = ""
    )

    private val _state = MutableStateFlow(MediaState())
    val state: StateFlow<MediaState> = _state.asStateFlow()

    private var player: MediaPlayer? = null
    private var toneGenerator: ToneGenerator? = null
    private val handler = Handler(Looper.getMainLooper())
    private var sleepRunnable: Runnable? = null

    private val ticker = object : Runnable {
        override fun run() {
            val p = player
            if (p != null) {
                try {
                    _state.value = _state.value.copy(
                        positionMs = p.currentPosition,
                        durationMs = p.duration.coerceAtLeast(0),
                        isPlaying = p.isPlaying
                    )
                } catch (e: IllegalStateException) {
                    // Player released mid-tick; stop ticking.
                    return
                }
                handler.postDelayed(this, 250L)
            }
        }
    }

    /** Play an audio file from an installed pack (or anywhere readable). */
    fun playFile(file: File, title: String = file.nameWithoutExtension) {
        if (!file.isFile) {
            _state.value = _state.value.copy(
                title = title, isPlaying = false,
                error = "Audio file not downloaded yet"
            )
            return
        }
        startPlayer(title, isPlaceholder = false) { setDataSource(file.absolutePath) }
    }

    /**
     * Play a generated placeholder track (trainer tip / soothing stand-in).
     * The WAV is cached in cacheDir/placeholder-audio so seek/speed behave
     * exactly like a real track. [freqHz] varies the tone per track.
     */
    fun playPlaceholder(
        context: Context,
        title: String,
        freqHz: Int = 440,
        seconds: Int = 30
    ) {
        val file = placeholderTrackFile(context, title, freqHz, seconds)
        if (file == null) {
            playToneFallback(title)
            return
        }
        startPlayer(title, isPlaceholder = true) { setDataSource(file.absolutePath) }
    }

    /** Resolve + play a pack audio track by id, placeholder if not installed. */
    fun playTrack(context: Context, trackId: String, title: String = trackId) {
        val file = resolvePackAudio(context, trackId)
        if (file != null) playFile(file, title) else playPlaceholder(context, title)
    }

    fun pause() {
        try {
            if (player?.isPlaying == true) player?.pause()
        } catch (e: IllegalStateException) {
        }
        _state.value = _state.value.copy(isPlaying = false)
    }

    fun resume() {
        try {
            player?.start()
            _state.value = _state.value.copy(isPlaying = true, error = "")
            restartTicker()
        } catch (e: IllegalStateException) {
            _state.value = _state.value.copy(error = "Nothing to resume")
        }
    }

    fun toggle() {
        if (_state.value.isPlaying) pause() else resume()
    }

    fun seekTo(positionMs: Int) {
        val duration = _state.value.durationMs
        val target = if (duration > 0) positionMs.coerceIn(0, duration)
        else positionMs.coerceAtLeast(0)
        try {
            player?.seekTo(target)
            _state.value = _state.value.copy(positionMs = target)
        } catch (e: IllegalStateException) {
        }
    }

    /** Playback speed 0.5x–2.0x (trainer tips at 1.25x/1.5x, soothing slow). */
    fun setSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        try {
            player?.let { p ->
                val wasPlaying = p.isPlaying
                p.playbackParams = p.playbackParams.setSpeed(clamped)
                if (!wasPlaying) p.pause() // setting params can auto-start
            }
            _state.value = _state.value.copy(speed = clamped)
        } catch (e: Exception) {
            // Some codecs reject speed changes; keep playing at 1x.
        }
    }

    /** Pause playback after [minutes] (0 cancels). For soothing/settle audio. */
    fun setSleepTimer(minutes: Int) {
        sleepRunnable?.let { handler.removeCallbacks(it) }
        sleepRunnable = null
        if (minutes <= 0) {
            _state.value = _state.value.copy(sleepTimerEndsAtMs = 0L)
            return
        }
        val runnable = Runnable {
            pause()
            _state.value = _state.value.copy(sleepTimerEndsAtMs = 0L)
        }
        sleepRunnable = runnable
        handler.postDelayed(runnable, minutes * 60_000L)
        _state.value = _state.value.copy(
            sleepTimerEndsAtMs = System.currentTimeMillis() + minutes * 60_000L
        )
    }

    fun stop() {
        setSleepTimer(0)
        handler.removeCallbacks(ticker)
        try {
            player?.stop()
        } catch (e: IllegalStateException) {
        }
        player?.release()
        player = null
        toneGenerator?.release()
        toneGenerator = null
        _state.value = MediaState(speed = _state.value.speed)
    }

    /** Release everything. Call on dispose; engine is reusable afterwards. */
    fun release() = stop()

    // ---- internals ---------------------------------------------------------

    private fun startPlayer(
        title: String,
        isPlaceholder: Boolean,
        configure: MediaPlayer.() -> Unit
    ) {
        stop()
        val speed = _state.value.speed
        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                configure()
                setOnCompletionListener {
                    _state.value = _state.value.copy(
                        isPlaying = false,
                        positionMs = _state.value.durationMs
                    )
                }
                setOnErrorListener { _, _, _ ->
                    _state.value = _state.value.copy(
                        isPlaying = false, error = "Could not play this audio"
                    )
                    true
                }
                prepare()
                if (speed != 1.0f) {
                    try {
                        playbackParams = playbackParams.setSpeed(speed)
                    } catch (e: Exception) {
                    }
                }
                start()
            }
            player = mp
            _state.value = MediaState(
                title = title, isPlaying = true,
                durationMs = mp.duration.coerceAtLeast(0),
                speed = speed, isPlaceholder = isPlaceholder
            )
            restartTicker()
        } catch (e: Exception) {
            _state.value = MediaState(
                title = title, isPlaceholder = isPlaceholder, speed = speed,
                error = "Could not play this audio"
            )
            if (isPlaceholder) playToneFallback(title)
        }
    }

    /** Last resort when no file can play: a short system tone, clearly a stub. */
    private fun playToneFallback(title: String) {
        try {
            toneGenerator?.release()
            toneGenerator = ToneGenerator(AudioManager.STREAM_MUSIC, 60).also {
                it.startTone(ToneGenerator.TONE_PROP_BEEP, 600)
            }
            _state.value = _state.value.copy(
                title = title, isPlaying = false, isPlaceholder = true,
                error = "PLACEHOLDER tone — real audio arrives with the content pack"
            )
        } catch (e: Exception) {
            // Audio is a nice-to-have; never crash over it.
        }
    }

    private fun restartTicker() {
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    companion object {
        private val AUDIO_EXTENSIONS = listOf("mp3", "m4a", "aac", "ogg", "wav")
        private val VIDEO_EXTENSIONS = listOf("mp4", "webm", "mkv", "mov")
        // Image extensions/paths: data/PackImagePaths (single source).

        /** Cached generated WAV for [title]; null if it cannot be written. */
        fun placeholderTrackFile(
            context: Context,
            title: String,
            freqHz: Int = 440,
            seconds: Int = 30
        ): File? = try {
            val dir = File(context.applicationContext.cacheDir, "placeholder-audio")
                .apply { mkdirs() }
            val safe = title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
                .ifBlank { "track" }
            val file = File(dir, "$safe-$freqHz-$seconds.wav")
            if (!file.isFile || file.length() == 0L) {
                file.writeBytes(PackManager.placeholderWavBytes(freqHz, seconds))
            }
            file
        } catch (e: Exception) {
            null
        }

        /**
         * Lesson video inside an installed pack, or null when the pack (or
         * the real video) is not on device yet — UI then shows the
         * placeholder/steps view instead of a broken player.
         * Looks for video/<lessonId>.<ext> and lessons/<lessonId>/video.<ext>
         * in [packId]'s pack, or in every installed pack when packId is null.
         */
        fun resolveLessonVideo(
            context: Context,
            lessonId: String,
            packId: String? = null
        ): File? = resolveInPacks(context, packId) { packDir ->
            VIDEO_EXTENSIONS.firstNotNullOfOrNull { ext ->
                listOf(
                    File(packDir, "video/$lessonId.$ext"),
                    File(packDir, "lessons/$lessonId/video.$ext"),
                    File(packDir, "$lessonId.$ext")
                ).firstOrNull { it.isFile }
            }
        }

        /**
         * Lesson cover inside an installed pack
         * (`images/lessons/<lessonId>.webp`; 40/40 GoDog covers ship).
         * Pass [packId] (PackManager.packIdForProgramme) when known so
         * only that pack is probed. Disk I/O: call off the main thread.
         */
        fun resolveLessonImage(
            context: Context,
            lessonId: String,
            packId: String? = null
        ): File? = resolveImageCandidates(
            context, com.krish.pawcoach.data.PackImagePaths.lessonCover(lessonId), packId
        )

        /**
         * Step illustration (`images/steps/<lessonId>_<n>.webp`;
         * 131/147 GoDog steps ship one — the rest are fallback-only).
         */
        fun resolveStepImage(
            context: Context,
            lessonId: String,
            stepNumber: Int,
            packId: String? = null
        ): File? = resolveImageCandidates(
            context,
            com.krish.pawcoach.data.PackImagePaths.stepImage(lessonId, stepNumber),
            packId
        )

        /**
         * Article/health cover (`images/health/<articleId>.webp`).
         * Only the 20 gd-health-* articles have one today; every other
         * article is fallback-only (PackImagePaths.packIdForArticle).
         */
        fun resolveArticleImage(
            context: Context,
            articleId: String,
            packId: String? = null
        ): File? = resolveImageCandidates(
            context, com.krish.pawcoach.data.PackImagePaths.articleCover(articleId), packId
        )

        /** Small article cover for list rows (`<articleId>_thumb.webp`). */
        fun resolveArticleThumb(
            context: Context,
            articleId: String,
            packId: String? = null
        ): File? = resolveImageCandidates(
            context, com.krish.pawcoach.data.PackImagePaths.articleThumb(articleId), packId
        )

        /** Health topic icon (`images/health/topic_<topic>.webp`). */
        fun resolveHealthTopicImage(
            context: Context,
            topic: String,
            packId: String? = com.krish.pawcoach.data.PackImagePaths.HEALTH_PACK_ID
        ): File? = resolveImageCandidates(
            context, com.krish.pawcoach.data.PackImagePaths.healthTopic(topic), packId
        )

        /** Command cover inside woofz-media.all (`images/commands/<id>.webp`). */
        fun resolveCommandImage(
            context: Context,
            commandId: String,
            packId: String? = com.krish.pawcoach.data.PackImagePaths.WOOFZ_PACK_ID
        ): File? = resolveImageCandidates(
            context, com.krish.pawcoach.data.PackImagePaths.commandCover(commandId), packId
        )

        /** Command icon inside woofz-media.all (`images/commands/<id>_icon.webp`). */
        fun resolveCommandIcon(
            context: Context,
            commandId: String,
            packId: String? = com.krish.pawcoach.data.PackImagePaths.WOOFZ_PACK_ID
        ): File? = resolveImageCandidates(
            context, com.krish.pawcoach.data.PackImagePaths.commandIcon(commandId), packId
        )

        /** Programme or plan cover inside woofz-media.all (`images/programmes/<id>.webp`). */
        fun resolveProgrammeImage(
            context: Context,
            programmeId: String,
            packId: String? = com.krish.pawcoach.data.PackImagePaths.WOOFZ_PACK_ID
        ): File? = resolveImageCandidates(
            context, com.krish.pawcoach.data.PackImagePaths.programmeCover(programmeId), packId
        )

        /** Sound effect MP3 inside woofz-audio.sfx (`audio/<name>.mp3`). */
        fun resolveAudioSfx(
            context: Context,
            name: String
        ): File? = resolveInPacks(context, com.krish.pawcoach.data.PackImagePaths.WOOFZ_AUDIO_PACK_ID) { packDir ->
            File(packDir, com.krish.pawcoach.data.PackImagePaths.audioSfx(name))
                .takeIf { it.isFile && it.length() > 0L }
        }

        /**
         * Breed photo from breed-media.all (published 1.0.0, 815
         * breeds): `breed/<breedId>-adult.webp`, or `-puppy` when
         * [puppy] with the adult photo as fallback before the
         * designed Canvas fallback.
         */
        fun resolveBreedImage(
            context: Context,
            breedId: String,
            puppy: Boolean = false,
            packId: String? = com.krish.pawcoach.data.PackImagePaths.BREED_PACK_ID
        ): File? = resolveImageCandidates(
            context,
            com.krish.pawcoach.data.PackImagePaths
                .breedImageCandidates(breedId, puppy),
            packId
        )

        /**
         * Solver illustration from solver-media.all
         * (`solver/<solverId>.webp`, 23/23 solvers; upload pending,
         * so this is null and slots show Canvas art until it lands).
         */
        fun resolveSolverImage(
            context: Context,
            solverId: String,
            packId: String? = com.krish.pawcoach.data.PackImagePaths.SOLVER_PACK_ID
        ): File? = resolveImageCandidates(
            context,
            com.krish.pawcoach.data.PackImagePaths.solverImage(solverId),
            packId
        )

        /** Empty-state illustration (`empty/<name>.webp`, same pack). */
        fun resolveEmptyImage(
            context: Context,
            name: String,
            packId: String? = com.krish.pawcoach.data.PackImagePaths.SOLVER_PACK_ID
        ): File? = resolveImageCandidates(
            context,
            com.krish.pawcoach.data.PackImagePaths.emptyImage(name),
            packId
        )

        /** Scene illustration from scene-media.all (`scene/<key>.webp`). */
        fun resolveSceneImage(
            context: Context,
            key: String,
            packId: String? = com.krish.pawcoach.data.PackImagePaths.SCENE_PACK_ID
        ): File? = resolveImageCandidates(
            context,
            com.krish.pawcoach.data.PackImagePaths.sceneImage(key),
            packId
        )

        /** Scene command cover (`scene/commands/<id>.webp`, the 22). */
        fun resolveSceneCommandImage(
            context: Context,
            commandId: String,
            packId: String? = com.krish.pawcoach.data.PackImagePaths.SCENE_PACK_ID
        ): File? = resolveImageCandidates(
            context,
            com.krish.pawcoach.data.PackImagePaths.sceneCommandImage(commandId),
            packId
        )

        /**
         * Demo video from demo-video.all (`demo/<kind>-<id>.mp4`,
         * kind "solver" x23 / "command" x70; pack generating, not
         * uploaded yet). Null while the pack is absent — the slot
         * keeps its existing cover art — and null for an unknown
         * kind/id (PackImagePaths.demoVideo). Disk I/O: call off
         * the main thread.
         */
        fun resolveDemoVideo(
            context: Context,
            kind: String,
            id: String,
            packId: String? = com.krish.pawcoach.data.PackImagePaths.DEMO_VIDEO_PACK_ID
        ): File? {
            val relative = com.krish.pawcoach.data.PackImagePaths
                .demoVideo(kind, id) ?: return null
            return resolveInPacks(context, packId) { packDir ->
                File(packDir, relative)
                    .takeIf { it.isFile && it.length() > 0L }
            }
        }

        /**
         * First existing file among [relativeCandidates] in [packId]'s
         * pack (or any installed pack). Exact path first, then a
         * case-insensitive match within the same folder, so a pack
         * built with different filename case still shows its images.
         */
        fun resolveImageCandidates(
            context: Context,
            relativeCandidates: List<String>,
            packId: String? = null
        ): File? {
            if (relativeCandidates.any { it.contains("..") }) return null
            return resolveInPacks(context, packId) { packDir ->
                relativeCandidates.firstNotNullOfOrNull { rel ->
                    File(packDir, rel).takeIf { it.isFile && it.length() > 0L }
                } ?: run {
                    // Case-insensitive fallback: list each candidate's
                    // folder once and match by lowercase relative path.
                    val wanted = relativeCandidates.map { it.lowercase() }.toSet()
                    relativeCandidates.map { it.substringBeforeLast('/', "") }
                        .distinct()
                        .firstNotNullOfOrNull { dir ->
                            val folder = if (dir.isEmpty()) packDir else File(packDir, dir)
                            folder.listFiles()
                                ?.firstOrNull { f ->
                                    f.isFile && f.length() > 0L &&
                                        ((if (dir.isEmpty()) f.name else "$dir/${f.name}")
                                            .lowercase() in wanted)
                                }
                        }
                }
            }
        }

        /**
         * Decode a pack image downsampled to roughly [maxDimensionPx]
         * on its long edge. Call off the main thread (the old call
         * sites decoded full-size inside remember{} during composition).
         * WebP is native on API 26+ (S23 included); null on any failure
         * so the slot falls back instead of crashing or going blank.
         */
        fun decodeImageFile(file: File, maxDimensionPx: Int = 1080): Bitmap? = try {
            if (!file.isFile || file.length() == 0L) {
                null
            } else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    null
                } else {
                    val options = BitmapFactory.Options().apply {
                        inSampleSize = com.krish.pawcoach.data.imageSampleSize(
                            bounds.outWidth, bounds.outHeight, maxDimensionPx
                        )
                    }
                    BitmapFactory.decodeFile(file.absolutePath, options)
                }
            }
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }

        /** Audio track inside an installed pack (audio/<trackId>.<ext>), or null. */
        fun resolvePackAudio(
            context: Context,
            trackId: String,
            packId: String? = null
        ): File? = resolveInPacks(context, packId) { packDir ->
            AUDIO_EXTENSIONS.firstNotNullOfOrNull { ext ->
                listOf(
                    File(packDir, "audio/$trackId.$ext"),
                    File(packDir, "$trackId.$ext")
                ).firstOrNull { it.isFile }
            }
        }

        /** Any file inside an installed pack by relative path, or null. */
        fun resolvePackFile(
            context: Context,
            relativePath: String,
            packId: String? = null
        ): File? {
            if (relativePath.contains("..")) return null
            return resolveInPacks(context, packId) { packDir ->
                File(packDir, relativePath).takeIf { it.isFile }
            }
        }

        private fun resolveInPacks(
            context: Context,
            packId: String?,
            finder: (File) -> File?
        ): File? {
            // Cheap directory listing only. The old path called
            // installedPacks(), which parsed every meta.json AND walked
            // every file of every pack to sum sizes (~143 MB) — per
            // image resolve, on the main thread inside remember{}.
            val dirs = if (packId != null) {
                listOf(PackManager.packDir(context, packId))
            } else {
                PackManager.installedPackDirs(context)
            }
            return dirs.firstNotNullOfOrNull { dir ->
                if (dir.isDirectory) finder(dir) else null
            }
        }
    }
}
