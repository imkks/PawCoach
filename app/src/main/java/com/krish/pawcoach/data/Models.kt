package com.krish.pawcoach.data

// ---------- Content pack (seed today, Krish's Woofz/GoDog exports later) ----------
data class ContentMeta(val note: String = "", val version: String = "")
data class Programme(
    val id: String = "", val title: String = "", val category: String = "",
    val level: String = "", val days: Int = 0, val description: String = "",
    val colour: String = "#1B5E5A", val premium: Boolean = false,
    val lessonIds: List<String> = emptyList(), val outcomes: List<String> = emptyList(),
    // Woofz source wiring (P0-5): programme kind (common / troubleshooting /
    // course plan-step / command) and, for the 18 plan steps, the title of
    // the short exam Woofz attached to the step. Blank for GoDog/seed.
    val sourceType: String = "", val sourceExamTitle: String = ""
)
data class LessonStep(val title: String = "", val instruction: String = "", val reps: String = "", val tip: String = "")
data class Lesson(
    val id: String = "", val programmeId: String = "", val title: String = "",
    val category: String = "", val day: Int = 1, val minutes: Int = 5,
    val points: Int = 20, val premium: Boolean = false,
    val steps: List<LessonStep> = emptyList(), val tips: List<String> = emptyList()
)
data class CommandItem(val id: String = "", val name: String = "", val level: String = "", val minutes: Int = 3, val premium: Boolean = false, val how: String = "")
/**
 * One solver assessment question. [redFlagOptions] are option indices that
 * pause the protocol behind professional help; [cautionOptions] route to a
 * safety/management card before the protocol. [referral] is one of
 * "management", "vet-check", "vet", "behaviourist", "vet+behaviourist".
 * Populated by SolverSafety.enrichSolver (PawCoach-added, sign-off pending);
 * absent in the source pack, which is preserved verbatim.
 */
data class AssessmentQ(
    val q: String = "", val options: List<String> = emptyList(),
    val redFlagOptions: List<Int> = emptyList(),
    val cautionOptions: List<Int> = emptyList(),
    val referral: String = "management"
)
// lessonId (additive, Lane C): real lesson this protocol day is built from; "" if none.
data class ProtocolDay(val day: Int = 1, val title: String = "", val task: String = "", val lessonId: String = "")
data class Solver(
    val id: String = "", val title: String = "", val premium: Boolean = false,
    val assessment: List<AssessmentQ> = emptyList(),
    val protocol: List<ProtocolDay> = emptyList(), val safety: String = "",
    /**
     * Safety (and assessment triage) is never entitlement-gated, even when
     * [premium] gates the protocol days. Forced true on load; see
     * SolverSafety.isSafetyVisible / isProtocolLocked.
     */
    val safetyPaywallExempt: Boolean = true,
    /** Solver safety copy is PawCoach-added, not source-reviewed copy. */
    val safetyProvenance: String = ""
)
data class Article(
    val id: String = "", val title: String = "", val category: String = "",
    val minutes: Int = 4, val premium: Boolean = false,
    val takeaways: List<String> = emptyList(), val body: List<String> = emptyList()
) {
    // Woofz certificate templates ship in the pack as "articles"; they are not
    // reading material and must never appear in article/reading lists.
    val isCertificateTemplate: Boolean
        get() = category.equals("Certificates", ignoreCase = true) || id.startsWith("wz-cert-")
}
data class Breed(
    val id: String = "", val name: String = "", val size: String = "",
    val weight: String = "", val lifespan: String = "", val temperament: String = "",
    val energy: Int = 3, val trainability: Int = 3, val grooming: Int = 3, val barking: Int = 3,
    val care: String = "", val programmeId: String = ""
) {
    // Only enriched breeds (229 of 815) carry real trait ratings, marked by the
    // "Scores:" segment in care text. The rest ship fake 3/5 defaults and blank
    // temperament/care, which must not be shown as if they were real data.
    val hasEnrichedTraits: Boolean
        get() = care.contains("Scores:")
}
data class ExamQ(
    val q: String = "", val options: List<String> = emptyList(),
    val answerIndex: Int = 0, val explanation: String = "",
    // Woofz source wiring (P0-5): which short exam this question belongs to
    // and its order inside that exam. sourceType/imageUrl are absent from
    // the current pack (the converter dropped type + cover_url); they are
    // modelled so a restored pack can re-enable image questions.
    val sourceOrder: Int = 0, val sourceExamId: String = "",
    val sourceExamTitle: String = "", val sourceType: String = "",
    val imageUrl: String = ""
)
data class PuppyBand(val ageBand: String = "", val items: List<String> = emptyList())
data class ReminderSeed(val title: String = "", val type: String = "care", val dueInDays: Int = 7)

