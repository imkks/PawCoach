package com.krish.pawcoach.data

/**
 * Rep target for the session counter, parsed from a step's `reps` text.
 *
 * The old parse concatenated every digit in the string, so "5-10 reps"
 * became 510 (capped to 99) and "4 rounds of 10 seconds" became 410.
 * Rules here, in order:
 *  - "3 sets of 5 reps" / "3 x 5" -> 15 (total clicks for the step).
 *  - "4 rounds of 10 seconds" -> 4 (the rounds are what you count;
 *    the seconds are a hold, not reps).
 *  - "5-10 reps" / "5–10" / "5 to 10 reps" -> 5. The low end is the
 *    prescription's floor: reaching it completes the step, more is
 *    bonus. A range in minutes/seconds is a duration, not reps -> 0.
 *  - "2 minutes" / "10 seconds" -> 0 (no rep target; UI shows the text).
 *  - Otherwise the first count wins: "5 reps each way" -> 5,
 *    "4 reps per paw" -> 4, "10 check-ins" -> 10. Word counts
 *    ("five reps") work too.
 *  - Blank / no count -> 0. Positive targets are capped at 99.
 */
object RepTarget {

    private val wordCounts = mapOf(
        "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5,
        "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10,
        "eleven" to 11, "twelve" to 12, "fifteen" to 15, "twenty" to 20
    )

    private const val COUNT = """\b(\d+|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|fifteen|twenty)\b"""
    private const val DURATION = """(?:seconds?|secs?|minutes?|mins?|hours?|hrs?)"""

    // "3 sets of 5 reps", "4 rounds of 10 seconds", "3 x 5"
    private val setsOf = Regex(
        """$COUNT\s*(?:sets?|rounds?)?\s*(?:of|x|×)\s*$COUNT\s*([a-z-]+)?"""
    )
    // "5-10 reps", "5–10", "5 to 10 reps"
    private val range = Regex(
        """$COUNT\s*(?:-|–|—|to)\s*$COUNT\s*([a-z-]+)?"""
    )
    private val firstCount = Regex("""$COUNT\s*([a-z-]+)?""")

    private fun count(token: String): Int =
        token.toIntOrNull() ?: wordCounts[token] ?: 0

    private fun cap(n: Int): Int = if (n <= 0) 0 else n.coerceAtMost(99)

    fun parse(reps: String): Int {
        val text = reps.trim().lowercase()
        if (text.isEmpty()) return 0

        setsOf.find(text)?.let { match ->
            // Only a sets/rounds/x phrase counts as multiplication;
            // "1 step closer per walk" must not match via a stray "of".
            val phrase = match.value
            if ("set" in phrase || "round" in phrase || "x" in phrase || "×" in phrase) {
                val outer = count(match.groupValues[1])
                val inner = count(match.groupValues[2])
                val unit = match.groupValues[3]
                return cap(
                    when {
                        outer <= 0 -> 0
                        // Hold time inside each round: count the rounds.
                        unit.matches(Regex(DURATION)) -> outer
                        inner <= 0 -> outer
                        else -> outer * inner
                    }
                )
            }
        }

        range.find(text)?.let { match ->
            val unit = match.groupValues[3]
            if (unit.matches(Regex(DURATION))) return 0
            val low = minOf(count(match.groupValues[1]), count(match.groupValues[2]))
            return cap(low)
        }

        val first = firstCount.find(text) ?: return 0
        val unit = first.groupValues[2]
        if (unit.matches(Regex(DURATION))) return 0
        return cap(count(first.groupValues[1]))
    }
}
