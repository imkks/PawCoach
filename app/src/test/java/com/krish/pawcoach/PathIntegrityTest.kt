package com.krish.pawcoach

import com.krish.pawcoach.data.AgeBandV2
import com.krish.pawcoach.data.ContentPack
import com.krish.pawcoach.data.CurriculumPath
import com.krish.pawcoach.data.DogProfile
import com.krish.pawcoach.data.DogProgress
import com.krish.pawcoach.data.Lesson
import com.krish.pawcoach.data.Logic
import com.krish.pawcoach.data.PlanV2
import com.krish.pawcoach.data.Programme
import com.krish.pawcoach.data.ProtocolDay
import com.krish.pawcoach.data.QuizAnswers
import com.krish.pawcoach.data.Solver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P0 path integrity (2026-12-27): one curriculum across onboarding,
 * Today and Train. Problem-first entry is allowed only with skipped
 * prerequisites queued in front of the target and explained; tricks
 * never before basics; course-complete hands off in reviewed order
 * (Safety late, Puppy parallel); Today never falls back backwards.
 */
class PathIntegrityTest {

    private val courses = linkedMapOf(
        CurriculumPath.ESSENTIAL to listOf("Good Dog", "Emotions", "Trust", "Targeting"),
        CurriculumPath.BASIC to listOf("Dog’s Name", "Sit", "Down (Part 1)", "Stay", "No", "Paw"),
        CurriculumPath.PUPPY to listOf("Feeding", "Toilet", "Collar", "Come on Leash"),
        CurriculumPath.BEHAVIOR to listOf(
            "Come", "Heel", "Sit & Stay", "Don't jump", "Self-control", "Stop barking",
            "Down (Part 2)"),
        CurriculumPath.BEHAVIOR_2 to listOf(
            "Don’t Bite", "Stop Chewing", "Dog Meeting", "Leave it", "Muzzle"),
        CurriculumPath.SOCIALIZATION to listOf(
            "Learning to be alone", "Grooming training", "Stop Leash Pulling"),
        CurriculumPath.SAFETY to listOf("Road crossing", "Walk without a leash"),
        CurriculumPath.GAMES to listOf(
            "Fetch", "Take It & Drop It", "Bring it", "Jump", "Sit Pretty", "Tug"),
        CurriculumPath.GAMES_2 to listOf("Shame", "Hold on nose", "Snoot")
    )

    private fun lessonId(courseId: String, title: String) =
        "$courseId-${title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')}"

    private val pack = ContentPack(
        programmes = courses.map { (id, titles) ->
            Programme(
                id = id, title = id, category = "Path", level = "Beginner",
                days = titles.size, lessonIds = titles.map { lessonId(id, it) }
            )
        },
        lessons = courses.flatMap { (id, titles) ->
            titles.mapIndexed { index, title ->
                Lesson(
                    id = lessonId(id, title), programmeId = id, title = title,
                    day = index + 1, minutes = 5
                )
            }
        },
        solvers = listOf(
            Solver(id = "solver-biting", title = "Stop Biting & Mouthing",
                protocol = listOf(ProtocolDay(1, "Teeth on toys", "Redirect."))),
            Solver(id = "solver-toilet", title = "Toilet Training, Sorted",
                protocol = listOf(ProtocolDay(1, "Routine first", "Out often."))),
            Solver(id = "solver-pulling", title = "No More Pulling: Start at Home",
                protocol = listOf(ProtocolDay(1, "Gear Up", "Harness on."))),
            Solver(id = "solver-jumping", title = "Stop Jumping Up",
                protocol = listOf(ProtocolDay(1, "Four on the floor", "Reward calm.")))
        )
    )

    private fun plan(
        ageGroup: String,
        goals: List<String> = emptyList(),
        issues: List<String> = emptyList(),
        experience: String = ""
    ) = PlanV2.recommendPlan(
        QuizAnswers(
            dogName = "Milo", ageGroup = ageGroup, goals = goals, issues = issues,
            minutesPerDay = 10, experience = experience
        ), pack
    )

