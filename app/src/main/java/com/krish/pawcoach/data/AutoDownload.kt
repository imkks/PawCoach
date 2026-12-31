package com.krish.pawcoach.data

/**
 * Auto-download planning (v4 Lane A) — pure Kotlin/JVM, no Android deps.
 *
 * Krish's model: offline means the user never manually downloads. After
 * onboarding (or first launch for an already-onboarded user) every real
 * content pack downloads itself in the background, unmetered Wi-Fi by
 * default, SHA-256 verified, then the app is fully offline. Nothing is
 * ever uploaded: the only network traffic is GETs of static pack zips
 * from the CDN (see platform/PackDownload.kt).
 *
 * "Real" pack = a manifest entry that is actually published: not the
 * bundled core and not a placeholder (placeholder = no SHA-256 yet /
 * placeholder version, i.e. no file on the CDN to fetch and nothing to
 * verify against). Today that is 14 packs — 9 GoDog course-video packs,
 * health-media.all, woofz-media.all, woofz-audio.sfx, breed-media.all
 * and solver-media.all. Placeholder rows (scene-media.all today: zip
 * built, upload pending) join the queue automatically once
 * published with a checksum; until then they never queue or boost.
 */

/** User setting: when may packs download themselves? Default Wi-Fi only. */
enum class AutoDownloadMode(val storageValue: String) {
    WIFI_ONLY("wifi_only"),
    ANY_NETWORK("any_network"),
    OFF("off");

    companion object {
        /** Unknown/absent stored value -> the safe default, Wi-Fi only. */
        fun parse(raw: String?): AutoDownloadMode =
            entries.firstOrNull { it.storageValue == raw } ?: WIFI_ONLY
    }
}

/** Network constraint a mode maps to (platform layer -> WorkManager). */
enum class AutoNetworkRequirement { UNMETERED, CONNECTED, NONE }

enum class LessonVideoStatus {
    /** Video file is on the phone: just play it. */
    READY,
    /** This lesson's pack is downloading right now. */
    DOWNLOADING,
    /** Queued behind other packs on an allowed network. */
    QUEUED,
    /** Wi-Fi-only mode and no unmetered network yet. */
    WAITING_FOR_WIFI,
    /** User paused downloads in Settings. */
    PAUSED,
    /** Auto-download setting is Off. */
    OFF,
    /** This pack failed permanently (checksum/4xx); retry lives in Settings. */
    FAILED,
    /** Pack installed but this lesson's file was not inside it. */
    MISSING_FILE,
    /** No video pack exists for this programme (e.g. Woofz lessons). */
    NO_PACK
}

/** Aggregate auto-download progress for Settings / Today. Bytes are estimates. */
data class AutoDownloadProgress(
    val totalPacks: Int,
    val installedPacks: Int,
    val totalBytes: Long,
    val doneBytes: Long
) {
    val remainingPacks: Int get() = (totalPacks - installedPacks).coerceAtLeast(0)
    val complete: Boolean get() = totalPacks > 0 && installedPacks >= totalPacks
    /** 0..100, or -1 when the total size is unknown. */
    val percent: Int
        get() = if (totalBytes > 0L) {
            ((doneBytes.coerceIn(0L, totalBytes) * 100L) / totalBytes).toInt()
        } else -1
}

object AutoDownloadPlanner {

    /** Published, fetchable, verifiable pack (see file header). */
    fun isAutoDownloadable(entry: PackManifestEntry): Boolean =
        !entry.isBundled && !entry.isPlaceholder

    fun autoDownloadable(entries: List<PackManifestEntry>): List<PackManifestEntry> =
        entries.filter { isAutoDownloadable(it) }

    /** GoDog programmeId (`gd-prog-basic`) -> video pack (`gd-video.basic`). */
    fun packIdForProgramme(programmeId: String): String? =
        if (programmeId.startsWith("gd-prog-")) {
            "gd-video." + programmeId.removePrefix("gd-prog-")
        } else {
            null
        }

    /**
     * Tiny published image-only packs (health-media.all, 0.53 MB) that
     * should land before the multi-MB course-video packs. Until v5 the
     * health covers queued LAST — after ~143 MB of video — so every
     * article looked imageless for the whole first download. Capped at
     * [IMAGE_FRONT_MAX_MB] so a future fat image pack cannot jump the
     * user's path courses.
     */
    const val IMAGE_FRONT_MAX_MB: Double = 2.0

