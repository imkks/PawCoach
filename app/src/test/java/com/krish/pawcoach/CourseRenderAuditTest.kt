package com.krish.pawcoach

import com.google.gson.Gson
import com.krish.pawcoach.data.ContentPack
import com.krish.pawcoach.data.CourseGuide
import com.krish.pawcoach.data.PlaceholderLessons
import com.krish.pawcoach.data.SearchItemType
import com.krish.pawcoach.data.SearchV2
import com.krish.pawcoach.data.SolverSafety
import com.krish.pawcoach.data.isReadingArticle
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Lane 4 (PawCoach v5, 2026-12-27): ALL-COURSES RENDER AUDIT.
 *
 * Every programme/lesson in the bundled core-pack.json must be renderable
 * end to end, not just present:
 *  - programme: non-blank id/title, an outcome/description line (pack
 *    description, pack outcomes, or a CourseGuide entry), >= 1 lesson or
 *    quarantined-empty (excluded from Search; Train's curateTrain applies
 *    the same lessonIds.isNotEmpty() + non-bucket rule), an image reference
 *    or the designed fallback (no programme carries an image field, so the
 *    fallback is DogIllustration seeded by programme.id.hashCode() in the
 *    Train card / ProgrammeDetail hero — that needs a non-blank id and a
 *    valid #RRGGBB colour), and a working first-lesson route: the lesson
 *    ProgrammeDetail's Start button opens (PlaceholderLessons
 *    .currentLessonIndex, i.e. first real/non-placeholder lesson) exists.
 *  - lesson: non-blank title, and either renderable steps (non-blank
 *    instruction, quiz-card steps filtered) with a non-blank step headline
 *    (Session renders step.title as the headline), or the placeholder
 *    label path (PlaceholderLessons.NOT_READY_LABEL / notReadyNote).
 *  - solver: after SolverSafety.enrichSolver (what ContentLoader applies),
 *    every protocol day has title + task and links an existing,
 *    non-placeholder lesson.
 *  - search: every SearchV2 index row (programme/lesson/command/article/
 *    breed/solver) resolves to a real pack target the UI can open
 *    (Route.ProgrammeDetail / Session / command dialog / ArticleDetail /
 *    BreedDetail / SolverDetail), with the renderable fields that target
 *    screen needs.
 *  - CourseGuide: every guide programme/lesson id, and every before/after
 *    programme id, exists in the pack.
 *
 * Assertions encode the FIXED expectation. On the 2026-12-27 pack two
 * tests fail by design until the coordinator lands the production fixes
 * listed in v5-lanes/4-course-audit.md:
 *  1. browsableProgrammes_haveWorkingFirstLessonRoute — 1 all-placeholder
 *     programme has no real first lesson.
 *  2. everyLesson_rendersTitleAndStepsOrPlaceholderLabel — 265 lessons /
 *     1,077 renderable steps render a blank step headline.
 * Failures are collected and reported in full (id + title), never
 * fail-fast, so one run lists every broken course/lesson.
 */
class CourseRenderAuditTest {

    private fun loadRealPack(): ContentPack {
        val candidates = listOf(
            File("src/main/assets/core-pack.json"),
            File("app/src/main/assets/core-pack.json")
        )
        val file = candidates.firstOrNull { it.isFile }
        assertTrue(
            "core-pack.json not found from ${File(".").absolutePath}",
            file != null
        )
        return Gson().fromJson(file!!.readText(), ContentPack::class.java)
    }

    private fun assertNoFailures(what: String, failures: List<String>) {
        if (failures.isNotEmpty()) {
            fail(
                "$what: ${failures.size} failure(s)\n" +
                    failures.joinToString("\n") { "  - $it" }
            )
        }
    }

    @Test
    fun catalogueCounts_areTheAuditedPack() {
        val pack = loadRealPack()
        assertEquals(88, pack.programmes.size)
        assertEquals(1107, pack.lessons.size)
        assertEquals(70, pack.commands.size)
        assertEquals(23, pack.solvers.size)
        assertEquals(122, pack.articles.size)
        assertEquals(815, pack.breeds.size)
        // 88 = 75 browsable + 11 quarantined-empty + 2 orphan buckets.
        assertEquals(11, pack.programmes.count { it.lessonIds.isEmpty() })
        assertEquals(
            2,
            pack.programmes.count { PlaceholderLessons.isBucketProgramme(it) }
        )
        assertEquals(
            75,
            pack.programmes.count {
                it.lessonIds.isNotEmpty() &&
                    !PlaceholderLessons.isBucketProgramme(it)
            }
        )
        assertEquals(35, CourseGuide.programmes.size)
        assertEquals(40, CourseGuide.lessons.size)
    }

