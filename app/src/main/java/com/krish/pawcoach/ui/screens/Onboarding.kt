package com.krish.pawcoach.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.krish.pawcoach.PawViewModel
import com.krish.pawcoach.data.Logic
import com.krish.pawcoach.ui.Route
import com.krish.pawcoach.ui.Tab
import com.krish.pawcoach.ui.art.CelebrationBurst
import com.krish.pawcoach.ui.art.DogIllustration
import com.krish.pawcoach.ui.art.PawIcon
import com.krish.pawcoach.ui.art.PawIconName
import com.krish.pawcoach.ui.art.PawPrint
import com.krish.pawcoach.ui.components.ChipPill
import com.krish.pawcoach.ui.components.EmptyState
import com.krish.pawcoach.ui.components.LockBadge
import com.krish.pawcoach.ui.components.PawCard
import com.krish.pawcoach.ui.components.PawProgressBar
import com.krish.pawcoach.ui.components.PrimaryButton
import com.krish.pawcoach.ui.components.SecondaryButton
import com.krish.pawcoach.ui.components.SelectableCard
import com.krish.pawcoach.ui.components.StatPill
import kotlinx.coroutines.delay

private data class Choice(val value: String, val subtitle: String, val icon: PawIconName)

@Composable
fun OnboardingScreen(vm: PawViewModel, nav: (Route) -> Unit) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current

    var step by remember { mutableIntStateOf(0) } // 0 welcome, 1..7 questions, 8 building
    var name by remember { mutableStateOf("") }
    var ageGroup by remember { mutableStateOf("") }
    var breed by remember { mutableStateOf("") }
    var customBreed by remember { mutableStateOf("") }
    var size by remember { mutableStateOf("") }
    var goals by remember { mutableStateOf<Set<String>>(emptySet()) }
    var issues by remember { mutableStateOf<Set<String>>(emptySet()) }
    var minutes by remember { mutableIntStateOf(10) }
    var buildingStage by remember { mutableIntStateOf(0) }
    var submitted by remember { mutableStateOf(false) }

    val effectiveBreed = customBreed.trim().ifBlank { breed }
    val canContinue = when (step) {
        1 -> name.trim().isNotEmpty()
        2 -> ageGroup.isNotEmpty()
        3 -> effectiveBreed.isNotEmpty()
        4 -> size.isNotEmpty()
        5 -> goals.isNotEmpty()
        6 -> issues.isNotEmpty()
        7 -> minutes > 0
        else -> true
    }

    LaunchedEffect(step) {
        if (step == 8 && !submitted) {
            buildingStage = 0
            repeat(4) { stage ->
                buildingStage = stage
                delay(450)
            }
            submitted = true
            vm.completeOnboarding(
                name = name.trim(),
                breed = effectiveBreed,
                ageGroup = ageGroup,
                size = size,
                goals = goals.toList(),
                issues = issues.filter { it != "None" },
                minutesPerDay = minutes
            )
            nav(Route.PlanSummary)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        if (step in 1..7) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        step -= 1
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .semantics { contentDescription = "Back to previous question" }
                ) {
                    PawIcon(PawIconName.Back, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.size(8.dp))
                PawProgressBar(progress = step / 7f, modifier = Modifier.weight(1f))
                Spacer(Modifier.size(12.dp))
                Text(
                    text = "$step of 7",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(20.dp))
        }

        AnimatedContent(
            targetState = step,
            transitionSpec = {
                (slideInHorizontally { it / 3 } + fadeIn()) togetherWith
                    (slideOutHorizontally { -it / 3 } + fadeOut())
            },
            label = "onboardingStep",
            modifier = Modifier.weight(1f)
        ) { current ->
            when (current) {
                0 -> WelcomeStep(
                    onStart = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        step = 1
                    },
                    onDemo = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        vm.useDemo()
                        nav(Route.Main(Tab.Today))
                    }
                )
                1 -> QuestionStep(
                    title = "Who are we training?",
                    subtitle = "We will use your dog's name in every session, reminder and celebration."
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { if (it.length <= 24) name = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Dog's name") },
                        placeholder = { Text("e.g. Milo") },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Next
                        )
                    )
                    Spacer(Modifier.height(16.dp))
                    PawCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            DogIllustration(modifier = Modifier.size(76.dp), seed = 1, happy = true)
                            Spacer(Modifier.size(14.dp))
                            Column {
                                Text(
                                    text = if (name.isBlank()) "A plan that feels personal" else "Hello, ${name.trim()}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Short daily sessions, built around real life — not long lectures.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                2 -> QuestionStep(
                    title = "How old is ${name.trim().ifBlank { "your dog" }}?",
                    subtitle = "Age changes session length, sleep needs and what to teach first."
                ) {
                    listOf(
                        Choice("Puppy", "Under 6 months — foundations and gentle exposure", PawIconName.Sparkle),
                        Choice("Young", "6–18 months — energy, impulse control, recall", PawIconName.Play),
                        Choice("Adult", "18 months to 7 years — polish and problem-solving", PawIconName.Target),
                        Choice("Senior", "7+ years — comfort, enrichment and easy wins", PawIconName.Heart)
                    ).forEach { choice ->
                        SelectableCard(
                            title = choice.value,
                            subtitle = choice.subtitle,
                            selected = ageGroup == choice.value,
                            icon = choice.icon,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                ageGroup = choice.value
                            }
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                }
                3 -> QuestionStep(
                    title = "What breed is ${name.trim().ifBlank { "your dog" }}?",
                    subtitle = "Breed tendencies help us pace training and care. Mixed breeds are very welcome."
                ) {
                    val breedNames = (ui.content.breeds.map { it.name } + listOf("Mixed breed", "Other"))
                        .distinct()
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(breedNames, key = { it }) { breedName ->
                            ChipPill(
                                text = breedName,
                                selected = breed == breedName && customBreed.isBlank(),
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    breed = breedName
                                    if (breedName != "Other") customBreed = ""
                                }
                            )
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    OutlinedTextField(
                        value = customBreed,
                        onValueChange = { if (it.length <= 40) customBreed = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Or type the breed / mix") },
                        placeholder = { Text("e.g. Golden x Poodle") },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Next
                        )
                    )
                    if (effectiveBreed.isNotEmpty() && effectiveBreed != "Other") {
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "Training for a $effectiveBreed — noted.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                4 -> QuestionStep(
                    title = "How big will ${name.trim().ifBlank { "your dog" }} be?",
                    subtitle = "Size helps with exercise, handling and equipment guidance."
                ) {
                    listOf(
                        Choice("Small", "Under 10 kg — pocket-sized, big opinions", PawIconName.Heart),
                        Choice("Medium", "10–25 kg — the versatile middle", PawIconName.Target),
                        Choice("Large", "Over 25 kg — gentle-giant manners matter", PawIconName.Star)
                    ).forEach { choice ->
                        SelectableCard(
                            title = choice.value,
                            subtitle = choice.subtitle,
                            selected = size == choice.value,
                            icon = choice.icon,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                size = choice.value
                            }
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                }
                5 -> QuestionStep(
                    title = "What would success look like?",
                    subtitle = "Pick as many as you like. Your first programme starts with the biggest win."
                ) {
                    listOf(
                        Choice("Calm walks", "Loose lead, check-ins, passing distractions", PawIconName.Walk),
                        Choice("Recall", "Come back first time, even at the park", PawIconName.Sound),
                        Choice("Tricks", "Fun skills that build focus and bonding", PawIconName.Sparkle),
                        Choice("Good manners", "Settle, greet politely, leave things alone", PawIconName.Heart),
                        Choice("Puppy basics", "Name, sit, handling and house rules", PawIconName.Today),
                        Choice("Less barking", "Quieter doorbells, windows and walks", PawIconName.Moon)
                    ).forEach { choice ->
                        SelectableCard(
                            title = choice.value,
                            subtitle = choice.subtitle,
                            selected = choice.value in goals,
                            icon = choice.icon,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                goals = if (choice.value in goals) goals - choice.value else goals + choice.value
                            }
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                }
                6 -> QuestionStep(
                    title = "Anything tricky right now?",
                    subtitle = "No judgement — every dog has a project. We will add solver protocols for these."
                ) {
                    listOf(
                        Choice("Barking", "At sounds, people, dogs or for attention", PawIconName.Sound),
                        Choice("Pulling", "Towards smells, dogs or everywhere", PawIconName.Walk),
                        Choice("Jumping", "On you, visitors or strangers", PawIconName.Play),
                        Choice("Chewing", "Furniture, shoes and forbidden treasures", PawIconName.Target),
                        Choice("Toilet", "House-soiling or slow toilet training", PawIconName.Calendar),
                        Choice("Separation", "Struggles being left alone", PawIconName.Heart),
                        Choice("None", "Smooth sailing so far", PawIconName.Check)
                    ).forEach { choice ->
                        SelectableCard(
                            title = choice.value,
                            subtitle = choice.subtitle,
                            selected = choice.value in issues,
                            icon = choice.icon,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                issues = when {
                                    choice.value == "None" -> setOf("None")
                                    choice.value in issues -> issues - choice.value
                                    else -> (issues - "None") + choice.value
                                }
                            }
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                }
                7 -> QuestionStep(
                    title = "How much time each day?",
                    subtitle = "Tiny and daily beats long and rare. You can change this any time."
                ) {
                    listOf(
                        5 to "A coffee-break session. Perfect for busy days.",
                        10 to "Our favourite rhythm — one focused session a day.",
                        20 to "Two short sessions, faster progress.",
                        30 to "Keen trainer mode, split across the day."
                    ).forEach { (value, subtitle) ->
                        SelectableCard(
                            title = "$value minutes a day",
                            subtitle = subtitle,
                            selected = minutes == value,
                            icon = PawIconName.Timer,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                minutes = value
                            }
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                }
                else -> BuildingStep(dogName = name.trim().ifBlank { "your dog" }, stage = buildingStage)
            }
        }

        if (step in 1..7) {
            Spacer(Modifier.height(16.dp))
            PrimaryButton(
                text = if (step == 7) "Build my plan" else "Continue",
                modifier = Modifier.fillMaxWidth(),
                enabled = canContinue,
                icon = if (step == 7) PawIconName.Sparkle else PawIconName.ChevronRight
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                step += 1
            }
            if (!canContinue) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = when (step) {
                        1 -> "Add a name to continue"
                        5 -> "Choose at least one goal"
                        6 -> "Choose an option — None is fine"
                        else -> "Choose an option to continue"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun WelcomeStep(onStart: () -> Unit, onDemo: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(32.dp))
                .background(MaterialTheme.colorScheme.primaryContainer)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                DogIllustration(modifier = Modifier.size(190.dp), seed = 1, happy = true)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(3) {
                        PawPrint(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f + it * 0.2f)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(28.dp))
        Text(
            text = "Train together.\nGrow together.",
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "A personal daily plan for your dog — short sessions, kind methods, and progress you can actually see. Fully offline, no account needed.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        PawCard(modifier = Modifier.fillMaxWidth()) {
            WelcomePoint(PawIconName.Target, "One clear session a day", "No decision fatigue — open the app and train.")
            Spacer(Modifier.height(16.dp))
            WelcomePoint(PawIconName.Calendar, "Programmes that build day by day", "Foundations, calm walks, recall, tricks and solvers.")
            Spacer(Modifier.height(16.dp))
            WelcomePoint(PawIconName.Heart, "Care, walks and tools included", "Reminders, health diary, clicker, whistle and walk tracker.")
        }
        Spacer(Modifier.height(24.dp))
        PrimaryButton(
            text = "Start the 1-minute quiz",
            modifier = Modifier.fillMaxWidth(),
            icon = PawIconName.Sparkle,
            onClick = onStart
        )
        Spacer(Modifier.height(12.dp))
        SecondaryButton(
            text = "Explore with demo dog Milo",
            modifier = Modifier.fillMaxWidth(),
            onClick = onDemo
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = "Your data stays on this phone.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun WelcomePoint(icon: PawIconName, title: String, body: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center
        ) {
            PawIcon(icon, modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
        }
        Spacer(Modifier.size(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun QuestionStep(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            subtitle,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))
        content()
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun BuildingStep(dogName: String, stage: Int) {
    val messages = listOf(
        "Reading $dogName's profile…",
        "Choosing the best first programme…",
        "Pacing sessions to your day…",
        "Adding reminders and solver support…"
    )
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        DogIllustration(modifier = Modifier.size(180.dp), seed = 2, happy = true)
        Spacer(Modifier.height(24.dp))
        Text(
            text = "Building $dogName's plan",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            repeat(4) { index ->
                PawPrint(
                    modifier = Modifier
                        .size(if (index == stage) 34.dp else 26.dp)
                        .alpha(if (index <= stage) 1f else 0.25f),
                    color = if (index <= stage) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.outline
                    }
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        AnimatedContent(targetState = stage, label = "buildingMessage") { current ->
            Text(
                text = messages.getOrElse(current) { messages.last() },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        Spacer(Modifier.height(20.dp))
        PawProgressBar(progress = (stage + 1) / 4f, modifier = Modifier.fillMaxWidth(0.75f))
    }
}

@Composable
fun PlanSummaryScreen(vm: PawViewModel, nav: (Route) -> Unit) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    val dog = ui.user.activeDog()
    var revealed by remember { mutableStateOf(false) }
    var burst by remember { mutableIntStateOf(0) }

    LaunchedEffect(dog?.id) {
        if (dog != null) {
            revealed = true
            burst = 1
        }
    }

    if (dog == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(20.dp),
            verticalArrangement = Arrangement.Center
        ) {
            EmptyState(
                title = "No plan yet",
                body = "Answer the one-minute quiz and we will build a personal plan for your dog.",
                actionText = "Start the quiz",
                onAction = { nav(Route.Onboarding) }
            )
        }
        return
    }

    val programme = ui.content.programme(dog.programmeId) ?: ui.content.programmes.firstOrNull()
    val progress = ui.user.progressOf(dog.id)
    val firstLesson = Logic.nextLesson(ui.content, dog, progress)
        ?: programme?.let { ui.content.lessonsOf(it).firstOrNull() }
    val programmeColour = parseColour(programme?.colour, MaterialTheme.colorScheme.primary)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            AnimatedVisibility(
                visible = revealed,
                enter = fadeIn() + slideInVertically { it / 4 }
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    DogIllustration(modifier = Modifier.size(150.dp), seed = dog.name.hashCode(), happy = true)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "${dog.name}'s plan is ready",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = listOf(dog.breed, dog.ageGroup, dog.size)
                            .filter { it.isNotBlank() }
                            .joinToString("  •  "),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    if (dog.goals.isNotEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(dog.goals, key = { it }) { goal ->
                                MetaPill(goal)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))

            if (programme != null) {
                PawCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        if (programme.premium && !com.krish.pawcoach.platform.FeatureFlags.isPremiumUnlocked(ui.user.premium)) {
                            nav(Route.Paywall)
                        } else {
                            nav(Route.ProgrammeDetail(programme.id))
                        }
                    }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(programmeColour.copy(alpha = 0.16f))
                            .padding(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            DogIllustration(
                                modifier = Modifier
                                    .size(84.dp)
                                    .alpha(if (programme.premium && !com.krish.pawcoach.platform.FeatureFlags.isPremiumUnlocked(ui.user.premium)) 0.55f else 1f),
                                seed = programme.id.hashCode(),
                                happy = true
                            )
                            Spacer(Modifier.size(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    MetaPill(programme.category)
                                    Spacer(Modifier.size(8.dp))
                                    LockBadge(programme.premium)
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    programme.title,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "${programme.days} days  •  ${programme.level}  •  ${dog.minutesPerDay} min a day",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        programme.description,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (programme.outcomes.isNotEmpty()) {
                        Spacer(Modifier.height(16.dp))
                        programme.outcomes.take(4).forEach { outcome ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                PawIcon(
                                    PawIconName.Check,
                                    modifier = Modifier.size(22.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.size(10.dp))
                                Text(outcome, style = MaterialTheme.typography.bodyLarge)
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatPill(
                    icon = PawIconName.Timer,
                    value = "${dog.minutesPerDay} min",
                    label = "Daily goal",
                    modifier = Modifier.weight(1f)
                )
                StatPill(
                    icon = PawIconName.Calendar,
                    value = "${programme?.days ?: 0} days",
                    label = "Programme",
                    modifier = Modifier.weight(1f)
                )
                StatPill(
                    icon = PawIconName.Flame,
                    value = "${progress.streak}",
                    label = "Day streak",
                    modifier = Modifier.weight(1f)
                )
            }

            if (firstLesson != null) {
                Spacer(Modifier.height(20.dp))
                Text(
                    "Your first session",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(12.dp))
                val locked = firstLesson.premium && !com.krish.pawcoach.platform.FeatureFlags.isPremiumUnlocked(ui.user.premium)
                PawCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (locked) nav(Route.Paywall) else nav(Route.Session(firstLesson.id))
                    }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            PawIcon(
                                if (locked) PawIconName.Lock else PawIconName.Play,
                                modifier = Modifier.size(26.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Spacer(Modifier.size(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    firstLesson.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Spacer(Modifier.size(8.dp))
                                LockBadge(firstLesson.premium)
                            }
                            Text(
                                "Day ${firstLesson.day}  •  ${firstLesson.minutes} minutes  •  +${firstLesson.points} points",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            firstLesson.steps.firstOrNull()?.let { step ->
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    step.instruction,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.alpha(if (locked) 0.55f else 1f)
                                )
                            }
                        }
                        PawIcon(PawIconName.ChevronRight, modifier = Modifier.size(24.dp))
                    }
                }
            }

            if (!ui.user.premium) {
                Spacer(Modifier.height(16.dp))
                PawCard(modifier = Modifier.fillMaxWidth(), onClick = { nav(Route.Paywall) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            PawIcon(
                                PawIconName.Sparkle,
                                modifier = Modifier.size(26.dp),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        Spacer(Modifier.size(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Unlock every programme",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Recall, tricks, all solvers and articles — with a free trial. Your starter plan stays free either way.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        PawIcon(PawIconName.ChevronRight, modifier = Modifier.size(24.dp))
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            PrimaryButton(
                text = "Start Day 1",
                modifier = Modifier.fillMaxWidth(),
                icon = PawIconName.Play
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                nav(Route.Main(Tab.Today))
            }
            if (programme != null) {
                Spacer(Modifier.height(12.dp))
                SecondaryButton(
                    text = "View the full programme",
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (programme.premium && !com.krish.pawcoach.platform.FeatureFlags.isPremiumUnlocked(ui.user.premium)) {
                        nav(Route.Paywall)
                    } else {
                        nav(Route.ProgrammeDetail(programme.id))
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        CelebrationBurst(trigger = burst, modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun MetaPill(text: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

private fun parseColour(hex: String?, fallback: Color): Color {
    if (hex.isNullOrBlank()) return fallback
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (e: IllegalArgumentException) {
        fallback
    }
}

