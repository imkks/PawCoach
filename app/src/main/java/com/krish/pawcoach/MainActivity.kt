package com.krish.pawcoach

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.krish.pawcoach.data.CurriculumPath
import com.krish.pawcoach.platform.AutoDownloads
import com.krish.pawcoach.ui.Route
import com.krish.pawcoach.ui.NavStack
import com.krish.pawcoach.ui.Tab
import com.krish.pawcoach.ui.art.DogIllustration
import com.krish.pawcoach.ui.art.PawIcon
import com.krish.pawcoach.ui.art.PawIconName
import com.krish.pawcoach.ui.art.PawPrint
import com.krish.pawcoach.ui.screens.ArticleScreen
import com.krish.pawcoach.ui.screens.BreedScreen
import com.krish.pawcoach.ui.screens.CareScreen
import com.krish.pawcoach.ui.screens.DogScreen
import com.krish.pawcoach.ui.screens.ExamScreen
import com.krish.pawcoach.ui.screens.OnboardingScreen
import com.krish.pawcoach.ui.screens.PaywallScreen
import com.krish.pawcoach.ui.screens.PlanSummaryScreen
import com.krish.pawcoach.ui.screens.ProgrammeDetailScreen
import com.krish.pawcoach.ui.screens.SessionScreen
import com.krish.pawcoach.ui.screens.SettingsScreen
import com.krish.pawcoach.ui.screens.SolverScreen
import com.krish.pawcoach.ui.screens.TodayScreen
import com.krish.pawcoach.ui.screens.ToolsScreen
import com.krish.pawcoach.ui.screens.TrainScreen
import com.krish.pawcoach.ui.screens.WalkScreen
import com.krish.pawcoach.ui.theme.LocalPawTokens
import com.krish.pawcoach.ui.theme.PawIcons
import com.krish.pawcoach.ui.theme.PawRadius
import com.krish.pawcoach.ui.theme.PawTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { PawCoachApp() }
    }
}

@Composable
fun PawCoachApp(vm: PawViewModel = viewModel()) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val systemDark = isSystemInDarkTheme()
    val dark = when (ui.user.darkMode) { 1 -> false; 2 -> true; else -> systemDark }

    PawTheme(dark = dark) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            if (!ui.loaded) {
                Splash()
                return@Surface
            }
            // Auto-download: packs fetch themselves after onboarding /
            // first launch, path courses first. Wi-Fi only by default.
            val context = LocalContext.current
            val activeDog = ui.user.activeDog()
            LaunchedEffect(ui.user.onboarded, activeDog?.programmeId, activeDog?.ageGroup) {
                if (ui.user.onboarded && activeDog != null) {
                    val path = CurriculumPath.queueForAnchor(
                        activeDog.programmeId,
                        CurriculumPath.bandOf(activeDog.ageGroup)
                    )
                    withContext(Dispatchers.IO) { AutoDownloads.ensure(context, path) }
                }
            }
            // Saveable stack: rotation / process death restore the tab
            // and route the owner was on, not a dump back at Today.
            val stack = rememberSaveable(
                saver = listSaver(
                    save = { NavStack.encode(it) },
                    restore = {
                        mutableStateListOf<Route>().apply {
                            addAll(NavStack.decode(it))
                        }
                    }
                )
            ) { mutableStateListOf<Route>() }
            // Per-route saveable state (scroll, session reps/page, video
            // position) survives tab switches and leaving/returning,
            // because only the top route is composed. Onboarding and
            // PlanSummary are excluded: a retained onboarding step=8
            // would re-submit and create a duplicate dog.
            val routeStateHolder = rememberSaveableStateHolder()
            LaunchedEffect(ui.loaded) {
                if (stack.isEmpty()) {
                    stack.add(if (ui.user.onboarded) Route.Main(Tab.Today) else Route.Onboarding)
                }
            }
            if (stack.isEmpty()) { Splash(); return@Surface }

            val nav: (Route) -> Unit = { route ->
                val next = NavStack.push(stack.toList(), route)
                stack.clear(); stack.addAll(next)
            }
            val back: () -> Unit = {
                val next = NavStack.back(stack.toList())
                stack.clear(); stack.addAll(next)
            }
            BackHandler(enabled = NavStack.canGoBack(stack.toList())) { back() }

            val current = stack.last()
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .statusBarsPadding()
                ) {
                    AnimatedContent(
                        targetState = current,
                        transitionSpec = {
                            (fadeIn() + slideInHorizontally { it / 12 }) togetherWith
                                (fadeOut() + slideOutHorizontally { -it / 12 })
                        },
                        label = "route"
                    ) { route ->
                        if (route == Route.Onboarding || route == Route.PlanSummary) {
                            RouteContent(vm, route, nav, back)
                        } else {
                            routeStateHolder.SaveableStateProvider(
                                key = NavStack.encode(listOf(route)).first()
                            ) {
                                RouteContent(vm, route, nav, back)
                            }
                        }
                    }
                }
                if (current is Route.Main) {
                    PawBottomBar(currentTab = current.tab, onTab = { nav(Route.Main(it)) })
                }
            }
        }
    }
}

