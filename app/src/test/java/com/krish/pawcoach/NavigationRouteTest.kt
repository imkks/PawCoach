package com.krish.pawcoach

import com.google.gson.Gson
import com.krish.pawcoach.data.AgeBandV2
import com.krish.pawcoach.data.ContentPack
import com.krish.pawcoach.data.CurriculumPath
import com.krish.pawcoach.data.DogProfile
import com.krish.pawcoach.data.DogProgress
import com.krish.pawcoach.data.Lesson
import com.krish.pawcoach.data.LessonStep
import com.krish.pawcoach.data.Logic
import com.krish.pawcoach.data.PlaceholderLessons
import com.krish.pawcoach.data.Programme
import com.krish.pawcoach.data.SearchItemType
import com.krish.pawcoach.data.SearchV2
import com.krish.pawcoach.ui.NavStack
import com.krish.pawcoach.ui.Route
import com.krish.pawcoach.ui.Tab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v5 lane 1 (2026-12-27): course-navigation routes over the real
 * core-pack. Every programme's lessons are walked in order
 * (Detail current -> Session -> complete -> next lesson -> next
 * course), every solver/search/command tap target must resolve, and
 * the NavStack policy must keep the back stack shallow and loop-free.
 */
class NavigationRouteTest {

    private val pack: ContentPack by lazy {
        val candidates = listOf(
            File("src/main/assets/core-pack.json"),
            File("app/src/main/assets/core-pack.json")
        )
        val file = candidates.firstOrNull { it.exists() }
        assertNotNull("core-pack.json not found from ${File(".").absolutePath}", file)
        Gson().fromJson(file!!.readText(), ContentPack::class.java)
    }

    private fun dog(programmeId: String, ageGroup: String = "Adult") =
        DogProfile(id = "d1", name = "Test", ageGroup = ageGroup, programmeId = programmeId)

    // ---------------------------------------------------------- pack shape

    @Test
    fun everyProgrammeLessonsResolveInOrderExactlyOnce() {
        assertEquals(88, pack.programmes.size)
        assertEquals(1107, pack.lessons.size)
        assertEquals("programme ids unique", 88, pack.programmes.map { it.id }.toSet().size)
        assertEquals("lesson ids unique", 1107, pack.lessons.map { it.id }.toSet().size)
        val listed = mutableListOf<String>()
        for (programme in pack.programmes) {
            val lessons = CurriculumPath.lessonsOf(pack, programme)
            assertEquals(
                "${programme.id}: lessonsOf must equal lessonIds in order",
                programme.lessonIds, lessons.map { it.id }
            )
            for (lesson in lessons) {
                assertEquals(
                    "${lesson.id} programmeId must match its programme",
                    programme.id, lesson.programmeId
                )
            }
            assertEquals(
                "${programme.id}: days must be non-decreasing in curriculum order",
                lessons.map { it.day }.sorted(), lessons.map { it.day }
            )
            listed += lessons.map { it.id }
        }
        assertEquals("every lesson listed exactly once", 1107, listed.size)
        assertEquals(1107, listed.toSet().size)
    }

    @Test
    fun everyProgrammeWalksCurrentToNextToComplete() {
        for (programme in pack.programmes) {
            val real = CurriculumPath.realLessonsOf(pack, programme)
            var completed = emptySet<String>()
            // Detail "Continue Day n" + Session "Next" must visit every
            // real lesson exactly once, in order, then finish.
            val visited = mutableListOf<String>()
            while (true) {
                val current = CurriculumPath.currentLesson(pack, programme, completed)
                    ?: break
                visited += current.id
                val next = CurriculumPath.nextLessonAfterCompletion(
                    pack, current, completed + current.id
                )
                completed = completed + current.id
                if (next == null) break
                assertEquals(
                    "${programme.id}: next after ${current.id} must be the " +
                        "following incomplete real lesson",
                    CurriculumPath.currentLesson(pack, programme, completed)?.id,
                    next.id
                )
            }
            assertEquals(
                "${programme.id}: walk must cover real lessons in order",
                real.map { it.id }, visited
            )
            assertNull(
                "${programme.id}: no current lesson once real lessons are done",
                CurriculumPath.currentLesson(pack, programme, completed)
            )
            if (programme.lessonIds.isNotEmpty()) {
                assertTrue(
                    "${programme.id}: complete once real lessons are done " +
                        "(placeholders must not block completion)",
                    CurriculumPath.isCourseComplete(pack, programme.id, completed)
                )
            } else {
                assertFalse(
                    "${programme.id}: empty programme is never complete",
                    CurriculumPath.isCourseComplete(pack, programme.id, completed)
                )
            }
            // Next-course hand-off: never itself, always a real programme.
            val handOff = CurriculumPath.nextCourseAfterCompletion(
                programme.id, CurriculumPath.ESSENTIAL, AgeBandV2.ADULT, pack, completed
            )
            if (handOff != null) {
                assertTrue(handOff != programme.id)
                assertNotNull("hand-off $handOff must exist", pack.programme(handOff))
            }
        }
    }

