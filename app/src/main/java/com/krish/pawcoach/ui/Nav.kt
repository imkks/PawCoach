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
    // Short exams (P0-5): no args = quiz catalogue; programmeId = that
    // programme's linked Woofz mini quiz; examId = one source exam.
    data class Exam(val programmeId: String? = null, val examId: String? = null) : Route
    data object Paywall : Route
    data object Settings : Route
    data object Walk : Route
    // v2 feature-complete routes (placeholder content where packs pending)
    data object PackManager : Route
    data object Search : Route
    data object Collections : Route
    data object PuppyCalendar : Route
    data object BehaviourDiary : Route
    data object Games : Route
    data object BreedId : Route
    data object FamilyShare : Route
    data object Moments : Route
    data object TrainerAudio : Route
    data object WellnessTrends : Route
    data class LessonVideo(val lessonId: String) : Route
}

/**
 * Back-stack policy for course navigation (v5 lane 1, 2026-12-27).
 *
 * The old policy in MainActivity was "push unless the top is already this
 * exact route". That made every lesson in a course its own stack entry:
 * Train -> Detail -> Session L1 -> (Next) Session L2 -> (Next) Session L3
 * -> (Next course) Detail B -> (Continue) Session ... grew without bound,
 * and system Back then unwound through the *start* of every finished
 * lesson (only the top route is composed, so a popped-to Session is
 * recreated fresh, not at its celebration). "Done today" (a plain back())
 * landed on the previous lesson/course instead of Today.
 *
 * This object is the single, pure, unit-tested replacement. MainActivity
 * must delegate to it (see v5-lanes/1-navigation.md for the exact patch):
 *
 *     val nav: (Route) -> Unit = { route ->
 *         val next = NavStack.push(stack.toList(), route)
 *         stack.clear(); stack.addAll(next)
 *     }
 *     val back: () -> Unit = {
 *         val next = NavStack.back(stack.toList())
 *         stack.clear(); stack.addAll(next)
 *     }
 *     BackHandler(enabled = NavStack.canGoBack(stack.toList())) { back() }
 *
 * Rules:
 *  - Root routes (Main / Onboarding / PlanSummary) reset the stack.
 *  - Exact duplicate on top is a no-op (double-tap guard).
 *  - Session over Session *replaces* the top: Next lesson / placeholder
 *    "next ready" is a hand-off inside one training visit, not a new
 *    place. Back from any lesson in the chain returns to wherever the
 *    chain started (Detail, Today, Search, Solver, PlanSummary).
 *  - ProgrammeDetail over Session is the course-complete hand-off: the
 *    finished Session is dropped, and a different ProgrammeDetail below
 *    it (the completed course) is replaced, so Back from the next course
 *    goes to Train/Today/Search — never back into the finished lesson.
 *    The same ProgrammeDetail below just pops the Session (returning to
 *    the course you came from).
 *  - LessonVideo is a leaf over a Session: pushing a Session or a
 *    ProgrammeDetail over it drops the video first (mark-complete in the
 *    player, then Next, must not strand the player in the stack).
 *  - Exam over Exam replaces (catalogue -> sitting is internal state;
 *    a second Exam route is a re-target, not a new place).
 *  - Cycle guard: pushing a route that is already in the stack below
 *    the top pops back to it instead of stacking a duplicate
 *    (Detail A -> Detail B -> Detail A, Article A -> B -> A, ...).
 *    Session/ProgrammeDetail hand-offs above run first, so a lesson
 *    chain can still revisit a lesson id it passed through.
 *  - Back at the PlanSummary root goes to Today instead of exiting the
 *    app (PlanSummary is a root after onboarding; the dog already has a
 *    plan, so Back must not throw the owner out).
 *  - Back at a non-Today tab root goes to Today; Back at Today (and at
 *    the onboarding welcome step, whose inner steps handle Back
 *    themselves) exits, as a root should. No root is a trap.
 */
object NavStack {

    fun push(stack: List<Route>, route: Route): List<Route> {
        when (route) {
            is Route.Main, Route.Onboarding, Route.PlanSummary -> return listOf(route)
            else -> Unit
        }
        if (stack.lastOrNull() == route) return stack

        var next = stack
        // Drop a leaf video player before hand-offs that leave the lesson.
        if ((route is Route.Session || route is Route.ProgrammeDetail) &&
            next.lastOrNull() is Route.LessonVideo
        ) {
            next = next.dropLast(1)
            if (next.lastOrNull() == route) return next
        }
        when {
            // Next lesson replaces the finished lesson.
            route is Route.Session && next.lastOrNull() is Route.Session ->
                return next.dropLast(1) + route
            // Course-complete hand-off out of a Session.
            route is Route.ProgrammeDetail && next.lastOrNull() is Route.Session -> {
                val below = next.dropLast(1)
                val top = below.lastOrNull()
                return when {
                    top == route -> below
                    top is Route.ProgrammeDetail -> below.dropLast(1) + route
                    else -> below + route
                }
            }
            route is Route.Exam && next.lastOrNull() is Route.Exam ->
                return next.dropLast(1) + route
            route is Route.LessonVideo && next.lastOrNull() is Route.LessonVideo ->
                return next.dropLast(1) + route
        }
        // Cycle guard: already in the stack -> pop back to it.
        val existing = next.indexOf(route)
        if (existing >= 0) return next.subList(0, existing + 1)
        return next + route
    }

