package com.krish.pawcoach.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import com.krish.pawcoach.platform.MediaEngine
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.krish.pawcoach.PawViewModel
import com.krish.pawcoach.data.Lesson
import com.krish.pawcoach.data.LessonStep
import com.krish.pawcoach.ui.Route
import com.krish.pawcoach.ui.art.CelebrationBurst
import com.krish.pawcoach.ui.art.DogIllustration
import com.krish.pawcoach.ui.art.PawIcon
import com.krish.pawcoach.ui.art.PawIconName
import com.krish.pawcoach.ui.art.StreakFlame
import com.krish.pawcoach.ui.components.AnimatedCount
import com.krish.pawcoach.ui.components.EmptyState
import com.krish.pawcoach.ui.components.LockBadge
import com.krish.pawcoach.ui.components.PawCard
import com.krish.pawcoach.ui.components.PawProgressBar
import com.krish.pawcoach.ui.components.PrimaryButton
import com.krish.pawcoach.ui.components.ScreenHeader
import com.krish.pawcoach.ui.components.SecondaryButton
import com.krish.pawcoach.ui.components.SelectableCard
import com.krish.pawcoach.ui.components.StatPill
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SessionScreen(
    vm: PawViewModel,
    lessonId: String,
    nav: (Route) -> Unit,
    back: () -> Unit
) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    if (!ui.loaded) {
        LoadingState()
        return
    }

    val lesson = ui.content.lesson(lessonId)
    if (lesson == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(20.dp)
        ) {
            ScreenHeader(title = "Session", onBack = back)
            Spacer(Modifier.height(24.dp))
            EmptyState(
                title = "Session not found",
                body = "This session may have been removed from the content pack.",
                actionText = "Back",
                onAction = back
            )
        }
        return
    }

    val dog = ui.user.activeDog()
    val progress = ui.user.activeProgress()
    val wasCompleted = remember(lessonId, ui.loaded) { lessonId in progress.completedLessons }
    val locked = lesson.premium && !com.krish.pawcoach.platform.FeatureFlags.isPremiumUnlocked(ui.user.premium) && !wasCompleted

    val steps = remember(lesson.id) {
        lesson.steps.ifEmpty {
            listOf(
                LessonStep(
                    title = lesson.title,
                    instruction = lesson.tips.firstOrNull()
                        ?: "Practise in short, successful reps. Mark the moment your dog gets it right, reward, then reset.",
                    reps = "5 reps",
                    tip = lesson.tips.getOrNull(1) ?: "End while your dog is still keen."
                )
            )
        }
    }
    val pageCount = steps.size + 1 // final page is feedback
    val pagerState = rememberPagerState(pageCount = { pageCount })
    val reps = remember(lesson.id) {
        mutableStateListOf<Int>().apply { repeat(steps.size) { add(0) } }
    }
    var feedback by remember(lesson.id) { mutableStateOf("") }
    var completed by remember(lesson.id) { mutableStateOf(false) }
    var burst by remember(lesson.id) { mutableIntStateOf(0) }
    var seconds by remember(lesson.id) { mutableIntStateOf(0) }
    var timerRunning by remember(lesson.id) { mutableStateOf(true) }

    val programmeLessons = ui.content.programme(lesson.programmeId)
        ?.let { ui.content.lessonsOf(it) }
        ?: emptyList()
    val followingLesson = nextLessonAfter(programmeLessons, lesson)

    if (locked) {
        LockedSession(lesson = lesson, dogName = dog?.name ?: "your dog", nav = nav, back = back)
        return
    }

    LaunchedEffect(timerRunning, completed) {
        while (timerRunning && !completed) {
            delay(1000)
            seconds += 1
        }
    }

    AnimatedContent(
        targetState = completed,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "sessionComplete"
    ) { isComplete ->
        if (isComplete) {
            CelebrationScreen(
                lesson = lesson,
                dogName = dog?.name ?: "Your dog",
                feedback = feedback,
                seconds = seconds,
                wasCompleted = wasCompleted,
                points = progress.points,
                streak = progress.streak,
                burst = burst,
                nextLesson = followingLesson,
                premium = ui.user.premium,
                nav = nav,
                back = back
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .statusBarsPadding()
            ) {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = back,
                            modifier = Modifier
                                .size(48.dp)
                                .semantics { contentDescription = "Leave session" }
                        ) {
                            PawIcon(PawIconName.Back, modifier = Modifier.size(24.dp))
                        }
                        Spacer(Modifier.size(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                lesson.title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "Day ${lesson.day}  •  ${lesson.category}  •  ${lesson.minutes} min",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        LockBadge(lesson.premium)
                        Spacer(Modifier.size(8.dp))
                        TimerPill(
                            seconds = seconds,
                            running = timerRunning,
                            onToggle = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                timerRunning = !timerRunning
                            }
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    PawProgressBar(
                        progress = (pagerState.currentPage + 1).toFloat() / pageCount.toFloat(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    val sessionCtx = LocalContext.current
                    val hasLocalVideo = remember(lesson.id) {
                        MediaEngine.resolveLessonVideo(sessionCtx, lesson.id) != null
                    }
                    SecondaryButton(
                        text = if (hasLocalVideo) "Watch HD lesson video" else "Watch lesson video",
                        modifier = Modifier.fillMaxWidth()
                    ) { nav(Route.LessonVideo(lesson.id)) }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (pagerState.currentPage < steps.size) {
                            "Step ${pagerState.currentPage + 1} of ${steps.size}"
                        } else {
                            "Almost there — how did it go?"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.weight(1f)
                ) { page ->
                    if (page < steps.size) {
                        StepPage(
                            lessonId = lesson.id,
                            step = steps[page],
                            stepIndex = page,
                            stepCount = steps.size,
                            dogName = dog?.name ?: "your dog",
                            repsDone = reps.getOrElse(page) { 0 },
                            onRepsChange = { newValue ->
                                if (page in reps.indices) reps[page] = newValue
                            }
                        )
                    } else {
                        FeedbackPage(
                            dogName = dog?.name ?: "your dog",
                            feedback = feedback,
                            onFeedback = { feedback = it }
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        repeat(pageCount) { index ->
                            Box(
                                modifier = Modifier
                                    .size(if (index == pagerState.currentPage) 12.dp else 8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (index == pagerState.currentPage) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        }
                                    )
                                    .semantics {
                                        contentDescription = if (index < steps.size) {
                                            "Step ${index + 1}"
                                        } else {
                                            "Feedback"
                                        }
                                    }
                            )
                            if (index < pageCount - 1) Spacer(Modifier.size(8.dp))
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    if (pagerState.currentPage < steps.size) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (pagerState.currentPage > 0) {
                                SecondaryButton(
                                    text = "Back",
                                    modifier = Modifier.weight(1f)
                                ) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    scope.launch {
                                        pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                    }
                                }
                            }
                            PrimaryButton(
                                text = if (pagerState.currentPage == steps.lastIndex) {
                                    "Finish steps"
                                } else {
                                    "Next step"
                                },
                                modifier = Modifier.weight(2f),
                                icon = PawIconName.ChevronRight
                            ) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                scope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                }
                            }
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            SecondaryButton(
                                text = "Back",
                                modifier = Modifier.weight(1f)
                            ) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                scope.launch {
                                    pagerState.animateScrollToPage(steps.lastIndex)
                                }
                            }
                            PrimaryButton(
                                text = "Complete session",
                                modifier = Modifier.weight(2f),
                                enabled = feedback.isNotEmpty(),
                                icon = PawIconName.Check
                            ) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                vm.completeLesson(lesson.id, feedback)
                                completed = true
                                burst += 1
                            }
                        }
                        if (feedback.isEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Choose how it went to finish — it helps pace the next session.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepPage(
    lessonId: String,
    step: LessonStep,
    stepIndex: Int,
    stepCount: Int,
    dogName: String,
    repsDone: Int,
    onRepsChange: (Int) -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val stepBitmap = remember(lessonId, stepIndex) {
        MediaEngine.resolveStepImage(context, lessonId, stepIndex + 1)
            ?.let { runCatching { BitmapFactory.decodeFile(it.absolutePath)?.asImageBitmap() }.getOrNull() }
    }
    val target = remember(step.reps) {
        step.reps.filter { it.isDigit() }.toIntOrNull()?.coerceIn(1, 99) ?: 0
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.primaryContainer)
                .padding(if (stepBitmap != null) 10.dp else 20.dp),
            contentAlignment = Alignment.Center
        ) {
            if (stepBitmap != null) {
                Image(
                    bitmap = stepBitmap,
                    contentDescription = step.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(RoundedCornerShape(20.dp))
                )
            } else {
                DogIllustration(
                    modifier = Modifier.size(150.dp),
                    seed = stepIndex * 7 + dogName.hashCode(),
                    happy = true
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            MetaPill("Step ${stepIndex + 1} of $stepCount")
            if (step.reps.isNotBlank()) {
                Spacer(Modifier.size(8.dp))
                MetaPill(step.reps)
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            step.title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(10.dp))
        Text(
            step.instruction.replace("Milo", dogName),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (step.tip.isNotBlank()) {
            Spacer(Modifier.height(18.dp))
            PawCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.Top) {
                    PawIcon(
                        PawIconName.Sparkle,
                        modifier = Modifier.size(24.dp),
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    Spacer(Modifier.size(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Trainer tip",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            step.tip.replace("Milo", dogName),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        PawCard(modifier = Modifier.fillMaxWidth()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "Reps done",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (target > 0) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = when {
                            repsDone >= target -> "Target reached — brilliant work."
                            repsDone == 0 -> "Tap + after every successful rep."
                            else -> "${target - repsDone} to go. Keep it easy and successful."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(12.dp))
                    PawProgressBar(
                        progress = (repsDone.toFloat() / target.toFloat()).coerceIn(0f, 1f),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RepButton(
                        icon = PawIconName.Minus,
                        label = "Remove one rep",
                        enabled = repsDone > 0,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onRepsChange((repsDone - 1).coerceAtLeast(0))
                        }
                    )
                    Spacer(Modifier.size(20.dp))
                    AnimatedCount(
                        value = repsDone,
                        style = MaterialTheme.typography.displaySmall
                    )
                    if (target > 0) {
                        Text(
                            text = " / $target",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.size(20.dp))
                    RepButton(
                        icon = PawIconName.Plus,
                        label = "Add one rep",
                        enabled = true,
                        primary = true,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onRepsChange((repsDone + 1).coerceAtMost(999))
                        }
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun RepButton(
    icon: PawIconName,
    label: String,
    enabled: Boolean,
    primary: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = if (primary) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        contentColor = if (primary) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = Modifier
            .size(60.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .semantics { contentDescription = label }
    ) {
        Box(contentAlignment = Alignment.Center) {
            PawIcon(icon, modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
private fun FeedbackPage(
    dogName: String,
    feedback: String,
    onFeedback: (String) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        DogIllustration(modifier = Modifier.size(140.dp), seed = dogName.hashCode(), happy = true)
        Spacer(Modifier.height(18.dp))
        Text(
            "How did $dogName do?",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Honest feedback paces the next session — easier if today was tough, spicier if it was a breeze.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(22.dp))
        listOf(
            Triple("Too easy", "$dogName nailed it — ready for a bigger challenge.", PawIconName.Sparkle),
            Triple("Just right", "Challenging but successful. The sweet spot.", PawIconName.Target),
            Triple("Too hard", "A struggle today — we will make the next step smaller.", PawIconName.Heart)
        ).forEach { (value, subtitle, icon) ->
            SelectableCard(
                title = value,
                subtitle = subtitle,
                selected = feedback == value,
                icon = icon,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onFeedback(value)
                }
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun CelebrationScreen(
    lesson: Lesson,
    dogName: String,
    feedback: String,
    seconds: Int,
    wasCompleted: Boolean,
    points: Int,
    streak: Int,
    burst: Int,
    nextLesson: Lesson?,
    premium: Boolean,
    nav: (Route) -> Unit,
    back: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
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
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(12.dp))
            DogIllustration(modifier = Modifier.size(170.dp), seed = lesson.id.hashCode(), happy = true)
            Spacer(Modifier.height(18.dp))
            Text(
                text = if (wasCompleted) "Practice logged" else "$dogName did it",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = when (feedback) {
                    "Too easy" -> "\"${lesson.title}\" was a breeze. Time to raise the bar a little."
                    "Too hard" -> "\"${lesson.title}\" was tough today — and you showed up anyway. That counts."
                    else -> "\"${lesson.title}\" complete, right in the learning sweet spot."
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(22.dp))
            PawCard(modifier = Modifier.fillMaxWidth()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (!wasCompleted) {
                        Text(
                            "+${lesson.points} points",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                    Row(verticalAlignment = Alignment.Bottom) {
                        AnimatedCount(value = points)
                        Spacer(Modifier.size(6.dp))
                        Text(
                            "total points",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    StreakFlame(streak = streak)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = when {
                            streak <= 1 -> "Day 1 of the streak. Tomorrow makes it a habit."
                            else -> "$streak days in a row — consistency is the real trainer."
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatPill(
                    icon = PawIconName.Timer,
                    value = formatDuration(seconds),
                    label = "Session time",
                    modifier = Modifier.weight(1f)
                )
                StatPill(
                    icon = PawIconName.Check,
                    value = "${lesson.minutes} min",
                    label = "Goal credit",
                    modifier = Modifier.weight(1f)
                )
                StatPill(
                    icon = PawIconName.Star,
                    value = "+${lesson.points}",
                    label = "Points",
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(26.dp))
            if (nextLesson != null) {
                val nextLocked = nextLesson.premium && !com.krish.pawcoach.platform.FeatureFlags.isPremiumUnlocked(premium)
                PrimaryButton(
                    text = if (nextLocked) {
                        "Unlock next: ${nextLesson.title}"
                    } else {
                        "Next: ${nextLesson.title}"
                    },
                    modifier = Modifier.fillMaxWidth(),
                    icon = if (nextLocked) PawIconName.Lock else PawIconName.Play
                ) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (nextLocked) nav(Route.Paywall) else nav(Route.Session(nextLesson.id))
                }
                Spacer(Modifier.height(12.dp))
                SecondaryButton(text = "Done for today", modifier = Modifier.fillMaxWidth()) {
                    back()
                }
            } else {
                PrimaryButton(
                    text = "Done",
                    modifier = Modifier.fillMaxWidth(),
                    icon = PawIconName.Check
                ) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    back()
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "That was the last session in this programme. Certificate time — check the programme page.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(16.dp))
        }
        CelebrationBurst(trigger = burst, modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun LockedSession(
    lesson: Lesson,
    dogName: String,
    nav: (Route) -> Unit,
    back: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        ScreenHeader(title = lesson.category, subtitle = "Day ${lesson.day}", onBack = back)
        Spacer(Modifier.height(24.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            DogIllustration(
                modifier = Modifier
                    .size(160.dp)
                    .alpha(0.55f),
                seed = lesson.id.hashCode(),
                happy = true
            )
            Spacer(Modifier.height(18.dp))
            LockBadge(lesson.premium)
            Spacer(Modifier.height(12.dp))
            Text(
                lesson.title,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "${lesson.minutes} minutes  •  +${lesson.points} points  •  ${lesson.steps.size} guided steps",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(16.dp))
            Text(
                "This session is part of PawCoach Premium. Unlock every programme, solver and article for $dogName — your free starter plan stays free either way.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.alpha(0.85f)
            )
        }
        Spacer(Modifier.height(26.dp))
        PrimaryButton(
            text = "Unlock Premium",
            modifier = Modifier.fillMaxWidth(),
            icon = PawIconName.Sparkle
        ) {
            nav(Route.Paywall)
        }
        Spacer(Modifier.height(12.dp))
        SecondaryButton(text = "Back", modifier = Modifier.fillMaxWidth(), onClick = back)
    }
}

@Composable
private fun TimerPill(seconds: Int, running: Boolean, onToggle: () -> Unit) {
    Surface(
        onClick = onToggle,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.semantics {
            contentDescription = if (running) {
                "Session timer ${formatDuration(seconds)}, tap to pause"
            } else {
                "Session timer paused at ${formatDuration(seconds)}, tap to resume"
            }
        }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PawIcon(
                if (running) PawIconName.Pause else PawIconName.Play,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.size(6.dp))
            Text(
                formatDuration(seconds),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun LoadingState() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        DogIllustration(modifier = Modifier.size(150.dp), seed = 5, happy = true)
        Spacer(Modifier.height(20.dp))
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text(
            "Preparing your session…",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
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
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

private fun nextLessonAfter(lessons: List<Lesson>, lesson: Lesson): Lesson? {
    val index = lessons.indexOfFirst { it.id == lesson.id }
    return if (index >= 0) lessons.getOrNull(index + 1) else null
}

private fun formatDuration(totalSeconds: Int): String {
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