    @Test
    fun outOfOrderCompletionWrapsToSkippedLessonThenHandsOff() {
        val basic = pack.programme(CurriculumPath.BASIC)!!
        val lessons = CurriculumPath.lessonsOf(pack, basic)
        // Complete everything except the first lesson (Search jump), then it.
        val completed = lessons.drop(1).map { it.id }.toSet()
        assertEquals(
            lessons.first().id,
            CurriculumPath.currentLesson(pack, basic, completed)?.id
        )
        assertNull(
            "finishing the last incomplete lesson must not chain into " +
                "already-completed lessons",
            CurriculumPath.nextLessonAfterCompletion(
                pack, lessons.first(), completed + lessons.first().id
            )
        )
        // Mid-course out-of-order: next wraps to the skipped earlier lesson.
        val onlyLastDone = setOf(lessons.last().id)
        assertEquals(
            lessons.first().id,
            CurriculumPath.nextLessonAfterCompletion(
                pack, lessons[lessons.size - 2],
                onlyLastDone + lessons[lessons.size - 2].id
            )?.id
        )
    }

    // ---------------------------------------------------------- Today / path

    @Test
    fun todayWalksWholeQueueInOrderForEveryPathAnchorAndBand() {
        val anchors = CurriculumPath.MAIN_PATH + CurriculumPath.PUPPY
        for (anchor in anchors) {
            for (band in listOf(AgeBandV2.PUPPY, AgeBandV2.ADULT)) {
                val queue = CurriculumPath.queueForAnchor(anchor, band)
                assertEquals("queue distinct for $anchor/$band", queue.size, queue.toSet().size)
                val expected = queue.flatMap { courseId ->
                    CurriculumPath.realLessonsOf(pack, pack.programme(courseId)!!)
                        .map { it.id }
                }
                var completed = emptySet<String>()
                val visited = mutableListOf<String>()
                val ageGroup = if (band == AgeBandV2.PUPPY) "Puppy" else "Adult"
                while (true) {
                    val next = Logic.nextLesson(
                        pack, dog(anchor, ageGroup), DogProgress(completedLessons = completed)
                    ) ?: break
                    visited += next.id
                    completed = completed + next.id
                    assertTrue("walk must terminate", visited.size <= expected.size)
                }
                assertEquals(
                    "Today walk for anchor $anchor band $band",
                    expected, visited
                )
            }
        }
    }

    @Test
    fun todayNeverDeadEndsOnEmptyPlaceholderOrFinishedAnchor() {
        val essentialFirst = CurriculumPath.realLessonsOf(
            pack, pack.programme(CurriculumPath.ESSENTIAL)!!
        ).first().id
        val empty = pack.programmes.filter { it.lessonIds.isEmpty() }
        assertEquals("11 empty Woofz command shells in pack", 11, empty.size)
        for (programme in empty) {
            assertEquals(
                "empty anchor ${programme.id} must fall through to Essential",
                essentialFirst,
                Logic.nextLesson(pack, dog(programme.id), DogProgress())?.id
            )
        }
        val allPlaceholder = pack.programmes.filter { programme ->
            val lessons = CurriculumPath.lessonsOf(pack, programme)
            lessons.isNotEmpty() && lessons.all { PlaceholderLessons.isPlaceholder(it) }
        }
        assertTrue("pack has an all-placeholder programme", allPlaceholder.isNotEmpty())
        for (programme in allPlaceholder) {
            assertEquals(
                "all-placeholder anchor ${programme.id} must fall through",
                essentialFirst,
                Logic.nextLesson(pack, dog(programme.id), DogProgress())?.id
            )
            assertTrue(
                "all-placeholder programme is complete for hand-off purposes",
                CurriculumPath.isCourseComplete(pack, programme.id, emptySet())
            )
            assertEquals(
                CurriculumPath.ESSENTIAL,
                CurriculumPath.nextCourseAfterCompletion(
                    programme.id, CurriculumPath.ESSENTIAL, AgeBandV2.ADULT,
                    pack, emptySet()
                )
            )
        }
        // Finished Woofz anchor: hand off to the path, not "all done".
        val woofz = pack.programmes.first {
            it.id.startsWith("wz-") && CurriculumPath.realLessonsOf(pack, it).isNotEmpty() &&
                !PlaceholderLessons.isBucketProgramme(it)
        }
        val woofzDone = CurriculumPath.realLessonsOf(pack, woofz).map { it.id }.toSet()
        assertEquals(
            essentialFirst,
            Logic.nextLesson(pack, dog(woofz.id), DogProgress(completedLessons = woofzDone))?.id
        )
        // Whole path done: genuinely null.
        val pathDone = (CurriculumPath.MAIN_PATH + CurriculumPath.PUPPY).flatMap { courseId ->
            CurriculumPath.realLessonsOf(pack, pack.programme(courseId)!!).map { it.id }
        }.toSet()
        assertNull(
            Logic.nextLesson(
                pack, dog(CurriculumPath.ESSENTIAL),
                DogProgress(completedLessons = pathDone)
            )
        )
    }