    /**
     * Front-tier order once published: health, then woofz-media,
     * then solver-media, then scene-media (1.84 MB — every lesson/
     * article/command/shelf/hero slot at once, still ahead of the
     * breed tier and every video pack), then any future tiny image
     * pack smallest-first. scene-media.all is a placeholder today,
     * so it is filtered out above until its upload lands.
     */
    private val IMAGE_FRONT_ORDER = listOf(
        PackImagePaths.HEALTH_PACK_ID,
        PackImagePaths.WOOFZ_PACK_ID,
        PackImagePaths.SOLVER_PACK_ID,
        PackImagePaths.SCENE_PACK_ID
    )

    fun imageFrontPackIds(entries: List<PackManifestEntry>): List<String> =
        autoDownloadable(entries)
            .filter {
                PackImagePaths.isImageOnlyPack(it) &&
                    (it.estSizeMb ?: Double.MAX_VALUE) <= IMAGE_FRONT_MAX_MB
            }
            .sortedWith(
                compareBy<PackManifestEntry> {
                    IMAGE_FRONT_ORDER.indexOf(it.id)
                        .let { i -> if (i < 0) IMAGE_FRONT_ORDER.size else i }
                }.thenBy { it.estSizeMb ?: Double.MAX_VALUE }
            )
            .map { it.id }

    /**
     * Cap for the second image tier. breed-media.all is 20.3 MB of
     * photos for all 815 breeds: worth landing before the video packs
     * (every breed card/picker/search row lights up at once), but it
     * must not jump the tiny packs above or a boosted course. A pack
     * fatter than this queues in manifest order like everything else.
     */
    const val IMAGE_PACK_MAX_MB: Double = 24.0

    /**
     * Image-only packs too fat for [imageFrontPackIds] but still
     * image-first: queued after the tiny packs and the boosted pack,
     * ahead of path-course video. Empty until breed-media.all
     * publishes (placeholder packs are never auto-downloadable).
     */
    fun imagePackIds(entries: List<PackManifestEntry>): List<String> =
        autoDownloadable(entries)
            .filter {
                PackImagePaths.isImageOnlyPack(it) &&
                    (it.estSizeMb ?: Double.MAX_VALUE) > IMAGE_FRONT_MAX_MB &&
                    (it.estSizeMb ?: Double.MAX_VALUE) <= IMAGE_PACK_MAX_MB
            }
            .sortedBy { it.estSizeMb ?: Double.MAX_VALUE }
            .map { it.id }

    /**
     * May a visible slot boost this pack? Only a published pack can
     * queue; boosting a placeholder (scene-media.all before upload)
     * must be a no-op, never a queue rebuild chasing a 404.
     */
    fun isBoostable(entry: PackManifestEntry?): Boolean =
        entry != null && isAutoDownloadable(entry)

    /**
     * Download order (image-first, Lane 3): [frontPackIds] first (tiny
     * image-only packs, see [imageFrontPackIds] — health-media.all is
     * 0.53 MB, seconds, so Care/article/topic slots light up before
     * any video pack), then the boosted pack (the lesson/course the
     * owner just opened), then [imagePackIds] (fatter image-only packs
     * — breed-media.all at 20.3 MB: after the tiny packs and the boost,
     * ahead of video), then the user's own path courses in path
     * order ([pathProgrammeIds] = CurriculumPath.queueForAnchor
     * output: foundations, current course, gap-fill), then every
     * remaining pack in manifest order. Installed, excluded
     * (permanently failed at this version), bundled and placeholder
     * packs never queue. No duplicates.
     *
     * Limit, honestly: lesson covers/step images ride inside the
     * 8-30 MB course-video packs, so a cover cannot arrive before its
     * whole pack within the current pack structure. Splitting a tiny
     * `gd-images.<course>` pack per course (covers+steps only) and
     * publishing it in the manifest would let [imageFrontPackIds]
     * front those too — that needs new CDN packs, not app code.
     */
    fun queue(
        entries: List<PackManifestEntry>,
        pathProgrammeIds: List<String>,
        installedIds: Set<String>,
        excludedIds: Set<String> = emptySet(),
        boostPackId: String? = null,
        frontPackIds: List<String> = emptyList(),
        imagePackIds: List<String> = emptyList()
    ): List<PackManifestEntry> {
        val eligible = autoDownloadable(entries)
            .filter { it.id !in installedIds && it.id !in excludedIds }
        val byId = eligible.associateBy { it.id }
        val ordered = LinkedHashMap<String, PackManifestEntry>()
        for (packId in frontPackIds) {
            byId[packId]?.let { ordered[it.id] = it }
        }
        boostPackId?.let { byId[it]?.let { e -> ordered[e.id] = e } }
        for (packId in imagePackIds) {
            byId[packId]?.let { ordered[it.id] = it }
        }
        for (programmeId in pathProgrammeIds) {
            val packId = packIdForProgramme(programmeId) ?: continue
            byId[packId]?.let { ordered[it.id] = it }
        }
        for (entry in eligible) ordered.putIfAbsent(entry.id, entry)
        return ordered.values.toList()
    }