    private fun completed(vararg courseIds: String): Set<String> =
        courseIds.flatMap { id -> courses.getValue(id).map { lessonId(id, it) } }.toSet()

    private fun dog(ageGroup: String, programmeId: String) =
        DogProfile(id = "d1", name = "Milo", ageGroup = ageGroup, programmeId = programmeId)

    // ------------------------------------------------------------ matrix

    @Test
    fun ownerMatrixNeverSkipsFoundationsSilently() {
        val ages = listOf("Puppy", "Young", "Adult", "Senior")
        val goalSets = listOf(
            emptyList(), listOf("Puppy basics"), listOf("Good manners"),
            listOf("Recall"), listOf("Calm walks"), listOf("Less barking"),
            listOf("Tricks")
        )
        val issueSets = listOf(
            emptyList(), listOf("Biting"), listOf("Chewing"), listOf("Barking"),
            listOf("Jumping"), listOf("Pulling"), listOf("Separation"),
            listOf("Toilet"), listOf("Tricks"), listOf("Biting", "Pulling", "Toilet")
        )
        for (age in ages) for (goals in goalSets) for (issues in issueSets) {
            val rec = plan(age, goals, issues)
            val queue = rec.queuedProgrammeIds
            val label = "$age goals=$goals issues=$issues -> ${rec.programmeId} queue=$queue"
            assertTrue(label, queue.isNotEmpty())
            assertTrue(label, rec.programmeId in queue)
            // Essential is always in the queue and never after the target.
            assertTrue(label, CurriculumPath.ESSENTIAL in queue)
            assertTrue(
                label,
                queue.indexOf(CurriculumPath.ESSENTIAL) <= queue.indexOf(rec.programmeId)
            )
            // Foundations are exactly the queued courses before the target.
            assertEquals(
                label,
                queue.take(queue.indexOf(rec.programmeId)),
                rec.foundationProgrammeIds
            )
            // Week one serves the queue from the front, not the target.
            val firstQueuedLesson = pack.programme(queue.first())!!.lessonIds.first()
            assertEquals(label, firstQueuedLesson, rec.weekPlan[0].lessonId)
            // Tricks never before basics, at any age.
            for (tricks in listOf(CurriculumPath.GAMES, CurriculumPath.GAMES_2)) {
                if (rec.programmeId == tricks) {
                    assertTrue(label, queue.indexOf(CurriculumPath.BASIC) in
                        0 until queue.indexOf(tricks))
                    assertTrue(label, CurriculumPath.BASIC in rec.foundationProgrammeIds)
                }
            }
            // Puppy track only for puppies.
            if (age != "Puppy") {
                assertFalse(label, CurriculumPath.PUPPY in queue)
                assertFalse(label, rec.programmeId == CurriculumPath.PUPPY)
            }
            // Every main-path course is queued somewhere: nothing dropped.
            assertTrue(label, queue.containsAll(CurriculumPath.MAIN_PATH))
            // Safety stays late in the canonical path.
            assertTrue(
                label,
                CurriculumPath.MAIN_PATH.indexOf(CurriculumPath.SAFETY) >
                    CurriculumPath.MAIN_PATH.indexOf(CurriculumPath.SOCIALIZATION)
            )
            // Explained when foundations were inserted.
            if (rec.foundationProgrammeIds.isNotEmpty()) {
                assertTrue(
                    label,
                    rec.reasons.any { it.contains("Foundations first, not skipped") }
                )
            }
        }
    }

    @Test
    fun bitingOwnerGetsFoundationsQueuedBeforeBehavior2AndSolverTonight() {
        val rec = plan("Adult", issues = listOf("Biting"))
        assertEquals(CurriculumPath.BEHAVIOR_2, rec.programmeId)
        assertEquals(
            listOf(CurriculumPath.ESSENTIAL, CurriculumPath.BASIC),
            rec.foundationProgrammeIds
        )
        // Behavior is gap-fill right after the target, not dropped.
        assertEquals(CurriculumPath.BEHAVIOR, rec.nextProgrammeId)
        assertEquals(listOf("solver-biting"), rec.solverIds)
        assertEquals("solver-biting", rec.weekPlan[0].solverId)
        assertTrue(rec.reasons.any { it.contains("starts tonight") })
    }

