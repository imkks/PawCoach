package com.krish.pawcoach.data

/**
 * Solver safety branching (P0, 2026-12-27 content review, lane 4).
 *
 * Provenance, stated plainly: the Woofz/GoDog lesson bodies in
 * `core-pack.json` are the professionally reviewed source content and are
 * NOT edited by this file — the asset stays verbatim. Everything here is
 * PawCoach-added safety curation on top of it: which assessment answers are
 * red flags, the referral guidance shown for them, the reconciled
 * biting/jumping/toilet protocol order, and the render-time replacement of
 * the dead Woofz "Talk to a Coach" escalation (no coach exists in PawCoach;
 * no AI/community either). Added safety copy is force-free and is marked
 * in the UI as trainer sign-off pending until a trainer/vet signs it off.
 *
 * Why an overlay instead of editing the pack: core-pack.json is a 3.1 MB
 * single-line asset; editing it would destroy source fidelity and produce
 * an unreviewable patch. [enrichSolver] is applied once in
 * [ContentLoader] so every screen sees the same enriched solver.
 */

enum class SolverRoute { PROTOCOL, SAFETY_FIRST }

/** Completion gate for protocol days; see [SolverSafety.gate]. */
enum class SolverGate { OPEN, ANSWER_CHECK_FIRST, PROFESSIONAL_FIRST }

enum class ReferralKind {
    /** Management first (gate/leash/distance); protocol may proceed with precautions. */
    MANAGEMENT,
    /** Rule out a medical cause with a vet; protocol may proceed meanwhile. */
    VET_CHECK,
    /** Vet before following the protocol. */
    VET_FIRST,
    /** Qualified behaviourist before following the protocol. */
    BEHAVIOURIST_FIRST,
    /** Vet (pain/medical) and qualified behaviourist before the protocol. */
    VET_AND_BEHAVIOURIST_FIRST
}

data class RedFlagHit(
    val questionIndex: Int,
    val optionIndex: Int,
    val question: String,
    val option: String,
    val referral: ReferralKind,
    /** True when the protocol must pause behind professional help. */
    val professionalFirst: Boolean
)

data class SolverOutcome(
    val route: SolverRoute,
    val hits: List<RedFlagHit>,
    val complete: Boolean
) {
    val professionalFirst: Boolean get() = hits.any { it.professionalFirst }
    /** Protocol days are shown unless a professional-first red flag pauses them. */
    val protocolVisibleByDefault: Boolean get() = !professionalFirst
}

object SolverSafety {

    const val PROVENANCE =
        "PawCoach-added safety guidance — trainer sign-off pending. " +
            "Source lesson content is preserved unchanged in the content pack."

    const val QUALIFIED_BEHAVIOURIST =
        "a qualified behaviourist (certified, force-free, and ideally vet-referred — " +
            "anyone can use the title, so check credentials and methods before booking)"

    // ------------------------------------------------------------------ gating

    /**
     * Safety copy is never entitlement-gated. [Solver.safetyPaywallExempt]
     * is forced true by [enrichSolver]; this is the check UI must use.
     */
    fun isSafetyVisible(solver: Solver, premiumUnlocked: Boolean): Boolean =
        solver.safetyPaywallExempt || !solver.premium || premiumUnlocked

    /** The assessment is safety triage, so it is exempt for the same reason. */
    fun isAssessmentVisible(solver: Solver, premiumUnlocked: Boolean): Boolean =
        isSafetyVisible(solver, premiumUnlocked)

    /** Legacy gate check; unlock-all means callers pass premiumUnlocked=true. */
    fun isProtocolLocked(solver: Solver, premiumUnlocked: Boolean): Boolean =
        solver.premium && !premiumUnlocked

    // ------------------------------------------------------- completion gate

