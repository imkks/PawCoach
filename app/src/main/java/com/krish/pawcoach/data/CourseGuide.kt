package com.krish.pawcoach.data

/**
 * Owner-comprehension layer over core-pack.json (Lane D, 2026-12-27).
 *
 * The pack's own titles/descriptions are trainer jargon or generated filler
 * ("Essential Course", "Good Dog", "Emotions", "Video-guided course
 * (4 lessons)…", "14 lessons"). An owner meeting them cold cannot tell what
 * a course is, who it is for, or what their dog will learn. This file is
 * the plain-English answer, keyed by the pack's real programme/lesson ids.
 *
 * Rules followed when writing it:
 *  - Derived from the actual steps/tips in the pack, never invented.
 *  - Where the pack text cannot teach the lesson (caption-only steps,
 *    placeholder lessons), [LessonKind.VIDEO_REQUIRED] / contentNote say
 *    so honestly instead of dressing captions up as instructions.
 *  - This whole file is PawCoach-added owner wording, never source copy:
 *    source titles/order/steps stay in the pack untouched. Safety
 *    boundaries that are not in the source steps are explicitly marked
 *    "(PawCoach note: …)" so they are never mistaken for source guidance.
 *  - Original titles are kept ([ProgrammeGuide.originalTitle],
 *    [LessonGuide.originalTitle]) so the UI can show them as secondary
 *    text, not lose them.
 *  - Pure Kotlin, no Android dependencies. Safe to call from anywhere.
 *
 * Coverage: all 9 GoDog courses + all 40 GoDog lessons, plus the Woofz
 * programmes an owner is most likely to meet first (non-empty, non-bucket).
 * Anything not covered returns null — callers must fall back to pack text.
 */

enum class LessonKind {
    /** Owner practises with the dog, following the steps. */
    PRACTICE,
    /** Owner reads/watches and changes their own behaviour; no drill. */
    UNDERSTAND,
    /**
     * The pack text alone cannot teach this (steps are video captions or
     * placeholder). Show the video/images, or an honest "needs video"
     * state — never present the captions as practice steps.
     */
    VIDEO_REQUIRED
}

data class ProgrammeGuide(
    val id: String,
    /** Plain-English title to show first, e.g. "Start here: how training works". */
    val ownerTitle: String,
    /** The pack's original title, to show as secondary text. */
    val originalTitle: String,
    /** One/two-line plain-English summary for cards and headers. */
    val subtitle: String,
    /** Who this course is for, in owner language. */
    val whoFor: String,
    /** "What your dog will learn" — concrete outcomes. */
    val outcome: String,
    /** Why this course sits at this point in the path. "" if not applicable. */
    val whyNow: String,
    /** Equipment/preparation needed. Empty if not derivable from the pack. */
    val needs: List<String>,
    /** Programme id to do before this one, or null. */
    val beforeId: String?,
    /** Human text for the prerequisite (shown even when beforeId is null). */
    val beforeText: String,
    /** Programme id to do next, or null. */
    val afterId: String?,
    /** Human text for what comes next. */
    val afterText: String,
    val lessonCount: Int,
    /** Sum of the pack's per-lesson minutes; null if unknown. */
    val minutesEstimate: Int?,
    /**
     * Honesty note about the underlying content (placeholder lessons,
     * video-only lessons). "" when there is nothing to warn about.
     * Surface this wherever the course is sold/shown as playable.
     */
    val contentNote: String = ""
)

data class LessonGuide(
    val id: String,
    val programmeId: String,
    /** Plain-English title to show first. */
    val plainTitle: String,
    /** The pack's original lesson title, secondary text. */
    val originalTitle: String,
    /** One-line subtitle for lesson lists. */
    val subtitle: String,
    /** "Your dog will…" (or "You will…" for UNDERSTAND lessons). */
    val outcome: String,
    /** Why this lesson matters / why now. */
    val why: String,
    val needs: List<String>,
    val kind: LessonKind,
    /** Pack minutes for this lesson. */
    val minutes: Int,
    /**
     * Honesty/context note: title-vs-steps mismatches, prerequisites,
     * caption-only warnings, safety caveats. "" when none.
     * Show on the session intro screen.
     */
    val note: String = ""
)

object CourseGuide {

    fun programme(id: String): ProgrammeGuide? = programmesById[id]

    fun lesson(id: String): LessonGuide? = lessonsById[id]

    /** All guided programmes, GoDog path first (in path order), then Woofz. */
    val programmes: List<ProgrammeGuide> get() = programmeList

    /** All guided lessons (the 40 GoDog lessons, in course order). */
    val lessons: List<LessonGuide> get() = lessonList

    fun lessonsOfProgramme(programmeId: String): List<LessonGuide> =
        lessonList.filter { it.programmeId == programmeId }

    /**
     * Raw pack tips the guide flags as not to surface as guidance. The
     * source text stays in the pack (preserved, not rewritten); the UI
     * simply does not render these as trainer tips. Currently the Good
     * Dog tip telling owners to halve the dog's food for a week — the
     * lesson note gives the safe version instead.
     */
    fun isSuppressedTip(text: String): Boolean {
        val t = text.lowercase()
        return "reduce the amount of food by 50%" in t ||
            ("food" in t && "50%" in t)
    }

    /** Pack text carries literal "\\n" sequences; render real line breaks. */
    fun cleanPackText(text: String): String =
        text.replace("\\n", "\n").trim()

    /**
     * A lesson's source description. In the pack, tips[0] is the lesson
     * description/introduction and tips[1..] are trainer tips; the
     * description was previously never displayed anywhere.
     */
    fun lessonDescription(tips: List<String>): String? =
        tips.firstOrNull()?.takeIf { it.isNotBlank() && !isSuppressedTip(it) }
            ?.let { cleanPackText(it) }

    /**
     * Source trainer tips (tips[1..]) that are not already shown as a
     * step tip, minus suppressed ones — so every non-suppressed source
     * tip reaches the owner exactly once.
     */
    fun extraLessonTips(tips: List<String>, shownStepTips: List<String>): List<String> {
        val shown = shownStepTips.map { cleanPackText(it) }.toSet()
        return tips.drop(1)
            .filter { it.isNotBlank() && !isSuppressedTip(it) }
            .map { cleanPackText(it) }
            .filter { it !in shown }
            .distinct()
    }

