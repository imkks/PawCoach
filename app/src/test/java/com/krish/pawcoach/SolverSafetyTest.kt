package com.krish.pawcoach

import com.krish.pawcoach.data.AssessmentQ
import com.krish.pawcoach.data.DogProgress
import com.krish.pawcoach.data.DogProfile
import com.krish.pawcoach.data.Logic
import com.krish.pawcoach.data.ProtocolDay
import com.krish.pawcoach.data.ReferralKind
import com.krish.pawcoach.data.Solver
import com.krish.pawcoach.data.SolverRoute
import com.krish.pawcoach.data.SolverSafety
import com.krish.pawcoach.data.UserState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P0 solver safety lane: red-flag branching, paywall-exempt safety,
 * dead-coach replacement, reconciled new-solver protocols, persisted answers.
 * Fixtures mirror core-pack solver titles/questions (tests cannot read assets);
 * pack-level verification is in solver-report.md.
 */
class SolverSafetyTest {

    private fun bitingSolver(): Solver = SolverSafety.enrichSolver(
        Solver(
            id = "solver-biting", title = "Stop Biting & Mouthing", premium = false,
            assessment = listOf(
                AssessmentQ(
                    "What does the biting look like?",
                    listOf(
                        "Playful mouthing, relaxed body", "Hard nips during play or excitement",
                        "Stiff body, growling or guarding", "Snapping when handled or approached"
                    )
                ),
                AssessmentQ(
                    "Has a bite broken skin?",
                    listOf("Never", "Once, during play", "Yes — more than once")
                ),
                AssessmentQ(
                    "When does it happen most?",
                    listOf(
                        "During play", "When overtired or overexcited",
                        "Around food, toys or resting spots", "When touched, groomed or picked up"
                    )
                )
            ),
            protocol = listOf(ProtocolDay(1, "old", "old")),
            safety = "Never punish biting."
        )
    )

    // ---------------------------------------------------------- branching

    @Test
    fun skinBreakingBitesRouteToSafetyFirstAndPauseProtocol() {
        val solver = bitingSolver()
        val outcome = SolverSafety.evaluate(solver, mapOf(0 to 0, 1 to 2, 2 to 0))
        assertEquals(SolverRoute.SAFETY_FIRST, outcome.route)
        assertTrue(outcome.professionalFirst)
        assertFalse(outcome.protocolVisibleByDefault)
        assertEquals(ReferralKind.VET_AND_BEHAVIOURIST_FIRST, outcome.hits.single().referral)
        val guidance = SolverSafety.guidance(solver, outcome)
        assertTrue(guidance.contains("qualified behaviourist"))
        assertTrue(guidance.contains("vet"))
        assertFalse(guidance.contains("Coach"))
    }

    @Test
    fun guardingAndStiffBodyRouteToSafetyFirst() {
        val solver = bitingSolver()
        assertEquals(
            SolverRoute.SAFETY_FIRST,
            SolverSafety.evaluate(solver, mapOf(0 to 2)).route
        )
        assertEquals(
            SolverRoute.SAFETY_FIRST,
            SolverSafety.evaluate(solver, mapOf(2 to 2)).route
        )
        // A single skin-breaking bite is already professional-first.
        assertTrue(SolverSafety.evaluate(solver, mapOf(1 to 1)).professionalFirst)
    }

    @Test
    fun normalAnswersRouteToProtocol() {
        val solver = bitingSolver()
        val outcome = SolverSafety.evaluate(solver, mapOf(0 to 0, 1 to 0, 2 to 0))
        assertEquals(SolverRoute.PROTOCOL, outcome.route)
        assertTrue(outcome.hits.isEmpty())
        assertTrue(outcome.complete)
        assertTrue(outcome.protocolVisibleByDefault)
        assertEquals("", SolverSafety.guidance(solver, outcome))
    }

    @Test
    fun cautionAnswerRoutesSafetyFirstButKeepsProtocolVisible() {
        val jumping = SolverSafety.enrichSolver(
            Solver(
                id = "solver-jumping", title = "Stop Jumping Up",
                assessment = listOf(
                    AssessmentQ("Who gets jumped on?", listOf("Me", "Guests", "Walks", "Everyone")),
                    AssessmentQ("After a jump?", listOf("Attention", "Pushed off", "Laughter", "Ignored")),
                    AssessmentQ("Sit on cue?", listOf("Yes", "Sometimes", "Not yet")),
                    AssessmentQ(
                        "Is anyone at risk — small children, elderly visitors, a big strong dog?",
                        listOf("Yes", "No", "Sometimes")
                    )
                ),
                safety = "Never knee your dog."
            )
        )
        val atRisk = SolverSafety.evaluate(jumping, mapOf(3 to 0))
        assertEquals(SolverRoute.SAFETY_FIRST, atRisk.route)
        assertFalse(atRisk.professionalFirst)
        assertTrue(atRisk.protocolVisibleByDefault)
        assertTrue(SolverSafety.guidance(jumping, atRisk).contains("gate"))
        assertEquals(
            SolverRoute.PROTOCOL,
            SolverSafety.evaluate(jumping, mapOf(0 to 0, 1 to 3, 2 to 0, 3 to 1)).route
        )
    }

