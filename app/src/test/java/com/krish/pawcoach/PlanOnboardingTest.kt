package com.krish.pawcoach

import com.krish.pawcoach.data.Breed
import com.krish.pawcoach.data.CommandItem
import com.krish.pawcoach.data.ContentPack
import com.krish.pawcoach.data.DogProfile
import com.krish.pawcoach.data.Lesson
import com.krish.pawcoach.data.Logic
import com.krish.pawcoach.data.PlanV2
import com.krish.pawcoach.data.Programme
import com.krish.pawcoach.data.ProtocolDay
import com.krish.pawcoach.data.QuizAnswers
import com.krish.pawcoach.data.Solver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Onboarding -> plan rules against a fixture that mirrors the integrated
 * core-pack: real GoDog course ids/titles/lesson titles, real Woofz solver
 * and command titles, plus the traps from the content audit (Welcome to
 * Woofz, an empty programme, and the two orphan buckets).
 */
class PlanOnboardingTest {

    private fun programme(id: String, title: String, category: String, vararg lessons: String) =
        Programme(
            id = id, title = title, category = category, level = "Beginner",
            days = lessons.size, lessonIds = lessons.toList()
        )

    private fun lesson(id: String, programmeId: String, title: String) =
        Lesson(id = id, programmeId = programmeId, title = title, minutes = 5)