    /**
     * Whether protocol days may be marked done (P0 night lane). Tonight /
     * Mark Day done is gated behind the red-flag assessment: no day can be
     * completed before every assessment question is answered, and a
     * professional-first red flag (e.g. skin-breaking biting) keeps the
     * protocol paused behind safety-first routing even after the owner
     * chooses to view the days. A caution-only outcome opens once the
     * check is complete — safety steps first, then the protocol with
     * precautions, per [guidance]. Solvers with no assessment have
     * nothing to gate on. Unchecking a day is never gated: an owner who
     * ticked a day before answering (or before answers changed) must
     * always be able to undo it.
     */
    fun gate(solver: Solver, answers: Map<Int, Int>): SolverGate {
        val outcome = evaluate(solver, answers)
        return when {
            outcome.professionalFirst -> SolverGate.PROFESSIONAL_FIRST
            solver.assessment.isNotEmpty() && !outcome.complete ->
                SolverGate.ANSWER_CHECK_FIRST
            else -> SolverGate.OPEN
        }
    }

    fun canMarkDayDone(solver: Solver, answers: Map<Int, Int>): Boolean =
        gate(solver, answers) == SolverGate.OPEN

    /** Checking a day on is gated; unchecking (undo) never is. */
    fun canToggleDay(
        solver: Solver,
        answers: Map<Int, Int>,
        currentlyChecked: Boolean
    ): Boolean = currentlyChecked || canMarkDayDone(solver, answers)

    /**
     * Whether protocol task text and the linked-lesson door may show
     * (P1-2: gate doing, not just marking). Before the check is answered
     * the protocol is day titles only — acknowledgement cannot bypass an
     * unanswered check. Professional-first (e.g. biting) stays titles
     * only until the referral is explicitly acknowledged; after that the
     * steps may be read, but marking done stays paused ([gate] is still
     * PROFESSIONAL_FIRST) and undo stays ungated. A clear or caution-only
     * completed check, and solvers with no assessment, show details.
     */
    fun protocolDetailsVisible(
        solver: Solver,
        answers: Map<Int, Int>,
        referralAcknowledged: Boolean
    ): Boolean = when (gate(solver, answers)) {
        SolverGate.OPEN -> true
        SolverGate.PROFESSIONAL_FIRST -> referralAcknowledged
        SolverGate.ANSWER_CHECK_FIRST -> false
    }

    // --------------------------------------------------------------- branching

    fun evaluate(solver: Solver, answers: Map<Int, Int>): SolverOutcome {
        val hits = mutableListOf<RedFlagHit>()
        solver.assessment.forEachIndexed { qi, question ->
            val optionIndex = answers[qi] ?: return@forEachIndexed
            val option = question.options.getOrNull(optionIndex) ?: return@forEachIndexed
            val referral = referralOf(question.referral)
            when (optionIndex) {
                in question.redFlagOptions -> hits += RedFlagHit(
                    qi, optionIndex, question.q, option, referral, professionalFirst = true
                )
                in question.cautionOptions -> hits += RedFlagHit(
                    qi, optionIndex, question.q, option, referral, professionalFirst = false
                )
            }
        }
        return SolverOutcome(
            route = if (hits.isEmpty()) SolverRoute.PROTOCOL else SolverRoute.SAFETY_FIRST,
            hits = hits,
            complete = solver.assessment.isNotEmpty() &&
                solver.assessment.indices.all { answers.containsKey(it) }
        )
    }

    private fun referralOf(raw: String): ReferralKind = when (raw) {
        "vet" -> ReferralKind.VET_FIRST
        "behaviourist" -> ReferralKind.BEHAVIOURIST_FIRST
        "vet+behaviourist" -> ReferralKind.VET_AND_BEHAVIOURIST_FIRST
        "vet-check" -> ReferralKind.VET_CHECK
        else -> ReferralKind.MANAGEMENT
    }

