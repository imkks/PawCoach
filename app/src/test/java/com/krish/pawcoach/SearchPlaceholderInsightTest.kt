package com.krish.pawcoach

import com.google.gson.Gson
import com.krish.pawcoach.data.Article
import com.krish.pawcoach.data.Breed
import com.krish.pawcoach.data.CommandItem
import com.krish.pawcoach.data.ContentPack
import com.krish.pawcoach.data.DogProfile
import com.krish.pawcoach.data.DogProgress
import com.krish.pawcoach.data.InsightTargeting
import com.krish.pawcoach.data.Lesson
import com.krish.pawcoach.data.LessonStep
import com.krish.pawcoach.data.Logic
import com.krish.pawcoach.data.PlaceholderLessons
import com.krish.pawcoach.data.Programme
import com.krish.pawcoach.data.ProtocolDay
import com.krish.pawcoach.data.SearchFilters
import com.krish.pawcoach.data.SearchItemType
import com.krish.pawcoach.data.SearchV2
import com.krish.pawcoach.data.Solver
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P0-2 / P0-6 / P1-7 (2026-12-27): full-catalogue search counts, placeholder
 * gating/points, quiz-card filtering, and breed/age insight targeting.
 * Pure-logic tests; the real-pack test reads the bundled core-pack.json.
 */
class SearchPlaceholderInsightTest {

    private fun placeholderLesson(id: String, programmeId: String, day: Int) = Lesson(
        id = id, programmeId = programmeId, title = "Video lesson $id",
        category = "Walks", day = day, minutes = 4, points = 20,
        steps = listOf(
            LessonStep(
                title = "Video lesson $id",
                instruction = "PLACEHOLDER — video lesson (about 4 minutes); " +
                    "the video ships in its CDN pack (see packs-manifest.json)."
            )
        )
    )

    private fun realLesson(id: String, programmeId: String, day: Int, title: String = id) =
        Lesson(
            id = id, programmeId = programmeId, title = title,
            category = "Walks", day = day, minutes = 5, points = 20,
            steps = listOf(
                LessonStep(title = "Start", instruction = "Reward calm walking."),
                // Woofz quiz card: statement title, blank instruction.
                LessonStep(title = "Pulling means your dog is stubborn", instruction = "")
            )
        )

    private val pack = ContentPack(
        programmes = listOf(
            Programme(
                id = "walks", title = "Calm Walks", category = "Walks",
                lessonIds = listOf("ph-1", "real-1", "real-2")
            ),
            Programme(
                id = "empty-sit", title = "Sit", category = "Personal plan",
                lessonIds = emptyList()
            ),
            Programme(
                id = "wz-prog-orphan-plan", title = "Personal Plan Lessons",
                category = "Personal plan", lessonIds = listOf("bucket-1", "bucket-2")
            ),
            Programme(
                id = "wz-prog-orphan-training", title = "More Training Lessons",
                category = "Programmes", lessonIds = listOf("bucket-3")
            )
        ),
        lessons = listOf(
            placeholderLesson("ph-1", "walks", 1),
            realLesson("real-1", "walks", 2, "Loose lead basics"),
            realLesson("real-2", "walks", 3, "Passing distractions"),
            realLesson("bucket-1", "wz-prog-orphan-plan", 1, "Bucket recall"),
            realLesson("bucket-2", "wz-prog-orphan-plan", 2, "Bucket settle"),
            placeholderLesson("bucket-3", "wz-prog-orphan-training", 1)
        ),
        commands = listOf(
            CommandItem(id = "sit", name = "Sit", level = "Beginner", how = "Lure up."),
            CommandItem(id = "come", name = "Come", level = "Beginner", how = "Recall cue.")
        ),
        solvers = listOf(
            Solver(
                id = "pulling", title = "Pulling on Lead",
                protocol = listOf(ProtocolDay(1, "Stop", "Be a tree."))
            )
        ),
        articles = listOf(
            Article(id = "art-1", title = "Why dogs pull", category = "Walks"),
            Article(id = "wz-cert-1", title = "Certificate", category = "Certificates"),
            Article(id = "exam-1", title = "Dog Parent Commitment", category = "Exams")
        ),
        breeds = listOf(
            Breed(
                id = "lab", name = "Labrador Retriever", size = "Large",
                temperament = "Friendly", care = "Brush weekly. Scores: intelligence 4/5."
            ),
            Breed(
                id = "rare", name = "Rare Breed", size = "Small",
                care = "PLACEHOLDER breed guide pending enrichment (traits/care TBD)."
            )
        )
    )

    // ---------------------------------------------------------- P0-2 search

