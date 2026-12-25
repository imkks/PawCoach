package com.krish.pawcoach.ui

enum class Tab { Today, Train, Dog, Care, Tools }

sealed interface Route {
    data object Onboarding : Route
    data object PlanSummary : Route
    data class Main(val tab: Tab) : Route
    data class ProgrammeDetail(val id: String) : Route
    data class Session(val lessonId: String) : Route
    data class SolverDetail(val id: String) : Route
    data class ArticleDetail(val id: String) : Route
    data class BreedDetail(val id: String) : Route
    data object Exam : Route
    data object Paywall : Route
    data object Settings : Route
    data object Walk : Route
}
