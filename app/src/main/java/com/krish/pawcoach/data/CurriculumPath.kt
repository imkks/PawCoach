package com.krish.pawcoach.data

/**
 * One curriculum (P0 path integrity, 2026-12-27).
 *
 * The professionally reviewed GoDog sequence is preserved as the spine:
 * Essential -> Basic -> Behavior -> Behavior 2 -> Socialization -> Safety
 * -> Circus -> Circus 2, with Safety late (off-leash last) and Puppy as a
 * parallel track for puppies, never "step 3" of the main path.
 *
 * Onboarding may still pick a problem/tricks course as the owner's *target*
 * (problem-first entry), but the target is never the first thing served
 * when its prerequisites are incomplete: [queueForAnchor] inserts the
 * skipped foundations in front of the target and queues every remaining
 * main-path course after it, so no part of the reviewed sequence is
 * silently dropped. Urgent help tonight is carried by the attached solver,
 * not by pretending the curriculum was skipped.
 *
 * Pure Kotlin/JVM, no Android imports. All owner-facing copy built from
 * this file is PawCoach-added text (marked ADDED at the render site), not
 * source GoDog/Woofz text.
 */
object CurriculumPath {

    const val ESSENTIAL = "gd-prog-essential"
    const val BASIC = "gd-prog-basic"
    const val PUPPY = "gd-prog-puppy"
    const val BEHAVIOR = "gd-prog-behavior"
    const val BEHAVIOR_2 = "gd-prog-behavior-2"
    const val SOCIALIZATION = "gd-prog-socialization"
    const val SAFETY = "gd-prog-safety"
    const val GAMES = "gd-prog-games"
    const val GAMES_2 = "gd-prog-games-2"

    /** Main path in reviewed source order. Puppy is deliberately absent. */
    val MAIN_PATH: List<String> = listOf(
        ESSENTIAL, BASIC, BEHAVIOR, BEHAVIOR_2, SOCIALIZATION, SAFETY, GAMES, GAMES_2
    )

    fun isPathCourse(programmeId: String): Boolean =
        programmeId in MAIN_PATH || programmeId == PUPPY

    fun bandOf(ageGroup: String): AgeBandV2 = ageBandOf(QuizAnswers(ageGroup = ageGroup))

    /**
     * Minimal professional prerequisites that must be queued *before* a
     * target course. Derived from CourseGuide beforeId/whyNow plus the
     * P0 decisions: biting gets Essential/Basic before Behavior 2 (the
     * biting solver helps tonight; Behavior is queued right after as a
     * gap-fill, see [queueForAnchor]), pulling/separation get Behavior
     * because Heel is the real prerequisite for Stop Leash Pulling, and
     * tricks are never served before Essential + Basic at any age.
     */
    fun prerequisitesFor(anchorId: String, band: AgeBandV2): List<String> {
        val base = when (anchorId) {
            ESSENTIAL -> emptyList()
            PUPPY -> listOf(ESSENTIAL)
            BASIC -> listOf(ESSENTIAL)
            BEHAVIOR, BEHAVIOR_2 -> listOf(ESSENTIAL, BASIC)
            // Heel (Behavior) before Stop Leash Pulling (Socialization).
            SOCIALIZATION -> listOf(ESSENTIAL, BASIC, BEHAVIOR)
            // Safety is late in the reviewed order: the whole spine before it.
            SAFETY -> listOf(ESSENTIAL, BASIC, BEHAVIOR, BEHAVIOR_2, SOCIALIZATION)
            GAMES -> listOf(ESSENTIAL, BASIC)
            GAMES_2 -> listOf(ESSENTIAL, BASIC, GAMES)
            else -> emptyList()
        }
        // Puppy track runs parallel: linearised for the daily session as
        // Essential -> Puppy -> Basic, only ever for a puppy.
        if (band == AgeBandV2.PUPPY && anchorId != ESSENTIAL && anchorId != PUPPY &&
            isPathCourse(anchorId)
        ) {
            val withPuppy = base.toMutableList()
            val insertAt = (withPuppy.indexOf(ESSENTIAL) + 1).coerceAtLeast(0)
            if (PUPPY !in withPuppy) withPuppy.add(insertAt, PUPPY)
            return withPuppy
        }
        return base
    }