    @Test
    fun everyProgramme_rendersTitleOutcomeImageFallbackAndLessons() {
        val pack = loadRealPack()
        val lessonById = pack.lessons.associateBy { it.id }
        val failures = mutableListOf<String>()
        val colourPattern = Regex("^#[0-9A-Fa-f]{6}$")

        // No duplicate ids anywhere a route/search target is keyed by id.
        fun dupCheck(kind: String, ids: List<String>) {
            ids.groupingBy { it }.eachCount()
                .filterValues { it > 1 }.keys
                .forEach { failures += "duplicate $kind id: $it" }
            ids.filter { it.isBlank() }
                .forEach { failures += "blank $kind id" }
        }
        dupCheck("programme", pack.programmes.map { it.id })
        dupCheck("lesson", pack.lessons.map { it.id })
        dupCheck("command", pack.commands.map { it.id })
        dupCheck("solver", pack.solvers.map { it.id })
        dupCheck("article", pack.articles.map { it.id })
        dupCheck("breed", pack.breeds.map { it.id })

        for (programme in pack.programmes) {
            val tag = "programme ${programme.id} '${programme.title}'"
            if (programme.title.isBlank()) failures += "$tag: blank title"
            if (programme.category.isBlank()) failures += "$tag: blank category"

            // Outcome/description line: guide subtitle+outcome, else pack
            // description, else a non-blank pack outcome.
            val guide = CourseGuide.programme(programme.id)
            val hasOutcomeLine = when {
                guide != null ->
                    guide.subtitle.isNotBlank() && guide.outcome.isNotBlank()
                programme.description.isNotBlank() -> true
                else -> programme.outcomes.any { it.isNotBlank() }
            }
            if (!hasOutcomeLine) {
                failures += "$tag: no description/outcome line and no CourseGuide entry"
            }

            // Image reference or designed fallback: the pack/model has no
            // image field, so DogIllustration(seed = id.hashCode()) is the
            // fallback on every card/hero; it needs a stable non-blank id,
            // and the programme colour must be a renderable hex value.
            if (programme.id.isBlank()) {
                failures += "$tag: blank id breaks DogIllustration seed fallback"
            }
            if (!colourPattern.matches(programme.colour.trim())) {
                failures += "$tag: colour '${programme.colour}' is not #RRGGBB"
            }

            // >= 1 lesson, or quarantined empty (search exclusion is
            // asserted in quarantinedProgrammes_neverReachSearch).
            val lessons = programme.lessonIds.map { lessonById[it] }
            if (programme.lessonIds.isNotEmpty() && lessons.any { it == null }) {
                val missing = programme.lessonIds.filter { it !in lessonById }
                failures += "$tag: lessonIds do not resolve: $missing"
            }
            if (programme.lessonIds.size != programme.lessonIds.toSet().size) {
                failures += "$tag: duplicate lessonIds"
            }
            lessons.filterNotNull().forEach { lesson ->
                if (lesson.programmeId != programme.id) {
                    failures += "$tag: lesson ${lesson.id} '${lesson.title}' " +
                        "claims programmeId ${lesson.programmeId}"
                }
            }
        }

        // Every lesson belongs to exactly one programme's lessonIds (no
        // orphans unreachable from a course, no double-homing), and its
        // programmeId points at a real programme.
        val membership = pack.programmes.flatMap { it.lessonIds }
            .groupingBy { it }.eachCount()
        val programmeIds = pack.programmes.map { it.id }.toSet()
        for (lesson in pack.lessons) {
            val count = membership[lesson.id] ?: 0
            if (count != 1) {
                failures += "lesson ${lesson.id} '${lesson.title}': " +
                    "appears in $count programme lessonIds (expected 1)"
            }
            if (lesson.programmeId !in programmeIds) {
                failures += "lesson ${lesson.id} '${lesson.title}': " +
                    "programmeId ${lesson.programmeId} is not a programme"
            }
        }
        assertNoFailures("programme render audit", failures)
    }

    @Test
    fun browsableProgrammes_haveWorkingFirstLessonRoute() {
        val pack = loadRealPack()
        val failures = mutableListOf<String>()
        val browsable = pack.programmes.filter {
            it.lessonIds.isNotEmpty() &&
                !PlaceholderLessons.isBucketProgramme(it) &&
                PlaceholderLessons.realLessons(pack.lessonsOf(it)).isNotEmpty()
        }
        // 75 non-empty non-bucket minus 1 all-placeholder (quarantined v5).
        assertEquals(74, browsable.size)
        for (programme in browsable) {
            val lessons = pack.lessonsOf(programme)
            // Route.Session target of ProgrammeDetail's Start button:
            // first real (non-placeholder) lesson. -1 = Start degrades to
            // "Back to training" and the course can never be started.
            val current = PlaceholderLessons.currentLessonIndex(
                lessons, emptySet()
            )
            val firstLesson = lessons.getOrNull(current)
            if (firstLesson == null) {
                failures += "programme ${programme.id} '${programme.title}': " +
                    "${lessons.size} lesson(s), all placeholder " +
                    "(${PlaceholderLessons.programmeNote(lessons)}); " +
                    "no working first-lesson route"
            } else if (pack.lesson(firstLesson.id) == null) {
                failures += "programme ${programme.id} '${programme.title}': " +
                    "first-lesson route id ${firstLesson.id} does not exist"
            }
        }
        assertNoFailures("first-lesson route audit", failures)
    }

