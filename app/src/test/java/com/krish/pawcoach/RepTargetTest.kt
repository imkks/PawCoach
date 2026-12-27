package com.krish.pawcoach

import com.krish.pawcoach.data.RepTarget
import org.junit.Assert.assertEquals
import org.junit.Test

/** Rep-target parsing: ranges/sets/durations must not concatenate digits. */
class RepTargetTest {

    @Test
    fun plainCounts() {
        assertEquals(5, RepTarget.parse("5 reps"))
        assertEquals(25, RepTarget.parse("25 reps"))
        assertEquals(10, RepTarget.parse("10 check-ins"))
        assertEquals(5, RepTarget.parse("5 reps each way"))
        assertEquals(4, RepTarget.parse("4 reps per paw/ear"))
        assertEquals(4, RepTarget.parse("4 rounds"))
        assertEquals(1, RepTarget.parse("1 step closer per walk"))
        assertEquals(5, RepTarget.parse("five reps"))
        assertEquals(99, RepTarget.parse("150 reps"))
    }

    @Test
    fun rangesUseLowEnd() {
        assertEquals(5, RepTarget.parse("5-10 reps"))
        assertEquals(5, RepTarget.parse("5–10 reps"))
        assertEquals(5, RepTarget.parse("5 to 10 reps"))
        assertEquals(3, RepTarget.parse("3-5"))
        assertEquals(5, RepTarget.parse("10-5 reps"))
    }

    @Test
    fun setsMultiplyRoundsOfHoldsDoNot() {
        assertEquals(15, RepTarget.parse("3 sets of 5 reps"))
        assertEquals(15, RepTarget.parse("3 x 5"))
        assertEquals(4, RepTarget.parse("4 rounds of 10 seconds"))
        assertEquals(4, RepTarget.parse("4 rounds of 20 seconds"))
    }

    @Test
    fun durationsAndBlanksHaveNoTarget() {
        assertEquals(0, RepTarget.parse("2 minutes"))
        assertEquals(0, RepTarget.parse("10 seconds"))
        assertEquals(0, RepTarget.parse("5-10 minutes"))
        assertEquals(0, RepTarget.parse(""))
        assertEquals(0, RepTarget.parse("   "))
        assertEquals(0, RepTarget.parse("reps"))
        assertEquals(0, RepTarget.parse("0 reps"))
    }
}
