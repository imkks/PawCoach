package com.krish.pawcoach

import com.krish.pawcoach.data.Article
import com.krish.pawcoach.data.ContentPack
import com.krish.pawcoach.data.DiaryEntry
import com.krish.pawcoach.data.DogProfile
import com.krish.pawcoach.data.DogProgress
import com.krish.pawcoach.data.ExamQ
import com.krish.pawcoach.data.Lesson
import com.krish.pawcoach.data.Logic
import com.krish.pawcoach.data.Programme
import com.krish.pawcoach.data.ProtocolDay
import com.krish.pawcoach.data.Reminder
import com.krish.pawcoach.data.ReminderSeed
import com.krish.pawcoach.data.Solver
import com.krish.pawcoach.data.UserState
import com.krish.pawcoach.data.WalkRecord
import com.krish.pawcoach.data.WeightEntry
import com.krish.pawcoach.data.WellnessEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {

    // Fixture mirroring the seed pack's ids/order (unit tests cannot read assets).
    private val content = ContentPack(
        programmes = listOf(
            Programme(id = "puppy-foundations", title = "Puppy Foundations", category = "Foundations",
                lessonIds = listOf("name-game", "sit-and-settle", "handling-with-calm")),
            Programme(id = "calm-walks", title = "Calm Walks", category = "Walks",
                lessonIds = listOf("loose-lead-basics", "check-in-game", "passing-distractions")),
            Programme(id = "recall-reliability", title = "Recall Reliability", category = "Recall",
                premium = true,
                lessonIds = listOf("recall-foundations", "whistle-conditioning", "recall-past-distractions")),
            Programme(id = "tricks-and-bonding", title = "Tricks and Bonding", category = "Tricks",
                premium = true,
                lessonIds = listOf("paw-and-high-five", "spin-both-ways", "chin-rest"))
        ),
        lessons = listOf(
            Lesson(id = "name-game", programmeId = "puppy-foundations", day = 1, minutes = 5, points = 20),
            Lesson(id = "sit-and-settle", programmeId = "puppy-foundations", day = 3, minutes = 6, points = 25),
            Lesson(id = "handling-with-calm", programmeId = "puppy-foundations", day = 6, minutes = 5, points = 25),
            Lesson(id = "loose-lead-basics", programmeId = "calm-walks", day = 1, minutes = 7, points = 30),
            Lesson(id = "check-in-game", programmeId = "calm-walks", day = 4, minutes = 8, points = 30),
            Lesson(id = "passing-distractions", programmeId = "calm-walks", day = 9, minutes = 10, points = 40),
            Lesson(id = "recall-foundations", programmeId = "recall-reliability", day = 1, minutes = 6, points = 30),
            Lesson(id = "whistle-conditioning", programmeId = "recall-reliability", day = 5, minutes = 5, points = 35),
            Lesson(id = "recall-past-distractions", programmeId = "recall-reliability", day = 11, minutes = 10, points = 45),
            Lesson(id = "paw-and-high-five", programmeId = "tricks-and-bonding", day = 1, minutes = 5, points = 20),
            Lesson(id = "spin-both-ways", programmeId = "tricks-and-bonding", day = 4, minutes = 5, points = 25),
            Lesson(id = "chin-rest", programmeId = "tricks-and-bonding", day = 8, minutes = 6, points = 30)
        ),
        solvers = listOf(
            Solver(id = "pulling-on-lead", title = "Pulling on Lead",
                protocol = listOf(ProtocolDay(1, "a", "b"), ProtocolDay(2, "c", "d")))
        ),
        articles = listOf(Article(id = "reading-dog-body-language", title = "Body Language")),
        examQuestions = (1..10).map { ExamQ(q = "q$it", options = listOf("a", "b", "c"), answerIndex = 1) },
        insights = listOf("Milo checks in on morning walks.", "Short sessions suit Milo best."),
        remindersSeed = listOf(
            ReminderSeed(title = "Booster vaccination check", type = "vet", dueInDays = 14),
            ReminderSeed(title = "Brush Milo's coat + check ears", type = "grooming", dueInDays = 2),
            ReminderSeed(title = "Practise recall in the garden", type = "training", dueInDays = 1)
        )
    )

    private val today = 20_000L

    // ---------------------------------------------------------- chooseProgramme

    @Test
    fun puppyAlwaysStartsOnFoundations() {
        assertEquals("puppy-foundations",
            Logic.chooseProgramme("Puppy <6mo", listOf("Tricks"), listOf("Barking"), content))
        assertEquals("puppy-foundations",
            Logic.chooseProgramme("Puppy (5 months)", listOf("Recall"), emptyList(), content))
    }

    @Test
    fun goalsMapToProgrammes() {
        assertEquals("calm-walks",
            Logic.chooseProgramme("Adult", listOf("Calm walks"), emptyList(), content))
        assertEquals("recall-reliability",
            Logic.chooseProgramme("Adult", listOf("Recall"), emptyList(), content))
        assertEquals("tricks-and-bonding",
            Logic.chooseProgramme("Adult", listOf("Tricks"), listOf("None"), content))
        assertEquals("puppy-foundations",
            Logic.chooseProgramme("Young 6-18mo", listOf("Puppy basics"), emptyList(), content))
        assertEquals("calm-walks",
            Logic.chooseProgramme("Adult", listOf("Less barking"), emptyList(), content))
    }

    @Test
    fun firstListedGoalWinsTies() {
        assertEquals("recall-reliability",
            Logic.chooseProgramme("Adult", listOf("Recall", "Calm walks"), emptyList(), content))
        assertEquals("calm-walks",
            Logic.chooseProgramme("Adult", listOf("Calm walks", "Recall"), emptyList(), content))
    }

    @Test
    fun issuesSteerThePlan() {
        assertEquals("calm-walks",
            Logic.chooseProgramme("Adult", emptyList(), listOf("Pulling"), content))
        assertEquals("puppy-foundations",
            Logic.chooseProgramme("Young 6-18mo", emptyList(), listOf("Toilet"), content))
        assertEquals("calm-walks",
            Logic.chooseProgramme("Adult", listOf("Good manners"), listOf("Jumping"), content))
    }

    @Test
    fun noSignalDefaultsByAge() {
        assertEquals("puppy-foundations",
            Logic.chooseProgramme("Young 6-18mo", emptyList(), emptyList(), content))
        assertEquals("calm-walks",
            Logic.chooseProgramme("Adult", emptyList(), emptyList(), content))
    }

    @Test
    fun missingProgrammeFallsBack() {
        val withoutRecall = content.copy(
            programmes = content.programmes.filter { it.id != "recall-reliability" })
        // Themed match by category/title, else first non-premium programme.
        assertEquals("puppy-foundations",
            Logic.chooseProgramme("Adult", listOf("Recall"), emptyList(), withoutRecall))
        val renamed = ContentPack(programmes = listOf(
            Programme(id = "come-when-called", title = "Come When Called", category = "Recall")))
        assertEquals("come-when-called",
            Logic.chooseProgramme("Adult", listOf("Recall"), emptyList(), renamed))
        // Empty pack: canonical id survives until real content loads.
        assertEquals("recall-reliability",
            Logic.chooseProgramme("Adult", listOf("Recall"), emptyList(), ContentPack()))
    }

    // ---------------------------------------------------------- daily goal / next lesson

    @Test
    fun dailyGoalMinutesRules() {
        assertEquals(20, Logic.dailyGoalMinutes(DogProfile(minutesPerDay = 20)))
        assertEquals(60, Logic.dailyGoalMinutes(DogProfile(minutesPerDay = 500)))
        assertEquals(5, Logic.dailyGoalMinutes(DogProfile(minutesPerDay = 2)))
        assertEquals(10, Logic.dailyGoalMinutes(DogProfile(ageGroup = "Puppy", minutesPerDay = 0)))
        assertEquals(15, Logic.dailyGoalMinutes(DogProfile(ageGroup = "Adult", minutesPerDay = 0)))
    }

    @Test
    fun nextLessonFollowsProgrammeOrder() {
        val dog = DogProfile(id = "d1", programmeId = "puppy-foundations")
        assertEquals("name-game", Logic.nextLesson(content, dog, DogProgress())?.id)
        assertEquals("sit-and-settle", Logic.nextLesson(content, dog,
            DogProgress(completedLessons = setOf("name-game")))?.id)
        // Out-of-order completion still returns the earliest incomplete lesson.
        assertEquals("name-game", Logic.nextLesson(content, dog,
            DogProgress(completedLessons = setOf("handling-with-calm")))?.id)
        assertNull(Logic.nextLesson(content, dog, DogProgress(
            completedLessons = setOf("name-game", "sit-and-settle", "handling-with-calm"))))
    }

    @Test
    fun nextLessonWithoutProgrammeOffersFirstIncomplete() {
        val dog = DogProfile(id = "d1", programmeId = "")
        assertEquals("name-game", Logic.nextLesson(content, dog, DogProgress())?.id)
        assertEquals("sit-and-settle", Logic.nextLesson(content, dog,
            DogProgress(completedLessons = setOf("name-game")))?.id)
        assertNull(Logic.nextLesson(ContentPack(), dog, DogProgress()))
    }

    // ---------------------------------------------------------- streak

    @Test
    fun streakSameDayUnchangedAndMinutesKept() {
        val p = DogProgress(streak = 4, lastActiveEpochDay = today,
            todayEpochDay = today, todayMinutes = 6)
        val updated = Logic.updatedStreak(p, today)
        assertEquals(4, updated.streak)
        assertEquals(6, updated.todayMinutes)
        assertEquals(today, updated.lastActiveEpochDay)
    }

    @Test
    fun streakYesterdayIncrementsAndMinutesReset() {
        val p = DogProgress(streak = 4, lastActiveEpochDay = today - 1,
            todayEpochDay = today - 1, todayMinutes = 12)
        val updated = Logic.updatedStreak(p, today)
        assertEquals(5, updated.streak)
        assertEquals(0, updated.todayMinutes)
        assertEquals(today, updated.todayEpochDay)
    }

    @Test
    fun streakGapAndFirstEverResetToOne() {
        val gap = DogProgress(streak = 9, lastActiveEpochDay = today - 3,
            todayEpochDay = today - 3, todayMinutes = 20)
        assertEquals(1, Logic.updatedStreak(gap, today).streak)
        assertEquals(0, Logic.updatedStreak(gap, today).todayMinutes)
        assertEquals(1, Logic.updatedStreak(DogProgress(), today).streak)
    }

    // ---------------------------------------------------------- awardSession

    @Test
    fun awardFirstCompletion() {
        val lesson = content.lessons.first { it.id == "name-game" }
        val awarded = Logic.awardSession(DogProgress(), lesson, "Just right", today)
        assertEquals(20, awarded.points)
        assertEquals(5, awarded.todayMinutes)
        assertEquals(setOf("name-game"), awarded.completedLessons)
        assertEquals("Just right", awarded.feedback["name-game"])
        assertEquals(1, awarded.streak)
        assertTrue("first-lesson" in awarded.stamps)
    }

    @Test
    fun awardRepeatEarnsReviewPointsButFullMinutes() {
        val lesson = content.lessons.first { it.id == "name-game" }
        val once = Logic.awardSession(DogProgress(), lesson, "Just right", today)
        val twice = Logic.awardSession(once, lesson, "", today)
        assertEquals(20 + 4, twice.points) // 20% of 20
        assertEquals(10, twice.todayMinutes)
        assertEquals("Just right", twice.feedback["name-game"]) // blank keeps old feedback
        assertEquals(1, twice.streak) // same day, no double count
    }

    @Test
    fun awardNextDayExtendsStreakWithOrWithoutPreCall() {
        val lesson = content.lessons.first { it.id == "sit-and-settle" }
        val yesterday = DogProgress(streak = 3, lastActiveEpochDay = today - 1,
            todayEpochDay = today - 1, todayMinutes = 10,
            completedLessons = setOf("name-game"))
        val direct = Logic.awardSession(yesterday, lesson, "Too easy", today)
        val preCalled = Logic.awardSession(Logic.updatedStreak(yesterday, today), lesson, "Too easy", today)
        assertEquals(4, direct.streak)
        assertEquals(direct, preCalled)
        assertEquals(6, direct.todayMinutes) // reset, then this lesson only
        assertTrue("streak-3" in direct.stamps)
    }

    // ---------------------------------------------------------- exam / wellness / walk

    @Test
    fun examScoringAndPassMark() {
        val questions = content.examQuestions // all answerIndex = 1
        assertEquals(100, Logic.examScorePercent(List(10) { 1 }, questions))
        assertEquals(80, Logic.examScorePercent(List(8) { 1 } + listOf(0, 0), questions))
        assertTrue(Logic.examPassed(80))
        assertFalse(Logic.examPassed(79))
        assertEquals(70, Logic.examScorePercent(List(7) { 1 } + listOf(0, 0, 0), questions))
        // Missing answers are wrong, extra answers ignored, no questions -> 0.
        assertEquals(50, Logic.examScorePercent(List(5) { 1 }, questions))
        assertEquals(100, Logic.examScorePercent(List(15) { 1 }, questions))
        assertEquals(0, Logic.examScorePercent(listOf(1), emptyList()))
    }

    @Test
    fun wellnessScoring() {
        assertEquals(100, Logic.wellnessScore(listOf(3, 3, 3, 3, 3)))
        assertEquals(0, Logic.wellnessScore(listOf(0, 0, 0, 0, 0)))
        assertEquals(87, Logic.wellnessScore(listOf(3, 2, 3, 2, 3))) // 13/15
        assertEquals(0, Logic.wellnessScore(emptyList()))
        assertEquals(100, Logic.wellnessScore(listOf(9, 9))) // clamped to 3 each
    }

    @Test
    fun walkPointsFormulaAndCap() {
        assertEquals(0, Logic.walkPoints(0, 0))
        assertEquals(0, Logic.walkPoints(-100, -500))
        assertEquals(15, Logic.walkPoints(18 * 60, 1200)) // 9 + 6
        assertEquals(25, Logic.walkPoints(30 * 60, 2000)) // 15 + 10
        assertEquals(60, Logic.walkPoints(4 * 3600, 30_000)) // capped
    }

    // ---------------------------------------------------------- insight & stamps

    @Test
    fun insightRotatesAndUsesDogName() {
        val day0 = Logic.insightForDay(content, 20_000L, "Bella")
        val day1 = Logic.insightForDay(content, 20_001L, "Bella")
        assertEquals(day0, Logic.insightForDay(content, 20_002L, "Bella")) // 2 insights, wraps
        assertTrue(day0.contains("Bella") && !day0.contains("Milo"))
        assertTrue(day1.contains("Bella"))
        assertTrue(Logic.insightForDay(content, 20_000L, "Milo").contains("Milo"))
        assertTrue(Logic.insightForDay(ContentPack(), 1L, "Bella").contains("Bella"))
        assertTrue(Logic.insightForDay(ContentPack(), 1L, "").contains("your dog"))
    }

    @Test
    fun stampsDerivedFromProgressAndContent() {
        val p = DogProgress(
            points = 120, streak = 7,
            completedLessons = setOf("name-game", "sit-and-settle", "handling-with-calm"),
            solverDays = mapOf("pulling-on-lead" to setOf(1, 2)),
            examBest = 100, examPassed = true,
            stamps = setOf("streak-30") // stored stamps are never revoked
        )
        val stamps = Logic.stampsFor(p, content)
        assertTrue("first-lesson" in stamps)
        assertTrue("lessons-3" in stamps)
        assertFalse("lessons-5" in stamps)
        assertTrue("streak-7" in stamps)
        assertTrue("streak-30" in stamps)
        assertTrue("points-100" in stamps)
        assertTrue("programme-complete:puppy-foundations" in stamps)
        assertFalse("programme-complete:calm-walks" in stamps)
        assertTrue("solver-complete:pulling-on-lead" in stamps)
        assertTrue("exam-passed" in stamps)
        assertTrue("exam-perfect" in stamps)
    }

    // ---------------------------------------------------------- backup

    private fun sampleUser() = UserState(
        onboarded = true, demo = false, premium = true,
        darkMode = 2, notifications = false, language = "en",
        activeDogId = "dog-1",
        dogs = listOf(
            DogProfile(id = "dog-1", name = "Bella", breed = "Beagle", ageGroup = "Adult",
                size = "Medium", goals = listOf("Calm walks"), issues = listOf("Pulling"),
                minutesPerDay = 20, programmeId = "calm-walks"),
            DogProfile(id = "dog-2", name = "Rocky", breed = "Mixed", ageGroup = "Senior",
                size = "Large", minutesPerDay = 10, programmeId = "tricks-and-bonding")
        ),
        progress = mapOf(
            "dog-1" to DogProgress(
                points = 340, streak = 6, lastActiveEpochDay = today,
                todayEpochDay = today, todayMinutes = 14,
                completedLessons = setOf("loose-lead-basics", "check-in-game"),
                feedback = mapOf("loose-lead-basics" to "Just right"),
                favourites = setOf("sit", "reading-dog-body-language"),
                solverDays = mapOf("pulling-on-lead" to setOf(1, 2, 3)),
                examBest = 90, examPassed = true,
                stamps = setOf("first-lesson", "lessons-3", "streak-3"),
                clickerCount = 42
            ),
            "dog-2" to DogProgress()
        ),
        reminders = listOf(Reminder(id = "r1", dogId = "dog-1", title = "Vet check",
            type = "vet", dueEpochDay = today + 7, done = false)),
        diary = listOf(DiaryEntry(id = "d1", dogId = "dog-1", epochDay = today,
            title = "Good walk", note = "No pulling past the gate.")),
        weights = listOf(WeightEntry(id = "w1", dogId = "dog-1", epochDay = today, kg = 11.25)),
        wellness = listOf(WellnessEntry(id = "we1", dogId = "dog-1", epochDay = today,
            score = 87, answers = listOf(3, 2, 3, 2, 3))),
        walks = listOf(WalkRecord(id = "wa1", dogId = "dog-1", epochDay = today,
            seconds = 1800, distanceMeters = 2000, pee = 2, poo = 1,
            points = 25, simulated = false))
    )

    @Test
    fun backupRoundTripsSetsAndMaps() {
        val user = sampleUser()
        val decoded = Logic.decodeBackup(Logic.encodeBackup(user))
        assertNotNull(decoded)
        assertEquals(user, decoded)
        // Sets/maps specifically survive Gson with equal contents.
        assertEquals(setOf("loose-lead-basics", "check-in-game"),
            decoded!!.progress["dog-1"]?.completedLessons)
        assertEquals(mapOf("pulling-on-lead" to setOf(1, 2, 3)),
            decoded.progress["dog-1"]?.solverDays)
    }

    @Test
    fun backupRejectsForeignAndCorrupt() {
        assertNull(Logic.decodeBackup(""))
        assertNull(Logic.decodeBackup("not json"))
        assertNull(Logic.decodeBackup("{}"))
        assertNull(Logic.decodeBackup("""{"app":"other-app","version":1,"user":{}}"""))
        assertNull(Logic.decodeBackup("""{"app":"pawcoach","version":2,"user":{}}"""))
        assertNull(Logic.decodeBackup("""{"app":"pawcoach","version":"1","user":{}}"""))
        assertNull(Logic.decodeBackup("""{"app":"pawcoach","version":1}"""))
        assertNull(Logic.decodeBackup("""{"app":"pawcoach","version":1,"user":"nope"}"""))
        assertNull(Logic.decodeBackup("""{"app":"pawcoach","version":1,"user":{"dogs":"nope"}}"""))
        assertNull(Logic.decodeBackup("""[{"app":"pawcoach"}]"""))
    }

    @Test
    fun backupSanitisesMissingFields() {
        val decoded = Logic.decodeBackup(
            """{"app":"pawcoach","version":1,"user":{"onboarded":true,"darkMode":9,""" +
                """"dogs":[{"id":"dog-1","name":"Bella"}],"progress":{"dog-1":{"points":50}}}}"""
        )
        assertNotNull(decoded)
        assertEquals(2, decoded!!.darkMode) // clamped
        assertEquals("en", decoded.language)
        assertEquals("dog-1", decoded.activeDogId) // repaired to first dog
        assertEquals(emptyList<String>(), decoded.dogs[0].goals) // null -> empty, no crash
        assertEquals(50, decoded.progress["dog-1"]?.points)
        assertEquals(emptySet<String>(), decoded.progress["dog-1"]?.completedLessons)
    }

    // ---------------------------------------------------------- demo & seed reminders

    @Test
    fun seedRemindersAreDatedSortedAndGenericised() {
        val reminders = Logic.seedReminders(content, "dog-9", today)
        assertEquals(3, reminders.size)
        assertEquals(listOf(today + 1, today + 2, today + 14), reminders.map { it.dueEpochDay })
        assertTrue(reminders.all { it.dogId == "dog-9" && !it.done })
        assertTrue(reminders.any { it.title == "Brush your dog's coat + check ears" })
        assertEquals(reminders.map { it.id }.toSet().size, reminders.size) // unique ids
    }

    @Test
    fun demoStateIsMiloMidJourney() {
        val demo = Logic.demoState(content, today)
        assertTrue(demo.onboarded)
        assertTrue(demo.demo)
        assertFalse(demo.premium)
        val milo = demo.activeDog()
        assertNotNull(milo)
        assertEquals("Milo", milo!!.name)
        assertEquals("Golden Retriever", milo.breed)
        assertEquals("puppy-foundations", milo.programmeId)
        val progress = demo.activeProgress()
        assertEquals(4, progress.streak)
        assertEquals(today, progress.lastActiveEpochDay)
        assertEquals(setOf("name-game", "sit-and-settle"), progress.completedLessons)
        assertEquals("handling-with-calm", Logic.nextLesson(content, milo, progress)?.id)
        // Points = lessons 20+25 + solver 10 + walks (21 + 15).
        assertEquals(91, progress.points)
        assertEquals(3, demo.reminders.size)
        assertTrue(demo.reminders.any { it.title.contains("Milo's coat") })
        assertTrue(demo.walks.isNotEmpty() && demo.weights.isNotEmpty() && demo.wellness.isNotEmpty())
        // Demo state itself must survive a backup round-trip unchanged.
        assertEquals(demo, Logic.decodeBackup(Logic.encodeBackup(demo)))
    }
}