    @Test
    fun quarantinedProgrammes_neverReachSearch() {
        val pack = loadRealPack()
        val indexedProgrammeIds = SearchV2.index(pack).items
            .filter { it.type == SearchItemType.PROGRAMME }
            .map { it.id }.toSet()
        val failures = mutableListOf<String>()
        for (programme in pack.programmes) {
            // v5 quarantine: empty, orphan bucket, or all-placeholder
            // (no real lesson to start) programmes never reach search.
            val quarantined = programme.lessonIds.isEmpty() ||
                PlaceholderLessons.isBucketProgramme(programme) ||
                PlaceholderLessons.realLessons(pack.lessonsOf(programme))
                    .isEmpty()
            if (quarantined && programme.id in indexedProgrammeIds) {
                failures += "quarantined programme ${programme.id} " +
                    "'${programme.title}' is searchable"
            }
            if (!quarantined && programme.id !in indexedProgrammeIds) {
                failures += "browsable programme ${programme.id} " +
                    "'${programme.title}' missing from search index"
            }
        }
        assertNoFailures("quarantine audit", failures)
    }

    @Test
    fun everyLesson_rendersTitleAndStepsOrPlaceholderLabel() {
        val pack = loadRealPack()
        val failures = mutableListOf<String>()
        var placeholders = 0
        for (lesson in pack.lessons) {
            val tag = "lesson ${lesson.id} '${lesson.title}' " +
                "(programme ${lesson.programmeId})"
            if (lesson.title.isBlank()) failures += "$tag: blank title"
            if (lesson.minutes <= 0) {
                failures += "$tag: minutes ${lesson.minutes} <= 0"
            }
            if (PlaceholderLessons.isPlaceholder(lesson)) {
                placeholders++
                // Placeholder path must render its label + honest note,
                // never the raw converter text.
                if (PlaceholderLessons.NOT_READY_LABEL.isBlank() ||
                    PlaceholderLessons.notReadyNote(lesson).isBlank()
                ) {
                    failures += "$tag: placeholder without label/note"
                }
                continue
            }
            val renderable = PlaceholderLessons.renderableSteps(lesson)
            if (renderable.isEmpty()) {
                failures += "$tag: no renderable steps and no placeholder label"
                continue
            }
            // Session headline = PlaceholderLessons.stepHeadline, which
            // falls back to "Step N" for the 265 lessons with blank
            // source step titles; headline must never render blank.
            renderable.forEachIndexed { index, step ->
                if (PlaceholderLessons.stepHeadline(step, index).isBlank()) {
                    failures += "$tag: renderable step ${index + 1} " +
                        "renders a blank Session headline"
                }
            }
        }
        assertEquals(109, placeholders)
        assertNoFailures("lesson render audit", failures)
    }

    @Test
    fun everySolverProtocolDay_linksExistingLesson() {
        val pack = loadRealPack()
        val failures = mutableListOf<String>()
        var days = 0
        for (raw in pack.solvers) {
            // Exactly what ContentLoader hands the UI.
            val solver = SolverSafety.enrichSolver(raw)
            val tag = "solver ${solver.id} '${solver.title}'"
            if (solver.title.isBlank()) failures += "$tag: blank title"
            if (solver.safety.isBlank()) failures += "$tag: blank safety line"
            if (solver.protocol.isEmpty()) failures += "$tag: empty protocol"
            for (day in solver.protocol) {
                days++
                val dayTag = "$tag day ${day.day} '${day.title}'"
                if (day.title.isBlank()) failures += "$dayTag: blank title"
                if (day.task.isBlank()) failures += "$dayTag: blank task"
                val linked = pack.lesson(day.lessonId)
                when {
                    day.lessonId.isBlank() ->
                        failures += "$dayTag: no linked lessonId"
                    linked == null ->
                        failures += "$dayTag: lessonId ${day.lessonId} does not exist"
                    PlaceholderLessons.isPlaceholder(linked) ->
                        failures += "$dayTag: linked lesson ${linked.id} " +
                            "'${linked.title}' is a placeholder"
                }
            }
        }
        assertEquals(80, days)
        assertNoFailures("solver protocol audit", failures)
    }

