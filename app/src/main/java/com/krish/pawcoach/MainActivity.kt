package com.krish.pawcoach

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import com.krish.pawcoach.ui.Route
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
import com.krish.pawcoach.ui.theme.PawColors
import com.krish.pawcoach.ui.theme.PawTheme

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
            val stack = remember { mutableStateListOf<Route>() }
            LaunchedEffect(ui.loaded) {
                if (stack.isEmpty()) {
                    stack.add(if (ui.user.onboarded) Route.Main(Tab.Today) else Route.Onboarding)
                }
            }
            if (stack.isEmpty()) { Splash(); return@Surface }

            val nav: (Route) -> Unit = { route ->
                when (route) {
                    is Route.Main -> { stack.clear(); stack.add(route) }
                    Route.PlanSummary -> { stack.clear(); stack.add(route) }
                    Route.Onboarding -> { stack.clear(); stack.add(route) }
                    else -> if (stack.lastOrNull() != route) stack.add(route)
                }
            }
            val back: () -> Unit = { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
            BackHandler(enabled = stack.size > 1) { back() }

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
                            Route.Exam -> ExamScreen(vm, nav, back)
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
                }
                if (current is Route.Main) {
                    PawBottomBar(currentTab = current.tab, onTab = { nav(Route.Main(it)) })
                }
            }
        }
    }
}

@Composable
private fun Splash() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            DogIllustration(modifier = Modifier.size(180.dp), seed = 0, happy = true)
            Spacer(Modifier.height(16.dp))
            Text("PawCoach", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            Text(
                "Train anywhere. No account, no signal needed.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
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
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(12.dp, RoundedCornerShape(32.dp))
                .clip(RoundedCornerShape(32.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { (tab, icon) ->
                val selected = tab == currentTab
                val scale by animateFloatAsState(
                    targetValue = if (selected) 1.12f else 1f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                    label = "tabScale"
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(24.dp))
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onTab(tab)
                        }
                        .semantics {
                            role = Role.Tab
                            this.selected = selected
                            contentDescription = tab.name
                        }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (tab == Tab.Dog) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .scale(scale)
                                .shadow(8.dp, CircleShape)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(listOf(PawColors.Teal, PawColors.Amber))
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            PawPrint(modifier = Modifier.size(26.dp), color = PawColors.Cream)
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .scale(scale)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surface
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            PawIcon(
                                name = icon,
                                modifier = Modifier.size(26.dp),
                                tint = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        tab.name,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