    private val pack = ContentPack(
        programmes = listOf(
            programme("gd-prog-essential", "Essential Course", "Foundations",
                "gd-lesson-good-dog", "gd-lesson-emotions", "gd-lesson-trust", "gd-lesson-targeting"),
            programme("gd-prog-basic", "Basic Course", "Basic Obedience",
                "gd-lesson-name", "gd-lesson-sit", "gd-lesson-down", "gd-lesson-stay",
                "gd-lesson-no", "gd-lesson-paw"),
            programme("gd-prog-puppy", "Puppy Course Course", "Puppy Course",
                "gd-lesson-feeding", "gd-lesson-toilet", "gd-lesson-collar", "gd-lesson-come-leash"),
            programme("gd-prog-behavior", "Behavior Course", "Behaviour",
                "gd-lesson-come", "gd-lesson-heel", "gd-lesson-sit-stay", "gd-lesson-dont-jump",
                "gd-lesson-self-control", "gd-lesson-stop-barking", "gd-lesson-down-2"),
            programme("gd-prog-behavior-2", "Behavior 2 Course", "Behaviour",
                "gd-lesson-dont-bite", "gd-lesson-stop-chewing", "gd-lesson-meeting",
                "gd-lesson-leave-it", "gd-lesson-muzzle"),
            programme("gd-prog-socialization", "Socialization Course", "Socialization",
                "gd-lesson-alone", "gd-lesson-grooming", "gd-lesson-pulling"),
            programme("gd-prog-safety", "Safety Course", "Safety",
                "gd-lesson-road", "gd-lesson-off-leash"),
            programme("gd-prog-games", "Circus Course", "Tricks & Games",
                "gd-lesson-fetch", "gd-lesson-take-drop", "gd-lesson-bring",
                "gd-lesson-jump", "gd-lesson-sit-pretty", "gd-lesson-tug"),
            programme("gd-prog-games-2", "Circus 2 Course", "Tricks & Games",
                "gd-lesson-shame", "gd-lesson-nose", "gd-lesson-snoot"),
            // Audit traps: keyword bait, empty shell, orphan buckets.
            programme("wz-plan-welcome", "Welcome to Woofz", "Personal plan",
                "wz-lesson-welcome-1", "wz-lesson-welcome-2"),
            programme("wz-plan-sit", "Sit", "Personal plan"),
            programme("wz-prog-orphan-training", "More Training Lessons", "Programmes",
                "wz-lesson-orphan-1"),
            programme("wz-prog-orphan-plan", "Personal Plan Lessons", "Personal plan",
                "wz-lesson-orphan-2")
        ),
        lessons = listOf(
            lesson("gd-lesson-good-dog", "gd-prog-essential", "Good Dog"),
            lesson("gd-lesson-emotions", "gd-prog-essential", "Emotions"),
            lesson("gd-lesson-trust", "gd-prog-essential", "Trust"),
            lesson("gd-lesson-targeting", "gd-prog-essential", "Targeting"),
            lesson("gd-lesson-name", "gd-prog-basic", "Dog’s Name"),
            lesson("gd-lesson-sit", "gd-prog-basic", "Sit"),
            lesson("gd-lesson-down", "gd-prog-basic", "Down (Part 1)"),
            lesson("gd-lesson-stay", "gd-prog-basic", "Stay"),
            lesson("gd-lesson-no", "gd-prog-basic", "No"),
            lesson("gd-lesson-paw", "gd-prog-basic", "Paw"),
            lesson("gd-lesson-feeding", "gd-prog-puppy", "Feeding"),
            lesson("gd-lesson-toilet", "gd-prog-puppy", "Toilet"),
            lesson("gd-lesson-collar", "gd-prog-puppy", "Collar"),
            lesson("gd-lesson-come-leash", "gd-prog-puppy", "Come on Leash"),
            lesson("gd-lesson-come", "gd-prog-behavior", "Come"),
            lesson("gd-lesson-heel", "gd-prog-behavior", "Heel"),
            lesson("gd-lesson-sit-stay", "gd-prog-behavior", "Sit & Stay"),
            lesson("gd-lesson-dont-jump", "gd-prog-behavior", "Don't jump"),
            lesson("gd-lesson-self-control", "gd-prog-behavior", "Self-control"),
            lesson("gd-lesson-stop-barking", "gd-prog-behavior", "Stop barking"),
            lesson("gd-lesson-down-2", "gd-prog-behavior", "Down (Part 2)"),
            lesson("gd-lesson-dont-bite", "gd-prog-behavior-2", "Don’t Bite"),
            lesson("gd-lesson-stop-chewing", "gd-prog-behavior-2", "Stop Chewing"),
            lesson("gd-lesson-meeting", "gd-prog-behavior-2", "Dog Meeting"),
            lesson("gd-lesson-leave-it", "gd-prog-behavior-2", "Leave it"),
            lesson("gd-lesson-muzzle", "gd-prog-behavior-2", "Muzzle"),
            lesson("gd-lesson-alone", "gd-prog-socialization", "Learning to be alone"),
            lesson("gd-lesson-grooming", "gd-prog-socialization", "Grooming training"),
            lesson("gd-lesson-pulling", "gd-prog-socialization", "Stop Leash Pulling"),
            lesson("gd-lesson-road", "gd-prog-safety", "Road crossing"),
            lesson("gd-lesson-off-leash", "gd-prog-safety", "Walk without a leash"),
            lesson("gd-lesson-fetch", "gd-prog-games", "Fetch"),
            lesson("gd-lesson-take-drop", "gd-prog-games", "Take It & Drop It"),
            lesson("gd-lesson-bring", "gd-prog-games", "Bring it"),
            lesson("gd-lesson-jump", "gd-prog-games", "Jump"),
            lesson("gd-lesson-sit-pretty", "gd-prog-games", "Sit Pretty"),
            lesson("gd-lesson-tug", "gd-prog-games", "Tug"),
            lesson("gd-lesson-shame", "gd-prog-games-2", "Shame"),
            lesson("gd-lesson-nose", "gd-prog-games-2", "Hold on nose"),
            lesson("gd-lesson-snoot", "gd-prog-games-2", "Snoot"),
            lesson("wz-lesson-welcome-1", "wz-plan-welcome", "Welcome Intro"),
            lesson("wz-lesson-welcome-2", "wz-plan-welcome", "Getting Started"),
            lesson("wz-lesson-orphan-1", "wz-prog-orphan-training", "Recall Regression"),
            lesson("wz-lesson-orphan-2", "wz-prog-orphan-plan", "How to Fix Jumping?")
        ),
        solvers = listOf(
            Solver(id = "wz-solver-doorbell", title = "Doorbell Barking Solution",
                protocol = listOf(ProtocolDay(1, "The Doorbell Drama", "Reward quiet."))),
            Solver(id = "wz-solver-pulling-home", title = "No More Pulling: Start at Home",
                protocol = listOf(ProtocolDay(1, "Gear Up for Success", "Harness on."))),
            Solver(id = "wz-solver-pulling-out", title = "No More Pulling: Take it Outdoors",
                protocol = listOf(ProtocolDay(1, "Calm at the Front Door", "Wait."))),
            Solver(id = "wz-solver-nips", title = "No More Puppy Nips",
                protocol = listOf(ProtocolDay(1, "Nipping Explained", "Redirect."))),
            Solver(id = "wz-solver-chewing", title = "Keep Chewing\nUnder Control",
                protocol = listOf(ProtocolDay(1, "Five Reasons Behind Chewing", "Manage."))),
            Solver(id = "wz-solver-toilet", title = "Accident-Free Puppy",
                protocol = listOf(ProtocolDay(1, "Deal with Accidents", "Clean quietly."))),
            Solver(id = "wz-solver-separation", title = "Separation Anxiety Starter Kit",
                protocol = listOf(ProtocolDay(1, "Spot Anxiety Signs", "Observe."))),
            Solver(id = "solver-biting", title = "Stop Biting & Mouthing",
                protocol = listOf(ProtocolDay(1, "Teeth on toys", "Redirect."))),
            Solver(id = "solver-toilet", title = "Toilet Training, Sorted",
                protocol = listOf(ProtocolDay(1, "Routine first", "Out often."))),
            Solver(id = "solver-jumping", title = "Stop Jumping Up",
                protocol = listOf(ProtocolDay(1, "Four on the floor", "Reward calm.")))
        ),
        commands = listOf(
            CommandItem(id = "wz-cmd-name", name = "Name"),
            CommandItem(id = "wz-cmd-sit", name = "Sit"),
            CommandItem(id = "wz-cmd-down", name = "Down"),
            CommandItem(id = "wz-cmd-stay", name = "Stay"),
            CommandItem(id = "wz-cmd-come", name = "Come"),
            CommandItem(id = "wz-cmd-leave", name = "Leave it"),
            CommandItem(id = "wz-cmd-drop", name = "Drop it"),
            CommandItem(id = "wz-cmd-off", name = "Off"),
            CommandItem(id = "wz-cmd-place", name = "Place"),
            CommandItem(id = "wz-cmd-high-five", name = "High Five"),
            CommandItem(id = "wz-cmd-spin", name = "Spin"),
            CommandItem(id = "wz-cmd-fetch", name = "Fetch"),
            CommandItem(id = "wz-cmd-greet", name = "Sit to Greet Practice"),
            CommandItem(id = "wz-cmd-potty", name = "Pick a potty spot")
        ),
        breeds = listOf(
            Breed(id = "wz-breed-golden", name = "Golden Retriever", size = "Medium",
                energy = 5, trainability = 5, barking = 3, programmeId = "gd-prog-games"),
            Breed(id = "wz-breed-frenchie", name = "French Bulldog", size = "Small",
                energy = 3, trainability = 4, barking = 3, programmeId = "gd-prog-basic")
        )
    )