    private val programmeList: List<ProgrammeGuide> = listOf(
        ProgrammeGuide(
            id = "gd-prog-essential", ownerTitle = "Start here: how training works", originalTitle = "Essential Course",
            subtitle = "Praise, handling, treat hand",
            whoFor = "Every owner, first. Puppy or adult, brand-new dog or one you have had for years.",
            outcome = "“Good dog” = treat coming. Calm handling. Follow treat hand.",
            whyNow = "First, before any command. Later lessons say “praise with ‘Good dog’” and lure with a treat hand without explaining either — this course is where those two tools are taught.",
            needs = listOf("Small soft treats your dog loves", "A quiet room with few distractions"),
            beforeId = null, beforeText = "Nothing — this is the starting point.",
            afterId = "gd-prog-basic", afterText = "Next: the first real commands (name, sit, down). Puppies can do the Puppy course alongside this one.",
            lessonCount = 4, minutesEstimate = 21,
            contentNote = "One lesson (Reading your dog's mood / “Emotions”) is caption-only text in the pack — watch it with its video/images; the captions are not practice steps."
        ),
        ProgrammeGuide(
            id = "gd-prog-basic", ownerTitle = "First commands: name, sit, down, place, “no”", originalTitle = "Basic Course",
            subtitle = "Name, sit, down, place, paw",
            whoFor = "Owners whose dog knows the “Good dog” praise marker from Start here, and any dog that does not yet look, sit, lie down or go to its place on cue. (Come is taught later, in Real-life manners.)",
            outcome = "Name, sit, down, place, “No”, paw — on cue.",
            whyNow = "Second, straight after Start here. Sit, down and “No” are reused inside almost every later course — behaviour, safety and tricks all assume them.",
            needs = listOf("Small soft treats", "A mat or bed to use as your dog's “place”", "A leash for the last “No” exercise"),
            beforeId = "gd-prog-essential", beforeText = "Do Start here first — these lessons reward with the “Good dog” marker and lure with a treat hand.",
            afterId = "gd-prog-behavior", afterText = "Next: come, heel and staying put around real life. Puppies: run the Puppy course in parallel.",
            lessonCount = 6, minutesEstimate = 34,
            contentNote = ""
        ),
        ProgrammeGuide(
            id = "gd-prog-puppy", ownerTitle = "Puppy basics: food, toilet, collar, first walks", originalTitle = "Puppy Course",
            subtitle = "Food, toilet, collar, leash",
            whoFor = "Owners of a puppy in its first weeks at home — toilet training is the puppy-specific part. A newly arrived adult dog may still use the feeding, collar and first-walk lessons; otherwise go to First commands.",
            outcome = "Wait for food. Toilet outside. Collar, leash — calmly.",
            whyNow = "Alongside Start here, as soon as the puppy arrives — toilet and feeding habits form in the first days whether you teach them or not.",
            needs = listOf("Puppy food and treats", "Toilet pads and two low boxes/partitions for the toilet setup", "A light collar that fits your puppy", "A leash"),
            beforeId = "gd-prog-essential", beforeText = "Start here first (or at the same time) — the puppy lessons reward with praise and treats the same way.",
            afterId = "gd-prog-basic", afterText = "Next: first commands, once the puppy is settled and toileting outside.",
            lessonCount = 4, minutesEstimate = 25,
            contentNote = ""
        ),
        ProgrammeGuide(
            id = "gd-prog-behavior", ownerTitle = "Real-life manners: first come, heel, stay, don't jump", originalTitle = "Behavior Course",
            subtitle = "Recall, heel, stay, greet",
            whoFor = "Owners whose dog already sits, lies down and understands “No” at home, and now needs those skills to work on walks and around visitors.",
            outcome = "Arm's-length recall, heel, stay, calm greetings. Bark-on-cue lesson rewards barking — not quieter barking.",
            whyNow = "After First commands. The Safety course asks for heel, come and “No/Stop” first — this course starts come and heel, but its arm's-length recall alone does not make a dog road-safe or off-leash ready.",
            needs = listOf("Small soft treats", "A leash", "A phone or other chosen sound for the barking lesson (the doorbell is the ignore-it example in the steps, not the practice sound)"),
            beforeId = "gd-prog-basic", beforeText = "Needs sit, down and “No” from First commands.",
            afterId = "gd-prog-behavior-2", afterText = "Next: biting, chewing, meeting other dogs, leaving food on the ground, and wearing a muzzle.",
            lessonCount = 7, minutesEstimate = 37,
            contentNote = ""
        ),
        ProgrammeGuide(
            id = "gd-prog-behavior-2", ownerTitle = "Puppy mouthing, chewing, other dogs, muzzle", originalTitle = "Behavior 2 Course",
            subtitle = "Mouthing, chewing, dogs, muzzle",
            whoFor = "Owners of a mouthing puppy, plus owners dealing with destructive chewing, tense dog-to-dog meetings, scavenging on walks, or a dog that may need a muzzle at the vet or on transport. (PawCoach note: this is not a course for an adult dog that bites — hard bites, guarding, or aggression need a vet check and a qualified behaviourist, not a puppy-mouthing lesson.)",
            outcome = "Mouth toys, chew toys, calm dog meetings, leave ground food, muzzle. Hard biting/guarding: vet + behaviourist (PawCoach note).",
            whyNow = "After Real-life manners: the ground-food lesson builds on “No” and “Take it” (the muzzle lesson uses “Yes”), and calm dog meetings need a dog that already walks beside you.",
            needs = listOf("Chew toys your dog is allowed to bite", "Small soft treats", "A leash", "A muzzle for the last lesson (this course does not teach choosing or fitting one — the Woofz muzzle course does)"),
            beforeId = "gd-prog-behavior", beforeText = "Needs “No” / “Take it” and calm leash walking from the earlier courses.",
            afterId = "gd-prog-socialization", afterText = "Next: everyday life skills — being alone, grooming, and not pulling. Or Safety, if road-edge and leash-fading work is your priority.",
            lessonCount = 5, minutesEstimate = 30,
            contentNote = ""
        ),
        ProgrammeGuide(
            id = "gd-prog-socialization", ownerTitle = "Everyday life skills: alone time, grooming, calmer walks", originalTitle = "Socialization Course",
            subtitle = "Alone, grooming, pulling",
            whoFor = "Owners building up mild alone-time difficulty in small steps, whose dog fears grooming tools or the hairdryer, or pulls hard on the leash. (PawCoach note: a dog that panics, injures itself or destroys things when left needs a vet check and a qualified behaviourist — this course's short steps are not a treatment for severe separation distress.)",
            outcome = "Alone 10–15 min (not workday). Grooming calm. No pulling.",
            whyNow = "Once basic commands work at home. Alone-time and grooming build on the calm-handling work in Start here; the pulling method here (a 3–5 m non-retractable leash, stop-and-wait) is its own system, different from Heel's close walking.",
            needs = listOf("Small soft treats", "A comb, scissors, clipper and hairdryer (cool setting)", "A casual (not retractable) leash, 3–5 metres long, for the pulling lesson", "Doors or gates to divide the home into zones for alone-time practice", "A timer, and a camera or neighbour check for alone-time practice"),
            beforeId = "gd-prog-basic", beforeText = "Calm handling from Start here helps grooming; the alone lesson uses its own “Place!” cue, which is not the same as Basic's go-to-your-place “Stay”.",
            afterId = "gd-prog-safety", afterText = "Next: stopping at road edges on leash and fading leash tension — or Tricks & games if you want fun next.",
            lessonCount = 3, minutesEstimate = 17,
            contentNote = ""
        ),
        ProgrammeGuide(
            id = "gd-prog-safety", ownerTitle = "Safety outdoors: road edges and fading the leash", originalTitle = "Safety Course",
            subtitle = "Road stop, leash fading",
            whoFor = "Owners who walk near roads, whose dog already heels, comes when called, and obeys “No/Stop” reliably — those are prerequisites for the whole course, not just the leash-fading lesson. Not a course to rush into, and not an off-leash promise.",
            outcome = "On leash: stop at kerb, cross on cue. Leash fading only — true off-leash not taught.",
            whyNow = "Late in the path, on purpose: the leash-fading lesson itself says heel, come and “No/Stop” must be solid first. Do Real-life manners before this — and note its recall is only a first, arm's-length step.",
            needs = listOf("A leash (short, then long, for road practice)", "Small soft treats", "A quiet road edge to practise at first", "A collar with an address plate with your phone number (from the source steps)"),
            beforeId = "gd-prog-behavior", beforeText = "Requires heel, come and “No/Stop” from Real-life manners.",
            afterId = "gd-prog-games", afterText = "Next: tricks and games — the fun course, once the safety skills are in.",
            lessonCount = 2, minutesEstimate = 11,
            contentNote = ""
        ),
        ProgrammeGuide(
            id = "gd-prog-games", ownerTitle = "Tricks & games: fetch, tug, jump, sit pretty", originalTitle = "Circus Course",
            subtitle = "Fetch, tug, tricks",
            whoFor = "Owners whose dog has the basics and who want play, exercise and party tricks, and to practise “drop it” with a toy. The Jump lesson is for advanced, physically mature dogs only — not young puppies or dogs with joint problems.",
            outcome = "Take, drop, fetch, tug, jump, sit pretty — on cue.",
            whyNow = "Any time after First commands — but note the lesson order quirk: Fetch is listed first yet needs Take it/Drop it and Bring it, which come after it. Do those two first.",
            needs = listOf("A favourite toy your dog will carry", "Small soft treats", "A stick or low hurdle for jumping"),
            beforeId = "gd-prog-basic", beforeText = "Needs sit and the “Good dog” marker; Sit Pretty requires Paw first.",
            afterId = "gd-prog-games-2", afterText = "Next: harder tricks — cover your face (“shame”), balance a treat on the nose, and nose-in-a-ring (“snoot”).",
            lessonCount = 6, minutesEstimate = 36,
            contentNote = ""
        ),
        ProgrammeGuide(
            id = "gd-prog-games-2", ownerTitle = "Harder tricks: shame, treat-on-nose, snoot", originalTitle = "Circus 2 Course",
            subtitle = "Shame, nose balance, snoot",
            whoFor = "Owners who finished Tricks & games and want more; snoot also helps a dog that will later need a muzzle, because it practises putting its face into a ring willingly.",
            outcome = "Face paw, nose balance, snoot — patiently.",
            whyNow = "Last. These are patience tricks — they work because sit, “No” and waiting for a release are already understood.",
            needs = listOf("Small soft treats", "A small piece of sticky tape for the first “Shame” repetitions"),
            beforeId = "gd-prog-games", beforeText = "Needs sit, “No” and the take/drop patience from Tricks & games.",
            afterId = null, afterText = "End of the GoDog path — revisit Safety or problem lessons as real life demands.",
            lessonCount = 3, minutesEstimate = 16,
            contentNote = ""
        ),
        ProgrammeGuide(
            id = "wz-prog-24dbae4f-01b3-4556-a176-3b3ae7c7c653", ownerTitle = "First days with a new puppy", originalTitle = "First Days at Home",
            subtitle = "First nights, feeding, vet",
            whoFor = "Owners in the first days/weeks with a new puppy.",
            outcome = "Prepare, feed, groom, vet, toilet.",
            whyNow = "",
            needs = emptyList(),
            beforeId = null, beforeText = "",
            afterId = null, afterText = "",
            lessonCount = 12, minutesEstimate = 45,
            contentNote = "6 of 12 lessons in this course are placeholder text in the pack today — the title and outcome describe the intended course, and those lessons are not playable yet."
        ),
        ProgrammeGuide(
            id = "wz-prog-56d07cac-d32d-40a0-b8f9-8f2b9c45f8db", ownerTitle = "Adopting a dog: the first months", originalTitle = "Adopting a Furry Pal",
            subtitle = "Adopted dog: prepare, paperwork",
            whoFor = "Owners adopting (or who just adopted) a dog of any age.",
            outcome = "Home ready. Paperwork. Early training. Reactivity signs.",
            whyNow = "",
            needs = emptyList(),
            beforeId = null, beforeText = "",
            afterId = null, afterText = "",
            lessonCount = 23, minutesEstimate = 106,
            contentNote = "4 of 23 lessons in this course are placeholder text in the pack today — the title and outcome describe the intended course, and those lessons are not playable yet."
        ),
        ProgrammeGuide(
            id = "wz-prog-e330bcbf-3c1e-47e8-b45f-ab8ea450d168", ownerTitle = "Potty training a puppy", originalTitle = "Potty Training Made Easy",
            subtitle = "Toilet routine, night breaks",
            whoFor = "Puppy owners teaching where to toilet.",
            outcome = "Right spot, routine, night breaks. Safety before vaccines.",
            whyNow = "",
            needs = emptyList(),
            beforeId = null, beforeText = "",
            afterId = null, afterText = "",
            lessonCount = 4, minutesEstimate = 12,
            contentNote = ""
        ),
        ProgrammeGuide(
            id = "wz-prog-889179e2-de4c-4519-93b3-d574fae0bf34", ownerTitle = "Fixing puppy toilet accidents", originalTitle = "Accident-Free Puppy",
            subtitle = "Accidents, nights, pads",
            whoFor = "Puppy owners whose potty training is going wrong.",
            outcome = "Prevent accidents. Nights, pads sorted.",
            whyNow = "",
            needs = emptyList(),
            beforeId = null, beforeText = "",
            afterId = null, afterText = "",
            lessonCount = 4, minutesEstimate = 9,
            contentNote = ""
        ),
        ProgrammeGuide(
            id = "wz-prog-01442278-a2ed-4ded-81b8-0f912a725fa8", ownerTitle = "Crate training without stress", originalTitle = "Stress-Free Crate Training",
            subtitle = "Crate, calm alone time",
            whoFor = "New-dog and puppy owners who want a crate as a safe resting place.",
            outcome = "Crate willingly, short periods. (PawCoach note: crated duration — see Home Alone.)",
            whyNow = "",
            needs = emptyList(),
            beforeId = null, beforeText = "",
            afterId = null, afterText = "",
            lessonCount = 4, minutesEstimate = 12,
            contentNote = ""
        ),
        ProgrammeGuide(
            id = "wz-prog-dc65ed00-b8ee-4e11-9d41-8cba56067487", ownerTitle = "Stop puppy nipping", originalTitle = "No More Puppy Nips",
            subtitle = "Mouthing, safe space, nipping",
            whoFor = "Owners being nipped and mouthed by a puppy.",
            outcome = "Manage nipping. Safe space. Hard/sudden biting, guarding, growling: vet + behaviourist.",
            whyNow = "",
            needs = emptyList(),
            beforeId = null, beforeText = "",
            afterId = null, afterText = "",
            lessonCount = 4, minutesEstimate = 20,
            contentNote = ""
        ),
        ProgrammeGuide(
            id = "wz-prog-e70e6149-e0fb-4317-8c70-68b50ef6420e", ownerTitle = "Prevent problems before they start", originalTitle = "Prevent Bad Behaviors",
            subtitle = "Socialisation, bite inhibition",
            whoFor = "Puppy and young-dog owners who want to prevent behaviour problems, not fix them later. The lessons name time-sensitive windows — fear stages around 8–12 weeks and 6–18 months, and bite inhibition from when the pup first comes home.",
            outcome = "Early socialisation. Bite inhibition. Barking, chewing, jumping.",
            whyNow = "",
            needs = emptyList(),
            beforeId = null, beforeText = "",
            afterId = null, afterText = "",
            lessonCount = 16, minutesEstimate = 55,
            contentNote = "4 of 16 lessons in this course are placeholder text in the pack today — the title and outcome describe the intended course, and those lessons are not playable yet."
        ),
        ProgrammeGuide(
            id = "wz-prog-74e7af98-db27-43df-bc43-f57e8ecabb52", ownerTitle = "Fix problem behaviours (teen dogs)", originalTitle = "Say Goodbye to Problem Behaviors",
            subtitle = "Teen problems, one by one",
            whoFor = "Owners of adolescent/teen dogs whose behaviour has got worse, not better.",
            outcome = "Door dashing, chewing, barking, peeing, pulling, excitement.",
            whyNow = "",
            needs = emptyList(),
            beforeId = null, beforeText = "",
            afterId = null, afterText = "",
            lessonCount = 14, minutesEstimate = 64,
            contentNote = "7 of 14 lessons in this course are placeholder text in the pack today — the title and outcome describe the intended course, and those lessons are not playable yet."
        ),
        ProgrammeGuide(
            id = "wz-prog-0cda594a-4290-4959-a0da-c5d36d574596", ownerTitle = "Walk without pulling (full course)", originalTitle = "Loose Leash Training",
            subtitle = "Heel, attention, stops",
            whoFor = "Owners whose dog pulls on the leash and who want the long, complete course.",
            outcome = "Heel position, attention, stop. “Corrections” lessons placeholder/video-only.",
            whyNow = "",
            needs = emptyList(),
            beforeId = null, beforeText = "",
            afterId = null, afterText = "",
            lessonCount = 18, minutesEstimate = 46,
            contentNote = "16 of 18 lessons in this course are placeholder text in the pack today — the title and outcome describe the intended course, and those lessons are not playable yet."
        ),
        ProgrammeGuide(
            id = "wz-prog-f8746504-26e5-4199-9ff3-2cac99f32da3", ownerTitle = "Stop pulling: start at home", originalTitle = "No More Pulling: Start at Home",
            subtitle = "No-pull skills, indoors first",
            whoFor = "Owners of pulling dogs — do this before the outdoors course.",
            outcome = "Loose leash at home first.",
            whyNow = "",
            needs = emptyList(),
            beforeId = null, beforeText = "",
            afterId = null, afterText = "",
            lessonCount = 3, minutesEstimate = 11,
            contentNote = ""
        ),
        ProgrammeGuide(
            id = "wz-prog-911f7ed7-3c36-4749-997a-df8c030cc24f", ownerTitle = "Stop pulling: take it outdoors", originalTitle = "No More Pulling: Take it Outdoors",
            subtitle = "Door exits, outdoor leash",
            whoFor = "Owners who did the at-home pulling work and are ready for real walks.",
            outcome = "Calm exits. Loose leash outdoors.",
            whyNow = "",
            needs = emptyList(),
            beforeId = null, beforeText = "",
            afterId = null, afterText = "",
            lessonCount = 3, minutesEstimate = 11,
            contentNote = ""
        ),
        ProgrammeGuide(
            id = "wz-prog-b8e7e33d-fa4b-45be-b65f-e5d12e483809", ownerTitle = "Heel: walk close beside me", originalTitle = "Heel Training",
            subtitle = "Heel, moving, real world",
            whoFor = "Owners who need close, controlled walking beside them. (These lessons teach position and motion, not reactivity work.)",
            outcome = "Hold heel, moving. Real-world ready.",
            whyNow = "",
            needs = emptyList(),
            beforeId = null, beforeText = "",
            afterId = null, afterText = "",
            lessonCount = 4, minutesEstimate = 12,
            contentNote = ""
        ),
        ProgrammeGuide(
            id = "wz-prog-33285a4a-9f76-479d-a4fc-b216cb01337c", ownerTitle = "Hand signals instead of words", originalTitle = "Hand Signals",
            subtitle = "Hand signals, common commands",
            whoFor = "Owners who want silent control, train at a distance, or have a dog that responds better to gestures.",
            outcome = "Respond to hand signals.",
            whyNow = "",
            needs = emptyList(),
            beforeId = null, beforeText = "",
            afterId = null, afterText = "",
            lessonCount = 3, minutesEstimate = 18,
            contentNote = ""
        ),
        ProgrammeGuide(
            id = "wz-prog-dc203d84-4994-4246-a837-224925f21709", ownerTitle = "Home alone without panic", originalTitle = "Home Alone",
            subtitle = "Leaving routine, toys, crate",
            whoFor = "Owners whose dog struggles being left alone. (PawCoach note: panic, self-injury or destruction when left needs a vet check and a qualified behaviourist; and the core leaving lessons here are placeholder text today — see the content note.)",
            outcome = "Cope alone. Routine, toys, crate.",
            whyNow = "",
            needs = emptyList(),
            beforeId = null, beforeText = "",
            afterId = null, afterText = "",
            lessonCount = 5, minutesEstimate = 16,
            contentNote = "3 of 5 lessons in this course are placeholder text in the pack today — the title and outcome describe the intended course, and those lessons are not playable yet."
        ),
        ProgrammeGuide(
            id = "wz-prog-e2dc6e0d-131e-435d-bbde-b6f935fc59a4", ownerTitle = "Separation anxiety: first steps", originalTitle = "Separation Anxiety Starter Kit",
            subtitle = "Stress signs, boring cues",
            whoFor = "Owners whose dog shows early stress when they prepare to leave. (PawCoach note: severe panic when left needs a vet check and a qualified behaviourist — these are first steps, not a treatment.)",
            outcome = "Spot stress. Keys/shoes boring. Build alone time.",
            whyNow = "",
            needs = emptyList(),
            beforeId = null, beforeText = "",
            afterId = null, afterText = "",
            lessonCount = 3, minutesEstimate = 10,
            contentNote = ""
        ),
        ProgrammeGuide(
            id = "wz-prog-043d4368-a8e4-4b59-bd91-e2074f754ab4", ownerTitle = "Clingy dog: love or stress?", originalTitle = "Following Around: Love or Stress?",
            subtitle = "Following you, independence",
            whoFor = "Owners whose dog shadows them from room to room.",
            outcome = "Affection or anxiety? Build independence.",
            whyNow = "",
            needs = emptyList(),
            beforeId = null, beforeText = "",
            afterId = null, afterText = "",
            lessonCount = 3, minutesEstimate = 9,
            contentNote = ""
        ),
        ProgrammeGuide(
            id = "wz-prog-0581a4aa-2b81-49fd-a949-434654487278", ownerTitle = "Read your dog's body language", originalTitle = "Speak Your Pet's Language",
            subtitle = "Personality, body language",
            whoFor = "Any owner who wants to understand their dog instead of guessing.",
            outcome = "Personality framing, body language, warning signs.",
            whyNow = "",
            needs = emptyList(),
            beforeId = null, beforeText = "",
            afterId = null, afterText = "",
            lessonCount = 3, minutesEstimate = 13,
            contentNote = ""
        ),
        ProgrammeGuide(
            id = "wz-prog-56cfd169-69dd-4761-9b31-a27395c3f972", ownerTitle = "Bonding: your dog's love language", originalTitle = "Dog Love Language",
            subtitle = "Affection signs, daily bond",
            whoFor = "New-dog owners building a relationship.",
            outcome = "Spot affection. Daily bond actions.",
            whyNow = "",
            needs = emptyList(),
            beforeId = null, beforeText = "",
            afterId = null, afterText = "",
            lessonCount = 3, minutesEstimate = 9,
            contentNote = ""
        ),
        ProgrammeGuide(
            id = "wz-prog-d7778884-4163-4866-9162-abdd602e75a1", ownerTitle = "Stop reactive barking on walks", originalTitle = "Fix Reactive Barking",
            subtitle = "Reactive barking, retrained",
            whoFor = "Owners whose dog barks/lunges at triggers on walks (reactivity).",
            outcome = "Calmer around triggers. Lunging/snapping: distance + qualified behaviourist (PawCoach note).",
            whyNow = "",
            needs = emptyList(),
            beforeId = null, beforeText = "",
            afterId = null, afterText = "",
            lessonCount = 3, minutesEstimate = 7,
            contentNote = ""
        ),
        ProgrammeGuide(
            id = "wz-prog-00ddcbb7-12e1-452b-859c-66ca88c2d0f0", ownerTitle = "Calm at the doorbell", originalTitle = "Doorbell Barking Solution",
            subtitle = "Doorbell, calm reaction",
            whoFor = "Owners whose dog erupts when the doorbell rings.",
            outcome = "Low-volume practice. Manage real doorbell.",
            whyNow = "",
            needs = emptyList(),
            beforeId = null, beforeText = "",
            afterId = null, afterText = "",
            lessonCount = 3, minutesEstimate = 7,
            contentNote = ""
        ),
        ProgrammeGuide(
            id = "wz-prog-69dbfe21-d016-4c1d-b9cf-3a8641c0afa5", ownerTitle = "Stop destructive chewing", originalTitle = "Keep Chewing Under Control",
            subtitle = "Chewing, safe space, toys",
            whoFor = "Owners of a puppy or teen dog losing shoes and furniture to chewing.",
            outcome = "Safe space. Redirect to chew toys.",
            whyNow = "",
            needs = emptyList(),
            beforeId = null, beforeText = "",
            afterId = null, afterText = "",
            lessonCount = 4, minutesEstimate = 20,
            contentNote = ""
        ),
        ProgrammeGuide(
            id = "wz-prog-ff2b0eb2-406a-428f-9471-98bc06d31ce4", ownerTitle = "Muzzle training, made easy", originalTitle = "Easy Muzzle Training",
            subtitle = "Muzzle choice, calm wearing",
            whoFor = "Owners whose dog needs a muzzle for vet visits, transport or safety.",
            outcome = "Right muzzle, worn calmly.",
            whyNow = "",
            needs = listOf("A correctly chosen muzzle — this course teaches type and sizing (Baskerville-type) and says never force it on; expect days to weeks"),
            beforeId = null, beforeText = "",
            afterId = null, afterText = "",
            lessonCount = 4, minutesEstimate = 11,
            contentNote = ""
        ),
        ProgrammeGuide(
            id = "wz-prog-58d7b37a-8899-4806-85cc-6b7eeb1912cb", ownerTitle = "Self-control foundations", originalTitle = "K9 Discipline Foundations",
            subtitle = "Self-control, five habits",
            whoFor = "Owners told their dog is stubborn or difficult.",
            outcome = "Five daily self-control habits.",
            whyNow = "",
            needs = emptyList(),
            beforeId = null, beforeText = "",
            afterId = null, afterText = "",
            lessonCount = 3, minutesEstimate = 9,
            contentNote = ""
        ),
        ProgrammeGuide(
            id = "wz-prog-f7b28377-0b67-434f-86a6-6fbfab7ec6cb", ownerTitle = "Puppy nutrition basics", originalTitle = "Puppy Nutrition Basics",
            subtitle = "Nutrients, schedule, food change",
            whoFor = "New puppy owners deciding what and how often to feed.",
            outcome = "Growth nutrients, schedule, safe food change.",
            whyNow = "",
            needs = emptyList(),
            beforeId = null, beforeText = "",
            afterId = null, afterText = "",
            lessonCount = 4, minutesEstimate = 12,
            contentNote = ""
        ),
        ProgrammeGuide(
            id = "wz-prog-721cd7c0-935f-46ef-8dbb-b8825cc9b658", ownerTitle = "Common feeding mistakes", originalTitle = "Common Feeding Mistakes",
            subtitle = "Overfeeding, toxic foods",
            whoFor = "Owners unsure if they are feeding too much or the wrong thing.",
            outcome = "Spot overfeeding. Toxic: chocolate, grapes, xylitol.",
            whyNow = "",
            needs = emptyList(),
            beforeId = null, beforeText = "",
            afterId = null, afterText = "",
            lessonCount = 4, minutesEstimate = 12,
            contentNote = ""
        ),
        ProgrammeGuide(
            id = "wz-prog-cee3390d-a961-429e-b318-532c21eb5599", ownerTitle = "Stop food stealing", originalTitle = "Stop Food-Stealing",
            subtitle = "Food stealing, better choices",
            whoFor = "Owners whose puppy steals food — the lessons are management-first (safe chew, leash, setup), not a counter-surfing cure for an adult dog.",
            outcome = "Block stealing. Allowed alternative.",
            whyNow = "",
            needs = emptyList(),
            beforeId = null, beforeText = "",
            afterId = null, afterText = "",
            lessonCount = 2, minutesEstimate = 5,
            contentNote = ""
        )
    )