    fun back(stack: List<Route>): List<Route> = when {
        stack.size > 1 -> stack.dropLast(1)
        stack.lastOrNull() == Route.PlanSummary -> listOf(Route.Main(Tab.Today))
        // Tab roots: Back lands on Today first, exits only from Today.
        (stack.lastOrNull() as? Route.Main)?.tab?.let { it != Tab.Today } == true ->
            listOf(Route.Main(Tab.Today))
        else -> stack
    }

    fun canGoBack(stack: List<Route>): Boolean =
        stack.size > 1 ||
            stack.lastOrNull() == Route.PlanSummary ||
            (stack.lastOrNull() as? Route.Main)?.tab?.let { it != Tab.Today } == true

    /**
     * Stack <-> strings, for rememberSaveable in MainActivity: rotation
     * and process death restore the tab/route the owner was on instead
     * of dumping them back at Today. Ids never contain '|'.
     */
    fun encode(stack: List<Route>): List<String> = stack.map { route ->
        when (route) {
            Route.Onboarding -> "onboarding"
            Route.PlanSummary -> "plan"
            is Route.Main -> "main|${route.tab.name}"
            is Route.ProgrammeDetail -> "programme|${route.id}"
            is Route.Session -> "session|${route.lessonId}"
            is Route.SolverDetail -> "solver|${route.id}"
            is Route.ArticleDetail -> "article|${route.id}"
            is Route.BreedDetail -> "breed|${route.id}"
            is Route.Exam -> "exam|${route.programmeId ?: ""}|${route.examId ?: ""}"
            Route.Paywall -> "paywall"
            Route.Settings -> "settings"
            Route.Walk -> "walk"
            Route.PackManager -> "packs"
            Route.Search -> "search"
            Route.Collections -> "collections"
            Route.PuppyCalendar -> "calendar"
            Route.BehaviourDiary -> "diary"
            Route.Games -> "games"
            Route.BreedId -> "breed-id"
            Route.FamilyShare -> "family"
            Route.Moments -> "moments"
            Route.TrainerAudio -> "audio"
            Route.WellnessTrends -> "wellness"
            is Route.LessonVideo -> "video|${route.lessonId}"
        }
    }

    fun decode(saved: List<String>): List<Route> = saved.mapNotNull { entry ->
        val parts = entry.split("|")
        val arg = parts.getOrNull(1).orEmpty()
        when (parts[0]) {
            "onboarding" -> Route.Onboarding
            "plan" -> Route.PlanSummary
            "main" -> Tab.entries.firstOrNull { it.name == arg }
                ?.let { Route.Main(it) }
            "programme" -> arg.takeIf { it.isNotBlank() }
                ?.let { Route.ProgrammeDetail(it) }
            "session" -> arg.takeIf { it.isNotBlank() }?.let { Route.Session(it) }
            "solver" -> arg.takeIf { it.isNotBlank() }?.let { Route.SolverDetail(it) }
            "article" -> arg.takeIf { it.isNotBlank() }?.let { Route.ArticleDetail(it) }
            "breed" -> arg.takeIf { it.isNotBlank() }?.let { Route.BreedDetail(it) }
            "exam" -> Route.Exam(
                programmeId = arg.takeIf { it.isNotBlank() },
                examId = parts.getOrNull(2)?.takeIf { it.isNotBlank() }
            )
            "paywall" -> Route.Paywall
            "settings" -> Route.Settings
            "walk" -> Route.Walk
            "packs" -> Route.PackManager
            "search" -> Route.Search
            "collections" -> Route.Collections
            "calendar" -> Route.PuppyCalendar
            "diary" -> Route.BehaviourDiary
            "games" -> Route.Games
            "breed-id" -> Route.BreedId
            "family" -> Route.FamilyShare
            "moments" -> Route.Moments
            "audio" -> Route.TrainerAudio
            "wellness" -> Route.WellnessTrends
            "video" -> arg.takeIf { it.isNotBlank() }?.let { Route.LessonVideo(it) }
            else -> null
        }
    }
}