    /**
     * Referral guidance for a safety-first outcome. Force-free, management
     * first, and specific about who to contact — never "talk to a coach".
     */
    fun guidance(solver: Solver, outcome: SolverOutcome): String {
        if (outcome.hits.isEmpty()) return ""
        val kinds = outcome.hits.map { it.referral }.toSet()
        val parts = mutableListOf<String>()
        if (outcome.professionalFirst) {
            parts += "Pause this protocol and get professional help first. " +
                "The exercises below are not a substitute for an in-person assessment " +
                "of what you described."
        } else {
            parts += "Start with the safety steps here, then follow the protocol " +
                "with those precautions in place."
        }
        if (ReferralKind.VET_FIRST in kinds || ReferralKind.VET_AND_BEHAVIOURIST_FIRST in kinds) {
            parts += "Book your vet promptly and describe exactly what you answered " +
                "above — pain and medical causes are common and must be ruled out first."
        }
        if (ReferralKind.BEHAVIOURIST_FIRST in kinds ||
            ReferralKind.VET_AND_BEHAVIOURIST_FIRST in kinds
        ) {
            parts += "Work with $QUALIFIED_BEHAVIOURIST before practising with real " +
                "people, dogs or guests."
        }
        if (ReferralKind.VET_CHECK in kinds) {
            parts += "Rule out a medical cause with your vet (sooner if this is sudden, " +
                "getting worse, or your dog is older) rather than training through it."
        }
        if (ReferralKind.MANAGEMENT in kinds) {
            parts += "Manage the situation so your dog cannot practise the problem " +
                "or put anyone at risk while you train: gates, a leash, distance and " +
                "supervision — never punishment, shouting or physical corrections."
        }
        solverSpecificGuidance(solver.title)?.let { parts += it }
        return parts.joinToString(" ")
    }

    private fun solverSpecificGuidance(title: String): String? = when (title.trim()) {
        "Stop Biting & Mouthing", "No More Puppy Nips" ->
            "Until you have been assessed, keep your dog separated from children and " +
                "visitors with gates or closed doors. During an incident do not reach " +
                "in, pull your dog away by the collar, or punish growling — create " +
                "distance with a barrier and let everyone calm down. A muzzle only " +
                "helps if your dog has already been taught to wear one calmly; never " +
                "put one on for the first time in a crisis. Wash any bite wound well " +
                "and seek medical advice for punctures, swelling, or bites to hands " +
                "and faces."
        "Stop Food-Stealing" ->
            "Do not chase, corner, trade under pressure or pry food from your dog's " +
                "mouth. Keep counters clear and bins lidded, and feed and give chews " +
                "where your dog will not be approached until a behaviourist has " +
                "assessed the guarding."
        "Toilet Training, Sorted", "Accident-Free Puppy" ->
            "Straining, blood, diarrhoea, vomiting or drinking much more than usual " +
                "are medical signs, not training problems — your vet comes before " +
                "any schedule change. Never punish accidents."
        "Stop Jumping Up" ->
            "While anyone is at risk, greetings happen with your dog on a leash or " +
                "behind a gate, and visitors are briefed to ignore jumping and reward " +
                "four paws on the floor. Do not practise with children or elderly " +
                "visitors until calm greetings are reliable with adults."
        "Common Feeding Mistakes", "Smart Feeding for Dogs", "Your Puppy Treat Guide" ->
            "If you suspect your dog has eaten something toxic, call your vet " +
                "immediately rather than waiting for symptoms, and do not induce " +
                "vomiting unless a vet tells you to."
        "Separation Anxiety Starter Kit", "From Anxiety to Calm Home Alone" ->
            "Do not leave your dog alone longer than they can cope with while you " +
                "wait for help — arrange a sitter or daycare for real absences, and " +
                "never crate a panicking dog to contain them."
        else -> null
    }

    // ------------------------------------------------- dead-coach replacement

    private const val COACH_REPLACEMENT =
        "If progress stalls or you feel stuck, contact your vet or " +
            "a qualified, force-free behaviourist (certified, ideally vet-referred) " +
            "for in-person help."

    private const val AGGRESSION_REPLACEMENT =
        "Think it might be aggression? This protocol doesn't cover aggression. " +
            "Separate your dog from people and other dogs with a gate or closed door, " +
            "don't reach in or pull them away by the collar, and contact your vet and " +
            "a qualified, force-free behaviourist (certified, ideally vet-referred) " +
            "before practising. A muzzle only helps if your dog has already been " +
            "taught to wear one calmly — don't put one on for the first time in a " +
            "crisis. [PawCoach-added safety note — trainer sign-off pending; source " +
            "wording preserved in the content pack.]"