    /**
     * Full ordered plan queue for a target ([anchorId]) course:
     * prerequisites first, then the target, then every remaining main-path
     * course in reviewed order (gap-fill), so a problem-first or
     * tricks-after-basics entry never deletes the rest of the curriculum.
     * Non-path programmes queue as themselves only.
     */
    fun queueForAnchor(anchorId: String, band: AgeBandV2): List<String> {
        if (!isPathCourse(anchorId)) return listOf(anchorId).filter { it.isNotBlank() }
        val queue = mutableListOf<String>()
        queue += prerequisitesFor(anchorId, band)
        if (anchorId == ESSENTIAL && band == AgeBandV2.PUPPY) {
            queue += ESSENTIAL
            queue += PUPPY
        } else {
            queue += anchorId
        }
        // Tricks progression stays together before gap-fill courses.
        if (anchorId == GAMES && GAMES_2 !in queue) queue += GAMES_2
        for (courseId in MAIN_PATH) {
            if (courseId !in queue) queue += courseId
        }
        return queue.distinct()
    }

    /** Courses queued in front of the target (the inserted foundations). */
    fun foundationIdsFor(anchorId: String, band: AgeBandV2): List<String> =
        prerequisitesFor(anchorId, band)

    /**
     * Canonical course-complete hand-off in reviewed order. Puppy is a
     * parallel track: Essential -> Puppy only for a puppy, Puppy -> Basic,
     * and an adult is never handed to Puppy. Null at the end of the path.
     */
    fun nextCourseId(courseId: String, band: AgeBandV2): String? = when (courseId) {
        ESSENTIAL -> if (band == AgeBandV2.PUPPY) PUPPY else BASIC
        PUPPY -> BASIC
        BASIC -> BEHAVIOR
        BEHAVIOR -> BEHAVIOR_2
        BEHAVIOR_2 -> SOCIALIZATION
        SOCIALIZATION -> SAFETY
        SAFETY -> GAMES
        GAMES -> GAMES_2
        else -> null
    }

    /** Lessons of a programme in curriculum order (pack-safe). */
    fun lessonsOf(pack: ContentPack, programme: Programme): List<Lesson> {
        val listed = safeListV2(programme.lessonIds).mapNotNull { pack.lesson(it) }
            .distinctBy { it.id }
        if (listed.isNotEmpty()) return listed
        return safeListV2(pack.lessons)
            .filter { it.programmeId == programme.id }
            .sortedBy { it.day }
            .distinctBy { it.id }
    }

    /**
     * Real (practisable) lessons only. Placeholder lessons can never be
     * completed (P0-6), so counting them here made any course containing
     * one permanently incomplete: Today stopped at a placeholder-only
     * remainder instead of moving to the next queued course, the anchor
     * never advanced, and an all-placeholder programme (1 in the pack)
     * had no hand-off at all. Completion is therefore judged on real
     * lessons, exactly as ProgrammeDetail already judged it.
     */
    fun realLessonsOf(pack: ContentPack, programme: Programme): List<Lesson> =
        PlaceholderLessons.realLessons(lessonsOf(pack, programme))

    /** First incomplete real lesson of a programme, in curriculum order. */
    fun currentLesson(
        pack: ContentPack, programme: Programme, completedLessons: Set<String>
    ): Lesson? = realLessonsOf(pack, programme).firstOrNull { it.id !in completedLessons }

    /**
     * Next lesson to offer after [lesson] is completed: the first
     * incomplete real lesson after it in programme order, wrapping to a
     * skipped earlier lesson, else null (course finished). The old
     * Session logic offered the next lesson in order regardless of
     * completion, so finishing the last *incomplete* lesson out of order
     * (Search/solver jump, then backfill) chained into already-completed
     * lessons and never showed the next-course hand-off.
     */
    fun nextLessonAfterCompletion(
        pack: ContentPack, lesson: Lesson, completedLessons: Set<String>
    ): Lesson? {
        val programme = pack.programme(lesson.programmeId) ?: return null
        val done = completedLessons + lesson.id
        val lessons = lessonsOf(pack, programme)
        val index = lessons.indexOfFirst { it.id == lesson.id }
        if (index < 0) return currentLesson(pack, programme, done)
        return lessons.drop(index + 1)
            .firstOrNull { !PlaceholderLessons.isPlaceholder(it) && it.id !in done }
            ?: lessons.take(index)
                .firstOrNull { !PlaceholderLessons.isPlaceholder(it) && it.id !in done }
    }