    @Test
    fun pullingIncludesHeelPrerequisiteBeforeSocialization() {
        val rec = plan("Adult", goals = listOf("Calm walks"), issues = listOf("Pulling"))
        assertEquals(CurriculumPath.SOCIALIZATION, rec.programmeId)
        assertEquals(
            listOf(
                CurriculumPath.ESSENTIAL, CurriculumPath.BASIC, CurriculumPath.BEHAVIOR
            ),
            rec.foundationProgrammeIds
        )
        // Heel attaches as the prerequisite support lesson; Stop Leash
        // Pulling itself lives inside the target course, queued after
        // Behavior in the plan queue.
        assertEquals(
            listOf(lessonId(CurriculumPath.BEHAVIOR, "Heel")),
            rec.supportLessonIds
        )
        assertTrue(
            rec.queuedProgrammeIds.indexOf(CurriculumPath.BEHAVIOR) <
                rec.queuedProgrammeIds.indexOf(CurriculumPath.SOCIALIZATION)
        )
        assertTrue(rec.reasons.any { it.contains("Heel is queued as the prerequisite") })
    }

    @Test
    fun seniorTricksNeverOutrankProblemsAndNeverSkipBasics() {
        // Senior + Tricks + a real problem: problem target wins.
        assertEquals(
            CurriculumPath.SOCIALIZATION,
            plan("Senior", goals = listOf("Tricks"), issues = listOf("Pulling")).programmeId
        )
        assertEquals(
            CurriculumPath.SOCIALIZATION,
            plan("Senior", goals = listOf("Tricks"), issues = listOf("Separation")).programmeId
        )
        assertEquals(
            CurriculumPath.BEHAVIOR,
            plan("Senior", goals = listOf("Tricks", "Recall")).programmeId
        )
        assertEquals(
            CurriculumPath.BASIC,
            plan("Senior", goals = listOf("Tricks"), issues = listOf("Toilet")).programmeId
        )
        assertEquals(
            CurriculumPath.BASIC,
            plan("Adult", goals = listOf("Tricks"), issues = listOf("Toilet")).programmeId
        )
        // Senior tricks-only: Circus target, basics queued in front.
        val seniorTricks = plan("Senior", goals = listOf("Tricks"))
        assertEquals(CurriculumPath.GAMES, seniorTricks.programmeId)
        assertEquals(
            listOf(CurriculumPath.ESSENTIAL, CurriculumPath.BASIC),
            seniorTricks.foundationProgrammeIds
        )
        assertEquals(
            lessonId(CurriculumPath.ESSENTIAL, "Good Dog"),
            seniorTricks.weekPlan[0].lessonId
        )
    }

    // -------------------------------------------------------- hand-off