    private fun plan(
        ageGroup: String,
        goals: List<String> = emptyList(),
        issues: List<String> = emptyList(),
        minutes: Int = 10,
        breed: String = "",
        size: String = "",
        experience: String = ""
    ) = PlanV2.recommendPlan(
        QuizAnswers(
            dogName = "Milo", breed = breed, ageGroup = ageGroup, size = size,
            goals = goals, issues = issues, minutesPerDay = minutes, experience = experience
        ), pack
    )

    @Test
    fun puppyBasicsAndToiletStartOnPuppyCourse() {
        // P0: Puppy is the parallel target track, Essential queued first
        // alongside it — never silently dropped (review-01 F1).
        val basics = plan("Puppy", goals = listOf("Puppy basics"), breed = "Golden Retriever")
        assertEquals("gd-prog-puppy", basics.programmeId)
        assertEquals("gd-prog-basic", basics.nextProgrammeId)
        assertEquals(listOf("gd-prog-essential"), basics.foundationProgrammeIds)
        assertEquals(
            listOf("gd-prog-essential", "gd-prog-puppy", "gd-prog-basic"),
            basics.queuedProgrammeIds.take(3))
        assertEquals("Good Dog", basics.weekPlan[0].focus)
        assertTrue(basics.reasons.any { it.contains("puppy (under 6 months)") })
        assertTrue(basics.reasons.any { it.contains("Golden Retriever") })
        assertTrue(basics.reasons.any { it.contains("Foundations first, not skipped") })

        val toilet = plan("Puppy", issues = listOf("Toilet"))
        assertEquals("gd-prog-puppy", toilet.programmeId)
        assertEquals(listOf("wz-solver-toilet"), toilet.solverIds)
        assertEquals("Good Dog", toilet.weekPlan[0].focus)
        assertTrue(toilet.weekPlan[0].solverId.isNotBlank())
    }