    /**
     * Rendered copy must never point at Woofz's human coach service, which
     * does not exist in PawCoach. The source lesson body stays verbatim in
     * core-pack.json; this transforms only what the owner reads. Applied to
     * every lesson (45 pack-wide, 13 of them solver-linked), not just
     * solver days, so the dead escalation cannot surface anywhere.
     */
    fun renderedText(text: String): String {
        if (text.isBlank()) return text
        var out = text.replace("At Woofz, we don't use punishment", "We don't use punishment")
            .replace("At Woofz, we don’t use punishment", "We don’t use punishment")
        if (!out.contains("coach", ignoreCase = true)) return out
        if (out.contains("might be aggression", ignoreCase = true)) {
            return AGGRESSION_REPLACEMENT
        }
        // Replace each coach sentence, keeping the surrounding source text.
        val sentence = Regex("""[^.!?]+[.!?]+["”']?\s*""")
        var replaced = false
        out = sentence.replace(out) { match ->
            val s = match.value
            if (s.contains("coach", ignoreCase = true)) {
                if (replaced) "" else {
                    replaced = true
                    "$COACH_REPLACEMENT "
                }
            } else s
        }
        // A trailing coach fragment without sentence punctuation.
        if (out.contains("coach", ignoreCase = true)) {
            out = out.replace(Regex("""(?i)[^.!?\n]*coach[^.!?\n]*"""), COACH_REPLACEMENT)
        }
        return out.replace(Regex("""[ \t]{2,}"""), " ")
            .replace(Regex(""" +\n"""), "\n")
            .trim()
    }

    // ------------------------------------------------------------ enrichment

    private data class FlagSpec(
        val red: Set<Int> = emptySet(),
        val caution: Set<Int> = emptySet(),
        val referral: String = "management"
    )

    /**
     * Red-flag / caution options per solver, keyed by title (pack solver ids
     * are UUIDs) then question index. Red = professional help before the
     * protocol; caution = safety/management/vet-check card before the
     * protocol, protocol still visible. Mapped from each solver's own
     * safety text thresholds in review-04 (skin-breaking bites, guarding,
     * blood/straining, child at risk, snapped, toxic/medical signs, …).
     */
    private val flagsByTitle: Map<String, Map<Int, FlagSpec>> = mapOf(
        "Fix Reactive Barking" to mapOf(
            2 to FlagSpec(caution = setOf(2))
        ),
        "Doorbell Barking Solution" to mapOf(
            0 to FlagSpec(caution = setOf(2))
        ),
        "Bye-Bye, Attention Barking" to mapOf(
            0 to FlagSpec(caution = setOf(3), referral = "vet-check"),
            2 to FlagSpec(caution = setOf(2), referral = "vet-check")
        ),
        "Stop Territorial Barking" to mapOf(
            2 to FlagSpec(caution = setOf(2))
        ),
        "Separation Anxiety Starter Kit" to mapOf(
            0 to FlagSpec(caution = setOf(1), referral = "vet-check")
        ),
        "No More Puppy Nips" to mapOf(
            0 to FlagSpec(red = setOf(3), caution = setOf(2), referral = "vet+behaviourist"),
            1 to FlagSpec(red = setOf(2), caution = setOf(1), referral = "vet+behaviourist")
        ),
        "Stop Your Dog from Humping" to mapOf(
            2 to FlagSpec(caution = setOf(0), referral = "vet-check")
        ),
        "Keep Chewing Under Control" to mapOf(
            0 to FlagSpec(caution = setOf(2), referral = "vet-check")
        ),
        "Step-by-Step Reactivity Fix" to mapOf(
            2 to FlagSpec(caution = setOf(0, 2))
        ),
        "Leash Reactivity: Emergency Moves" to mapOf(
            0 to FlagSpec(caution = setOf(2))
        ),
        // No More Pulling: Take it Outdoors — no medical/red-flag option is
        // asked; safety copy still renders before the protocol.
        "No More Pulling: Start at Home" to mapOf(
            0 to FlagSpec(caution = setOf(2))
        ),
        "From Anxiety to Calm Home Alone" to mapOf(
            1 to FlagSpec(caution = setOf(2), referral = "vet-check"),
            2 to FlagSpec(caution = setOf(2))
        ),
        "Accident-Free Puppy" to mapOf(
            2 to FlagSpec(caution = setOf(2))
        ),
        "Stop the Reactive Cycle" to mapOf(
            2 to FlagSpec(caution = setOf(2), referral = "vet-check")
        ),
        "Why Reactivity Training Fails" to mapOf(
            1 to FlagSpec(caution = setOf(2), referral = "vet-check")
        ),
        "Common Feeding Mistakes" to mapOf(
            2 to FlagSpec(red = setOf(2), caution = setOf(1), referral = "vet")
        ),
        "Smart Feeding for Dogs" to mapOf(
            1 to FlagSpec(red = setOf(3), referral = "vet"),
            2 to FlagSpec(red = setOf(2), caution = setOf(1), referral = "vet")
        ),
        "Your Puppy Treat Guide" to mapOf(
            1 to FlagSpec(caution = setOf(3), referral = "vet-check"),
            2 to FlagSpec(caution = setOf(2), referral = "vet-check")
        ),
        "Stop Food-Stealing" to mapOf(
            0 to FlagSpec(caution = setOf(1, 2)),
            1 to FlagSpec(red = setOf(2, 3), referral = "behaviourist")
        ),
        "Stop Biting & Mouthing" to mapOf(
            0 to FlagSpec(red = setOf(2, 3), caution = setOf(1), referral = "vet+behaviourist"),
            1 to FlagSpec(red = setOf(1, 2), referral = "vet+behaviourist"),
            2 to FlagSpec(red = setOf(2, 3), referral = "vet+behaviourist")
        ),
        "Toilet Training, Sorted" to mapOf(
            0 to FlagSpec(caution = setOf(3), referral = "vet-check"),
            2 to FlagSpec(caution = setOf(3)),
            3 to FlagSpec(red = setOf(1), caution = setOf(2), referral = "vet")
        ),
        "Stop Jumping Up" to mapOf(
            3 to FlagSpec(caution = setOf(0, 2))
        )
    )