data class ContentPack(
    val meta: ContentMeta = ContentMeta(),
    val programmes: List<Programme> = emptyList(),
    val lessons: List<Lesson> = emptyList(),
    val commands: List<CommandItem> = emptyList(),
    val solvers: List<Solver> = emptyList(),
    val articles: List<Article> = emptyList(),
    val breeds: List<Breed> = emptyList(),
    val examQuestions: List<ExamQ> = emptyList(),
    val insights: List<String> = emptyList(),
    val puppySchedule: List<PuppyBand> = emptyList(),
    val remindersSeed: List<ReminderSeed> = emptyList()
) {
    fun programme(id: String?) = programmes.firstOrNull { it.id == id }
    fun lesson(id: String?) = lessons.firstOrNull { it.id == id }
    fun solver(id: String?) = solvers.firstOrNull { it.id == id }
    fun article(id: String?) = articles.firstOrNull { it.id == id }
    fun breed(id: String?) = breeds.firstOrNull { it.id == id }
    fun lessonsOf(p: Programme) = p.lessonIds.mapNotNull { lesson(it) }
    /** Articles safe to show in reading lists (certificate templates excluded). */
    fun readingArticles() = articles.filterNot { it.isCertificateTemplate }
}

// ---------- User state (all on-device) ----------
data class DogProfile(
    val id: String = "", val name: String = "", val breed: String = "",
    val ageGroup: String = "", val size: String = "",
    val goals: List<String> = emptyList(), val issues: List<String> = emptyList(),
    val minutesPerDay: Int = 10, val programmeId: String = ""
)
data class Reminder(val id: String = "", val dogId: String = "", val title: String = "", val type: String = "care", val dueEpochDay: Long = 0, val done: Boolean = false)
data class DiaryEntry(val id: String = "", val dogId: String = "", val epochDay: Long = 0, val title: String = "", val note: String = "")
data class WeightEntry(val id: String = "", val dogId: String = "", val epochDay: Long = 0, val kg: Double = 0.0)
data class WellnessEntry(val id: String = "", val dogId: String = "", val epochDay: Long = 0, val score: Int = 0, val answers: List<Int> = emptyList())
data class WalkRecord(
    val id: String = "", val dogId: String = "", val epochDay: Long = 0,
    val seconds: Int = 0, val distanceMeters: Int = 0,
    val pee: Int = 0, val poo: Int = 0, val points: Int = 0, val simulated: Boolean = true
)
data class DogProgress(
    val points: Int = 0, val streak: Int = 0, val lastActiveEpochDay: Long = -1,
    val todayEpochDay: Long = -1, val todayMinutes: Int = 0,
    val completedLessons: Set<String> = emptySet(),
    val feedback: Map<String, String> = emptyMap(),
    val favourites: Set<String> = emptySet(),
    val solverDays: Map<String, Set<Int>> = emptyMap(),
    /** Persisted solver assessment answers: solverId -> option index per question (-1 = unanswered). */
    val solverAnswers: Map<String, List<Int>> = emptyMap(),
    val examBest: Int = 0, val examPassed: Boolean = false,
    val stamps: Set<String> = emptySet(),
    val clickerCount: Int = 0
)
data class UserState(
    val onboarded: Boolean = false, val demo: Boolean = false,
    val premium: Boolean = false,
    val darkMode: Int = 0, // 0 system, 1 light, 2 dark
    val notifications: Boolean = true,
    val language: String = "en",
    val activeDogId: String = "",
    val dogs: List<DogProfile> = emptyList(),
    val progress: Map<String, DogProgress> = emptyMap(),
    val reminders: List<Reminder> = emptyList(),
    val diary: List<DiaryEntry> = emptyList(),
    val weights: List<WeightEntry> = emptyList(),
    val wellness: List<WellnessEntry> = emptyList(),
    val walks: List<WalkRecord> = emptyList()
) {
    fun activeDog(): DogProfile? = dogs.firstOrNull { it.id == activeDogId } ?: dogs.firstOrNull()
    fun progressOf(dogId: String): DogProgress = progress[dogId] ?: DogProgress()
    fun activeProgress(): DogProgress = activeDog()?.let { progressOf(it.id) } ?: DogProgress()
}
