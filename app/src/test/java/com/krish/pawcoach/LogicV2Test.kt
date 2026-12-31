package com.krish.pawcoach

import com.krish.pawcoach.data.AdaptiveV2
import com.krish.pawcoach.data.Article
import com.krish.pawcoach.data.Breed
import com.krish.pawcoach.data.BreedIdAnswers
import com.krish.pawcoach.data.CommandItem
import com.krish.pawcoach.data.ContentPack
import com.krish.pawcoach.data.DiaryEntry
import com.krish.pawcoach.data.DiaryEntryV2
import com.krish.pawcoach.data.DogProfile
import com.krish.pawcoach.data.DogProgress
import com.krish.pawcoach.data.ExamQ
import com.krish.pawcoach.data.FamilyShareSummary
import com.krish.pawcoach.data.InsightsV2
import com.krish.pawcoach.data.Lesson
import com.krish.pawcoach.data.PlanV2
import com.krish.pawcoach.data.Programme
import com.krish.pawcoach.data.ProtocolDay
import com.krish.pawcoach.data.QuizAnswers
import com.krish.pawcoach.data.Reminder
import com.krish.pawcoach.data.SearchFilters
import com.krish.pawcoach.data.SearchItemType
import com.krish.pawcoach.data.SearchV2
import com.krish.pawcoach.data.Solver
import com.krish.pawcoach.data.StreakFreezeState
import com.krish.pawcoach.data.StreakFreezeV2
import com.krish.pawcoach.data.TodayCardKind
import com.krish.pawcoach.data.TodayV2
import com.krish.pawcoach.data.TrendDirection
import com.krish.pawcoach.data.WeightEntry
import com.krish.pawcoach.data.WellnessEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicV2Test {

    private val pack = ContentPack(
        programmes = listOf(
            Programme(id = "puppy-foundations", title = "Puppy Foundations", category = "Foundations",
                level = "Beginner", days = 14, description = "Puppy basics: name, sit, settle and socialisation.",
                lessonIds = listOf("name-game", "sit-and-settle", "handling-with-calm"),
                outcomes = listOf("Settles on a mat", "Responds to name")),
            Programme(id = "calm-walks", title = "Calm Walks", category = "Walks",
                level = "Beginner", days = 21, description = "Loose lead walking, heel position and passing distractions calmly.",
                lessonIds = listOf("loose-lead-basics", "check-in-game", "passing-distractions"),
                outcomes = listOf("Loose lead", "Calm passing")),
            Programme(id = "recall-reliability", title = "Recall Reliability", category = "Recall",
                level = "Intermediate", days = 21, premium = true,
                description = "Come when called, whistle recall and recall past distractions.",
                lessonIds = listOf("recall-foundations", "whistle-conditioning"),
                outcomes = listOf("Reliable recall")),
            Programme(id = "tricks-and-bonding", title = "Tricks and Bonding", category = "Tricks",
                level = "Intermediate", days = 14, premium = true,
                description = "Fun tricks and bonding games for clever dogs.",
                lessonIds = listOf("paw-and-high-five", "spin-both-ways"),
                outcomes = listOf("Five tricks"))
        ),
        lessons = listOf(
            Lesson(id = "name-game", programmeId = "puppy-foundations", title = "Name Game", category = "Foundations", day = 1, minutes = 5),
            Lesson(id = "sit-and-settle", programmeId = "puppy-foundations", title = "Sit and Settle", category = "Foundations", day = 3, minutes = 6),
            Lesson(id = "handling-with-calm", programmeId = "puppy-foundations", title = "Handling with Calm", category = "Foundations", day = 6, minutes = 5),
            Lesson(id = "loose-lead-basics", programmeId = "calm-walks", title = "Loose Lead Basics", category = "Walks", day = 1, minutes = 7),
            Lesson(id = "check-in-game", programmeId = "calm-walks", title = "Check-In Game", category = "Walks", day = 4, minutes = 8),
            Lesson(id = "passing-distractions", programmeId = "calm-walks", title = "Passing Distractions", category = "Walks", day = 9, minutes = 10),
            Lesson(id = "recall-foundations", programmeId = "recall-reliability", title = "Recall Foundations", category = "Recall", day = 1, minutes = 6, premium = true),
            Lesson(id = "whistle-conditioning", programmeId = "recall-reliability", title = "Whistle Conditioning", category = "Recall", day = 5, minutes = 5, premium = true),
            Lesson(id = "paw-and-high-five", programmeId = "tricks-and-bonding", title = "Paw and High Five", category = "Tricks", day = 1, minutes = 5, premium = true),
            Lesson(id = "spin-both-ways", programmeId = "tricks-and-bonding", title = "Spin Both Ways", category = "Tricks", day = 4, minutes = 5, premium = true)
        ),
        commands = listOf(
            CommandItem(id = "sit", name = "Sit", level = "Beginner", how = "Lure up and back."),
            CommandItem(id = "down", name = "Down", level = "Beginner", how = "Lure to the floor."),
            CommandItem(id = "stay", name = "Stay", level = "Beginner", how = "Build duration slowly."),
            CommandItem(id = "come", name = "Come", level = "Beginner", how = "Recall cue: be worth coming to."),
            CommandItem(id = "leave-it", name = "Leave It", level = "Intermediate", premium = true, how = "Ignore the thing, earn better."),
            CommandItem(id = "heel", name = "Heel", level = "Intermediate", premium = true, how = "Walk at your side on a loose lead.")
        ),
        solvers = listOf(
            Solver(id = "barking", title = "Barking at the Door", protocol = listOf(ProtocolDay(1, "Quiet cue", "Reward quiet."))),
            Solver(id = "pulling-on-lead", title = "Pulling on Lead", protocol = listOf(
                ProtocolDay(1, "Stop and wait", "Be a tree."), ProtocolDay(2, "Reward position", "Treat at your leg."))),
            Solver(id = "separation-anxiety", title = "Separation Anxiety", premium = true,
                protocol = listOf(ProtocolDay(1, "Tiny absences", "Seconds, not minutes.")))
        ),
        articles = listOf(
            Article(id = "reading-dog-body-language", title = "Reading Dog Body Language", category = "Behaviour",
                takeaways = listOf("Loose wiggly is friendly.")),
            Article(id = "puppy-sleep-and-settling", title = "Puppy Sleep and Settling", category = "Puppy",
                takeaways = listOf("Puppies need 18 hours of sleep.")),
            Article(id = "enrichment-on-a-budget", title = "Enrichment on a Budget", category = "Enrichment",
                premium = true, takeaways = listOf("Cardboard is a toy."))
        ),
        breeds = listOf(
            Breed(id = "golden-retriever", name = "Golden Retriever", size = "Large", temperament = "Friendly, gentle, eager",
                energy = 4, trainability = 5, grooming = 4, barking = 2,
                care = "Brush the double coat twice a week.", programmeId = "puppy-foundations"),
            Breed(id = "border-collie", name = "Border Collie", size = "Medium", temperament = "Intense, clever, driven",
                energy = 5, trainability = 5, grooming = 3, barking = 3,
                care = "Needs a job every day.", programmeId = "tricks-and-bonding"),
            Breed(id = "french-bulldog", name = "French Bulldog", size = "Small", temperament = "Calm, clownish, affectionate",
                energy = 2, trainability = 3, grooming = 2, barking = 2,
                care = "Watch breathing in heat.", programmeId = "calm-walks"),
            Breed(id = "beagle", name = "Beagle", size = "Medium", temperament = "Merry, curious, vocal",
                energy = 4, trainability = 2, grooming = 2, barking = 5,
                care = "Follow the nose.", programmeId = "recall-reliability")
        ),
        examQuestions = (1..10).map { ExamQ(q = "q$it", options = listOf("a", "b"), answerIndex = 0) },
        insights = listOf("Milo checks in on morning walks.", "Short sessions suit Milo best.", "Reward calm, not just clever.")
    )

    private val today = 20_000L

    // ---------------------------------------------------------- PlanV2.recommendPlan

    @Test
    fun puppyQuizRecommendsFoundationsWithExplainableReasons() {
        val rec = PlanV2.recommendPlan(
            QuizAnswers(dogName = "Milo", breed = "Golden Retriever", ageWeeks = 20,
                size = "Large", goals = listOf("Puppy basics"), issues = listOf("Jumping"),
                minutesPerDay = 10, experience = "First dog"), pack)
        assertEquals("puppy-foundations", rec.programmeId)
        assertEquals(10, rec.dailyMinutes)
        assertTrue(rec.reasons.any { it.startsWith("Because you said") })
        assertTrue(rec.reasons.any { it.contains("Golden Retriever") })
        assertEquals(7, rec.weekPlan.size)
        assertEquals("name-game", rec.weekPlan[0].lessonId)
    }

    @Test
    fun pullingIssueRecommendsCalmWalksAndPullingSolver() {
        val rec = PlanV2.recommendPlan(
            QuizAnswers(dogName = "Rex", ageGroup = "Adult", goals = listOf("Calm walks"),
                issues = listOf("Pulling on lead"), minutesPerDay = 15), pack)
        assertEquals("calm-walks", rec.programmeId)
        assertEquals("pulling-on-lead", rec.solverIds.first())
        assertTrue(rec.reasons.any { it.contains("pulling", ignoreCase = true) })
        assertTrue(rec.commandIds.isNotEmpty())
    }

    @Test
    fun recallGoalBeatsFreeTieNudgeAndKnownSkillsAreExcluded() {
        val rec = PlanV2.recommendPlan(
            QuizAnswers(ageGroup = "Adult", goals = listOf("Recall"),
                issues = listOf("Ignoring me"), knownSkills = listOf("Sit", "Come")), pack)
        assertEquals("recall-reliability", rec.programmeId)
        assertFalse("sit" in rec.commandIds)
        assertFalse("come" in rec.commandIds)
    }

    @Test
    fun recommendIsDeterministicAndHandlesEmptyPack() {
        val answers = QuizAnswers(ageGroup = "Adult", goals = listOf("Tricks"))
        assertEquals(PlanV2.recommendPlan(answers, pack), PlanV2.recommendPlan(answers, pack))
        val empty = PlanV2.recommendPlan(answers, ContentPack())
        assertTrue(empty.programmeId.isNotBlank())
        assertTrue(empty.reasons.isNotEmpty())
        assertEquals(7, empty.weekPlan.size)
    }

    @Test
    fun esaAndShelterWeightCalmSettlePlan() {
        val rec = PlanV2.recommendPlan(
            QuizAnswers(ageGroup = "Adult", shelter = true, esa = true, minutesPerDay = 5), pack)
        assertTrue(rec.reasons.any { it.contains("emotional-support", ignoreCase = true) })
        assertTrue(rec.reasons.any { it.contains("recently adopted", ignoreCase = true) })
        assertEquals(5, rec.dailyMinutes)
    }

    @Test
    fun editPlanSwapAndAdjustMinutes() {
        val rec = PlanV2.recommendPlan(QuizAnswers(ageGroup = "Adult", goals = listOf("Calm walks")), pack)
        val swapped = PlanV2.swapProgramme(rec, "tricks-and-bonding", pack)
        assertEquals("tricks-and-bonding", swapped.programmeId)
        assertEquals("paw-and-high-five", swapped.weekPlan[0].lessonId)
        assertTrue(swapped.reasons.first().contains("switched", ignoreCase = true))
        val adjusted = PlanV2.adjustMinutes(swapped, 500)
        assertEquals(60, adjusted.dailyMinutes)
        assertEquals(30, adjusted.weekPlan[6].minutes)
        val dog = PlanV2.applyToDog(DogProfile(id = "d1", name = "Rex"), adjusted)
        assertEquals("tricks-and-bonding", dog.programmeId)
        assertEquals(60, dog.minutesPerDay)
    }

    // ---------------------------------------------------------- adaptive difficulty

    @Test
    fun adaptiveDifficultyStepsUpDownAndHolds() {
        assertEquals(1, AdaptiveV2.adaptiveDifficulty(listOf("Too easy", "Too easy", "Too easy")).levelDelta)
        assertEquals(-1, AdaptiveV2.adaptiveDifficulty(listOf("Too hard", "Too hard")).levelDelta)
        assertEquals(0, AdaptiveV2.adaptiveDifficulty(listOf("Just right", "Just right")).levelDelta)
        assertEquals(0, AdaptiveV2.adaptiveDifficulty(emptyList()).levelDelta)
        // Recent feedback outweighs old: hard, hard, then easy, easy, easy → not easier.
        assertTrue(AdaptiveV2.adaptiveDifficulty(
            listOf("Too hard", "Too hard", "Too easy", "Too easy", "Too easy")).levelDelta >= 0)
        val adjusted = AdaptiveV2.applyAdaptive(10, 10,
            AdaptiveV2.adaptiveDifficulty(listOf("Too hard", "Too hard")))
        assertTrue(adjusted.reps < 10 && adjusted.minutes < 10)
    }

    // ---------------------------------------------------------- streak freeze

    @Test
    fun streakFreezeEarnApplyAndLimits() {
        var state = StreakFreezeV2.updateEarnings(DogProgress(streak = 7), StreakFreezeState())
        assertEquals(1, state.available)
        state = StreakFreezeV2.updateEarnings(DogProgress(streak = 21), state)
        assertEquals(2, state.available) // capped at MAX_HELD

        val missedYesterday = DogProgress(streak = 9, lastActiveEpochDay = today - 2)
        assertTrue(StreakFreezeV2.freezeAvailable(missedYesterday, state, today))
        val result = StreakFreezeV2.applyStreakFreeze(missedYesterday, state, today)
        assertTrue(result.applied)
        assertEquals(today - 1, result.progress.lastActiveEpochDay)
        assertEquals(state.available - 1, result.state.available)

        // Two missed days: a freeze cannot resurrect it.
        val longGone = DogProgress(streak = 9, lastActiveEpochDay = today - 3)
        assertFalse(StreakFreezeV2.applyStreakFreeze(longGone, state, today).applied)
        // No freeze held: no-op.
        assertFalse(StreakFreezeV2.applyStreakFreeze(missedYesterday, StreakFreezeState(), today).applied)
        assertTrue(StreakFreezeV2.streakAtRisk(
            DogProgress(streak = 3, lastActiveEpochDay = today - 1), today))
    }

    // ---------------------------------------------------------- Today variance

    @Test
    fun todayCardsCoverAllKindsAndRotateInsightByDayOfYear() {
        val dog = DogProfile(id = "d1", name = "Milo", breed = "Golden Retriever",
            ageGroup = "Puppy (5 months)", issues = listOf("Pulling"), programmeId = "puppy-foundations")
        val progress = DogProgress(streak = 4, lastActiveEpochDay = today - 1,
            completedLessons = setOf("name-game"))
        val cards = TodayV2.buildTodayCards(today, dog, progress, pack)
        val kinds = cards.map { it.kind }.toSet()
        assertTrue(TodayCardKind.STREAK in kinds)
        assertTrue(TodayCardKind.INSIGHT in kinds)
        assertTrue(TodayCardKind.SOLVER_NUDGE in kinds)
        assertTrue(TodayCardKind.BREED_TIP in kinds)
        assertTrue(TodayCardKind.EXAM in kinds)
        assertTrue(TodayCardKind.WALK_GOAL in kinds)
        assertTrue(TodayCardKind.TOMORROW_HOOK in kinds)
        assertEquals("pulling-on-lead", cards.first { it.kind == TodayCardKind.SOLVER_NUDGE }.refId)
        // Insight is stable within a day and changes across days of the year.
        val insightToday = cards.first { it.kind == TodayCardKind.INSIGHT }.body
        assertEquals(insightToday,
            TodayV2.buildTodayCards(today, dog, progress, pack).first { it.kind == TodayCardKind.INSIGHT }.body)
        val insightsSeen = (0L..6L).map { offset ->
            TodayV2.buildTodayCards(today + offset, dog, progress, pack)
                .first { it.kind == TodayCardKind.INSIGHT }.body
        }.toSet()
        assertTrue(insightsSeen.size > 1)
        assertFalse(insightToday.contains("Milo checks") && dog.name != "Milo")
    }

    @Test
    fun walkGoalScalesWithBreedEnergyAndAge() {
        val collie = pack.breed("border-collie")
        val frenchie = pack.breed("french-bulldog")
        val adult = DogProfile(name = "A", ageGroup = "Adult")
        val puppy = DogProfile(name = "P", ageGroup = "Puppy")
        val senior = DogProfile(name = "S", ageGroup = "Senior")
        assertTrue(TodayV2.walkGoalMinutes(adult, collie) > TodayV2.walkGoalMinutes(adult, frenchie))
        assertTrue(TodayV2.walkGoalMinutes(puppy, collie) <= 25)
        assertTrue(TodayV2.walkGoalMinutes(senior, collie) < TodayV2.walkGoalMinutes(adult, collie))
    }

    // ---------------------------------------------------------- SearchV2

    @Test
    fun searchRanksTitleMatchesAndExpandsSynonyms() {
        val bark = SearchV2.searchCatalogue(pack, "bark")
        assertTrue(bark.isNotEmpty())
        assertEquals("barking", bark.first().id) // synonym bark → barking solver
        val recall = SearchV2.searchCatalogue(pack, "recall")
        assertEquals("recall-reliability", recall.first().id)
        assertTrue(recall.first().score > recall.last().score)
        // "potty" has no catalogue match in this fixture — no crash, empty is fine.
        assertNotNull(SearchV2.searchCatalogue(pack, "potty"))
    }

    @Test
    fun searchFiltersTypeCategoryLevelAndPremium() {
        val commandsOnly = SearchV2.searchCatalogue(pack, "",
            SearchFilters(types = setOf(SearchItemType.COMMAND)))
        assertTrue(commandsOnly.all { it.type == SearchItemType.COMMAND })
        assertEquals(6, commandsOnly.size)

        val free = SearchV2.searchCatalogue(pack, "recall", SearchFilters(freeOnly = true))
        assertTrue(free.none { it.premium })
        val premium = SearchV2.searchCatalogue(pack, "", SearchFilters(premiumOnly = true))
        assertTrue(premium.isNotEmpty() && premium.all { it.premium })

        val walks = SearchV2.searchCatalogue(pack, "",
            SearchFilters(categories = setOf("walks")))
        assertTrue(walks.isNotEmpty() && walks.all { it.category == "Walks" })

        val beginner = SearchV2.searchCatalogue(pack, "",
            SearchFilters(levels = setOf("Beginner")))
        assertTrue(beginner.isNotEmpty() && beginner.all { it.level == "Beginner" })
    }

    @Test
    fun breedAwareRecommendationsLeadWithOwnBreedAndExplain() {
        val dog = DogProfile(id = "d1", name = "Milo", breed = "Beagle",
            ageGroup = "Adult", issues = listOf("Barking"))
        val recs = SearchV2.breedAwareRecommendations(dog, pack)
        assertTrue(recs.isNotEmpty())
        assertEquals("beagle", recs.first().result.id)
        assertTrue(recs.all { it.reason.isNotBlank() })
        assertTrue(recs.any { it.result.id == "barking" })
        assertEquals(recs.map { it.result.id }.distinct().size, recs.size)
    }

    @Test
    fun collectionsResolveAndFavouritesHelpers() {
        assertTrue(SearchV2.collections().size >= 6)
        val sos = SearchV2.collection("behaviour-sos")
        assertNotNull(sos)
        val resolved = SearchV2.resolveCollection(pack, sos!!)
        assertTrue(resolved.isNotEmpty())
        assertTrue(resolved.all { it.type == SearchItemType.SOLVER })

        var favourites = SearchV2.toggleFavourite(emptySet(), "sit")
        assertTrue(SearchV2.isFavourite(favourites, "sit"))
        favourites = SearchV2.toggleFavourite(favourites, "sit")
        assertFalse(SearchV2.isFavourite(favourites, "sit"))

        val withUnknown = setOf("sit", "no-such-id", "barking")
        assertEquals(setOf("sit", "barking"), SearchV2.pruneFavourites(pack, withUnknown))
        assertEquals(2, SearchV2.favouriteResults(pack, withUnknown).size)

        // Unlock-all: favourites are uncapped for everyone.
        val atCap = (1..SearchV2.FREE_FAVOURITE_CAP).map { "fav-$it" }.toSet()
        assertTrue(SearchV2.canAddFavourite(atCap, "one-more", premium = false))
        assertTrue(SearchV2.canAddFavourite(atCap, "one-more", premium = true))
    }

    // ---------------------------------------------------------- InsightsV2 diary

    @Test
    fun diaryInsightsFindTagTimeAndTriggerPatterns() {
        val entries = listOf(
            DiaryEntryV2(id = "1", epochDay = today - 6, hourOfDay = 18, tags = listOf("barking"), trigger = "doorbell", intensity = 4),
            DiaryEntryV2(id = "2", epochDay = today - 5, hourOfDay = 19, tags = listOf("barking"), trigger = "doorbell", intensity = 3),
            DiaryEntryV2(id = "3", epochDay = today - 4, hourOfDay = 18, tags = listOf("barking", "excited"), trigger = "doorbell", intensity = 5),
            DiaryEntryV2(id = "4", epochDay = today - 3, hourOfDay = 8, tags = listOf("pulling"), trigger = "other dog", intensity = 2),
            DiaryEntryV2(id = "5", epochDay = today - 2, hourOfDay = 18, tags = listOf("barking"), trigger = "postman", intensity = 3),
            DiaryEntryV2(id = "6", epochDay = today - 1, hourOfDay = 9, tags = listOf("settled"), intensity = 1)
        )
        val insights = InsightsV2.diaryInsights(entries, "Milo")
        assertEquals(6, insights.totalEntries)
        assertEquals("barking", insights.mostCommonTag)
        assertEquals(4, insights.tagFrequency.first().count)
        assertTrue(insights.peakTimeBucket.startsWith("Evening"))
        val correlation = insights.triggerCorrelations.first()
        assertEquals("barking", correlation.tag)
        assertEquals("doorbell", correlation.trigger)
        assertEquals(75, correlation.shareOfTagPercent)
        assertTrue(insights.insights.any { it.contains("doorbell") })
        assertTrue(insights.averageIntensity > 0.0)
    }

    @Test
    fun diaryAdapterExtractsHashtagsAndKeywords() {
        val adapted = InsightsV2.fromDiaryEntry(
            DiaryEntry(id = "x", dogId = "d1", epochDay = today,
                title = "Barking at fence #evening", note = "Settled after a chew."))
        assertTrue("evening" in adapted.tags)
        assertTrue("barking" in adapted.tags)
        assertEquals(0, InsightsV2.diaryInsights(emptyList()).totalEntries)
    }

    // ---------------------------------------------------------- wellness & weight

    @Test
    fun wellnessTrendDirectionDeltaAndChart() {
        val entries = listOf(
            WellnessEntry(id = "1", epochDay = today - 21, score = 55),
            WellnessEntry(id = "2", epochDay = today - 14, score = 65),
            WellnessEntry(id = "3", epochDay = today - 7, score = 72),
            WellnessEntry(id = "4", epochDay = today, score = 80)
        )
        val trend = InsightsV2.wellnessTrend(entries, "Milo")
        assertEquals(TrendDirection.UP, trend.direction)
        assertEquals(25, trend.delta)
        assertEquals(8, trend.recentDelta)
        assertEquals(80, trend.latestScore)
        assertEquals(4, trend.chartPoints.size)
        assertEquals(0.0, trend.chartPoints.first().x, 0.001)
        assertEquals(1.0, trend.chartPoints.last().x, 0.001)
        assertEquals(0.8, trend.chartPoints.last().y, 0.001)
        assertEquals(TrendDirection.INSUFFICIENT, InsightsV2.wellnessTrend(emptyList()).direction)
        assertEquals(TrendDirection.DOWN, InsightsV2.wellnessTrend(
            listOf(WellnessEntry(epochDay = 1, score = 80), WellnessEntry(epochDay = 8, score = 60))).direction)
    }

    @Test
    fun weightTrendBandAndGrowthPoints() {
        val weights = listOf(
            WeightEntry(id = "1", epochDay = today - 14, kg = 12.4),
            WeightEntry(id = "2", epochDay = today - 7, kg = 13.1),
            WeightEntry(id = "3", epochDay = today, kg = 13.8)
        )
        val trend = InsightsV2.weightTrend(weights, expectedAdultKg = 30.0, dogName = "Milo")
        assertEquals(TrendDirection.UP, trend.direction)
        assertEquals(1.4, trend.deltaKg, 0.001)
        assertEquals(0.7, trend.kgPerWeek, 0.001)
        assertEquals(3, trend.expectedBand.size)
        assertTrue(trend.expectedBand.all { it.lowKg < it.highKg })

        val growth = InsightsV2.growthChartPoints(weights, birthEpochDay = today - 140)
        assertEquals(3, growth.size)
        assertTrue(growth.last().label.contains("Week 20"))
        assertEquals(1.0, growth.last().y, 0.001)
    }

    // ---------------------------------------------------------- reminder intelligence

    @Test
    fun reminderIntelligencePrioritisesOverdueHealth() {
        val reminders = listOf(
            Reminder(id = "brush", title = "Brush coat", type = "grooming", dueEpochDay = today - 5),
            Reminder(id = "vet", title = "Booster vaccination", type = "vet", dueEpochDay = today - 2),
            Reminder(id = "future", title = "Nail trim", type = "care", dueEpochDay = today + 10),
            Reminder(id = "done", title = "Old task", type = "vet", dueEpochDay = today - 9, done = true)
        )
        val ordered = InsightsV2.overduePriority(reminders, today)
        assertEquals("vet", ordered.first().id)
        assertFalse(ordered.any { it.id == "done" })

        val suggestions = InsightsV2.reminderIntelligence(reminders, today, busyEpochDays = setOf(today + 1))
        assertEquals("vet", suggestions.first().reminderId)
        assertEquals(today, suggestions.first().suggestedEpochDay) // health → today
        assertEquals(2, suggestions.first().overdueDays)
        val brush = suggestions.first { it.reminderId == "brush" }
        assertEquals(today + 2, brush.suggestedEpochDay) // skips the busy day
        assertTrue(brush.snoozeOptions.size > suggestions.first().snoozeOptions.size)

        val snoozed = InsightsV2.snoozeReminder(reminders[0], today, 3)
        assertEquals(today + 3, snoozed.dueEpochDay)
    }

    // ---------------------------------------------------------- puppy calendar

    @Test
    fun puppyCalendarCoversWeeks8To52() {
        val calendar = InsightsV2.puppyCalendar()
        assertEquals(45, calendar.size)
        assertEquals(8, calendar.first().week)
        assertEquals(52, calendar.last().week)
        assertTrue(calendar.all { it.focus.isNotBlank() && it.socialisation.isNotBlank() && it.training.isNotBlank() })
        // Unlock-all: every week free.
        assertTrue(calendar.all { it.free })
        assertTrue(calendar.all { it.health.contains("Placeholder") })
        // Out-of-range requests clamp instead of crashing.
        assertEquals(8, InsightsV2.puppyCalendar(1, 10).first().week)
        assertEquals(52, InsightsV2.puppyCalendar(50, 99).last().week)
        assertNotNull(InsightsV2.puppyWeekForAge(10))
        assertNull(InsightsV2.puppyWeekForAge(60))
    }

    // ---------------------------------------------------------- breed-ID-lite

    @Test
    fun breedIdMatchesSizeEnergyAndTemperament() {
        val calmSmall = InsightsV2.breedIdMatches(
            BreedIdAnswers(size = "Small", energyLevel = 2,
                temperamentKeywords = listOf("calm", "affectionate"),
                groomingTolerance = 2, barkingTolerance = 2), pack)
        assertEquals("french-bulldog", calmSmall.first().breedId)
        assertTrue(calmSmall.first().matchPercent > calmSmall.last().matchPercent)
        assertTrue(calmSmall.first().reasons.any { it.contains("Size") })

        val athlete = InsightsV2.breedIdMatches(
            BreedIdAnswers(size = "Medium", energyLevel = 5,
                temperamentKeywords = listOf("clever", "driven"),
                trainabilityPreference = 5), pack)
        assertEquals("border-collie", athlete.first().breedId)
    }

    // ---------------------------------------------------------- family share code

    @Test
    fun shareCodeRoundTripsIncludingUnicodeAndPipes() {
        val summary = FamilyShareSummary(
            dogName = "Milo 🐾 | the Great", breed = "Golden Retriever",
            programmeId = "puppy-foundations", streak = 12, points = 340,
            completedLessons = 9, examBest = 90)
        val code = InsightsV2.encodeShareCode(summary)
        assertTrue(code.startsWith("PAW1-"))
        assertEquals(summary, InsightsV2.decodeShareCode(code))
        // Tolerant of lowercase and missing dashes (typed by a family member).
        assertEquals(summary, InsightsV2.decodeShareCode(code.lowercase().replace("-", "")))
    }

    @Test
    fun shareCodeRejectsCorruption() {
        val code = InsightsV2.encodeShareCode(FamilyShareSummary(dogName = "Milo", streak = 3))
        assertNull(InsightsV2.decodeShareCode("PAW1-XXXX-XXXX"))
        assertNull(InsightsV2.decodeShareCode("not a code"))
        assertNull(InsightsV2.decodeShareCode(""))
        // Flip a body character: checksum must catch it.
        val chars = code.toCharArray()
        val idx = code.indexOf('-') + 1
        chars[idx] = if (chars[idx] == '0') '1' else '0'
        assertNull(InsightsV2.decodeShareCode(String(chars)))
    }
}