    @Test
    fun searchIndexCountsMatchPackMinusDeadEnds() {
        val counts = SearchV2.index(pack).countsByType()
        // Programmes: 4 in pack - 1 empty - 2 buckets = 1 searchable.
        assertEquals(1, counts[SearchItemType.PROGRAMME])
        // Lessons: all of them, bucket lessons included.
        assertEquals(pack.lessons.size, counts[SearchItemType.LESSON])
        assertEquals(pack.commands.size, counts[SearchItemType.COMMAND])
        // Articles: real reading set only (no certificate/exam templates).
        assertEquals(1, counts[SearchItemType.ARTICLE])
        assertEquals(pack.breeds.size, counts[SearchItemType.BREED])
        assertEquals(pack.solvers.size, counts[SearchItemType.SOLVER])
    }

    @Test
    fun searchReachesBucketLessonsCommandsBreedsAndSolvers() {
        val index = SearchV2.index(pack)
        assertTrue(index.search("bucket recall").any { it.id == "bucket-1" })
        assertTrue(index.search("sit").any { it.type == SearchItemType.COMMAND })
        assertTrue(index.search("labrador").any { it.type == SearchItemType.BREED })
        assertTrue(index.search("pulling").any { it.type == SearchItemType.SOLVER })
        // Empty/bucket programmes never appear, even browsing everything.
        val browse = index.search("", limit = Int.MAX_VALUE)
        assertFalse(browse.any { it.id in setOf("empty-sit", "wz-prog-orphan-plan", "wz-prog-orphan-training") })
        assertEquals(index.items.size, browse.size)
        // Type filters work for every type, solvers included.
        SearchItemType.entries.forEach { type ->
            val only = index.search("", SearchFilters(types = setOf(type)), Int.MAX_VALUE)
            assertTrue(only.isNotEmpty() && only.all { it.type == type })
        }
    }

    @Test
    fun placeholderResultsAreLabelledAndDemoted() {
        val index = SearchV2.index(pack)
        val placeholder = index.items.first { it.id == "ph-1" }
        assertTrue(placeholder.placeholder)
        assertEquals(PlaceholderLessons.NOT_READY_LABEL, placeholder.note)
        assertFalse(placeholder.subtitle.contains("CDN"))
        // Browse: real lessons before placeholder lessons.
        val lessons = index.search(
            "", SearchFilters(types = setOf(SearchItemType.LESSON)), Int.MAX_VALUE
        )
        val lastReal = lessons.indexOfLast { !it.placeholder }
        val firstPlaceholder = lessons.indexOfFirst { it.placeholder }
        assertTrue(firstPlaceholder > lastReal)
        // Unenriched breed is labelled, placeholder care text not surfaced.
        val rare = index.items.first { it.id == "rare" }
        assertTrue(rare.placeholder)
        assertFalse(rare.subtitle.contains("PLACEHOLDER"))
    }

    // ----------------------------------------------------- P0-6 placeholders

    @Test
    fun placeholderLessonsDoNotGateOrAward() {
        val lessons = listOf(
            placeholderLesson("ph-1", "walks", 1),
            realLesson("real-1", "walks", 2),
            realLesson("real-2", "walks", 3)
        )
        // Current lesson is the first real one, not the placeholder Day 1.
        assertEquals(1, PlaceholderLessons.currentLessonIndex(lessons, emptySet()))
        assertFalse(PlaceholderLessons.isSequenceLocked(lessons, 0, emptySet()))
        assertFalse(PlaceholderLessons.isSequenceLocked(lessons, 1, emptySet()))
        assertTrue(PlaceholderLessons.isSequenceLocked(lessons, 2, emptySet()))
        assertEquals(
            2, PlaceholderLessons.currentLessonIndex(lessons, setOf("real-1"))
        )
        assertEquals(
            -1, PlaceholderLessons.currentLessonIndex(lessons, setOf("real-1", "real-2"))
        )
        // Next-lesson chaining skips placeholders.
        assertEquals(
            "real-2",
            PlaceholderLessons.nextRealLessonAfter(lessons, lessons[1])?.id
        )
        assertNull(PlaceholderLessons.nextRealLessonAfter(lessons, lessons[2]))

        // Points: placeholder 0, real full then review points.
        assertEquals(0, PlaceholderLessons.pointsFor(lessons[0], firstTime = true))
        assertEquals(20, PlaceholderLessons.pointsFor(lessons[1], firstTime = true))
        assertEquals(4, PlaceholderLessons.pointsFor(lessons[1], firstTime = false))

        // Completing a placeholder changes nothing at all.
        val before = DogProgress(points = 30, streak = 2, lastActiveEpochDay = 100)
        val after = Logic.awardSession(before, lessons[0], "Just right", today = 101)
        assertEquals(before, after)

        // Today/next-lesson never offers a placeholder.
        val dog = DogProfile(id = "d1", name = "Rex", programmeId = "walks")
        assertEquals("real-1", Logic.nextLesson(pack, dog, DogProgress())?.id)
        assertEquals(
            "real-2",
            Logic.nextLesson(pack, dog, DogProgress(completedLessons = setOf("real-1")))?.id
        )
    }