    @Test
    fun toiletBloodAndStrainingRouteToVetFirst() {
        val toilet = SolverSafety.enrichSolver(
            Solver(
                id = "solver-toilet", title = "Toilet Training, Sorted",
                assessment = listOf(
                    AssessmentQ("How old?", listOf("Under 3 months", "3–6 months", "6–12 months", "Adult / rescue")),
                    AssessmentQ("Where?", listOf("Anywhere", "Near door", "On pads", "Overnight")),
                    AssessmentQ("Breaks?", listOf("Hourly", "2–3 hours", "Few a day", "When they ask")),
                    AssessmentQ(
                        "Any straining, blood, diarrhoea or much more drinking than usual?",
                        listOf("No", "Yes — one of these", "Not sure")
                    )
                ),
                safety = "Never punish accidents."
            )
        )
        val outcome = SolverSafety.evaluate(toilet, mapOf(3 to 1))
        assertEquals(SolverRoute.SAFETY_FIRST, outcome.route)
        assertTrue(outcome.professionalFirst)
        assertEquals(ReferralKind.VET_FIRST, outcome.hits.single().referral)
        assertTrue(SolverSafety.guidance(toilet, outcome).contains("vet"))
    }

    @Test
    fun foodStealingSnapRoutesToBehaviourist() {
        val solver = SolverSafety.enrichSolver(
            Solver(
                id = "wz-solver-food", title = "Stop Food-Stealing", premium = true,
                assessment = listOf(
                    AssessmentQ("Where?", listOf("Counters", "Bins", "Ground", "Hands")),
                    AssessmentQ(
                        "Approach stolen food?",
                        listOf("Drops it", "Runs off", "Freezes or growls", "Has snapped")
                    ),
                    AssessmentQ("Manage access?", listOf("Yes", "Partly", "Not really"))
                ),
                safety = "Management first."
            )
        )
        val outcome = SolverSafety.evaluate(solver, mapOf(1 to 3))
        assertEquals(SolverRoute.SAFETY_FIRST, outcome.route)
        assertEquals(ReferralKind.BEHAVIOURIST_FIRST, outcome.hits.single().referral)
    }

    // ------------------------------------------------------- paywall exempt

    @Test
    fun safetyAndAssessmentArePaywallExemptProtocolMayLock() {
        val premiumSolver = SolverSafety.enrichSolver(
            Solver(
                id = "wz-solver-doorbell", title = "Doorbell Barking Solution",
                premium = true, safety = "Use a gate.",
                // Even a pack that (wrongly) marks safety non-exempt is overridden.
                safetyPaywallExempt = false
            )
        )
        assertTrue(premiumSolver.safetyPaywallExempt)
        // Paywall on, not purchased: safety + assessment visible, protocol locked.
        assertTrue(SolverSafety.isSafetyVisible(premiumSolver, premiumUnlocked = false))
        assertTrue(SolverSafety.isAssessmentVisible(premiumSolver, premiumUnlocked = false))
        assertTrue(SolverSafety.isProtocolLocked(premiumSolver, premiumUnlocked = false))
        // Purchased / paywall off: protocol unlocked too.
        assertFalse(SolverSafety.isProtocolLocked(premiumSolver, premiumUnlocked = true))
        // Free solver never locks.
        assertFalse(SolverSafety.isProtocolLocked(bitingSolver(), premiumUnlocked = false))
    }

    @Test
    fun safetyProvenanceMarksAddedCopySignOffPending() {
        val solver = bitingSolver()
        assertTrue(solver.safetyProvenance.contains("PawCoach-added"))
        assertTrue(solver.safetyProvenance.contains("sign-off pending"))
    }

    // ------------------------------------------------------ coach replacement

    @Test
    fun talkToACoachIsReplacedWithVetBehaviouristGuidance() {
        val cases = listOf(
            "Tap “Talk to a Coach” for personalized support.",
            "Need help? Tap \"Talk to a Coach\" for personalized support from our trainers!",
            "Just click the \"Talk to a Coach\" button. A Woofz coach can help you one-on-one.",
            "For support, advice, or a friendly chat, just tap the \"Talk to a Coach\" button anytime.",
            "If our recommendations isn't showing results after a few weeks, contact a Woofz coach for help.",
            "Keep practicing. Remember, our coaches are always here if you need extra support!",
            "Tip: If you're feeling burnt out or stuck, reach out. Our Woofz coaches are here to help!"
        )
        cases.forEach { source ->
            val rendered = SolverSafety.renderedText(source)
            assertFalse("coach remains in: $rendered", rendered.contains("coach", ignoreCase = true))
            assertTrue(rendered.contains("vet"))
            assertTrue(rendered.contains("behaviourist"))
        }
    }