    @Test
    fun puppyTricksAndBehaviourStartOnEssentialWithSolversAttached() {
        // Age gates tricks: foundations first, Circus later in the path.
        val tricks = plan("Puppy", goals = listOf("Tricks"))
        assertEquals("gd-prog-essential", tricks.programmeId)
        assertTrue(tricks.reasons.any { it.contains("tricks are in the path") })

        val barking = plan("Puppy", issues = listOf("Barking", "Biting"))
        assertEquals("gd-prog-essential", barking.programmeId)
        assertEquals(listOf("wz-solver-doorbell", "wz-solver-nips"), barking.solverIds)
        assertTrue(barking.reasons.any { it.contains("you picked barking") })
    }

    @Test
    fun adultBasicsStartOnBasicEvenWithBehaviourIssueCarriedBySolver() {
        val rec = plan("Adult", goals = listOf("Good manners"), issues = listOf("Pulling"))
        assertEquals("gd-prog-basic", rec.programmeId)
        assertEquals("gd-prog-behavior", rec.nextProgrammeId)
        assertEquals(listOf("wz-solver-pulling-home"), rec.solverIds)
        // Heel prerequisite queued before Stop Leash Pulling (P0).
        assertEquals(listOf("gd-lesson-heel", "gd-lesson-pulling"), rec.supportLessonIds)
        assertTrue(rec.reasons.any { it.contains("Heel is queued as the prerequisite") })
    }

    @Test
    fun behaviourIssuesStartOnBehaviorCourses() {
        assertEquals("gd-prog-behavior",
            plan("Adult", goals = listOf("Less barking")).programmeId)
        assertEquals("gd-prog-behavior",
            plan("Young", issues = listOf("Jumping")).programmeId)
        assertEquals("gd-prog-behavior-2",
            plan("Adult", issues = listOf("Biting")).programmeId)
        assertEquals("gd-prog-behavior-2",
            plan("Adult", issues = listOf("Chewing")).programmeId)
    }

    @Test
    fun tricksOnlyStartOnCircusWhenBasicsAbsent() {
        // P0: Circus is the target, never served before Essential + Basic.
        val tricks = plan("Adult", goals = listOf("Tricks"))
        assertEquals("gd-prog-games", tricks.programmeId)
        assertEquals(
            listOf("gd-prog-essential", "gd-prog-basic", "gd-prog-games", "gd-prog-games-2"),
            tricks.queuedProgrammeIds.take(4))
        assertEquals("Good Dog", tricks.weekPlan[0].focus)
        val experienced = plan("Adult", goals = listOf("Tricks"), experience = "Experienced")
        assertEquals("gd-prog-games-2", experienced.programmeId)
        assertEquals(
            listOf("gd-prog-essential", "gd-prog-basic", "gd-prog-games", "gd-prog-games-2"),
            experienced.queuedProgrammeIds.take(4))
        // Basics outrank tricks; tricks wait their turn in the path.
        assertEquals("gd-prog-basic",
            plan("Adult", goals = listOf("Tricks", "Puppy basics")).programmeId)
        val seniorTricks = plan("Senior", goals = listOf("Tricks"))
        assertEquals("gd-prog-games", seniorTricks.programmeId)
        assertEquals(listOf("gd-prog-essential", "gd-prog-basic"),
            seniorTricks.foundationProgrammeIds)
        assertEquals("gd-prog-essential", plan("Senior").programmeId)
    }

    @Test
    fun recallNeverPicksWelcome() {
        val rec = plan("Adult", goals = listOf("Recall"))
        assertEquals("gd-prog-behavior", rec.programmeId)
        assertFalse(rec.programmeId.contains("welcome"))
        // Foundations queued before Behavior/Come (P0).
        assertEquals("Good Dog", rec.weekPlan[0].focus)
        assertEquals(
            listOf("gd-prog-essential", "gd-prog-basic", "gd-prog-behavior"),
            rec.queuedProgrammeIds.take(3))
        assertTrue("wz-cmd-come" in rec.commandIds)

        // The v1 fallback has the same whole-token guard.
        val fallback = Logic.chooseProgramme("Adult", listOf("Recall"), emptyList(), pack)
        assertFalse(fallback.contains("welcome"))
    }