    /** Added safety notes where review-04 found the referral missing/unsafe. */
    private val safetyAddenda: Map<String, String> = mapOf(
        "No More Pulling: Start at Home" to
            "If pulling comes with lunging, snapping or biting, you are being pulled " +
                "over, or there is coughing, gagging, limping or a sudden change in " +
                "walking, see your vet and a qualified, force-free behaviourist " +
                "rather than practising through it. Use a well-fitted harness for a " +
                "strong puller, never leash jerks, choke chains or prong collars.",
        "Separation Anxiety Starter Kit" to
            "A crate is only for a dog who already rests calmly in one. Never crate " +
                "a panicking dog to contain them — use a gate or playpen, puppy-proof " +
                "the exit area, and arrange cover for real absences.",
        "From Anxiety to Calm Home Alone" to
            "A crate is only for a dog who already rests calmly in one. Never crate " +
                "a panicking dog to contain them.",
        "Keep Chewing Under Control" to
            "If your dog may have swallowed an object, or is vomiting, not eating, " +
                "drooling or pawing at their mouth, contact your vet now — a blockage " +
                "is an emergency. Do not induce vomiting unless a vet tells you to.",
        "Common Feeding Mistakes" to
            "Do not induce vomiting unless a vet tells you to.",
        "Fix Reactive Barking" to
            "A sudden change or worsening is worth a vet check for pain. A muzzle " +
                "only helps if it has been taught kindly in advance — never put one " +
                "on for the first time in a crisis.",
        "Step-by-Step Reactivity Fix" to
            "A sudden change or worsening is worth a vet check for pain, which " +
                "quietly lowers many dogs' thresholds.",
        "Leash Reactivity: Emergency Moves" to
            "A sudden change or worsening is worth a vet check for pain.",
        "Stop Biting & Mouthing" to
            "Qualified means certified and force-free, ideally vet-referred — check " +
                "credentials and methods, as anyone can use the title behaviourist."
    )

