package com.krish.pawcoach.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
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
import com.krish.pawcoach.data.CourseGuide
import com.krish.pawcoach.data.CurriculumPath
import com.krish.pawcoach.data.Logic
import com.krish.pawcoach.data.MediaWiring
import com.krish.pawcoach.data.PlanV2
import com.krish.pawcoach.ui.Route
import com.krish.pawcoach.ui.Tab
import com.krish.pawcoach.ui.art.CelebrationBurst
import com.krish.pawcoach.ui.art.DogAvatar
import com.krish.pawcoach.ui.art.PawIcon
import com.krish.pawcoach.ui.art.PawIconName
import com.krish.pawcoach.ui.art.PawPrint
import com.krish.pawcoach.ui.components.BreedPackImage
import com.krish.pawcoach.ui.components.LessonOrProgrammeCoverPackImage
import com.krish.pawcoach.ui.components.OwnDogBreedAvatar
import com.krish.pawcoach.ui.components.ProgrammeCoverPackImage
import com.krish.pawcoach.ui.components.ScenePackImage
import com.krish.pawcoach.ui.components.ChipPill
import com.krish.pawcoach.ui.components.EmptyState
import com.krish.pawcoach.ui.components.PawProgressBar
import com.krish.pawcoach.ui.components.PrimaryButton
import com.krish.pawcoach.ui.components.SecondaryButton
import com.krish.pawcoach.ui.components.SelectableCard
import kotlinx.coroutines.delay

private data class Choice(val value: String, val subtitle: String, val icon: PawIconName)