    @Test
    fun nextCourseMappingIsReviewedOrderWithPuppyParallel() {
        val adult = AgeBandV2.ADULT
        val puppy = AgeBandV2.PUPPY
        assertEquals(CurriculumPath.BASIC, CurriculumPath.nextCourseId(CurriculumPath.ESSENTIAL, adult))
        assertEquals(CurriculumPath.PUPPY, CurriculumPath.nextCourseId(CurriculumPath.ESSENTIAL, puppy))
        assertEquals(CurriculumPath.BASIC, CurriculumPath.nextCourseId(CurriculumPath.PUPPY, puppy))
        assertEquals(CurriculumPath.BEHAVIOR, CurriculumPath.nextCourseId(CurriculumPath.BASIC, adult))
        assertEquals(CurriculumPath.BEHAVIOR_2, CurriculumPath.nextCourseId(CurriculumPath.BEHAVIOR, adult))
        assertEquals(CurriculumPath.SOCIALIZATION, CurriculumPath.nextCourseId(CurriculumPath.BEHAVIOR_2, adult))
        assertEquals(CurriculumPath.SAFETY, CurriculumPath.nextCourseId(CurriculumPath.SOCIALIZATION, adult))
        assertEquals(CurriculumPath.GAMES, CurriculumPath.nextCourseId(CurriculumPath.SAFETY, adult))
        assertEquals(CurriculumPath.GAMES_2, CurriculumPath.nextCourseId(CurriculumPath.GAMES, adult))
        assertNull(CurriculumPath.nextCourseId(CurriculumPath.GAMES_2, adult))
        // Puppy is not a step of the main path; Safety is in it, late.
        assertFalse(CurriculumPath.PUPPY in CurriculumPath.MAIN_PATH)
        assertEquals(
            listOf(
                CurriculumPath.ESSENTIAL, CurriculumPath.BASIC, CurriculumPath.BEHAVIOR,
                CurriculumPath.BEHAVIOR_2, CurriculumPath.SOCIALIZATION,
                CurriculumPath.SAFETY, CurriculumPath.GAMES, CurriculumPath.GAMES_2
            ),
            CurriculumPath.MAIN_PATH
        )
    }

    @Test
    fun completionHandOffFollowsQueueIncludingGapFill() {
        // Biting plan: Behavior 2 done -> Behavior gap-fill, not exam/restart.
        assertEquals(
            CurriculumPath.BEHAVIOR,
            CurriculumPath.nextCourseAfterCompletion(
                CurriculumPath.BEHAVIOR_2, CurriculumPath.BEHAVIOR_2, AgeBandV2.ADULT,
                pack,
                completed(
                    CurriculumPath.ESSENTIAL, CurriculumPath.BASIC, CurriculumPath.BEHAVIOR_2
                )
            )
        )
        // Tricks plan: Basic done -> Circus (tricks after basics).
        assertEquals(
            CurriculumPath.GAMES,
            CurriculumPath.nextCourseAfterCompletion(
                CurriculumPath.BASIC, CurriculumPath.GAMES, AgeBandV2.SENIOR,
                pack, completed(CurriculumPath.ESSENTIAL, CurriculumPath.BASIC)
            )
        )
        // Canonical: Socialization done -> Safety.
        assertEquals(
            CurriculumPath.SAFETY,
            CurriculumPath.nextCourseAfterCompletion(
                CurriculumPath.SOCIALIZATION, CurriculumPath.ESSENTIAL, AgeBandV2.ADULT,
                pack,
                completed(
                    CurriculumPath.ESSENTIAL, CurriculumPath.BASIC, CurriculumPath.BEHAVIOR,
                    CurriculumPath.BEHAVIOR_2, CurriculumPath.SOCIALIZATION
                )
            )
        )
        // End of path: no hand-off, no restart.
        assertNull(
            CurriculumPath.nextCourseAfterCompletion(
                CurriculumPath.GAMES_2, CurriculumPath.ESSENTIAL, AgeBandV2.ADULT,
                pack, completed(*CurriculumPath.MAIN_PATH.toTypedArray())
            )
        )
    }

    @Test
    fun advanceAnchorOnlyMovesForwardOnTargetCompletion() {
        // Anchor incomplete: stays, even with foundations done.
        assertEquals(
            CurriculumPath.BEHAVIOR_2,
            CurriculumPath.advanceAnchor(
                CurriculumPath.BEHAVIOR_2, AgeBandV2.ADULT, pack,
                completed(CurriculumPath.ESSENTIAL, CurriculumPath.BASIC)
            )
        )
        // Target complete: advances to gap-fill.
        assertEquals(
            CurriculumPath.BEHAVIOR,
            CurriculumPath.advanceAnchor(
                CurriculumPath.BEHAVIOR_2, AgeBandV2.ADULT, pack,
                completed(
                    CurriculumPath.ESSENTIAL, CurriculumPath.BASIC, CurriculumPath.BEHAVIOR_2
                )
            )
        )
        // Essential complete (adult): Basic. Puppy: parallel Puppy track.
        assertEquals(
            CurriculumPath.BASIC,
            CurriculumPath.advanceAnchor(
                CurriculumPath.ESSENTIAL, AgeBandV2.ADULT, pack,
                completed(CurriculumPath.ESSENTIAL)
            )
        )
        assertEquals(
            CurriculumPath.PUPPY,
            CurriculumPath.advanceAnchor(
                CurriculumPath.ESSENTIAL, AgeBandV2.PUPPY, pack,
                completed(CurriculumPath.ESSENTIAL)
            )
        )
    }