    @Test
    fun placeholderRemainderDoesNotStallQueuedCourse() {
        // Synthetic: Essential's only remaining lesson is a placeholder;
        // Today must move on to Basic instead of returning null.
        val placeholder = Lesson(
            id = "ph-1", programmeId = CurriculumPath.ESSENTIAL, title = "Video",
            steps = listOf(LessonStep(title = "t", instruction = "PLACEHOLDER body"))
        )
        val real = Lesson(
            id = "real-1", programmeId = CurriculumPath.BASIC, title = "Sit",
            steps = listOf(LessonStep(title = "t", instruction = "Do it"))
        )
        val synthetic = ContentPack(
            programmes = listOf(
                Programme(
                    id = CurriculumPath.ESSENTIAL, title = "Essential",
                    lessonIds = listOf("ph-1")
                ),
                Programme(
                    id = CurriculumPath.BASIC, title = "Basic",
                    lessonIds = listOf("real-1")
                )
            ),
            lessons = listOf(placeholder, real)
        )
        assertEquals(
            "real-1",
            Logic.nextLesson(synthetic, dog(CurriculumPath.ESSENTIAL), DogProgress())?.id
        )
        assertTrue(
            CurriculumPath.isCourseComplete(
                synthetic, CurriculumPath.ESSENTIAL, emptySet()
            )
        )
    }

    @Test
    fun woofzCompletionHandsOffToDogsQueuedCourse() {
        val woofz = pack.programmes.first {
            it.id.startsWith("wz-") && CurriculumPath.realLessonsOf(pack, it).isNotEmpty() &&
                !PlaceholderLessons.isBucketProgramme(it)
        }
        val done = CurriculumPath.realLessonsOf(pack, woofz).map { it.id }.toSet()
        assertEquals(
            CurriculumPath.ESSENTIAL,
            CurriculumPath.nextCourseAfterCompletion(
                woofz.id, CurriculumPath.ESSENTIAL, AgeBandV2.ADULT, pack, done
            )
        )
    }

    // ---------------------------------------------------------- tap targets

    @Test
    fun everySolverLessonLinkResolvesToRealLesson() {
        var links = 0
        for (solver in pack.solvers) {
            for (day in solver.protocol) {
                assertTrue(
                    "${solver.id} day ${day.day} must link a lesson",
                    day.lessonId.isNotBlank()
                )
                val lesson = pack.lesson(day.lessonId)
                assertNotNull("${solver.id} day ${day.day} -> ${day.lessonId}", lesson)
                assertFalse(
                    "solver link must not be a placeholder lesson",
                    PlaceholderLessons.isPlaceholder(lesson!!)
                )
                links++
            }
        }
        assertEquals(80, links)
    }