    @Test
    fun everySearchTarget_existsAndRenders() {
        val pack = loadRealPack()
        val index = SearchV2.index(pack)
        val counts = index.countsByType()
        assertEquals(74, counts[SearchItemType.PROGRAMME])
        assertEquals(1107, counts[SearchItemType.LESSON])
        assertEquals(70, counts[SearchItemType.COMMAND])
        assertEquals(98, counts[SearchItemType.ARTICLE])
        assertEquals(815, counts[SearchItemType.BREED])
        assertEquals(23, counts[SearchItemType.SOLVER])

        val failures = mutableListOf<String>()
        for (item in index.items) {
            val tag = "search ${item.type} ${item.id} '${item.title}'"
            if (item.title.isBlank()) failures += "$tag: blank result title"
            when (item.type) {
                SearchItemType.PROGRAMME ->
                    if (pack.programme(item.id) == null) {
                        failures += "$tag: Route.ProgrammeDetail target missing"
                    }
                SearchItemType.LESSON ->
                    if (pack.lesson(item.id) == null) {
                        failures += "$tag: Route.Session target missing"
                    }
                SearchItemType.COMMAND -> {
                    // Opens the CommandHowToDialog: needs name + how.
                    val command = pack.commands.firstOrNull { it.id == item.id }
                    if (command == null) {
                        failures += "$tag: command dialog target missing"
                    } else {
                        if (command.name.isBlank()) {
                            failures += "$tag: blank command name"
                        }
                        if (command.how.isBlank()) {
                            failures += "$tag: blank command how-to"
                        }
                    }
                }
                SearchItemType.ARTICLE -> {
                    val article = pack.article(item.id)
                    if (article == null) {
                        failures += "$tag: Route.ArticleDetail target missing"
                    } else {
                        if (!article.isReadingArticle()) {
                            failures += "$tag: template article is searchable"
                        }
                        if (article.body.none { it.isNotBlank() } &&
                            article.takeaways.none { it.isNotBlank() }
                        ) {
                            failures += "$tag: no body and no takeaways"
                        }
                    }
                }
                SearchItemType.BREED -> {
                    val breed = pack.breed(item.id)
                    if (breed == null) {
                        failures += "$tag: Route.BreedDetail target missing"
                    } else {
                        if (breed.name.isBlank()) {
                            failures += "$tag: blank breed name"
                        }
                        // Linked programme (when set) must be a real,
                        // browsable course, not empty/bucket.
                        if (breed.programmeId.isNotBlank()) {
                            val linked = pack.programme(breed.programmeId)
                            if (linked == null) {
                                failures += "$tag: programmeId " +
                                    "${breed.programmeId} does not exist"
                            } else if (linked.lessonIds.isEmpty() ||
                                PlaceholderLessons.isBucketProgramme(linked)
                            ) {
                                failures += "$tag: programmeId " +
                                    "${breed.programmeId} is quarantined"
                            }
                        }
                    }
                }
                SearchItemType.SOLVER ->
                    if (pack.solver(item.id) == null) {
                        failures += "$tag: Route.SolverDetail target missing"
                    }
            }
        }
        assertNoFailures("search target audit", failures)
    }

    @Test
    fun courseGuideEntries_allResolve() {
        val pack = loadRealPack()
        val failures = mutableListOf<String>()
        for (guide in CourseGuide.programmes) {
            val tag = "guide programme ${guide.id} '${guide.originalTitle}'"
            if (pack.programme(guide.id) == null) {
                failures += "$tag: not in pack"
            }
            if (guide.ownerTitle.isBlank() || guide.subtitle.isBlank() ||
                guide.outcome.isBlank()
            ) {
                failures += "$tag: blank ownerTitle/subtitle/outcome"
            }
            listOf(guide.beforeId, guide.afterId).filterNotNull()
                .forEach { linkedId ->
                    if (pack.programme(linkedId) == null) {
                        failures += "$tag: before/after id $linkedId not in pack"
                    }
                }
        }
        for (guide in CourseGuide.lessons) {
            val tag = "guide lesson ${guide.id} '${guide.originalTitle}'"
            val lesson = pack.lesson(guide.id)
            if (lesson == null) {
                failures += "$tag: not in pack"
            } else if (lesson.programmeId != guide.programmeId) {
                failures += "$tag: pack programmeId ${lesson.programmeId} " +
                    "!= guide programmeId ${guide.programmeId}"
            }
            if (guide.plainTitle.isBlank() || guide.subtitle.isBlank() ||
                guide.outcome.isBlank()
            ) {
                failures += "$tag: blank plainTitle/subtitle/outcome"
            }
        }
        assertNoFailures("CourseGuide audit", failures)
    }
}