    @Test
    fun aggressionCoachStepBecomesQualifiedReferralWithMuzzleQualification() {
        val rendered = SolverSafety.renderedText(
            "Think it might be aggression? Tap \"Talk to a Coach\" for help.\n\n" +
                "This course doesn't cover aggression. Manage your dog with a leash, " +
                "muzzle, or crate until you get expert advice."
        )
        // ("PawCoach-added" in the provenance note is not the dead coach service.)
        assertFalse(rendered.contains("Talk to a Coach"))
        assertFalse(rendered.contains("Woofz coach"))
        assertFalse(rendered.contains("leash, muzzle, or crate"))
        assertTrue(rendered.contains("qualified, force-free behaviourist"))
        assertTrue(rendered.contains("already been taught to wear one calmly"))
        assertTrue(rendered.contains("sign-off pending"))
    }

    @Test
    fun nonCoachSourceTextIsUnchanged() {
        val source = "Reward calm looking at triggers from a safe distance."
        assertEquals(source, SolverSafety.renderedText(source))
    }

    // ------------------------------------------------- reconciled protocols

    @Test
    fun bitingProtocolHasOneConsistentMethod() {
        val protocol = bitingSolver().protocol
        val text = protocol.joinToString(" ") { it.title + " " + it.task }
        assertEquals(5, protocol.size)
        assertFalse(text.contains("munching your hand"))
        assertFalse(text.contains("Bite inhibition"))
        assertFalse(text.contains("(GoDog)"))
        assertTrue(text.contains("Never use your hands as toys"))
        // Contradicting lessons are no longer linked.
        assertFalse(protocol.any { it.lessonId == "gd-lesson-lesson_dont_bite" })
        assertFalse(protocol.any { it.lessonId == "wz-lesson-2d44593e-4a06-4651-9f3f-28169d8ac93e" })
    }

    @Test
    fun jumpingProtocolDropsRestraintAndBodyBlocking() {
        val jumping = SolverSafety.enrichSolver(
            Solver(id = "solver-jumping", title = "Stop Jumping Up", safety = "s")
        )
        val text = jumping.protocol.joinToString(" ") { it.title + " " + it.task }
        assertFalse(text.contains("(GoDog)"))
        assertFalse(jumping.protocol.any { it.lessonId == "gd-lesson-lesson_dont_jump" })
        assertTrue(text.contains("turn away"))
        assertTrue(text.contains("four paws"))
        assertTrue(text.contains("skip the linked lesson's \"walk into them\""))
        assertTrue(text.contains("Never hold your dog down"))
    }

    @Test
    fun toiletProtocolIsOutdoorWithPadsAsAlternativeOnly() {
        val toilet = SolverSafety.enrichSolver(
            Solver(id = "solver-toilet", title = "Toilet Training, Sorted", safety = "s")
        )
        assertEquals(5, toilet.protocol.size)
        val padDay = toilet.protocol.last()
        assertTrue(padDay.title.contains("Alternative route only"))
        assertTrue(padDay.task.contains("instead of the outdoor schedule"))
        assertTrue(padDay.task.contains("not as an extra step"))
        assertFalse(toilet.protocol.any { it.title.contains("(GoDog)") })
        assertTrue(toilet.protocol.first().task.contains("pick one route"))
    }

    // ------------------------------------------------------ persisted answers

    @Test
    fun solverAnswersSurviveBackupRoundTrip() {
        val user = UserState(
            onboarded = true, activeDogId = "dog-1",
            dogs = listOf(DogProfile(id = "dog-1", name = "Milo")),
            progress = mapOf(
                "dog-1" to DogProgress(
                    solverAnswers = mapOf("solver-biting" to listOf(2, 2, -1))
                )
            )
        )
        val restored = Logic.decodeBackup(Logic.encodeBackup(user))
        assertEquals(
            listOf(2, 2, -1),
            restored?.progress?.get("dog-1")?.solverAnswers?.get("solver-biting")
        )
        // And the restored answers still branch to safety-first.
        val answers = restored!!.progress.getValue("dog-1")
            .solverAnswers.getValue("solver-biting")
            .mapIndexedNotNull { i, o -> if (o >= 0) i to o else null }.toMap()
        assertEquals(
            SolverRoute.SAFETY_FIRST,
            SolverSafety.evaluate(bitingSolver(), answers).route
        )
    }
}
