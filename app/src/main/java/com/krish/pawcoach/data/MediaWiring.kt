package com.krish.pawcoach.data

/**
 * Which published CDN media a UI slot may show (Lane 3, CDN wiring).
 * Pure Kotlin/JVM so the counts are unit-testable against core-pack.
 *
 * Published today (CDN-AUDIT.md, verified 2026-12-27/28): the 9 GoDog
 * course packs (`gd-video.*`: 40 lesson covers + videos + 131 step
 * images) and `health-media.all` (20 article covers/thumbs + 3 topic
 * icons). Everything else — Woofz lessons/programmes/articles, breeds,
 * solvers, commands — has no published media; those slots keep the
 * designed animated fallback and must never promise an image/video
 * that cannot arrive. Breed slots are the one deliberate exception:
 * they resolve through [PackImagePaths.breedImage] so publishing
 * `breed-media.all` lights them up with no call-site change.
 */
object MediaWiring {

    /** Care chip label -> health topic icon name, or null ("All"). */
    fun healthTopicForLabel(label: String): String? =
        when (label.trim().lowercase()) {
            "vaccination", "vaccinations" -> "vaccination"
            "ticks & fleas", "ticks and fleas", "ticks", "fleas" -> "ticks"
            "deworming", "worms", "worming" -> "worms"
            else -> null
        }

    /** The 3 topic icons published in health-media.all, in chip order. */
    val healthTopics: List<String> = listOf("vaccination", "ticks", "worms")

    /**
     * First-lesson cover for a programme, or null when no published
     * pack carries one (every Woofz programme today). GoDog programmes
     * reuse their first lesson's cover — there is no programme art.
     */
    fun programmeCoverLessonId(
        programmeId: String,
        lessonIds: List<String>
    ): String? =
        if (AutoDownloadPlanner.packIdForProgramme(programmeId) == null) null
        else lessonIds.firstOrNull { it.isNotBlank() }

    /** True when this lesson's cover/video/step media is published. */
    fun hasPublishedLessonMedia(programmeId: String): Boolean =
        AutoDownloadPlanner.packIdForProgramme(programmeId) != null

    /** True when this programme/plan has a direct cover in woofz-media.all. */
    fun hasPublishedWoofzProgrammeCover(programmeId: String): Boolean =
        programmeId.startsWith("wz-prog-") || programmeId.startsWith("wz-plan-")

    /** True when this command has a cover/icon in woofz-media.all. */
    fun hasPublishedCommandMedia(commandId: String): Boolean =
        commandId.startsWith("wz-cmd-")

    /** True when this article's cover/thumb is published (health or certificate). */
    fun hasPublishedArticleMedia(articleId: String): Boolean =
        PackImagePaths.packIdForArticle(articleId) != null

    /**
     * Show the Session video row only when a video can exist: a
     * published course pack, or a local file already on the phone.
     * Woofz lessons get no row at all — never "Watch video" leading
     * to an "Arriving" player with no file behind it.
     */
    fun showLessonVideoRow(programmeId: String, hasLocalVideo: Boolean): Boolean =
        hasPublishedLessonMedia(programmeId) || hasLocalVideo

    enum class SearchMediaKind { LESSON_COVER, ARTICLE_THUMB, PROGRAMME_COVER, COMMAND_ICON }

    /** Thumbnail a search row may show; [mediaId] is the image's own id. */
    data class SearchMedia(
        val kind: SearchMediaKind,
        val mediaId: String,
        /** Owning programme for lesson/programme covers (pack lookup). */
        val programmeId: String? = null
    )

    /**
     * Media for one search result, or null for the quiet fallback
     * (command/solver/breed/Woofz rows: no published media exists —
     * breed cards/picker carry the future breed-photo slot, search
     * rows stay quiet until that pack actually publishes).
     * [programmeId] is the lesson's programme; [coverLessonId] is a
     * programme's first lesson.
     */
    fun searchMedia(
        kind: String,
        id: String,
        programmeId: String? = null,
        coverLessonId: String? = null
    ): SearchMedia? = when (kind.trim().lowercase()) {
        "lesson" ->
            if (programmeId != null && hasPublishedLessonMedia(programmeId)) {
                SearchMedia(SearchMediaKind.LESSON_COVER, id, programmeId)
            } else null
        "article" ->
            if (hasPublishedArticleMedia(id)) {
                SearchMedia(SearchMediaKind.ARTICLE_THUMB, id)
            } else null
        "programme" -> when {
            hasPublishedLessonMedia(id) -> {
                val cover = coverLessonId?.takeIf { it.isNotBlank() }
                    ?: programmeCoverLessonId(id, listOfNotNull(coverLessonId))
                if (cover != null) SearchMedia(SearchMediaKind.PROGRAMME_COVER, cover, id) else null
            }
            hasPublishedWoofzProgrammeCover(id) -> {
                SearchMedia(SearchMediaKind.PROGRAMME_COVER, id, id)
            }
            else -> null
        }
        "command" ->
            if (hasPublishedCommandMedia(id)) {
                SearchMedia(SearchMediaKind.COMMAND_ICON, id)
            } else null
        else -> null
    }
}