    @Test
    fun pullingAndSeparationStartOnSocializationWithSolvers() {
        val pulling = plan("Adult", goals = listOf("Calm walks"), issues = listOf("Pulling"))
        assertEquals("gd-prog-socialization", pulling.programmeId)
        assertEquals(listOf("wz-solver-pulling-home"), pulling.solverIds)

        val separation = plan("Adult", issues = listOf("Separation"))
        assertEquals("gd-prog-socialization", separation.programmeId)
        assertEquals(listOf("wz-solver-separation"), separation.solverIds)
    }

    @Test
    fun jumpingAttachesSupportLessonNotInventedSolver() {
        // Jumping now has a real solver (solver-jumping, built from the
        // Don't jump lesson); basics-first plan carries both.
        val rec = plan("Adult", goals = listOf("Good manners"), issues = listOf("Jumping"))
        assertEquals("gd-prog-basic", rec.programmeId)
        assertEquals(listOf("solver-jumping"), rec.solverIds)
        assertEquals(listOf("gd-lesson-dont-jump"), rec.supportLessonIds)
        // Week one serves queued foundations; jumping help runs alongside
        // as the solver from day one (P0 urgent door).
        assertEquals("Good Dog", rec.weekPlan[0].focus)
        assertTrue(rec.weekPlan.any { it.solverId == "solver-jumping" })
        assertTrue(rec.reasons.any { it.contains("you picked jumping") })
    }

    @Test
    fun adultBitingAndToiletDoNotGetPuppySolvers() {
        val biting = plan("Adult", issues = listOf("Biting"))
        assertFalse("wz-solver-nips" in biting.solverIds)
        assertEquals(listOf("solver-biting"), biting.solverIds)
        // Don't Bite is inside Behavior 2, so no duplicate support lesson.
        // P0: Essential/Basic queued before Behavior 2; biting solver
        // starts tonight alongside foundations.
        assertTrue(biting.supportLessonIds.isEmpty())
        assertEquals(
            listOf("gd-prog-essential", "gd-prog-basic", "gd-prog-behavior-2",
                "gd-prog-behavior"),
            biting.queuedProgrammeIds.take(4))
        assertEquals("Good Dog", biting.weekPlan[0].focus)
        assertTrue(biting.weekPlan.any { it.solverId == "solver-biting" })
        assertTrue(biting.reasons.any { it.contains("Foundations first, not skipped") })
        assertTrue(biting.reasons.any { it.contains("starts tonight") })

        val toilet = plan("Adult", goals = listOf("Good manners"), issues = listOf("Toilet"))
        assertFalse("wz-solver-toilet" in toilet.solverIds)
        assertEquals(listOf("solver-toilet"), toilet.solverIds)
        assertEquals(listOf("gd-lesson-toilet"), toilet.supportLessonIds)
    }

    @Test
    fun emptyAndBucketProgrammesAreNeverRecommended() {
        val profiles = listOf(
            plan("Puppy", goals = listOf("Puppy basics")),
            plan("Puppy", goals = listOf("Tricks"), issues = listOf("Jumping")),
            plan("Young", goals = listOf("Recall"), issues = listOf("Pulling")),
            plan("Adult", goals = listOf("Tricks")),
            plan("Adult", issues = listOf("Barking", "Chewing", "Toilet")),
            plan("Senior"),
            plan("Adult")
        )
        val banned = setOf(
            "wz-plan-sit", "wz-prog-orphan-training", "wz-prog-orphan-plan", "wz-plan-welcome")
        profiles.forEach { rec ->
            assertFalse("${rec.programmeId} must be quarantined", rec.programmeId in banned)
            assertTrue(rec.programmeScores.keys.none { it in banned })
        }
    }