    /**
     * Reconciled protocols for the three new solvers. One force-free method
     * each, built only from real linked lessons:
     * - Biting: freeze → redirect to a chew/toy → pause/time-out. The GoDog
     *   "say 'No!'" day and the bite-inhibition "encourage hand-munching"
     *   day are dropped — hands are never toys in this protocol.
     * - Jumping: ignore/turn away → reward four paws → sit-to-greet. The
     *   GoDog "hold the pet, say 'Quiet' repeatedly, dominance" day is
     *   dropped, and Day 4 explicitly skips the linked lesson's
     *   "walk into them" body-blocking step.
     * - Toilet: outdoor schedule is the protocol; pads are an alternative
     *   route to choose instead from the start, not a consecutive day.
     * Owner-facing "(GoDog)" provenance suffixes are removed.
     */
    private val protocolFixes: Map<String, List<ProtocolDay>> = mapOf(
        "Stop Biting & Mouthing" to listOf(
            ProtocolDay(
                1, "Mouthing vs. aggressive bites",
                "Learn the difference first: mouthing is gentle, playful and " +
                    "loose-bodied; aggressive bites are harder or sudden, with a stiff " +
                    "body, growling, guarding or fear. If you see the second kind, stop " +
                    "here and follow the safety guidance above — do not start exercises.",
                "wz-lesson-5a955b47-c26c-4daa-b513-cb5ca1a7d2f7"
            ),
            ProtocolDay(
                2, "Create a safe space first",
                "Management before training: a gate or playpen where your dog can rest " +
                    "and be separated from children and visitors when you cannot watch, " +
                    "legal chews always available, and enough sleep — overtired dogs " +
                    "mouth far more. A crate only if your dog already rests calmly in one.",
                "wz-lesson-97917076-48ba-4959-99f9-f0ea761a8076"
            ),
            ProtocolDay(
                3, "Manage nipping: freeze and redirect",
                "Never use your hands as toys — play with a toy instead. When teeth " +
                    "meet skin, freeze and stop the game, then calmly offer a chew or " +
                    "toy and praise biting that. No shouting, scruffing or muzzle-holding.",
                "wz-lesson-24ed6a2b-59af-4784-a99c-c732ae0765a5"
            ),
            ProtocolDay(
                4, "Help your dog quit mouthing",
                "The moment mouthing starts, stop moving — quick reactions look like a " +
                    "game. Redirect to a chew or a simple cue like Sit, then praise the " +
                    "right choice like you mean it.",
                "wz-lesson-eb92da66-a7a8-43a0-a4c3-122be0d68e3a"
            ),
            ProtocolDay(
                5, "Time-outs when redirection isn't working",
                "Calmly end the fun: leave the room or guide your dog behind a gate " +
                    "for 2–3 minutes. Return calmly, offer a toy, and repeat the same " +
                    "rule every time, with everyone in the house — consistency is the " +
                    "training. If mouthing escalates instead of settling, end the " +
                    "session and check sleep, exercise and pain.",
                "wz-lesson-12749785-4a99-430e-b2ae-64e7092e9c3e"
            )
        ),
        "Stop Jumping Up" to listOf(
            ProtocolDay(
                1, "The reasons behind jumping",
                "Jumping is a greeting aimed at your face, and almost any reaction — " +
                    "attention, touch, eye contact — accidentally rewards it. Spot what " +
                    "your dog is earning from each jump.",
                "wz-lesson-8a1a7d72-d96a-4444-871b-6b288f7193b2"
            ),
            ProtocolDay(
                2, "Four paws on the floor",
                "Prevent rehearsals with a gate or leash at greetings, turn away and " +
                    "ignore jumping completely, and reward four paws on the floor. One " +
                    "rule for everyone in the house, every time.",
                "wz-lesson-f153ff2f-78d1-4835-9384-7b093016f661"
            ),
            ProtocolDay(
                3, "Sit to greet, turn away if they jump",
                "Ask for Sit before any fuss, and kneel so your dog does not need to " +
                    "jump up to greet you. If they jump, turn away and give no attention " +
                    "for a few seconds, then try again and praise the calm greeting. " +
                    "Never hold your dog down, push them off, knee them or repeat a cue " +
                    "at them.",
                "wz-lesson-b1fe0b9f-ef07-4a50-97c4-879f32cdc44f"
            ),
            ProtocolDay(
                4, "Practise with one calm person",
                "On leash, the entering person asks for Sit before any jumping, then " +
                    "kneels to pet; if your dog jumps, they turn away. Start with the " +
                    "person who excites your dog least and build up person by person — " +
                    "expect weeks, not days. PawCoach note: use this sit-to-greet and " +
                    "turn-away method only; skip the linked lesson's \"walk into them\" " +
                    "step, as this protocol does not use body-blocking.",
                "wz-lesson-31e5a5ea-19f5-40d0-86ad-12b110fc802c"
            )
        ),
        "Toilet Training, Sorted" to listOf(
            ProtocolDay(
                1, "Pick one route: the outdoor schedule",
                "Choose the outdoor route as your protocol (pads are the alternative " +
                    "on the last day — pick one route, do not run both). Set up leash, " +
                    "treats and enzyme cleaner, and start with hourly breaks, plus after " +
                    "sleep, food and play. Puppies hold roughly an hour per month of " +
                    "age; for an adult or rescue dog ignore that rule, give frequent " +
                    "breaks, and see your vet if a previously clean dog regresses.",
                "wz-lesson-f71e009b-073c-4443-9469-42a64183bfc0"
            ),
            ProtocolDay(
                2, "Accident-proof your dog",
                "Prevention beats correction: supervise or use a gate or playpen " +
                    "between breaks (a crate only if your dog already rests calmly in " +
                    "one), interrupt accidents calmly and guide to the right spot, and " +
                    "clean misses with enzyme cleaner without scolding.",
                "wz-lesson-58358af8-809f-4dae-84ef-6f49332226a9"
            ),
            ProtocolDay(
                3, "Same spot, same cue",
                "Same outdoor spot, same cue ('Go potty'), breaks after meals, naps, " +
                    "play and before bed. Learn the signs — sniffing, circling, " +
                    "whining, pacing — and reward success on the spot.",
                "wz-lesson-69b7a5b8-2046-40fe-9727-cfadbbedc57f"
            ),
            ProtocolDay(
                4, "Night-time breaks",
                "Puppies under six months cannot hold it all night: last trip out " +
                    "before bed and a boring, business-only night break with no play. " +
                    "Added PawCoach note: do not limit water for very young, ill or " +
                    "older dogs, in hot weather, or against vet advice, and never " +
                    "restrict daytime water.",
                "wz-lesson-9052ab13-a575-42e9-b1c4-f821686c3449"
            ),
            ProtocolDay(
                5, "Alternative route only: pads at home",
                "Only if you cannot go outdoors yet — an unvaccinated puppy or no " +
                    "outdoor access — choose this pad route instead of the outdoor " +
                    "schedule from the start, not as an extra step after it. Pad beside " +
                    "the sleep area, praise every success on the pad, then move the pad " +
                    "step by step toward the door and finally outside with you.",
                "gd-lesson-lesson_toilet_advanced"
            )
        )
    )

    /**
     * Apply red-flag branching, protocol reconciliation, safety addenda and
     * the paywall exemption to one solver as loaded from the pack.
     */
    fun enrichSolver(solver: Solver): Solver {
        val title = solver.title.trim()
        val flags = flagsByTitle[title].orEmpty()
        val assessment = solver.assessment.mapIndexed { index, question ->
            val spec = flags[index]
            if (spec == null) question else question.copy(
                redFlagOptions = spec.red.sorted(),
                cautionOptions = spec.caution.sorted(),
                referral = spec.referral
            )
        }
        val addendum = safetyAddenda[title]
        val safety = renderedText(solver.safety).let { base ->
            if (addendum == null) base
            else "$base Added PawCoach note (trainer sign-off pending): $addendum"
        }
        return solver.copy(
            assessment = assessment,
            protocol = protocolFixes[title] ?: solver.protocol.map { day ->
                day.copy(
                    title = day.title.replace(" (GoDog)", "").replace(" (Woofz)", ""),
                    task = renderedText(day.task)
                )
            },
            safety = safety,
            // Safety is exempt even if a future pack marks the solver premium.
            safetyPaywallExempt = true,
            safetyProvenance = PROVENANCE
        )
    }
}