    fun isCourseComplete(pack: ContentPack, courseId: String, completedLessons: Set<String>): Boolean {
        val programme = pack.programme(courseId) ?: return false
        val lessons = lessonsOf(pack, programme)
        // Non-empty programme whose real lessons are all done. An
        // all-placeholder programme is vacuously complete so navigation
        // hands off instead of dead-ending; an empty programme is not.
        return lessons.isNotEmpty() &&
            realLessonsOf(pack, programme).all { it.id in completedLessons }
    }

    private fun hasIncompleteLesson(
        pack: ContentPack, courseId: String, completedLessons: Set<String>
    ): Boolean {
        val programme = pack.programme(courseId) ?: return false
        return realLessonsOf(pack, programme).any { it.id !in completedLessons }
    }

    /**
     * Course Today should serve from: the first queued course with an
     * incomplete lesson. This only ever moves forward through the queue —
     * it never falls back to the first lesson in the pack, and a completed
     * foundation is never re-served as an unlabelled restart.
     */
    fun currentCourseId(
        anchorId: String, band: AgeBandV2, pack: ContentPack, completedLessons: Set<String>
    ): String? = queueForAnchor(anchorId, band)
        .firstOrNull { hasIncompleteLesson(pack, it, completedLessons) }

    /**
     * Next course to hand off to after [completedCourseId] is finished.
     * Inside the dog's plan queue this is the next incomplete queued course
     * (foundation catch-up first if a target was finished manually before
     * its foundations, gap-fill after a problem-first target). Outside the
     * queue it is the canonical reviewed-order successor, skipping courses
     * already complete. Null when the path is finished.
     */
    fun nextCourseAfterCompletion(
        completedCourseId: String,
        anchorId: String,
        band: AgeBandV2,
        pack: ContentPack,
        completedLessons: Set<String>
    ): String? {
        val queue = queueForAnchor(anchorId, band)
        if (completedCourseId in queue) {
            return queue.firstOrNull {
                it != completedCourseId && hasIncompleteLesson(pack, it, completedLessons)
            }
        }
        var next = nextCourseId(completedCourseId, band)
        while (next != null && !hasIncompleteLesson(pack, next, completedLessons)) {
            next = nextCourseId(next, band)
        }
        if (next != null) return next
        // A Woofz guide / all-placeholder programme has no canonical
        // successor. Hand off to the dog's own queued course instead of
        // a bare "Done" that pretends training is finished, when the
        // anchor is a real programme in the pack with work left.
        if (anchorId.isNotBlank() && anchorId != completedCourseId &&
            pack.programme(anchorId) != null
        ) {
            return currentCourseId(anchorId, band, pack, completedLessons)
                ?: anchorId.takeIf { hasIncompleteLesson(pack, it, completedLessons) }
        }
        return null
    }

    /**
     * Stored-anchor advancement on course completion. The anchor (target)
     * is kept while foundations in front of it are still being served;
     * once the anchor course itself is complete, the anchor moves forward
     * to the next incomplete queued course after it. Never moves backwards,
     * and stays put at the end of the path.
     */
    fun advanceAnchor(
        anchorId: String, band: AgeBandV2, pack: ContentPack, completedLessons: Set<String>
    ): String {
        if (!isPathCourse(anchorId)) return anchorId
        if (!isCourseComplete(pack, anchorId, completedLessons)) return anchorId
        val queue = queueForAnchor(anchorId, band)
        val anchorIndex = queue.indexOf(anchorId)
        return queue.drop(anchorIndex + 1)
            .firstOrNull { hasIncompleteLesson(pack, it, completedLessons) }
            ?: anchorId
    }
}