    @Test
    fun quizCardStepsAreFilteredNotRenderedBlank() {
        val lesson = realLesson("real-1", "walks", 2)
        assertEquals(2, lesson.steps.size)
        assertTrue(PlaceholderLessons.isQuizCardStep(lesson.steps[1]))
        val renderable = PlaceholderLessons.renderableSteps(lesson)
        assertEquals(1, renderable.size)
        assertTrue(renderable.all { it.instruction.isNotBlank() })
    }

    @Test
    fun mostlyPlaceholderProgrammesAreNotPromotable() {
        val looseLeash = (1..16).map { placeholderLesson("ph-$it", "loose", it) } +
            listOf(realLesson("r1", "loose", 17), realLesson("r2", "loose", 18))
        assertTrue(PlaceholderLessons.isMostlyPlaceholder(looseLeash))
        assertEquals(
            "16 of 18 lessons not ready yet",
            PlaceholderLessons.programmeNote(looseLeash)
        )
        val mostlyReal = listOf(
            placeholderLesson("ph-1", "walks", 1),
            realLesson("r1", "walks", 2), realLesson("r2", "walks", 3)
        )
        assertFalse(PlaceholderLessons.isMostlyPlaceholder(mostlyReal))
        // The not-ready note makes no download promise and is marked added text.
        val note = PlaceholderLessons.notReadyNote(looseLeash.first())
        assertTrue(note.startsWith("PawCoach note:"))
        assertFalse(note.contains("CDN"))
        assertFalse(note.contains("ships in"))
    }

    // -------------------------------------------------------- P1-7 insights

    /** Synthetic verified-structure pack: 5 age bands x20 + 20 breeds x10. */
    private fun structuredInsights(): List<String> {
        val age = listOf(
            "A puppy insight", "A teen insight", "A young adult insight",
            "An adult insight", "A senior insight"
        ).flatMap { label -> (1..20).map { "$label number $it." } }
        val breed = InsightTargeting.breedGroups.flatMap { group ->
            (1..10).map {
                "A ${group.canonical} (${group.textMarkers.first()}) insight number $it."
            }
        }
        return age + breed
    }

    @Test
    fun insightsAreTargetedByBreedAndAge() {
        val insights = structuredInsights()
        assertEquals(300, insights.size)
        assertTrue(InsightTargeting.hasVerifiedPackStructure(insights))

        // Labrador adult: adult band (20) + Labrador block (10), nothing else.
        val lab = InsightTargeting.eligibleInsights(insights, "Labrador Retriever", "Adult")
        assertEquals(30, lab.size)
        assertTrue(lab.all { it.contains("adult insight") || it.contains("Labrador (") })

        // Beagle (not one of the 20): generic age-band subset only.
        val beagle = InsightTargeting.eligibleInsights(insights, "Beagle", "Adult")
        assertEquals(20, beagle.size)
        assertTrue(beagle.all { it.contains("adult insight") })

        // Puppy of a listed breed: puppy band + own breed, no senior text.
        val frenchiePuppy =
            InsightTargeting.eligibleInsights(insights, "French Bulldog", "Puppy")
        assertEquals(30, frenchiePuppy.size)
        assertTrue(
            frenchiePuppy.all {
                it.contains("puppy insight") || it.contains("French Bulldog (")
            }
        )

        // Young (6-18 months) spans teen + young-adult bands.
        val young = InsightTargeting.eligibleInsights(insights, "Beagle", "Young")
        assertEquals(40, young.size)

        // Exact-alias matching: Toy Poodle is not the Poodle block,
        // Goldendoodle is not the Golden block, mixes get generic only.
        val toy = InsightTargeting.eligibleInsights(insights, "Toy Poodle", "Adult")
        assertTrue(toy.any { it.contains("Toy Poodle (") })
        assertFalse(toy.any { it.contains("A Poodle (") })
        val doodle = InsightTargeting.eligibleInsights(insights, "Goldendoodle", "Adult")
        assertTrue(doodle.any { it.contains("Goldendoodle (") })
        assertFalse(doodle.any { it.contains("Golden Retriever (") })
        val mix = InsightTargeting.eligibleInsights(insights, "Labrador mix", "Adult")
        assertEquals(20, mix.size)

        // A full rotation never serves another breed or age band.
        val served = (0L until 60L).map { day ->
            InsightTargeting.insightForDay(insights, day, "Beagle", "Senior", "Rex")
        }.toSet()
        assertTrue(served.all { it.contains("senior insight") })
    }

