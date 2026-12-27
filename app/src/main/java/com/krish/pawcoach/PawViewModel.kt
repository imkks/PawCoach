package com.krish.pawcoach

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.krish.pawcoach.data.ContentLoader
import com.krish.pawcoach.data.ContentPack
import com.krish.pawcoach.data.CurriculumPath
import com.krish.pawcoach.data.DiaryEntry
import com.krish.pawcoach.data.DogProfile
import com.krish.pawcoach.data.DogProgress
import com.krish.pawcoach.data.Logic
import com.krish.pawcoach.data.PlanRecommendation
import com.krish.pawcoach.data.PlanV2
import com.krish.pawcoach.data.QuizAnswers
import com.krish.pawcoach.data.PawStore
import com.krish.pawcoach.data.Reminder
import com.krish.pawcoach.data.UserState
import com.krish.pawcoach.data.WalkRecord
import com.krish.pawcoach.data.WeightEntry
import com.krish.pawcoach.data.WellnessEntry
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AppUiState(
    val content: ContentPack = ContentPack(),
    val user: UserState = UserState(),
    val loaded: Boolean = false
)

class PawViewModel(app: Application) : AndroidViewModel(app) {
    private val store = PawStore(app)
    private val _state = MutableStateFlow(AppUiState())
    val state: StateFlow<AppUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val content = ContentLoader.load(app)
            val saved = try { store.userFlow.first() } catch (e: Exception) { null }
            _state.value = AppUiState(content = content, user = saved ?: UserState(), loaded = true)
            mirrorWidget(_state.value)
        }
    }

    // Saves are chained in mutation order. Launching one coroutine per
    // mutation let two rapid course actions (complete lesson -> toggle
    // solver day, double-tapped hearts) reach DataStore out of order,
    // so the older snapshot could overwrite the newer progress and a
    // completed lesson silently became incomplete again on restart.
    private var saveChain: kotlinx.coroutines.Job? = null

    private fun mutate(transform: (UserState) -> UserState) {
        _state.update { it.copy(user = transform(it.user)) }
        val snapshot = _state.value
        val previous = saveChain
        saveChain = viewModelScope.launch {
            previous?.join()
            try { store.save(snapshot.user) } catch (e: Exception) { }
        }
        mirrorWidget(snapshot)
    }

    private fun mirrorWidget(ui: AppUiState) {
        try {
            val dog = ui.user.activeDog()
            val progress = ui.user.activeProgress()
            val next = dog?.let { Logic.nextLesson(ui.content, it, progress) }
            getApplication<Application>()
                .getSharedPreferences("paw_widget", Context.MODE_PRIVATE).edit()
                .putInt("streak", progress.streak)
                .putInt("points", progress.points)
                .putString("dogName", dog?.name ?: "PawCoach")
                .putString("nextLesson", next?.title ?: "All caught up")
                .apply()
        } catch (e: Exception) { }
    }

    /**
     * Onboarding answers -> real plan (PlanV2 curated GoDog-path rules with
     * Woofz solvers/commands attached). The chosen programme and daily
     * minutes persist on the profile; attached solvers persist as
     * DogProgress.solverDays keys with no days checked yet, so Today/Train
     * solver progress starts from the plan the owner was shown.
     */
    private fun newDog(
        name: String, breed: String, ageGroup: String, size: String,
        goals: List<String>, issues: List<String>, minutesPerDay: Int
    ): Pair<DogProfile, PlanRecommendation> {
        val content = _state.value.content
        val dogName = name.ifBlank { "Buddy" }
        val plan = PlanV2.recommendPlan(
            QuizAnswers(
                dogName = dogName, breed = breed, ageGroup = ageGroup, size = size,
                goals = goals, issues = issues, minutesPerDay = minutesPerDay
            ),
            content
        )
        val dog = DogProfile(
            id = UUID.randomUUID().toString(),
            name = dogName, breed = breed, ageGroup = ageGroup, size = size,
            goals = goals, issues = issues, minutesPerDay = plan.dailyMinutes,
            programmeId = plan.programmeId
        )
        return dog to plan
    }

    fun completeOnboarding(
        name: String, breed: String, ageGroup: String, size: String,
        goals: List<String>, issues: List<String>, minutesPerDay: Int
    ) {
        val (dog, plan) = newDog(name, breed, ageGroup, size, goals, issues, minutesPerDay)
        val today = Logic.todayEpochDay()
        mutate { user ->
            user.copy(
                onboarded = true, demo = false,
                dogs = user.dogs + dog, activeDogId = dog.id,
                progress = user.progress + (dog.id to DogProgress(
                    solverDays = PlanV2.initialSolverDays(plan)
                )),
                reminders = user.reminders + Logic.seedReminders(_state.value.content, dog.id, today)
            )
        }
    }

    fun useDemo() {
        val demo = Logic.demoState(_state.value.content, Logic.todayEpochDay())
        mutate { demo.copy(darkMode = it.darkMode, premium = it.premium) }
    }

    fun addDog(name: String, breed: String, ageGroup: String, size: String, minutesPerDay: Int) {
        val (dog, plan) = newDog(name, breed, ageGroup, size, emptyList(), emptyList(), minutesPerDay)
        val today = Logic.todayEpochDay()
        mutate { user ->
            user.copy(
                onboarded = true,
                dogs = user.dogs + dog, activeDogId = dog.id,
                progress = user.progress + (dog.id to DogProgress(
                    solverDays = PlanV2.initialSolverDays(plan)
                )),
                reminders = user.reminders + Logic.seedReminders(_state.value.content, dog.id, today)
            )
        }
    }

    fun switchDog(id: String) = mutate { user ->
        // A stale id must not strand the app with no active dog (Today
        // would fall back to the onboarding door mid-course).
        if (user.dogs.any { it.id == id }) user.copy(activeDogId = id) else user
    }

    private fun updateProgress(transform: (DogProgress) -> DogProgress) {
        mutate { user ->
            val dog = user.activeDog() ?: return@mutate user
            user.copy(progress = user.progress + (dog.id to transform(user.progressOf(dog.id))))
        }
    }

    fun completeLesson(lessonId: String, feedback: String) {
        val lesson = _state.value.content.lesson(lessonId) ?: return
        // Placeholder lessons cannot be completed and award nothing (P0-6).
        if (com.krish.pawcoach.data.PlaceholderLessons.isPlaceholder(lesson)) return
        val content = _state.value.content
        val today = Logic.todayEpochDay()
        // P0 path integrity: when the dog's target course is finished, the
        // stored programme advances forward to the next queued course
        // (gap-fill included) instead of staying put while Today fell
        // back backwards. Foundations in front of the target keep the
        // anchor until the target itself is complete.
        mutate { user ->
            val dog = user.activeDog() ?: return@mutate user
            val p = user.progressOf(dog.id)
            val withStamps = Logic.awardSession(Logic.updatedStreak(p, today), lesson, feedback, today)
            val awarded = withStamps.copy(
                stamps = withStamps.stamps + Logic.stampsFor(withStamps, content))
            val advanced = CurriculumPath.advanceAnchor(
                dog.programmeId, CurriculumPath.bandOf(dog.ageGroup),
                content, awarded.completedLessons)
            user.copy(
                dogs = if (advanced == dog.programmeId) user.dogs
                    else user.dogs.map {
                        if (it.id == dog.id) it.copy(programmeId = advanced) else it
                    },
                progress = user.progress + (dog.id to awarded)
            )
        }
    }

    fun toggleFavourite(id: String) = updateProgress { p ->
        p.copy(favourites = if (id in p.favourites) p.favourites - id else p.favourites + id)
    }

    /**
     * Persist one solver assessment answer (option index per question,
     * -1 = unanswered) so safety branching survives leaving the screen.
     * Stored via the normal UserState/DataStore path in [updateProgress].
     */
    fun setSolverAnswer(solverId: String, questionIndex: Int, optionIndex: Int, questionCount: Int) {
        if (questionIndex < 0 || questionCount <= 0) return
        updateProgress { p ->
            val current = p.solverAnswers[solverId].orEmpty()
            val next = MutableList(maxOf(questionCount, current.size)) { i ->
                current.getOrElse(i) { -1 }
            }
            if (questionIndex < next.size) next[questionIndex] = optionIndex
            p.copy(solverAnswers = p.solverAnswers + (solverId to next.toList()))
        }
    }

    fun toggleSolverDay(solverId: String, day: Int) {
        val today = Logic.todayEpochDay()
        updateProgress { p ->
            val days = p.solverDays[solverId] ?: emptySet()
            val checkingOn = day !in days
            val base = Logic.updatedStreak(p, today)
            base.copy(
                solverDays = base.solverDays + (solverId to if (checkingOn) days + day else days - day),
                points = base.points + if (checkingOn) 5 else 0
            )
        }
    }

    fun recordExam(scorePercent: Int) = updateProgress { p ->
        val passed = Logic.examPassed(scorePercent)
        p.copy(
            examBest = maxOf(p.examBest, scorePercent),
            examPassed = p.examPassed || passed,
            stamps = if (passed) p.stamps + "exam-pass" else p.stamps,
            points = p.points + if (passed && !p.examPassed) 50 else 0
        )
    }

    fun addReminder(title: String, type: String, dueInDays: Int) {
        val dogId = _state.value.user.activeDog()?.id ?: return
        val reminder = Reminder(
            id = UUID.randomUUID().toString(), dogId = dogId, title = title, type = type,
            dueEpochDay = Logic.todayEpochDay() + dueInDays
        )
        mutate { it.copy(reminders = it.reminders + reminder) }
    }

    fun toggleReminder(id: String) = mutate { user ->
        user.copy(reminders = user.reminders.map { if (it.id == id) it.copy(done = !it.done) else it })
    }

    fun deleteReminder(id: String) = mutate { user ->
        user.copy(reminders = user.reminders.filterNot { it.id == id })
    }

    fun addDiary(title: String, note: String) {
        val dogId = _state.value.user.activeDog()?.id ?: return
        mutate {
            it.copy(diary = it.diary + DiaryEntry(UUID.randomUUID().toString(), dogId, Logic.todayEpochDay(), title, note))
        }
    }

    fun addWeight(kg: Double) {
        val dogId = _state.value.user.activeDog()?.id ?: return
        mutate {
            it.copy(weights = it.weights + WeightEntry(UUID.randomUUID().toString(), dogId, Logic.todayEpochDay(), kg))
        }
    }

    fun addWellness(answers: List<Int>) {
        val dogId = _state.value.user.activeDog()?.id ?: return
        val score = Logic.wellnessScore(answers)
        mutate {
            it.copy(wellness = it.wellness + WellnessEntry(UUID.randomUUID().toString(), dogId, Logic.todayEpochDay(), score, answers))
        }
    }

    fun incrementClicker() = updateProgress { it.copy(clickerCount = it.clickerCount + 1) }
    fun resetClicker() = updateProgress { it.copy(clickerCount = 0) }

    fun addWalk(seconds: Int, distanceMeters: Int, pee: Int, poo: Int, simulated: Boolean) {
        val dogId = _state.value.user.activeDog()?.id ?: return
        val today = Logic.todayEpochDay()
        val points = Logic.walkPoints(seconds, distanceMeters)
        mutate { user ->
            val p = Logic.updatedStreak(user.progressOf(dogId), today)
            user.copy(
                walks = user.walks + WalkRecord(
                    UUID.randomUUID().toString(), dogId, today, seconds, distanceMeters, pee, poo, points, simulated
                ),
                progress = user.progress + (dogId to p.copy(
                    points = p.points + points,
                    todayMinutes = p.todayMinutes + (seconds / 60).coerceAtLeast(1)
                ))
            )
        }
    }

    fun setPremium(v: Boolean) = mutate { it.copy(premium = v) }
    fun setDarkMode(v: Int) = mutate { it.copy(darkMode = v) }
    fun setNotifications(v: Boolean) = mutate { it.copy(notifications = v) }
    fun setLanguage(v: String) = mutate { it.copy(language = v) }
    fun resetAll() = mutate { UserState(darkMode = it.darkMode) }

    fun exportBackup(): String = Logic.encodeBackup(_state.value.user)

    fun importBackup(json: String): Boolean {
        val restored = Logic.decodeBackup(json) ?: return false
        mutate { restored }
        return true
    }
}