    private val lessonList: List<LessonGuide> = listOf(
        LessonGuide(
            id = "gd-lesson-lesson_good_dog", programmeId = "gd-prog-essential",
            plainTitle = "“Good dog” means: that was right", originalTitle = "Good Dog",
            subtitle = "Teach the praise marker every other lesson uses",
            outcome = "“Good dog” predicts a treat.",
            why = "This is the foundation of the whole app. Every later lesson says praise with “Good dog” the moment your dog gets it right; that only works if the words already mean something.",
            needs = listOf("Small soft treats"),
            kind = LessonKind.PRACTICE, minutes = 4,
            note = "(PawCoach note: a slightly hungry dog before a session — training before a meal — is all the steps need. Do not cut your dog's food for a week to do this lesson; that original tip is not shown in the app.)"
        ),
        LessonGuide(
            id = "gd-lesson-lesson_emotions", programmeId = "gd-prog-essential",
            plainTitle = "Reading your dog's mood", originalTitle = "Emotions",
            subtitle = "Five mood captions from the video — the text alone cannot teach recognition",
            outcome = "Five mood captions. Text alone cannot teach recognition.",
            why = "The source lesson says to keep an eye on your dog's reactions and emotions while teaching, to keep training effective.",
            needs = listOf("Nothing to buy — watch first, then observe your own dog"),
            kind = LessonKind.VIDEO_REQUIRED, minutes = 7,
            note = "Watch/read, not a drill: the captions below describe what the video shows. (PawCoach note: “guilty” is the source caption's word — a so-called guilty look is not proof your dog knows it did wrong.)"
        ),
        LessonGuide(
            id = "gd-lesson-lesson_trust", programmeId = "gd-prog-essential",
            plainTitle = "Calm handling: touch from you", originalTitle = "Trust",
            subtitle = "Get your dog happy being touched on back, sides, belly, tail, face and paws",
            outcome = "Calm while touched all over.",
            why = "The source goals are trust in you, no overstimulation, and weaning biting and uncontrolled pampering; touches start calm and gentle and gradually strengthen. Handling by vets, groomers or strangers is not taught in these steps.",
            needs = listOf("Small soft treats"),
            kind = LessonKind.PRACTICE, minutes = 5,
            note = ""
        ),
        LessonGuide(
            id = "gd-lesson-lesson_targeting", programmeId = "gd-prog-essential",
            plainTitle = "Steer your dog with your treat hand", originalTitle = "Targeting",
            subtitle = "Your dog follows your hand so you can guide it into the positions later lessons teach",
            outcome = "Follow treat hand, nose on it.",
            why = "This “luring” hand is how sit, down and heel are taught later. If your dog will follow your hand, you can show it a movement without pushing or pulling it.",
            needs = listOf("Small soft treats, held in your palm under your thumb", "A glove if your dog bites or scratches at the treat hand (from the source tips)"),
            kind = LessonKind.PRACTICE, minutes = 5,
            note = "Despite the trainer name “Targeting”, this is not nose-touch targeting: the steps teach following a treat hand (luring)."
        ),
        LessonGuide(
            id = "gd-lesson-lesson_dog_name", programmeId = "gd-prog-basic",
            plainTitle = "Your name means: look at me", originalTitle = "Dog’s Name",
            subtitle = "Teach your dog that its name means eye contact with you",
            outcome = "Look at you on name.",
            why = "Attention comes before every command. If your dog looks at you when you say its name, you can give the next instruction; if it doesn't, nothing else will land.",
            needs = listOf("Small soft treats"),
            kind = LessonKind.PRACTICE, minutes = 5,
            note = ""
        ),
        LessonGuide(
            id = "gd-lesson-lesson_sit", programmeId = "gd-prog-basic",
            plainTitle = "Sit on cue", originalTitle = "Sit",
            subtitle = "The first real command — and a calmer dog",
            outcome = "Sit on cue.",
            why = "A sitting dog is a calmer, more controllable dog — at doors, at roads, meeting people. Sit is also the starting position for stay, paw and several tricks.",
            needs = listOf("Small soft treats"),
            kind = LessonKind.PRACTICE, minutes = 5,
            note = ""
        ),
        LessonGuide(
            id = "gd-lesson-lesson_down_new", programmeId = "gd-prog-basic",
            plainTitle = "Lie down on cue (part 1)", originalTitle = "Down (Part 1)",
            subtitle = "Following a treat to the floor into a down (standing can be easier than sit)",
            outcome = "Down on cue.",
            why = "The source calls down a passive posture that is harder for a dog to break than sit or stand, which is why it is taught in two parts.",
            needs = listOf("Small soft treats"),
            kind = LessonKind.PRACTICE, minutes = 5,
            note = ""
        ),
        LessonGuide(
            id = "gd-lesson-lesson_stay", programmeId = "gd-prog-basic",
            plainTitle = "Go to your place", originalTitle = "Stay",
            subtitle = "Send your dog to its mat or bed and reward it there",
            outcome = "Go to place on “Stay”.",
            why = "A dog that goes to its place on cue has a clear spot to be sent to. How long it stays there, and a release cue, are not taught in this lesson.",
            needs = listOf("Small soft treats", "A mat or bed as the “place”"),
            kind = LessonKind.PRACTICE, minutes = 5,
            note = "Title warning: although called “Stay”, the steps teach go-to-your-place, not holding a position while you walk away. Holding a sit while you move away is “Sit & Stay” in Real-life manners."
        ),
        LessonGuide(
            id = "gd-lesson-lesson_no", programmeId = "gd-prog-basic",
            plainTitle = "“No” means: leave that treat alone", originalTitle = "No",
            subtitle = "Refuse a treat in a fist, on an open palm, on the floor, then on a walk",
            outcome = "Refuse food on “No”. Dangerous items out of reach; toxic eaten: vet at once (PawCoach note).",
            why = "The steps teach refusing treats — fist, open palm, pile, dropped, then ground on a walk — because ignoring food goes against instinct. They do not by themselves make dropped medicine, chocolate or plate food safe: keep dangerous items out of reach, and call a vet at once if your dog eats something toxic. (PawCoach note.) Say “No” loudly and clearly in your usual tone — the source tip says it shouldn't sound like a threat. Start only after your dog trusts you and knows a few basic commands (source tip).",
            needs = listOf("Small soft treats (plenty — rewards come from the other hand)", "A leash for the final outdoor step"),
            kind = LessonKind.PRACTICE, minutes = 8,
            note = "“No” is also the cue word in the later Leave-food-on-the-ground lesson (with “Take it”) — same word, harder setting, not a different command."
        ),
        LessonGuide(
            id = "gd-lesson-lesson_paw_new", programmeId = "gd-prog-basic",
            plainTitle = "Give a paw (and high-five)", originalTitle = "Paw",
            subtitle = "Paw on your hand on cue — handy for paw washing and nail trims",
            outcome = "Paw on hand on cue.",
            why = "Part trick, part practical: a dog that offers its paw is easy to wash, dry and trim nails on. Each paw has to be taught separately.",
            needs = listOf("Small soft treats"),
            kind = LessonKind.PRACTICE, minutes = 6,
            note = ""
        ),
        LessonGuide(
            id = "gd-lesson-lesson_feeding", programmeId = "gd-prog-puppy",
            plainTitle = "Wait for your food", originalTitle = "Feeding",
            subtitle = "No lunging at the bowl — eat only when you say “Eat”",
            outcome = "Wait, eat on “Eat”.",
            why = "Mealtimes happen every day, so they are free training. A puppy that waits for permission is calmer around food and learns self-control from day one.",
            needs = listOf("Your puppy's food bowl and food"),
            kind = LessonKind.PRACTICE, minutes = 7,
            note = ""
        ),
        LessonGuide(
            id = "gd-lesson-lesson_toilet_advanced", programmeId = "gd-prog-puppy",
            plainTitle = "Toilet training: pad first, then outside", originalTitle = "Toilet",
            subtitle = "From a pad by its bed, to a pad by the door, to outside with no pad",
            outcome = "Pad, then outside.",
            why = "Puppies toilet as soon as they wake up. This lesson uses that pattern instead of fighting it, moving the “right place” step by step from indoors to outdoors.",
            needs = listOf("Toilet pads", "Two low boxes or partitions (about 40–50 cm high)"),
            kind = LessonKind.PRACTICE, minutes = 7,
            note = ""
        ),
        LessonGuide(
            id = "gd-lesson-lesson_collar", programmeId = "gd-prog-puppy",
            plainTitle = "Accepting a collar", originalTitle = "Collar",
            subtitle = "Head through the collar willingly, chasing a treat",
            outcome = "Head through collar willingly.",
            why = "A puppy that fights the collar makes every walk start with a battle. Making the collar predict treats prevents that from the first day.",
            needs = listOf("A light collar that fits your puppy", "Small soft treats"),
            kind = LessonKind.PRACTICE, minutes = 6,
            note = ""
        ),
        LessonGuide(
            id = "gd-lesson-lesson_come_start", programmeId = "gd-prog-puppy",
            plainTitle = "First walks: follow me", originalTitle = "Come on Leash",
            subtitle = "A puppy's first “come” — follow you for a treat, a few steps at a time",
            outcome = "Come for a treat, few steps.",
            why = "Puppies do not naturally understand why they should follow a person on a leash. This teaches following you is rewarding, before pulling habits form.",
            needs = listOf("Small soft treats", "A leash and collar"),
            kind = LessonKind.PRACTICE, minutes = 5,
            note = "The steps themselves use a treat lure and stepping backwards; the leash is the context, not something the steps describe handling."
        ),
        LessonGuide(
            id = "gd-lesson-lesson_come", programmeId = "gd-prog-behavior",
            plainTitle = "Come when called: first steps", originalTitle = "Come",
            subtitle = "Arm's-length recall — not yet distance, distractions or roads",
            outcome = "Arm's-length come. Not distance/roads.",
            why = "This is the first building block of a recall. On its own it does not bring a dog back from a road, another dog or danger, and it does not make off-leash walking safe.",
            needs = listOf("Small soft treats"),
            kind = LessonKind.PRACTICE, minutes = 5,
            note = "(PawCoach note: keep the leash on near roads and other dangers. A road-safe recall needs distance and distraction proofing that this lesson does not contain.)"
        ),
        LessonGuide(
            id = "gd-lesson-lesson_heel", programmeId = "gd-prog-behavior",
            plainTitle = "Heel: walk right beside me", originalTitle = "Heel",
            subtitle = "Close walking at your left side, following your treat hand",
            outcome = "Walk at left side on “Heel”.",
            why = "Heel is close walking at your left side. The source tip describes the finished picture as walking beside you unleashed with hands busy — these steps teach it on leash, following your treat hand.",
            needs = listOf("Small soft treats", "A leash to start with"),
            kind = LessonKind.PRACTICE, minutes = 5,
            note = ""
        ),
        LessonGuide(
            id = "gd-lesson-lesson_sit_advanced", programmeId = "gd-prog-behavior",
            plainTitle = "Sit and stay while I walk away", originalTitle = "Sit & Stay",
            subtitle = "Hold the sit as you step back further and further",
            outcome = "Hold sit as you step back.",
            why = "This is the real “stay”: self-control and waiting for you instead of following or wandering off — at doors, roads and when you need your hands free.",
            needs = listOf("Small soft treats"),
            kind = LessonKind.PRACTICE, minutes = 6,
            note = ""
        ),
        LessonGuide(
            id = "gd-lesson-lesson_dont_jump", programmeId = "gd-prog-behavior",
            plainTitle = "Greet people without jumping", originalTitle = "Don't jump",
            subtitle = "Four paws on the floor when you come home",
            outcome = "Greet, four paws down.",
            why = "Jumping up is a friendly greeting that knocks over children, dirties clothes and frightens visitors. This teaches a calm greeting instead.",
            needs = listOf("No equipment — practise at real greetings, indoors or out"),
            kind = LessonKind.PRACTICE, minutes = 6,
            note = ""
        ),
        LessonGuide(
            id = "gd-lesson-lesson_self_control", programmeId = "gd-prog-behavior",
            plainTitle = "Wait for “Take it”", originalTitle = "Self-control",
            subtitle = "Food in front of you is not yours until I say so",
            outcome = "Take only on “Take it”.",
            why = "Hand-feeding self-control practises waiting instead of grabbing from your hand. It is the companion skill to “No”; ground food and stealing are worked on in later lessons, not guaranteed by this one.",
            needs = listOf("Small soft treats or part of a meal, fed by hand"),
            kind = LessonKind.PRACTICE, minutes = 6,
            note = ""
        ),
        LessonGuide(
            id = "gd-lesson-lesson_stop_barking", programmeId = "gd-prog-behavior",
            plainTitle = "Bark at one sound only", originalTitle = "Stop barking",
            subtitle = "Reward barking at a chosen sound (e.g. the phone); ignore the rest",
            outcome = "Praised for barking at one chosen sound. Not quieter barking.",
            why = "If you want an alert dog without the noise, this teaches discrimination: this sound matters, those don't.",
            needs = listOf("Small soft treats", "A phone or chosen sound to practise with"),
            kind = LessonKind.PRACTICE, minutes = 5,
            note = "Title warning: this is not a general “stop barking” lesson. The steps deliberately reward barking at one chosen sound. Owners whose dog barks at everything need the Woofz barking courses, not this."
        ),
        LessonGuide(
            id = "gd-lesson-lesson_down_2", programmeId = "gd-prog-behavior",
            plainTitle = "Lie down and stay (part 2)", originalTitle = "Down (Part 2)",
            subtitle = "Hold the down while you move, step back, and walk away",
            outcome = "Hold down as you move away.",
            why = "A down-stay at a distance is how you park your dog safely while you open a gate, cross a road first, or deal with something ahead on the path.",
            needs = listOf("Small soft treats", "A leash — the source steps tie the dog to a tree or other object, then hide from its sight, if it keeps following you"),
            kind = LessonKind.PRACTICE, minutes = 4,
            note = "Do Lie down (part 1) in First commands first — this lesson assumes the down itself is already solid."
        ),
        LessonGuide(
            id = "gd-lesson-lesson_dont_bite", programmeId = "gd-prog-behavior-2",
            plainTitle = "Puppy mouthing: bite toys, not hands", originalTitle = "Don’t Bite",
            subtitle = "Redirect puppy mouthing to a toy — not a fix for adult biting",
            outcome = "Mouth toys, not hands. Adult biting/guarding: vet + behaviourist.",
            why = "Mouthing is normal puppy exploration and play, but it must be aimed at toys. Puppies under about 3 months should not be punished for it — redirection is the method here. (PawCoach note: hard bites, guarding, or an adult dog that bites are a different problem — vet check and a qualified behaviourist.)",
            needs = listOf("A selection of chew/play toys, always within reach"),
            kind = LessonKind.UNDERSTAND, minutes = 4,
            note = "Mostly owner behaviour, not a drill: the change is what you do with your hands and toys every day."
        ),
        LessonGuide(
            id = "gd-lesson-lesson_stop_chewing", programmeId = "gd-prog-behavior-2",
            plainTitle = "Chew your toys, not my things", originalTitle = "Stop Chewing",
            subtitle = "Why dogs chew, and how to redirect it without punishment",
            outcome = "Chew allowed things. No punishment after.",
            why = "Chewing is a natural need, especially in the first months; the lesson redirects it and manages access to forbidden items rather than punishing after the fact.",
            needs = listOf("Chew toys your dog is allowed to chew (supervise chewing — PawCoach note)", "Daily walks and play to burn energy"),
            kind = LessonKind.UNDERSTAND, minutes = 5,
            note = "Mostly owner behaviour and management, not a drill. Do not make toys out of old shoes or clothes — your dog cannot tell them from the real thing."
        ),
        LessonGuide(
            id = "gd-lesson-lesson_social_meeting", programmeId = "gd-prog-behavior-2",
            plainTitle = "Meeting other dogs on a walk", originalTitle = "Dog Meeting",
            subtitle = "Calm greetings, loose leash, and spotting stress signs",
            outcome = "Calm greeting only if neither stressed; leave if either is.",
            why = "You cannot avoid meeting other dogs on walks. Reading both dogs early is what prevents a greeting turning into a fight.",
            needs = listOf("A leash (kept loose)"),
            kind = LessonKind.UNDERSTAND, minutes = 8,
            note = "Observation and management, not a drill. (PawCoach note: if your dog lunges, snaps or cannot settle at a distance from other dogs, keep distance and get a qualified behaviourist — do not practise closer greetings.)"
        ),
        LessonGuide(
            id = "gd-lesson-lesson_stop_eating_from_ground", programmeId = "gd-prog-behavior-2",
            plainTitle = "Leave food on the ground", originalTitle = "Leave it",
            subtitle = "From a treat in your hand to food scattered on a walk",
            outcome = "Leave ground food on “No”.",
            why = "Scavenging can mean worms, infections or poisoning — dropped food and litter on walks are a real danger, not just bad manners.",
            needs = listOf("Small soft treats", "A leash for the outdoor stage"),
            kind = LessonKind.PRACTICE, minutes = 5,
            note = "Called “Leave it” in the pack, but the cue words taught are “No” and “Take it” — there is no “leave it” command in the steps. The source's final stage releases the dog from the leash around ground food; the outcome above stops at the on-leash stage — do not rush to the off-leash stage near real hazards. (PawCoach note.)"
        ),
        LessonGuide(
            id = "gd-lesson-lesson_muzzle", programmeId = "gd-prog-behavior-2",
            plainTitle = "Wear a muzzle happily", originalTitle = "Muzzle",
            subtitle = "Face into the muzzle for a treat, then wear it, then walk in it",
            outcome = "Face in muzzle, wear, walk.",
            why = "Muzzles are required on some transport and at some vets, and keep everyone safe if your dog is injured or frightened. A dog trained this way does not fight it when it matters.",
            needs = listOf("A muzzle (choosing type, sizing, pant/drink access and strap habituation are not taught here — the Woofz muzzle course covers them)", "Small soft treats that fit through/inside it"),
            kind = LessonKind.PRACTICE, minutes = 8,
            note = ""
        ),
        LessonGuide(
            id = "gd-lesson-lesson_learn_to_be_alone", programmeId = "gd-prog-socialization",
            plainTitle = "Staying home alone calmly", originalTitle = "Learning to be alone",
            subtitle = "One safe zone first, seconds alone, building to 10–15 minutes, then more zones",
            outcome = "Alone in one zone, to 10–15 minutes. Not a workday.",
            why = "Short, calm, gradually longer absences teach that you always come back. These steps reach 10–15 minutes in one zone, a few minutes out of the home, then supervised access to other zones — not a workday alone.",
            needs = listOf("Small soft treats", "Doors or gates to divide the home into zones", "A safe zone with nothing dangerous to chew", "A timer, and a camera or neighbour check (the source tips mention a timer; monitoring is a PawCoach addition)"),
            kind = LessonKind.PRACTICE, minutes = 6,
            note = "(PawCoach note: panic, self-injury or destruction when left needs a vet check and a qualified behaviourist — do not just extend the minutes. The source also refers large breeds to a Cage / Playpen Training lesson that is not in this course.)"
        ),
        LessonGuide(
            id = "gd-lesson-lesson_grooming", programmeId = "gd-prog-socialization",
            plainTitle = "Grooming without fear", originalTitle = "Grooming training",
            subtitle = "Comb, scissors, clipper and hairdryer become boring — then pleasant",
            outcome = "Tools, dryer — calm.",
            why = "Grooming is lifelong: brushing, clipping and drying. Starting early and positively prevents a dog that panics at the groomer or at home.",
            needs = listOf("A comb, scissors, clipper and hairdryer (cool/low setting)", "Small soft treats"),
            kind = LessonKind.PRACTICE, minutes = 6,
            note = ""
        ),
        LessonGuide(
            id = "gd-lesson-lesson_pulls_the_leash", programmeId = "gd-prog-socialization",
            plainTitle = "Stop pulling on the leash", originalTitle = "Stop Leash Pulling",
            subtitle = "Pulling stops the walk; walking near you pays",
            outcome = "Pulling stops walk. Near you pays.",
            why = "Pulling is self-rewarding: the dog pulls, you follow, it gets where it wanted. This breaks that loop — pulling gets nowhere, attention gets rewarded.",
            needs = listOf("A casual (not retractable) leash, 3–5 metres long — the source tip says a retractable leash itself trains pulling", "Small soft treats"),
            kind = LessonKind.PRACTICE, minutes = 5,
            note = ""
        ),
        LessonGuide(
            id = "gd-lesson-lesson_road_crossing", programmeId = "gd-prog-safety",
            plainTitle = "Stop at the road edge (on leash)", originalTitle = "Road crossing",
            subtitle = "“Road” means stop at the edge on leash; cross only on “Heel”",
            outcome = "On leash: stop at edge, cross on “Heel”.",
            why = "Pet dogs often have no fear of cars and may even associate them with trips. This builds a cued kerb-stop on leash — you stop first, check, then cross together. It is not uncued or off-leash road safety.",
            needs = listOf("A leash, short first then long", "Small soft treats", "A quiet road edge to start"),
            kind = LessonKind.PRACTICE, minutes = 5,
            note = "Always on leash in these steps (short, then long). (PawCoach note: never test this off-leash at a real road.)"
        ),
        LessonGuide(
            id = "gd-lesson-lesson_walk_without_leach", programmeId = "gd-prog-safety",
            plainTitle = "Fading the leash: to a trailing leash", originalTitle = "Walk without a leash",
            subtitle = "Fade leash tension only when heel, come and “No” are solid — leash stays on",
            outcome = "Leash tension faded. True off-leash not taught.",
            why = "A dog that bolts at a scare or runs into a road is in danger, so this fades leash tension in stages instead of one risky leap. The final stage is a trailing leash you can step on — true off-leash walking is not taught or promised here.",
            needs = listOf("A leash", "Small soft treats", "A collar with an address plate with your phone number (from the source steps)", "A safe area away from traffic to practise (PawCoach addition — the steps do not specify the area)"),
            kind = LessonKind.PRACTICE, minutes = 6,
            note = "Prerequisite, stated in the steps: heel, come and “No/Stop” must already be good before tension is faded. Do not start here — and do not read finishing this lesson as off-leash readiness."
        ),
        LessonGuide(
            id = "gd-lesson-lesson_fetch", programmeId = "gd-prog-games",
            plainTitle = "Fetch: chase it and bring it back", originalTitle = "Fetch",
            subtitle = "Throw, chase, return, drop — the full game",
            outcome = "Chase, return, drop.",
            why = "Fetch is exercise, play and training in one, and a dog that brings and drops toys is easy to play with anywhere.",
            needs = listOf("A toy your dog will chase and carry", "Small soft treats"),
            kind = LessonKind.PRACTICE, minutes = 5,
            note = "Order warning: this lesson assumes “Bring it” and “Take it / Drop it”, which are the next two lessons in the course. Do those first, then come back to Fetch."
        ),
        LessonGuide(
            id = "gd-lesson-lesson_take_drop", programmeId = "gd-prog-games",
            plainTitle = "Take it and drop it", originalTitle = "Take It & Drop It",
            subtitle = "Pick up a toy on cue, and give it up on cue",
            outcome = "Take and drop on cue. Guarding/snapping: behaviourist; never wrestle items away.",
            why = "“Drop it” practises giving up a toy for a treat. (PawCoach note: a dog that guards food or objects, stiffens or snaps over them needs a qualified behaviourist — do not reach into its mouth or wrestle items away.)",
            needs = listOf("A toy", "Small soft treats"),
            kind = LessonKind.PRACTICE, minutes = 6,
            note = ""
        ),
        LessonGuide(
            id = "gd-lesson-lesson_bring", programmeId = "gd-prog-games",
            plainTitle = "Bring it to me", originalTitle = "Bring it",
            subtitle = "Carry the toy back to you and drop it for a treat",
            outcome = "Carry toy back, drop it.",
            why = "Bringing is the middle of fetch: carrying a toy back to you instead of running off with it.",
            needs = listOf("A toy", "Small soft treats"),
            kind = LessonKind.PRACTICE, minutes = 6,
            note = ""
        ),
        LessonGuide(
            id = "gd-lesson-lesson_jump", programmeId = "gd-prog-games",
            plainTitle = "Jump over a hurdle", originalTitle = "Jump",
            subtitle = "A small jump on cue, rewarded on landing",
            outcome = "Jump low hurdle on cue. Fit, grown dogs.",
            why = "A fun, athletic trick for a fit, grown dog — and a building block for agility-style games.",
            needs = listOf("A stick or low hurdle", "Small soft treats"),
            kind = LessonKind.PRACTICE, minutes = 5,
            note = "For advanced, physically mature dogs. Keep the hurdle low; do not jump young puppies or dogs with joint problems."
        ),
        LessonGuide(
            id = "gd-lesson-lesson_sit_pretty", programmeId = "gd-prog-games",
            plainTitle = "Sit pretty: sit up and beg", originalTitle = "Sit Pretty",
            subtitle = "Balance sitting on hind legs, front paws up",
            outcome = "Sit on hind legs, supported.",
            why = "A classic cute trick. Usually easier for small dogs, and Paw must be known first (source tip).",
            needs = listOf("Small soft treats"),
            kind = LessonKind.PRACTICE, minutes = 7,
            note = "(PawCoach note: keep repetitions short and stop if your dog struggles to balance; skip it for dogs with back or joint problems.)"
        ),
        LessonGuide(
            id = "gd-lesson-lesson_tug", programmeId = "gd-prog-games",
            plainTitle = "Tug with rules", originalTitle = "Tug",
            subtitle = "Pull on cue, let go on “Drop it”, get rewarded",
            outcome = "Tug, drop on cue.",
            why = "Tug is great play and exercise when it has an on/off switch: take, tug and drop on cue.",
            needs = listOf("A sturdy tug toy", "Small soft treats"),
            kind = LessonKind.PRACTICE, minutes = 7,
            note = ""
        ),
        LessonGuide(
            id = "gd-lesson-lesson_shame", programmeId = "gd-prog-games-2",
            plainTitle = "“Shame”: paw over your face", originalTitle = "Shame",
            subtitle = "The cover-your-face trick, taught with a bit of tape",
            outcome = "Paw face on “Shame”.",
            why = "Pure trick, no practical purpose — but like all training it builds focus, patience and your bond.",
            needs = listOf("A small piece of sticky tape", "Small soft treats"),
            kind = LessonKind.PRACTICE, minutes = 5,
            note = "Uses tape on the nose to trigger the pawing. Keep it brief and gentle, and stop if your dog is distressed by it."
        ),
        LessonGuide(
            id = "gd-lesson-lesson_hold_on_nose", programmeId = "gd-prog-games-2",
            plainTitle = "Balance a treat on your nose", originalTitle = "Hold on nose",
            subtitle = "Hold still with food on your nose until released",
            outcome = "Treat on nose, wait for release.",
            why = "A patience trick: impulse control dressed as a party piece. A dog that can ignore food on its own nose can ignore a lot.",
            needs = listOf("Small soft treats", "A dog that is not hungry, walked before training (source tip)"),
            kind = LessonKind.PRACTICE, minutes = 5,
            note = ""
        ),
        LessonGuide(
            id = "gd-lesson-lesson_snoot", programmeId = "gd-prog-games-2",
            plainTitle = "Snoot: nose through the ring", originalTitle = "Snoot",
            subtitle = "Push your muzzle through a ring made by my hands — and wait",
            outcome = "Muzzle through hand ring, wait.",
            why = "A cute trick with a practical side: a dog happy to put its face into a ring accepts a muzzle much faster.",
            needs = listOf("Small soft treats"),
            kind = LessonKind.PRACTICE, minutes = 6,
            note = "The steps spell the cue both “Snoop” and “Snoot” — pick one word and use it consistently."
        )
    )

    private val programmesById: Map<String, ProgrammeGuide> =
        programmeList.associateBy { it.id }
    private val lessonsById: Map<String, LessonGuide> =
        lessonList.associateBy { it.id }
}