    fun networkRequirement(mode: AutoDownloadMode): AutoNetworkRequirement = when (mode) {
        AutoDownloadMode.WIFI_ONLY -> AutoNetworkRequirement.UNMETERED
        AutoDownloadMode.ANY_NETWORK -> AutoNetworkRequirement.CONNECTED
        AutoDownloadMode.OFF -> AutoNetworkRequirement.NONE
    }

    /**
     * May a download run on this network right now? Wi-Fi only means an
     * unmetered connection (Android's UNMETERED semantics); any-network
     * means any connection; Off / paused never run.
     */
    fun canRun(
        mode: AutoDownloadMode,
        paused: Boolean,
        connected: Boolean,
        unmetered: Boolean
    ): Boolean {
        if (paused) return false
        return when (mode) {
            AutoDownloadMode.OFF -> false
            AutoDownloadMode.ANY_NETWORK -> connected
            AutoDownloadMode.WIFI_ONLY -> connected && unmetered
        }
    }

    /**
     * Overall progress across all auto-downloadable packs. [activePackId]
     * + [activePackBytes] add the in-flight pack's partial bytes, capped
     * at its estimated size so the total never overshoots.
     */
    fun progress(
        entries: List<PackManifestEntry>,
        installedIds: Set<String>,
        activePackId: String? = null,
        activePackBytes: Long = 0L
    ): AutoDownloadProgress {
        val eligible = autoDownloadable(entries)
        val installed = eligible.filter { it.id in installedIds }
        var done = installed.sumOf { packSizeBytes(it) }
        val active = eligible.firstOrNull { it.id == activePackId && it.id !in installedIds }
        if (active != null && activePackBytes > 0L) {
            done += minOf(activePackBytes, packSizeBytes(active))
        }
        return AutoDownloadProgress(
            totalPacks = eligible.size,
            installedPacks = installed.size,
            totalBytes = eligible.sumOf { packSizeBytes(it) },
            doneBytes = done
        )
    }

    /**
     * One-line status decision for a lesson whose video may not have
     * arrived yet. Streaming is not an option today: packs are zips on
     * the CDN, there is no per-lesson file to stream, so the honest
     * states are downloading / queued / waiting / off — never a
     * pack-manager detour.
     */
    fun lessonVideoStatus(
        hasPack: Boolean,
        hasVideoFile: Boolean,
        packInstalled: Boolean,
        mode: AutoDownloadMode,
        paused: Boolean,
        failed: Boolean,
        downloadingThisPack: Boolean,
        queueActive: Boolean,
        connected: Boolean,
        unmetered: Boolean
    ): LessonVideoStatus = when {
        !hasPack -> LessonVideoStatus.NO_PACK
        hasVideoFile -> LessonVideoStatus.READY
        packInstalled -> LessonVideoStatus.MISSING_FILE
        downloadingThisPack -> LessonVideoStatus.DOWNLOADING
        failed -> LessonVideoStatus.FAILED
        mode == AutoDownloadMode.OFF -> LessonVideoStatus.OFF
        paused -> LessonVideoStatus.PAUSED
        queueActive -> LessonVideoStatus.QUEUED
        mode == AutoDownloadMode.WIFI_ONLY && !(connected && unmetered) ->
            LessonVideoStatus.WAITING_FOR_WIFI
        // Allowed network but no active work (e.g. between launches):
        // the queue is (re)started on launch, so this is still queued.
        else -> LessonVideoStatus.QUEUED
    }
}