@Composable
private fun RouteContent(
    vm: PawViewModel,
    route: Route,
    nav: (Route) -> Unit,
    back: () -> Unit
) {
    when (route) {
        Route.Onboarding -> OnboardingScreen(vm, nav)
        Route.PlanSummary -> PlanSummaryScreen(vm, nav)
        is Route.Main -> when (route.tab) {
            Tab.Today -> TodayScreen(vm, nav)
            Tab.Train -> TrainScreen(vm, nav)
            Tab.Dog -> DogScreen(vm, nav)
            Tab.Care -> CareScreen(vm, nav)
            Tab.Tools -> ToolsScreen(vm, nav)
        }
        is Route.ProgrammeDetail -> ProgrammeDetailScreen(vm, route.id, nav, back)
        is Route.Session -> SessionScreen(vm, route.lessonId, nav, back)
        is Route.SolverDetail -> SolverScreen(vm, route.id, nav, back)
        is Route.ArticleDetail -> ArticleScreen(vm, route.id, nav, back)
        is Route.BreedDetail -> BreedScreen(vm, route.id, nav, back)
        is Route.Exam -> ExamScreen(vm, nav, back, programmeId = route.programmeId, examId = route.examId)
        Route.Paywall -> PaywallScreen(vm, nav, back)
        Route.Settings -> SettingsScreen(vm, nav, back)
        Route.Walk -> WalkScreen(vm, nav, back)
        Route.PackManager -> com.krish.pawcoach.ui.screens.PackManagerRoute(vm, back)
        Route.Search -> com.krish.pawcoach.ui.screens.CatalogueSearchRoute(vm, nav, back)
        Route.Collections -> com.krish.pawcoach.ui.screens.CollectionsRoute(vm, nav, back)
        Route.PuppyCalendar -> com.krish.pawcoach.ui.screens.PuppyCalendarRoute(vm, nav, back)
        Route.BehaviourDiary -> com.krish.pawcoach.ui.screens.BehaviourDiaryRoute(vm, back)
        Route.Games -> com.krish.pawcoach.ui.screens.GamesRoute(vm, back)
        Route.BreedId -> com.krish.pawcoach.ui.screens.BreedIdRoute(vm, nav, back)
        Route.FamilyShare -> com.krish.pawcoach.ui.screens.FamilyShareRoute(vm, back)
        Route.Moments -> com.krish.pawcoach.ui.screens.MomentsRoute(vm, back)
        Route.TrainerAudio -> com.krish.pawcoach.ui.screens.TrainerAudioRoute(vm, back)
        Route.WellnessTrends -> com.krish.pawcoach.ui.screens.WellnessTrendsRoute(vm, back)
        is Route.LessonVideo -> com.krish.pawcoach.ui.screens.LessonVideoRoute(vm, route.lessonId, nav, back)
    }
}

@Composable
private fun Splash() {
    val tokens = LocalPawTokens.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.deepSurface),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            DogIllustration(modifier = Modifier.size(176.dp), seed = 0, happy = true)
            Spacer(Modifier.height(16.dp))
            Text(
                "PawCoach",
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Medium,
                color = tokens.onDeepSurface
            )
            Spacer(Modifier.height(12.dp))
            // The lead line, once: berry line, clip dot at the head.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(width = 48.dp, height = 2.dp)
                        .background(tokens.signalBright)
                )
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(tokens.signalBright)
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "Train anywhere. No account, no signal needed.",
                style = MaterialTheme.typography.bodyLarge,
                color = tokens.onDeepSurface.copy(alpha = 0.75f)
            )
        }
    }
}

@Composable
private fun PawBottomBar(currentTab: Tab, onTab: (Tab) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val tabs = listOf(
        Tab.Today to PawIconName.Today,
        Tab.Train to PawIconName.Train,
        Tab.Dog to PawIconName.Dog,
        Tab.Care to PawIconName.Care,
        Tab.Tools to PawIconName.Tools
    )
    val tokens = LocalPawTokens.current
    val barShape = RoundedCornerShape(PawRadius.card)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(barShape)
                .background(tokens.surface)
                .border(1.dp, tokens.hairline, barShape)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { (tab, icon) ->
                val selected = tab == currentTab
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(PawRadius.control))
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onTab(tab)
                        }
                        .semantics {
                            role = Role.Tab
                            this.selected = selected
                            contentDescription = tab.name
                        }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 48.dp, height = 32.dp)
                            .clip(RoundedCornerShape(PawRadius.control))
                            .background(
                                if (selected) tokens.signalSoft else tokens.surface
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (tab == Tab.Dog) {
                            PawPrint(
                                modifier = Modifier.size(PawIcons.size),
                                color = if (selected) tokens.signal else tokens.quiet
                            )
                        } else {
                            PawIcon(
                                name = icon,
                                modifier = Modifier.size(PawIcons.size),
                                tint = if (selected) tokens.signal else tokens.quiet
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        tab.name,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                        color = if (selected) tokens.ink else tokens.quiet
                    )
                }
            }
        }
    }
}