    @Test
    fun everySearchResultResolvesAndCommandsHaveHowTo() {
        val items = SearchV2.index(pack).items
        val byType = items.groupBy { it.type }
        assertEquals(1107, byType[SearchItemType.LESSON]?.size)
        for (item in items) {
            val resolves = when (item.type) {
                SearchItemType.PROGRAMME -> pack.programme(item.id) != null &&
                    pack.programme(item.id)!!.lessonIds.isNotEmpty() &&
                    !PlaceholderLessons.isBucketProgramme(pack.programme(item.id)!!)
                SearchItemType.LESSON -> pack.lesson(item.id) != null
                SearchItemType.COMMAND -> pack.commands.any { it.id == item.id }
                SearchItemType.ARTICLE -> pack.article(item.id) != null
                SearchItemType.BREED -> pack.breed(item.id) != null
                SearchItemType.SOLVER -> pack.solver(item.id) != null
            }
            assertTrue("search result ${item.type}/${item.id} must resolve", resolves)
        }
        assertEquals(70, pack.commands.size)
        assertEquals(70, pack.commands.map { it.id }.toSet().size)
        for (command in pack.commands) {
            assertTrue("command ${command.id} needs a how-to", command.how.isNotBlank())
        }
        // Breed "Start course" targets resolve.
        for (breed in pack.breeds) {
            if (breed.programmeId.isNotBlank()) {
                assertNotNull(
                    "breed ${breed.id} programme ${breed.programmeId}",
                    pack.programme(breed.programmeId)
                )
            }
        }
    }

    // ---------------------------------------------------------- NavStack

    private fun pushAll(vararg routes: Route): List<Route> =
        routes.fold(emptyList()) { stack, route -> NavStack.push(stack, route) }

    @Test
    fun lessonChainReplacesInsteadOfStacking() {
        val stack = pushAll(
            Route.Main(Tab.Train),
            Route.ProgrammeDetail(CurriculumPath.ESSENTIAL),
            Route.Session("l1"),
            Route.Session("l2"),
            Route.Session("l3"),
            Route.Session("l4")
        )
        assertEquals(
            listOf(
                Route.Main(Tab.Train),
                Route.ProgrammeDetail(CurriculumPath.ESSENTIAL),
                Route.Session("l4")
            ),
            stack
        )
        // Back from the chain returns to the course, not lesson 3's start.
        assertEquals(
            listOf(Route.Main(Tab.Train), Route.ProgrammeDetail(CurriculumPath.ESSENTIAL)),
            NavStack.back(stack)
        )
    }

    @Test
    fun nextCourseHandOffDropsFinishedLessonAndCourse() {
        val stack = pushAll(
            Route.Main(Tab.Train),
            Route.ProgrammeDetail(CurriculumPath.ESSENTIAL),
            Route.Session("last"),
            Route.ProgrammeDetail(CurriculumPath.BASIC)
        )
        assertEquals(
            listOf(Route.Main(Tab.Train), Route.ProgrammeDetail(CurriculumPath.BASIC)),
            stack
        )
        assertEquals(listOf(Route.Main(Tab.Train)), NavStack.back(stack))
        // Continue into the next course, finish it, hand off again: depth stays 3.
        val deeper = listOf(
            Route.Session("b1"), Route.Session("b2"),
            Route.ProgrammeDetail(CurriculumPath.BEHAVIOR)
        ).fold(stack) { s, r -> NavStack.push(s, r) }
        assertEquals(
            listOf(Route.Main(Tab.Train), Route.ProgrammeDetail(CurriculumPath.BEHAVIOR)),
            deeper
        )
    }

    @Test
    fun solverAndSearchChainsBackToTheirEntryPoint() {
        val solverChain = pushAll(
            Route.Main(Tab.Today), Route.SolverDetail("solver-biting"),
            Route.Session("l1"), Route.Session("l2")
        )
        assertEquals(
            listOf(Route.Main(Tab.Today), Route.SolverDetail("solver-biting")),
            NavStack.back(solverChain)
        )
        val searchChain = pushAll(
            Route.Main(Tab.Train), Route.Search,
            Route.Session("l1"), Route.Session("l2")
        )
        assertEquals(
            listOf(Route.Main(Tab.Train), Route.Search),
            NavStack.back(searchChain)
        )
        // Returning to the same course from a session just pops the session.
        val sameCourse = pushAll(
            Route.Main(Tab.Train), Route.ProgrammeDetail("a"),
            Route.Session("l1"), Route.ProgrammeDetail("a")
        )
        assertEquals(
            listOf(Route.Main(Tab.Train), Route.ProgrammeDetail("a")), sameCourse
        )
    }