@Composable
fun OnboardingScreen(vm: PawViewModel, nav: (Route) -> Unit) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current

    // Saveable: rotation / process death mid-quiz keeps step + answers.
    // (MainActivity deliberately does not retain this route's state
    // across leaving it, so a finished quiz never re-submits.)
    var step by rememberSaveable { mutableIntStateOf(0) } // 0 welcome, 1..7 questions, 8 building
    var name by rememberSaveable { mutableStateOf("") }
    var ageGroup by rememberSaveable { mutableStateOf("") }
    var breed by rememberSaveable { mutableStateOf("") }
    var customBreed by rememberSaveable { mutableStateOf("") }
    var breedQuery by rememberSaveable { mutableStateOf("") }
    var size by rememberSaveable { mutableStateOf("") }
    var goals by rememberSaveable(
        stateSaver = listSaver<Set<String>, String>(save = { it.toList() }, restore = { it.toSet() })
    ) { mutableStateOf<Set<String>>(emptySet()) }
    var issues by rememberSaveable(
        stateSaver = listSaver<Set<String>, String>(save = { it.toList() }, restore = { it.toSet() })
    ) { mutableStateOf<Set<String>>(emptySet()) }
    var minutes by rememberSaveable { mutableIntStateOf(10) }
    var buildingStage by remember { mutableIntStateOf(0) }
    var submitted by remember { mutableStateOf(false) }

    // System Back steps back through the questions (same as the top
    // back arrow) instead of throwing the owner out of the app
    // mid-quiz. Welcome (step 0) keeps the normal root exit; building
    // (step 8) steps back to the last question until submitted.
    BackHandler(enabled = step in 1..8 && !submitted) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        step -= 1
    }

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
                // Lead line: the line fills as answers land; dots mark each question.
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(step / 7f)
                            .height(3.dp)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
                Spacer(Modifier.size(12.dp))
                Text(
                    text = "$step/7",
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
                    subtitle = ""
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
                    Spacer(Modifier.height(20.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ScenePackImage(sceneKey = "puppy_training_aussie", modifier = Modifier.size(72.dp), seed = 1, happy = true)
                        if (name.isNotBlank()) {
                            Spacer(Modifier.size(14.dp))
                            Text(
                                text = "Hello, ${name.trim()}",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
                2 -> QuestionStep(
                    title = "How old is ${name.trim().ifBlank { "your dog" }}?",
                    subtitle = ""
                ) {
                    listOf(
                        Choice("Puppy", "Under 6 months", PawIconName.Heart),
                        Choice("Young", "6–18 months", PawIconName.Play),
                        Choice("Adult", "18 months – 7 years", PawIconName.Target),
                        Choice("Senior", "7+ years", PawIconName.Heart)
                    ).forEach { choice ->
                        SelectableCard(
                            title = choice.value,
                            subtitle = choice.subtitle.ifBlank { null },
                            selected = ageGroup == choice.value,
                            icon = choice.icon,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                ageGroup = choice.value
                            }
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }
                3 -> QuestionStep(
                    title = "What breed is ${name.trim().ifBlank { "your dog" }}?",
                    subtitle = ""
                ) {
                    OutlinedTextField(
                        value = breedQuery,
                        onValueChange = { if (it.length <= 40) breedQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Breed") },
                        placeholder = { Text("e.g. Golden") },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Next
                        )
                    )
                    Spacer(Modifier.height(14.dp))
                    val suggestions = PlanV2.breedSuggestions(ui.content.breeds, breedQuery, limit = 24)
                    val extras = listOf("Mixed breed", "Other").filter {
                        breedQuery.isBlank() || it.contains(breedQuery.trim(), ignoreCase = true)
                    }
                    val breedNames = (extras + suggestions).distinct()
                    if (breedNames.isEmpty()) {
                        Text(
                            text = "Type below.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(breedNames, key = { it }) { breedName ->
                                // Breed photo (puppy when the age
                                // step said Puppy); Mixed/Other have
                                // no breed id and stay text-only.
                                val breedId = ui.content.breeds
                                    .firstOrNull { it.name == breedName }?.id
                                ChipPill(
                                    text = breedName,
                                    selected = breed == breedName && customBreed.isBlank(),
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        breed = breedName
                                        if (breedName != "Other") customBreed = ""
                                    },
                                    leading = if (breedId == null) null else {
                                        {
                                            BreedPackImage(
                                                breedId = breedId,
                                                breedName = breedName,
                                                puppy = MediaWiring
                                                    .breedPhotoPuppy(ageGroup),
                                                boostOnMissing = false,
                                                contentDescription = null,
                                                modifier = Modifier.size(28.dp)
                                                    .clip(RoundedCornerShape(8.dp)),
                                                fallback = {
                                                    DogAvatar(
                                                        name = breedName,
                                                        size = 28.dp
                                                    )
                                                }
                                            )
                                        }
                                    }
                                )
                            }
                        }
                    }
                    if (breed == "Other" || breedNames.isEmpty()) {
                    Spacer(Modifier.height(18.dp))
                    OutlinedTextField(
                        value = customBreed,
                        onValueChange = { if (it.length <= 40) customBreed = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Breed / mix") },
                        placeholder = { Text("e.g. Golden x Poodle") },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Next
                        )
                    )
                    }
                }
                4 -> QuestionStep(
                    title = "How big will ${name.trim().ifBlank { "your dog" }} be?",
                    subtitle = ""
                ) {
                    listOf(
                        Choice("Small", "Under 10 kg", PawIconName.Heart),
                        Choice("Medium", "10–25 kg", PawIconName.Target),
                        Choice("Large", "Over 25 kg", PawIconName.Star)
                    ).forEach { choice ->
                        SelectableCard(
                            title = choice.value,
                            subtitle = choice.subtitle.ifBlank { null },
                            selected = size == choice.value,
                            icon = choice.icon,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                size = choice.value
                            }
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }
                5 -> QuestionStep(
                    title = "What matters most?",
                    subtitle = ""
                ) {
                    listOf(
                        Choice("Calm walks", "", PawIconName.Walk),
                        Choice("Recall", "", PawIconName.Sound),
                        Choice("Tricks", "", PawIconName.Star),
                        Choice("Good manners", "", PawIconName.Heart),
                        Choice("Puppy basics", "", PawIconName.Today),
                        Choice("Less barking", "", PawIconName.Moon)
                    ).forEach { choice ->
                        SelectableCard(
                            title = choice.value,
                            subtitle = choice.subtitle.ifBlank { null },
                            selected = choice.value in goals,
                            icon = choice.icon,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                goals = if (choice.value in goals) goals - choice.value else goals + choice.value
                            }
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }
                6 -> QuestionStep(
                    title = "Anything tricky right now?",
                    subtitle = ""
                ) {
                    listOf(
                        Choice("Barking", "", PawIconName.Sound),
                        Choice("Pulling", "", PawIconName.Walk),
                        Choice("Jumping", "", PawIconName.Play),
                        Choice("Biting", "", PawIconName.Target),
                        Choice("Chewing", "", PawIconName.Target),
                        Choice("Toilet", "", PawIconName.Calendar),
                        Choice("Separation", "", PawIconName.Heart),
                        Choice("None", "", PawIconName.Check)
                    ).forEach { choice ->
                        SelectableCard(
                            title = choice.value,
                            subtitle = choice.subtitle.ifBlank { null },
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
                        Spacer(Modifier.height(8.dp))
                    }
                }
                7 -> QuestionStep(
                    title = "How much time each day?",
                    subtitle = ""
                ) {
                    listOf(
                        5 to "",
                        10 to "",
                        20 to "",
                        30 to ""
                    ).forEach { (value, subtitle) ->
                        SelectableCard(
                            title = "$value min",
                            subtitle = subtitle.ifBlank { null },
                            selected = minutes == value,
                            icon = PawIconName.Timer,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                minutes = value
                            }
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }
                else -> BuildingStep(dogName = name.trim().ifBlank { "your dog" }, stage = buildingStage)
            }
        }

        if (step in 1..7) {
            Spacer(Modifier.height(16.dp))
            PrimaryButton(
                text = if (step == 7) "Plan" else "Next",
                modifier = Modifier.fillMaxWidth(),
                enabled = canContinue,
                icon = PawIconName.ChevronRight
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                step += 1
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
        Spacer(Modifier.height(24.dp))
        ScenePackImage(sceneKey = "onboarding_welcome_corgi", modifier = Modifier.size(190.dp), seed = 1, happy = true)
        Spacer(Modifier.height(20.dp))
        Text(
            text = "Train together.",
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Daily. Offline.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(28.dp))
        PrimaryButton(
            text = "Start",
            modifier = Modifier.fillMaxWidth(),
            icon = PawIconName.Play,
            onClick = onStart
        )
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onDemo) { Text("Demo") }
        Spacer(Modifier.height(12.dp))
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
        Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(20.dp))
        content()
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun BuildingStep(dogName: String, stage: Int) {
    val messages = listOf(
        "…",
        "…",
        "…",
        "…"
    )
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        ScenePackImage(sceneKey = "onboarding_building_plan_poodle", modifier = Modifier.size(180.dp), seed = 2, happy = true)
        Spacer(Modifier.height(24.dp))
        Text(
            text = "Building $dogName's plan",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(4) { index ->
                Box(
                    modifier = Modifier
                        .size(if (index == stage) 12.dp else 8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (index <= stage) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant
                        )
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
    }
}

@OptIn(ExperimentalLayoutApi::class)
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
            ScenePackImage(
                sceneKey = "onboarding_plan_ready_shepherd",
                modifier = Modifier.size(144.dp),
                seed = 2, happy = true
            )
            Spacer(Modifier.height(16.dp))
            EmptyState(
                title = "No plan yet",
                body = "7 questions.",
                actionText = "Start",
                onAction = { nav(Route.Onboarding) }
            )
        }
        return
    }

    val programme = ui.content.programme(dog.programmeId) ?: ui.content.programmes.firstOrNull()
    val progress = ui.user.progressOf(dog.id)
    // The plan behind this summary: reasons, week one and attachments are
    // re-derived from the stored answers; the stored programme wins.
    val plan = remember(dog, ui.content) { PlanV2.planForDog(dog, ui.content) }
    val firstLesson = Logic.nextLesson(ui.content, dog, progress)
        ?: programme?.let { ui.content.lessonsOf(it).firstOrNull() }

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
                    OwnDogBreedAvatar(
                        breedId = MediaWiring.breedIdForName(
                            dog.breed, ui.content.breeds
                        ),
                        dogName = dog.name,
                        breedName = dog.breed,
                        puppy = MediaWiring.breedPhotoPuppy(dog.ageGroup),
                        size = 104.dp
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "${dog.name}'s plan",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(Modifier.height(24.dp))

            if (programme != null) {
                // Course first: cover + title + numbers.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProgrammeCoverPackImage(
                        programmeId = programme.id,
                        lessonIds = programme.lessonIds,
                        contentDescription = null,
                        title = programme.title,
                        modifier = Modifier.size(88.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                    Spacer(Modifier.size(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            PlanV2.displayTitle(programme.title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${PlanV2.programmeLessons(programme, ui.content).size} lessons · ${dog.minutesPerDay} min/day",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            Text(
                "Week one · ${plan.weekPlan.size} days",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(6.dp))
            Column {
                plan.weekPlan.forEach { day ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (day.lessonId.isNotBlank()) Modifier.clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    nav(Route.Session(day.lessonId))
                                } else Modifier
                            )
                            .padding(vertical = 7.dp)
                            .semantics {
                                contentDescription = "Day ${day.dayOffset + 1}: ${day.focus}"
                            }
                    ) {
                        Text(
                            "${day.dayOffset + 1}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(width = 28.dp, height = 24.dp)
                        )
                        val dayLesson = ui.content.lesson(day.lessonId)
                        if (dayLesson != null &&
                            MediaWiring.coverForLesson(
                                dayLesson.id, dayLesson.programmeId
                            ) != null
                        ) {
                            LessonOrProgrammeCoverPackImage(
                                lessonId = dayLesson.id,
                                programmeId = dayLesson.programmeId,
                                contentDescription = null,
                                title = day.focus,
                                boostOnMissing = false,
                                modifier = Modifier.size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            Spacer(Modifier.size(12.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                day.focus,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                "${day.minutes} min",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (day.lessonId.isNotBlank()) {
                            PawIcon(PawIconName.ChevronRight, modifier = Modifier.size(22.dp))
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            PrimaryButton(
                text = if (firstLesson != null) {
                    "Day 1 · ${firstLesson.minutes} min"
                } else {
                    "Start"
                },
                modifier = Modifier.fillMaxWidth(),
                icon = PawIconName.Play
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                if (firstLesson != null) {
                    nav(Route.Session(firstLesson.id))
                } else {
                    nav(Route.Main(Tab.Today))
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        CelebrationBurst(trigger = burst, modifier = Modifier.fillMaxSize())
    }
}


