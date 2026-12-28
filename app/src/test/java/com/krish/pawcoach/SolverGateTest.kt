package com.krish.pawcoach

import com.krish.pawcoach.data.AssessmentQ
import com.krish.pawcoach.data.ProtocolDay
import com.krish.pawcoach.data.Solver
import com.krish.pawcoach.data.SolverGate
import com.krish.pawcoach.data.SolverSafety
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P0 night lane: Tonight / Mark Day done is gated behind the red-flag
 * assessment. No protocol day can be completed before the check is
 * answered; a professional-first red flag (biting) keeps completion
 * paused behind safety-first; undo is never gated.
 * P1-2: doing is gated too — protocol task text and the linked-lesson
 * door ([SolverSafety.protocolDetailsVisible]) stay hidden (day titles
 * only) before the check is answered, and professional-first until the
 * referral is acknowledged. Acknowledgement never reopens marking.
 * Fixtures mirror SolverSafetyTest (tests cannot read assets).
 */
class SolverGateTest {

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

    private fun jumpingSolver(): Solver = SolverSafety.enrichSolver(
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

    @Test
    fun unansweredCheckBlocksMarkingDone() {
        val solver = bitingSolver()
        assertEquals(SolverGate.ANSWER_CHECK_FIRST, SolverSafety.gate(solver, emptyMap()))
        assertFalse(SolverSafety.canMarkDayDone(solver, emptyMap()))
        assertFalse(
            SolverSafety.canToggleDay(solver, emptyMap(), currentlyChecked = false)
        )
    }

    @Test
    fun partialCheckStillBlocksMarkingDone() {
        val solver = bitingSolver()
        // Two of three answered, both benign: still gated.
        val partial = mapOf(0 to 0, 1 to 0)
        assertEquals(SolverGate.ANSWER_CHECK_FIRST, SolverSafety.gate(solver, partial))
        assertFalse(SolverSafety.canMarkDayDone(solver, partial))
    }

    @Test
    fun completeClearCheckOpensGate() {
        val solver = bitingSolver()
        val clear = mapOf(0 to 0, 1 to 0, 2 to 0)
        assertEquals(SolverGate.OPEN, SolverSafety.gate(solver, clear))
        assertTrue(SolverSafety.canMarkDayDone(solver, clear))
        assertTrue(SolverSafety.canToggleDay(solver, clear, currentlyChecked = false))
    }

    @Test
    fun bitingRedFlagKeepsCompletionPausedEvenWhenComplete() {
        val solver = bitingSolver()
        // Skin-breaking bites, fully answered: safety-first, no marking done.
        val redFlag = mapOf(0 to 0, 1 to 2, 2 to 0)
        assertEquals(SolverGate.PROFESSIONAL_FIRST, SolverSafety.gate(solver, redFlag))
        assertFalse(SolverSafety.canMarkDayDone(solver, redFlag))
        assertFalse(
            SolverSafety.canToggleDay(solver, redFlag, currentlyChecked = false)
        )
    }

    @Test
    fun bitingRedFlagPausesImmediatelyBeforeCheckIsComplete() {
        val solver = bitingSolver()
        // One red-flag answer is enough; do not wait for the rest.
        assertEquals(
            SolverGate.PROFESSIONAL_FIRST,
            SolverSafety.gate(solver, mapOf(0 to 2))
        )
        assertEquals(
            SolverGate.PROFESSIONAL_FIRST,
            SolverSafety.gate(solver, mapOf(1 to 1))
        )
    }

    @Test
    fun cautionOpensOnlyAfterCheckComplete() {
        val solver = jumpingSolver()
        // Child/elderly at risk is caution, not professional-first:
        // gated while partial, open once fully answered (safety steps
        // first, then protocol with precautions).
        assertEquals(
            SolverGate.ANSWER_CHECK_FIRST,
            SolverSafety.gate(solver, mapOf(3 to 0))
        )
        val completeCaution = mapOf(0 to 0, 1 to 3, 2 to 0, 3 to 0)
        assertEquals(SolverGate.OPEN, SolverSafety.gate(solver, completeCaution))
        assertTrue(SolverSafety.canMarkDayDone(solver, completeCaution))
    }

    @Test
    fun undoIsNeverGated() {
        val solver = bitingSolver()
        // A day ticked before answering / before a red flag must stay
        // un-tickable in every gate state.
        assertTrue(
            SolverSafety.canToggleDay(solver, emptyMap(), currentlyChecked = true)
        )
        assertTrue(
            SolverSafety.canToggleDay(
                solver, mapOf(0 to 0, 1 to 2, 2 to 0), currentlyChecked = true
            )
        )
    }

    // ------------------------------------------------------------ P1-2
    // Protocol details = task text + linked-lesson door. Hidden means
    // the UI renders day titles only (Detail.kt ProtocolDayRow).

    @Test
    fun unansweredCheckHidesProtocolDetails() {
        val solver = bitingSolver()
        assertFalse(
            SolverSafety.protocolDetailsVisible(
                solver, emptyMap(), referralAcknowledged = false
            )
        )
        // Acknowledgement cannot bypass an unanswered check.
        assertFalse(
            SolverSafety.protocolDetailsVisible(
                solver, emptyMap(), referralAcknowledged = true
            )
        )
    }

    @Test
    fun partialCheckHidesProtocolDetails() {
        val solver = bitingSolver()
        val partial = mapOf(0 to 0, 1 to 0)
        assertFalse(
            SolverSafety.protocolDetailsVisible(
                solver, partial, referralAcknowledged = false
            )
        )
        assertFalse(
            SolverSafety.protocolDetailsVisible(
                solver, partial, referralAcknowledged = true
            )
        )
    }

    @Test
    fun completeClearCheckShowsProtocolDetails() {
        val solver = bitingSolver()
        val clear = mapOf(0 to 0, 1 to 0, 2 to 0)
        assertTrue(
            SolverSafety.protocolDetailsVisible(
                solver, clear, referralAcknowledged = false
            )
        )
    }

    @Test
    fun cautionShowsDetailsOnlyAfterCheckComplete() {
        val solver = jumpingSolver()
        assertFalse(
            SolverSafety.protocolDetailsVisible(
                solver, mapOf(3 to 0), referralAcknowledged = false
            )
        )
        val completeCaution = mapOf(0 to 0, 1 to 3, 2 to 0, 3 to 0)
        assertTrue(
            SolverSafety.protocolDetailsVisible(
                solver, completeCaution, referralAcknowledged = false
            )
        )
    }

    @Test
    fun professionalFirstHidesDetailsUntilReferralAcknowledged() {
        val solver = bitingSolver()
        val redFlag = mapOf(0 to 0, 1 to 2, 2 to 0)
        assertFalse(
            SolverSafety.protocolDetailsVisible(
                solver, redFlag, referralAcknowledged = false
            )
        )
        assertTrue(
            SolverSafety.protocolDetailsVisible(
                solver, redFlag, referralAcknowledged = true
            )
        )
        // Reading after acknowledgement never reopens marking done,
        // and undo stays ungated.
        assertFalse(SolverSafety.canMarkDayDone(solver, redFlag))
        assertTrue(
            SolverSafety.canToggleDay(solver, redFlag, currentlyChecked = true)
        )
        assertFalse(
            SolverSafety.canToggleDay(solver, redFlag, currentlyChecked = false)
        )
    }

    @Test
    fun earlyRedFlagHidesDetailsUntilAcknowledged() {
        val solver = bitingSolver()
        // One red-flag answer, check incomplete: already professional-first.
        assertFalse(
            SolverSafety.protocolDetailsVisible(
                solver, mapOf(0 to 2), referralAcknowledged = false
            )
        )
        assertTrue(
            SolverSafety.protocolDetailsVisible(
                solver, mapOf(0 to 2), referralAcknowledged = true
            )
        )
    }

    @Test
    fun solverWithoutAssessmentIsNotGated() {
        val solver = SolverSafety.enrichSolver(
            Solver(
                id = "solver-plain", title = "Plain Solver",
                protocol = listOf(ProtocolDay(1, "Day one", "Task")),
                safety = "Be kind."
            )
        )
        assertEquals(SolverGate.OPEN, SolverSafety.gate(solver, emptyMap()))
        assertTrue(SolverSafety.canMarkDayDone(solver, emptyMap()))
        assertTrue(
            SolverSafety.protocolDetailsVisible(
                solver, emptyMap(), referralAcknowledged = false
            )
        )
    }
}