    @Test
    fun insightFallbackClassifiesByText() {
        val insights = listOf(
            "A Labrador loves food.", "A Chihuahua has tiny teeth.",
            "Your puppy needs sleep.", "Your senior dog needs rest.",
            "Short sessions build focus."
        )
        val beagleAdult = InsightTargeting.eligibleInsights(insights, "Beagle", "Adult")
        assertEquals(listOf("Short sessions build focus."), beagleAdult)
        val labAdult =
            InsightTargeting.eligibleInsights(insights, "Labrador", "Adult")
        assertTrue(labAdult.contains("A Labrador loves food."))
        assertFalse(labAdult.any { it.contains("Chihuahua") })
    }

    // ------------------------------------------------------- real pack proof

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

    @Test
    fun realPackSearchCountsAndPlaceholderCounts() {
        val real = loadRealPack()
        assertEquals(88, real.programmes.size)
        assertEquals(1107, real.lessons.size)
        assertEquals(70, real.commands.size)
        assertEquals(122, real.articles.size)
        assertEquals(815, real.breeds.size)
        assertEquals(23, real.solvers.size)

        val counts = SearchV2.index(real).countsByType()
        // 88 programmes - 11 empty - 2 buckets - 1 all-placeholder; articles = 122 - 20
        // certificate templates - 4 exam/commitment templates.
        assertEquals(74, counts[SearchItemType.PROGRAMME])
        assertEquals(1107, counts[SearchItemType.LESSON])
        assertEquals(70, counts[SearchItemType.COMMAND])
        assertEquals(98, counts[SearchItemType.ARTICLE])
        assertEquals(815, counts[SearchItemType.BREED])
        assertEquals(23, counts[SearchItemType.SOLVER])

        // Placeholder accounting from the review: 109 total, 56 browsable.
        val placeholders = real.lessons.filter { PlaceholderLessons.isPlaceholder(it) }
        assertEquals(109, placeholders.size)
        assertEquals(
            56,
            placeholders.count { it.programmeId !in PlaceholderLessons.BUCKET_PROGRAMME_IDS }
        )
        // 339 quiz-card steps, none renderable.
        val quizSteps = real.lessons.flatMap { it.steps }
            .count { PlaceholderLessons.isQuizCardStep(it) }
        assertEquals(339, quizSteps)
        assertTrue(
            real.lessons.all { lesson ->
                PlaceholderLessons.renderableSteps(lesson)
                    .all { it.instruction.isNotBlank() }
            }
        )
        // Loose Leash Training is mostly placeholder (16/18): not promotable.
        val looseLeash = real.programmes.first { it.title == "Loose Leash Training" }
        val looseLessons = looseLeash.lessonIds.mapNotNull { id ->
            real.lessons.firstOrNull { it.id == id }
        }
        assertEquals(18, looseLessons.size)
        assertEquals(16, PlaceholderLessons.placeholderCount(looseLessons))
        assertTrue(PlaceholderLessons.isMostlyPlaceholder(looseLessons))
    }

    @Test
    fun realPackInsightsNeverCrossBreedOrAge() {
        val real = loadRealPack()
        assertEquals(300, real.insights.size)
        assertTrue(InsightTargeting.hasVerifiedPackStructure(real.insights))

        // Every dog: eligible = age band(s) + own breed block only.
        InsightTargeting.breedGroups.forEach { group ->
            val eligible = InsightTargeting.eligibleInsights(
                real.insights, group.canonical, "Adult"
            )
            assertEquals("${group.canonical} eligible", 30, eligible.size)
            val breedTexts = eligible.filter { it !in real.insights.subList(60, 80) }
            // Exactly this breed's source block, nothing from other breeds.
            val block = InsightTargeting.breedGroups.indexOf(group)
            assertEquals(
                real.insights.subList(100 + block * 10, 100 + block * 10 + 10),
                breedTexts
            )
            assertTrue(
                breedTexts.count { text ->
                    group.textMarkers.any { marker ->
                        text.contains(marker, ignoreCase = true)
                    }
                } >= 9
            )
        }
        // Non-listed breed + puppy: puppy band only, no breed text at all.
        val beaglePuppy =
            InsightTargeting.eligibleInsights(real.insights, "Beagle", "Puppy")
        assertEquals(real.insights.subList(0, 20), beaglePuppy)
        // Senior Labrador: senior band + Labrador block, no puppy text.
        val seniorLab = InsightTargeting.eligibleInsights(
            real.insights, "Labrador Retriever", "Senior"
        )
        assertEquals(30, seniorLab.size)
        assertFalse(seniorLab.any { it in real.insights.subList(0, 20) })
    }
}