    // ------------------------------------------------------------ Today

    @Test
    fun todayServesFoundationsFirstThenTargetThenForward() {
        val bitingDog = dog("Adult", CurriculumPath.BEHAVIOR_2)
        // Nothing done: foundation first, labelled by the queue.
        assertEquals(
            lessonId(CurriculumPath.ESSENTIAL, "Good Dog"),
            Logic.nextLesson(pack, bitingDog, DogProgress())?.id
        )
        // Foundations done: target course, first lesson.
        assertEquals(
            lessonId(CurriculumPath.BEHAVIOR_2, "Don’t Bite"),
            Logic.nextLesson(
                pack, bitingDog,
                DogProgress(completedLessons = completed(
                    CurriculumPath.ESSENTIAL, CurriculumPath.BASIC))
            )?.id
        )
        // Target done: gap-fill Behavior — never back to Good Dog.
        assertEquals(
            lessonId(CurriculumPath.BEHAVIOR, "Come"),
            Logic.nextLesson(
                pack, bitingDog,
                DogProgress(completedLessons = completed(
                    CurriculumPath.ESSENTIAL, CurriculumPath.BASIC,
                    CurriculumPath.BEHAVIOR_2))
            )?.id
        )
    }

    @Test
    fun todayNeverFallsBackBackwardsOrToPuppyForAdults() {
        // Adult finished Essential + Basic: Behavior next, not Puppy Feeding.
        val adultBasic = dog("Adult", CurriculumPath.BASIC)
        assertEquals(
            lessonId(CurriculumPath.BEHAVIOR, "Come"),
            Logic.nextLesson(
                pack, adultBasic,
                DogProgress(completedLessons = completed(
                    CurriculumPath.ESSENTIAL, CurriculumPath.BASIC))
            )?.id
        )
        // Adult finished Essential only: Basic, not Puppy.
        assertEquals(
            lessonId(CurriculumPath.BASIC, "Dog’s Name"),
            Logic.nextLesson(
                pack, dog("Adult", CurriculumPath.ESSENTIAL),
                DogProgress(completedLessons = completed(CurriculumPath.ESSENTIAL))
            )?.id
        )
        // Puppy finished Essential: parallel Puppy track.
        assertEquals(
            lessonId(CurriculumPath.PUPPY, "Feeding"),
            Logic.nextLesson(
                pack, dog("Puppy", CurriculumPath.ESSENTIAL),
                DogProgress(completedLessons = completed(CurriculumPath.ESSENTIAL))
            )?.id
        )
        // Whole queue complete: null (path complete), no pack fallback.
        assertNull(
            Logic.nextLesson(
                pack, dog("Adult", CurriculumPath.ESSENTIAL),
                DogProgress(completedLessons = completed(
                    *CurriculumPath.MAIN_PATH.toTypedArray()))
            )
        )
        // Unknown programme on a GoDog pack: foundation start.
        assertEquals(
            lessonId(CurriculumPath.ESSENTIAL, "Good Dog"),
            Logic.nextLesson(pack, dog("Adult", ""), DogProgress())?.id
        )
        assertEquals(
            lessonId(CurriculumPath.ESSENTIAL, "Good Dog"),
            Logic.nextLesson(pack, dog("Adult", "no-such-course"), DogProgress())?.id
        )
    }
}
