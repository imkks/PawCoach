package com.krish.pawcoach

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.krish.pawcoach.data.ContentLoader
import com.krish.pawcoach.data.ContentPack
import com.krish.pawcoach.data.DiaryEntry
import com.krish.pawcoach.data.DogProfile
import com.krish.pawcoach.data.DogProgress
import com.krish.pawcoach.data.Logic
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

    private fun mutate(transform: (UserState) -> UserState) {
        _state.update { it.copy(user = transform(it.user)) }
        val snapshot = _state.value
        viewModelScope.launch { try { store.save(snapshot.user) } catch (e: Exception) { } }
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

    private fun newDog(
        name: String, breed: String, ageGroup: String, size: String,
        goals: List<String>, issues: List<String>, minutesPerDay: Int
    ): DogProfile {
        val content = _state.value.content
        return DogProfile(
            id = UUID.randomUUID().toString(),
            name = name.ifBlank { "Buddy" }, breed = breed, ageGroup = ageGroup, size = size,
            goals = goals, issues = issues, minutesPerDay = minutesPerDay,
            programmeId = Logic.chooseProgramme(ageGroup, goals, issues, content)
        )
    }

    fun completeOnboarding(
        name: String, breed: String, ageGroup: String, size: String,
        goals: List<String>, issues: List<String>, minutesPerDay: Int
    ) {
        val dog = newDog(name, breed, ageGroup, size, goals, issues, minutesPerDay)
        val today = Logic.todayEpochDay()
        mutate { user ->
            user.copy(
                onboarded = true, demo = false,
                dogs = user.dogs + dog, activeDogId = dog.id,
                progress = user.progress + (dog.id to DogProgress()),
                reminders = user.reminders + Logic.seedReminders(_state.value.content, dog.id, today)
            )
        }
    }

    fun useDemo() {
        val demo = Logic.demoState(_state.value.content, Logic.todayEpochDay())
        mutate { demo.copy(darkMode = it.darkMode, premium = it.premium) }
    }

    fun addDog(name: String, breed: String, ageGroup: String, size: String, minutesPerDay: Int) {
        val dog = newDog(name, breed, ageGroup, size, emptyList(), emptyList(), minutesPerDay)
        val today = Logic.todayEpochDay()
        mutate { user ->
            user.copy(
                onboarded = true,
                dogs = user.dogs + dog, activeDogId = dog.id,
                progress = user.progress + (dog.id to DogProgress()),
                reminders = user.reminders + Logic.seedReminders(_state.value.content, dog.id, today)
            )
        }
    }

    fun switchDog(id: String) = mutate { it.copy(activeDogId = id) }

    private fun updateProgress(transform: (DogProgress) -> DogProgress) {
        mutate { user ->
            val dog = user.activeDog() ?: return@mutate user
            user.copy(progress = user.progress + (dog.id to transform(user.progressOf(dog.id))))
        }
    }

    fun completeLesson(lessonId: String, feedback: String) {
        val lesson = _state.value.content.lesson(lessonId) ?: return
        val today = Logic.todayEpochDay()
        updateProgress { p ->
            val withStamps = Logic.awardSession(Logic.updatedStreak(p, today), lesson, feedback, today)
            withStamps.copy(stamps = withStamps.stamps + Logic.stampsFor(withStamps, _state.value.content))
        }
    }

    fun toggleFavourite(id: String) = updateProgress { p ->
        p.copy(favourites = if (id in p.favourites) p.favourites - id else p.favourites + id)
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