    @Test
    fun everyRecommendedIdExistsInPack() {
        val rec = plan(
            "Young", goals = listOf("Calm walks", "Recall"),
            issues = listOf("Pulling", "Barking", "Jumping"), minutes = 20)
        assertTrue(pack.programme(rec.programmeId) != null)
        assertTrue(pack.programme(rec.nextProgrammeId) != null)
        rec.solverIds.forEach { assertTrue("solver $it", pack.solver(it) != null) }
        rec.supportLessonIds.forEach { assertTrue("lesson $it", pack.lesson(it) != null) }
        rec.commandIds.forEach { id ->
            assertTrue("command $id", pack.commands.any { it.id == id })
        }
        rec.weekPlan.forEach { day ->
            if (day.lessonId.isNotBlank()) assertTrue(pack.lesson(day.lessonId) != null)
            if (day.solverId.isNotBlank()) assertTrue(pack.solver(day.solverId) != null)
        }
    }

    @Test
    fun weekViewIsSevenRealDaysAndMinutesChangeItsShape() {
        val short = plan("Puppy", goals = listOf("Puppy basics"),
            issues = listOf("Toilet"), minutes = 5)
        assertEquals(7, short.weekPlan.size)
        // Week one serves the queue: Essential foundations, then the
        // parallel Puppy track lessons.
        assertEquals(
            listOf("Good Dog", "Emotions", "Trust", "Targeting"),
            short.weekPlan.take(4).map { it.focus })
        assertEquals(
            listOf("Feeding", "Toilet", "Collar"),
            short.weekPlan.drop(4).map { it.focus })
        assertTrue(short.weekPlan.all { it.focus.isNotBlank() })
        // 5-minute budget: solver practice on alternate days only.
        assertTrue(short.weekPlan[1].solverId.isBlank())
        assertTrue(short.weekPlan[0].solverId.isNotBlank())
        assertEquals(5, short.dailyMinutes)

        val keen = plan("Puppy", goals = listOf("Puppy basics"),
            issues = listOf("Toilet"), minutes = 20)
        assertEquals(20, keen.dailyMinutes)
        assertTrue(keen.weekPlan.take(4).all { it.solverId.isNotBlank() })
        assertTrue(keen.reasons.any { it.contains("20 minutes") })
    }

    @Test
    fun sizeAndBreedVisiblyShapeReasons() {
        val large = plan("Adult", goals = listOf("Good manners"),
            issues = listOf("Jumping"), size = "Large", breed = "Golden Retriever")
        assertTrue(large.reasons.any { it.contains("will be large") })
        assertTrue(large.reasons.any { it.contains("energy 5/5") })
        // Breed heuristic (Golden -> Circus) never hijacks a basics plan.
        assertEquals("gd-prog-basic", large.programmeId)
    }

    @Test
    fun planForDogRespectsStoredProgrammeAndSolverPersistenceShape() {
        val dog = DogProfile(
            id = "d1", name = "Milo", breed = "Golden Retriever", ageGroup = "Puppy",
            size = "Large", goals = listOf("Puppy basics"), issues = listOf("Toilet"),
            minutesPerDay = 10, programmeId = "gd-prog-essential")
        val rec = PlanV2.planForDog(dog, pack)
        assertEquals("gd-prog-essential", rec.programmeId)
        assertEquals("Good Dog", rec.weekPlan[0].focus)

        val fresh = plan("Puppy", goals = listOf("Puppy basics"), issues = listOf("Toilet"))
        assertEquals(mapOf("wz-solver-toilet" to emptySet<Int>()), PlanV2.initialSolverDays(fresh))
    }

    @Test
    fun breedSuggestionsAreCappedSearchableAndPopularFirst() {
        val many = (1..200).map { Breed(id = "b$it", name = "Breed $it") } + pack.breeds
        val blank = PlanV2.breedSuggestions(many, "", limit = 24)
        assertEquals(24, blank.size)
        assertEquals("Golden Retriever", blank.first())

        val search = PlanV2.breedSuggestions(many, "golden", limit = 24)
        assertEquals(listOf("Golden Retriever"), search)
        assertTrue(PlanV2.breedSuggestions(many, "no such breed").isEmpty())
    }

    @Test
    fun displayTitleCollapsesConverterDuplication() {
        assertEquals("Puppy Course", PlanV2.displayTitle("Puppy Course Course"))
        assertEquals("Basic Course", PlanV2.displayTitle("Basic Course"))
    }
}