    @Test
    fun cyclesDuplicatesAndRootsDoNotGrowStack() {
        // Double-tap guard.
        val once = pushAll(Route.Main(Tab.Train), Route.ProgrammeDetail("a"))
        assertEquals(once, NavStack.push(once, Route.ProgrammeDetail("a")))
        // Detail A -> B (go deeper) -> A pops back instead of A-B-A.
        val cycle = pushAll(
            Route.Main(Tab.Train), Route.ProgrammeDetail("a"),
            Route.ProgrammeDetail("b"), Route.ProgrammeDetail("a")
        )
        assertEquals(listOf(Route.Main(Tab.Train), Route.ProgrammeDetail("a")), cycle)
        // Article related chain cycle.
        val articles = pushAll(
            Route.Main(Tab.Train), Route.ArticleDetail("a"),
            Route.ArticleDetail("b"), Route.ArticleDetail("a")
        )
        assertEquals(listOf(Route.Main(Tab.Train), Route.ArticleDetail("a")), articles)
        // Roots reset.
        assertEquals(
            listOf(Route.Main(Tab.Today)),
            NavStack.push(cycle, Route.Main(Tab.Today))
        )
        assertEquals(
            listOf(Route.PlanSummary),
            NavStack.push(cycle, Route.PlanSummary)
        )
        // Paywall duplicate is a no-op; Exam re-target replaces.
        val paywall = pushAll(Route.Main(Tab.Train), Route.Paywall, Route.Paywall)
        assertEquals(listOf(Route.Main(Tab.Train), Route.Paywall), paywall)
        val exam = pushAll(
            Route.Main(Tab.Dog), Route.Exam(), Route.Exam(programmeId = "a")
        )
        assertEquals(
            listOf(Route.Main(Tab.Dog), Route.Exam(programmeId = "a")), exam
        )
    }

    @Test
    fun videoLeafAndPlanSummaryBack() {
        // Session -> video -> next session: video must not stay in stack.
        val stack = pushAll(
            Route.Main(Tab.Today), Route.Session("l1"),
            Route.LessonVideo("l1"), Route.Session("l2")
        )
        assertEquals(listOf(Route.Main(Tab.Today), Route.Session("l2")), stack)
        // PlanSummary root: Back goes to Today, not out of the app.
        assertTrue(NavStack.canGoBack(listOf(Route.PlanSummary)))
        assertEquals(
            listOf(Route.Main(Tab.Today)),
            NavStack.back(listOf(Route.PlanSummary))
        )
        assertFalse(NavStack.canGoBack(listOf(Route.Main(Tab.Today))))
        assertEquals(
            listOf(Route.Main(Tab.Today)),
            NavStack.back(listOf(Route.Main(Tab.Today)))
        )
        // Onboarding -> PlanSummary -> first session -> back to summary.
        val plan = pushAll(
            Route.Onboarding, Route.PlanSummary, Route.Session("l1")
        )
        assertEquals(listOf(Route.PlanSummary), NavStack.back(plan))
    }

    @Test
    fun tabRootBackGoesToTodayAndStackRoundTrips() {
        for (tab in Tab.entries) {
            val root = listOf(Route.Main(tab))
            if (tab == Tab.Today) {
                assertFalse(NavStack.canGoBack(root))
                assertEquals(root, NavStack.back(root))
            } else {
                assertTrue("$tab root back must be handled", NavStack.canGoBack(root))
                assertEquals(listOf(Route.Main(Tab.Today)), NavStack.back(root))
            }
        }
        // Detail over a tab root pops to the tab, then Back goes Today.
        val stack = pushAll(Route.Main(Tab.Care), Route.Settings)
        assertEquals(listOf(Route.Main(Tab.Care)), NavStack.back(stack))
        assertEquals(
            listOf(Route.Main(Tab.Today)),
            NavStack.back(NavStack.back(stack))
        )
        // Onboarding root: inner steps handle Back; welcome may exit.
        assertFalse(NavStack.canGoBack(listOf(Route.Onboarding)))

        // rememberSaveable encoding: every route shape round-trips,
        // junk entries are dropped instead of crashing restore.
        val everyRoute = listOf(
            Route.Onboarding, Route.PlanSummary, Route.Main(Tab.Tools),
            Route.ProgrammeDetail("gd-prog-basic"), Route.Session("l1"),
            Route.SolverDetail("s1"), Route.ArticleDetail("a1"),
            Route.BreedDetail("b1"), Route.Exam(), Route.Exam("p1", "e1"),
            Route.Paywall, Route.Settings, Route.Walk, Route.PackManager,
            Route.Search, Route.Collections, Route.PuppyCalendar,
            Route.BehaviourDiary, Route.Games, Route.BreedId,
            Route.FamilyShare, Route.Moments, Route.TrainerAudio,
            Route.WellnessTrends, Route.LessonVideo("l1")
        )
        assertEquals(everyRoute, NavStack.decode(NavStack.encode(everyRoute)))
        assertEquals(
            listOf(Route.Main(Tab.Today)),
            NavStack.decode(listOf("junk", "main|Today", "session|"))
        )
    }
}
