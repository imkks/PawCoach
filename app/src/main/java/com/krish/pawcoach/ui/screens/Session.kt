package com.krish.pawcoach.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.krish.pawcoach.PawViewModel
import com.krish.pawcoach.data.AutoDownloadPlanner
import com.krish.pawcoach.data.CourseGuide
import com.krish.pawcoach.data.CurriculumPath
import com.krish.pawcoach.data.Lesson
import com.krish.pawcoach.data.LessonKind
import com.krish.pawcoach.data.MediaWiring
import com.krish.pawcoach.data.LessonVideoStatus
import com.krish.pawcoach.data.LessonStep
import com.krish.pawcoach.data.PlaceholderLessons
import com.krish.pawcoach.data.RepTarget
import com.krish.pawcoach.data.Programme
import com.krish.pawcoach.platform.AutoDownloads
import com.krish.pawcoach.platform.MediaEngine
import com.krish.pawcoach.platform.PawAudio
import com.krish.pawcoach.platform.PackManager
import com.krish.pawcoach.ui.Route
import com.krish.pawcoach.ui.Tab
import com.krish.pawcoach.ui.art.CelebrationBurst
import com.krish.pawcoach.ui.art.ArtContext
import com.krish.pawcoach.ui.art.DogIllustration
import com.krish.pawcoach.ui.art.DogMood
import com.krish.pawcoach.ui.art.artSeedFor
import com.krish.pawcoach.ui.art.PawIcon
import com.krish.pawcoach.ui.art.PawIconName
import com.krish.pawcoach.ui.components.EmptyState
import com.krish.pawcoach.ui.components.LessonCoverPackImage
import com.krish.pawcoach.ui.components.LessonOrProgrammeCoverPackImage
import com.krish.pawcoach.ui.components.ProgrammeCoverPackImage
import com.krish.pawcoach.ui.components.ScenePackImage
import com.krish.pawcoach.ui.components.StepPackImage
import com.krish.pawcoach.ui.components.PrimaryButton
import com.krish.pawcoach.ui.components.ScreenHeader
import com.krish.pawcoach.ui.components.SecondaryButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Session presentation (Lane C): video/image first, ONE instruction line
// visible, reps dots + big Click, timer quiet, tips collapsed, step
// progress on the lead line. Recap/reading lessons say watch/read.
// Logic, sequencing and completion are unchanged.
// P0 night lane: Click is pinned in a dock above Back/Next (always above
// the fold, thumb reach while holding leash/treats), plays the real
// clicker sample via PawAudio (SoundPool, synth fallback), and the
// screen stays on for the session. No mute setting exists in the app;
// the click follows the system media volume (USAGE_MEDIA).

@Composable
fun SessionScreen(
    vm: PawViewModel,
    lessonId: String,
    nav: (Route) -> Unit,
    back: () -> Unit
) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val view = LocalView.current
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
                body = "This session isn't in the pack. Go back and pick another lesson.",
                actionText = "Back",
                onAction = back
            )
        }
        return
    }

    val dog = ui.user.activeDog()
    val progress = ui.user.activeProgress()
    val wasCompleted = remember(lessonId, ui.loaded) { lessonId in progress.completedLessons }

    val steps = remember(lesson.id) {
        // 339 pack steps are Woofz quiz cards (statement title, blank
        // instruction, no answer key in the pack). Filter them properly
        // instead of rendering blank-instruction cards (P0-6).
        PlaceholderLessons.renderableSteps(lesson).ifEmpty {
            listOf(
                LessonStep(
                    title = plainLessonTitle(lesson.id, lesson.title),
                    instruction = CourseGuide.lessonDescription(lesson.tips)
                        ?: "Reward the right moment.",
                    reps = "5 reps",
                    tip = lesson.tips.drop(1)
                        .firstOrNull { !CourseGuide.isSuppressedTip(it) }
                        ?: ""
                )
            )
        }
    }
    val pageCount = steps.size + 1 // final page is feedback
    val pagerState = rememberPagerState(pageCount = { pageCount })
    // Saveable (+ MainActivity's per-route holder): reps, feedback and
    // timer survive rotation, process death, and a trip to the video
    // player and back. `completed` stays plain remember so revisiting
    // a finished lesson opens the steps, not the celebration.
    val reps = rememberSaveable(
        lesson.id,
        saver = listSaver(
            save = { it.toList() },
            restore = { mutableStateListOf<Int>().apply { addAll(it) } }
        )
    ) {
        mutableStateListOf<Int>().apply { repeat(steps.size) { add(0) } }
    }
    var feedback by rememberSaveable(lesson.id) { mutableStateOf("Just right") }
    // Default is real, not just initial (P2-3): a blank restored value
    // still shows "Just right" selected and Complete always works.
    val effectiveFeedback = feedback.ifBlank { "Just right" }
    var completed by remember(lesson.id) { mutableStateOf(false) }
    var burst by remember(lesson.id) { mutableIntStateOf(0) }
    var seconds by rememberSaveable(lesson.id) { mutableIntStateOf(0) }
    var timerRunning by rememberSaveable(lesson.id) { mutableStateOf(true) }

    val programmeLessons = ui.content.programme(lesson.programmeId)
        ?.let { ui.content.lessonsOf(it) }
        ?: emptyList()
    val followingLesson = CurriculumPath.nextLessonAfterCompletion(
        ui.content, lesson, progress.completedLessons + lesson.id
    )
    // P0 hand-off: finishing the last lesson of a course names the next
    // queued course (reviewed order, gap-fill included), not only a
    // certificate. ADDED (PawCoach) copy in CelebrationScreen.
    val nextCourse = if (followingLesson == null) {
        CurriculumPath.nextCourseAfterCompletion(
            lesson.programmeId, dog?.programmeId ?: "",
            CurriculumPath.bandOf(dog?.ageGroup ?: ""),
            ui.content, progress.completedLessons + lesson.id
        )?.let { ui.content.programme(it) }
    } else null

    if (PlaceholderLessons.isPlaceholder(lesson)) {
        PlaceholderLessonScreen(
            lesson = lesson,
            nextLesson = followingLesson,
            nav = nav,
            back = back
        )
        return
    }

    LaunchedEffect(timerRunning, completed) {
        while (timerRunning && !completed) {
            delay(1000)
            seconds += 1
        }
    }

    // Hands are on the dog, not the phone: keep the screen on for the
    // session and preload the clicker sample so the first Click is the
    // real sound, not the synth fallback. Both release on leaving.
    DisposableEffect(context, view) {
        PawAudio.preloadClicker(context)
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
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
                feedback = effectiveFeedback,
                seconds = seconds,
                wasCompleted = wasCompleted,
                lessonsDone = (progress.completedLessons + lesson.id).size,
                streak = progress.streak,
                burst = burst,
                nextLesson = followingLesson,
                nextCourse = nextCourse,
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
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = plainLessonTitle(lesson.id, lesson.title),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            MetaLine(
                                "Day ${lesson.day} · ${lesson.minutes} min"
                            )
                        }
                        QuietTimer(
                            seconds = seconds,
                            running = timerRunning,
                            onToggle = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                timerRunning = !timerRunning
                            }
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    // Step progress on the signature lead line.
                    LeadLine(
                        progress = (pagerState.currentPage + 1).toFloat() /
                            pageCount.toFloat()
                    )
                    Spacer(Modifier.height(8.dp))
                    MetaLine(
                        text = if (pagerState.currentPage >= steps.size) {
                            "Feedback"
                        } else {
                            "${pagerState.currentPage + 1}/${steps.size}"
                        }
                    )
                    Spacer(Modifier.height(12.dp))
                    // Own demo first: when a demo clip maps, it plays
                    // in step 1 and the old GoDog video row is hidden.
                    // No demo: old video row stays, labelled plainly.
                    val lessonDemo = remember(lesson.id, ui.content) {
                        MediaWiring.demoVideoForLesson(lesson, ui.content)
                    }
                    if (lessonDemo == null) {
                        LessonVideoRow(lesson = lesson, nav = nav)
                    }
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.weight(1f)
                ) { page ->
                    if (page < steps.size) {
                        StepPage(
                            lesson = lesson,
                            demoVideo = remember(lesson.id, ui.content) {
                                MediaWiring.demoVideoForLesson(
                                    lesson, ui.content
                                )
                            },
                            lessonId = lesson.id,
                            step = steps[page],
                            stepIndex = page,
                            dogName = dog?.name ?: "your dog",
                            captionRecap = isCaptionRecapLesson(lesson.id)
                        )
                    } else {
                        FeedbackPage(
                            dogName = dog?.name ?: "your dog",
                            feedback = effectiveFeedback,
                            onFeedback = { feedback = it }
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    // One primary per screen: Click on drill steps; Next
                    // only leads on read/recap. Click is pinned here so
                    // it is always above the fold.
                    val drillStep = pagerState.currentPage < steps.size &&
                        !isCaptionRecapLesson(lesson.id) &&
                        CourseGuide.lesson(lesson.id)?.kind != LessonKind.UNDERSTAND
                    if (drillStep) {
                        val page = pagerState.currentPage
                        ClickDock(
                            step = steps[page],
                            repsDone = reps.getOrElse(page) { 0 },
                            onClick = {
                                // Sound first: the click marks the
                                // moment, the count follows.
                                PawAudio.click(context)
                                if (page in reps.indices) {
                                    reps[page] = (reps[page] + 1).coerceAtMost(999)
                                }
                            },
                            onUndo = {
                                if (page in reps.indices) {
                                    reps[page] = (reps[page] - 1).coerceAtLeast(0)
                                }
                            }
                        )
                        Spacer(Modifier.height(12.dp))
                    }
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
                            if (drillStep) {
                                SecondaryButton(
                                    text = if (pagerState.currentPage == steps.lastIndex) {
                                        "Finish"
                                    } else {
                                        "Next"
                                    },
                                    modifier = Modifier.weight(2f)
                                ) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    scope.launch {
                                        pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                    }
                                }
                            } else PrimaryButton(
                                text = if (pagerState.currentPage == steps.lastIndex) {
                                    "Finish"
                                } else {
                                    "Next"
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
                            // Always works (P2-3): feedback defaults to
                            // "Just right", never a form before done.
                            PrimaryButton(
                                text = "Complete",
                                modifier = Modifier.weight(2f),
                                icon = PawIconName.Check
                            ) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                vm.completeLesson(
                                    lesson.id, effectiveFeedback
                                )
                                completed = true
                                burst += 1
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Timer as quiet text — tap to pause/resume, never a pill. */
@Composable
private fun QuietTimer(seconds: Int, running: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics {
                contentDescription = if (running) {
                    "Session timer ${formatDuration(seconds)}, tap to pause"
                } else {
                    "Session timer paused at ${formatDuration(seconds)}, tap to resume"
                }
            }
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PawIcon(
            if (running) PawIconName.Pause else PawIconName.Play,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = formatDuration(seconds),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Before-you-start, collapsed: guide why/needs, the source lesson
 * description (pack tips[0]) and extra trainer tips sit one tap deeper.
 * The guide note stays visible — it can carry a safety caveat.
 * Guide-flagged tips are suppressed everywhere.
 */
@Composable
private fun LessonIntro(lesson: Lesson) {
    val guide = CourseGuide.lesson(lesson.id)
    val description = CourseGuide.lessonDescription(lesson.tips)
    val extraTips = CourseGuide.extraLessonTips(
        lesson.tips,
        lesson.steps.map { it.tip }
    )
    val hasBody = guide?.needs?.isNotEmpty() == true ||
        description != null || extraTips.isNotEmpty()
    Column {
        guide?.note?.takeIf { it.isNotBlank() }?.let { note ->
            LeadNote(
                title = "Note",
                barColor = MaterialTheme.colorScheme.inversePrimary
            ) {
                ChunkedBody(note)
            }
            Spacer(Modifier.height(8.dp))
        }
        if (hasBody) {
            ExpandableNote(title = "Lesson text") {
                guide?.needs?.takeIf { it.isNotEmpty() }?.let { needs ->
                    Text(
                        text = needs.joinToString(" · "),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(Modifier.height(12.dp))
                }
                description?.let { text ->
                    ChunkedBody(text)
                    Spacer(Modifier.height(12.dp))
                }
                extraTips.forEach { tip ->
                    Text(
                        text = "Tip: $tip",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
            NotebookRule()
        }
    }
}

@Composable
private fun StepPage(
    lesson: Lesson,
    /** Mapped demo (solver/command) for the intro, null = skip honestly. */
    demoVideo: MediaWiring.DemoVideoRef? = null,
    lessonId: String,
    step: LessonStep,
    stepIndex: Int,
    dogName: String,
    // Caption-only lessons (e.g. Emotions): the "steps" are captions for
    // the video, so present them as a recap — no drill framing, no reps.
    captionRecap: Boolean = false
) {
    val reading = captionRecap ||
        CourseGuide.lesson(lessonId)?.kind == LessonKind.UNDERSTAND
    val stepTitle = PlaceholderLessons.stepHeadline(step, stepIndex)
    val instruction = CourseGuide.cleanPackText(step.instruction)
        .replace("Milo", dogName)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        // One bright moment: step photo when its pack has landed,
        // designed fallback until then; swaps in live, never blank.
        // Session intro (first step) for a Woofz lesson: no step
        // media exists, so the programme cover is the hero instead
        // of a motif dog; later steps keep the step slot.
        if (stepIndex == 0 && demoVideo != null) {
            // Session intro demo (demo-video.all placeholder until
            // upload): mapped solver/command demo, muted looping;
            // the lesson cover is the fallback until it lands.
            // Unmapped lessons skip this slot entirely below.
            DemoVideoSlot(
                kind = demoVideo.kind,
                id = demoVideo.id,
                title = lesson.title,
                modifier = Modifier.fillMaxWidth().height(220.dp)
                    .clip(RoundedCornerShape(16.dp)),
                fallback = { slotModifier ->
                    LessonOrProgrammeCoverPackImage(
                        lessonId = lessonId,
                        programmeId = lesson.programmeId,
                        contentDescription = lesson.title,
                        title = lesson.title,
                        boostOnMissing = false,
                        modifier = slotModifier
                    )
                }
            )
        } else if (MediaWiring.coverForLesson(lessonId, lesson.programmeId) != null) {
            LessonOrProgrammeCoverPackImage(
                lessonId = lessonId,
                programmeId = lesson.programmeId,
                contentDescription = lesson.title,
                title = lesson.title,
                modifier = Modifier.fillMaxWidth().height(220.dp)
                    .clip(RoundedCornerShape(16.dp))
            )
        } else StepPackImage(
            lessonId = lessonId,
            stepNumber = stepIndex + 1,
            programmeId = lesson.programmeId,
            contentDescription = stepTitle,
            modifier = Modifier.fillMaxWidth().height(220.dp)
                .clip(RoundedCornerShape(16.dp)),
            // Seeded by lesson+step, titled by both: every step of a
            // biting lesson stays serious, and no two lessons share a dog.
            seed = artSeedFor("$lessonId:${stepIndex + 1}"),
            title = lesson.title + " " + stepTitle
        )
        Spacer(Modifier.height(20.dp))

        Text(
            text = stepTitle,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(12.dp))

        if (reading) {
            // Watch/read mode: the text is the content, chunked, with
            // the tail one tap deeper.
            ChunkedBody(instruction, maxVisibleChunks = 1)
        } else {
            // One instruction visible. Short instructions show whole;
            // long ones lead with their first sentence and keep the
            // full text one tap deeper — never deleted.
            val (firstLine, rest) = firstSentenceOf(instruction)
            Text(
                text = firstLine,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            if (rest.isNotBlank()) {
                ExpandableNote(title = "Full step") {
                    ChunkedBody(instruction)
                }
            }
        }

        if (stepIndex == 0) {
            Spacer(Modifier.height(16.dp))
            LessonIntro(lesson = lesson)
        }

        // Guide-flagged raw tips (e.g. halving the dog's food for a week)
        // are never rendered as trainer guidance; the lesson note in the
        // intro gives the safe version. Source text stays in the pack.
        if (step.tip.isNotBlank() && !CourseGuide.isSuppressedTip(step.tip)) {
            Spacer(Modifier.height(8.dp))
            ExpandableNote(title = "Tip") {
                ChunkedBody(
                    CourseGuide.cleanPackText(step.tip).replace("Milo", dogName)
                )
            }
            NotebookRule()
        }

        // Reps + Click live in the pinned ClickDock below the pager
        // (drill steps only), never buried in this scroll.
        Spacer(Modifier.height(24.dp))
    }
}

private fun repTarget(step: LessonStep): Int = RepTarget.parse(step.reps)

/**
 * Pinned reps + Click dock: dots, count, Undo, one big Click. Always
 * above the fold on drill steps; absent on read/recap/feedback pages.
 * The click sound itself is fired by the caller (PawAudio.click) before
 * the count moves; PrimaryButton supplies the haptic.
 */
@Composable
private fun ClickDock(
    step: LessonStep,
    repsDone: Int,
    onClick: () -> Unit,
    onUndo: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val target = remember(step.reps) { repTarget(step) }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (target in 1..12) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(target) { dot ->
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(
                                    if (dot < repsDone) {
                                        MaterialTheme.colorScheme.inversePrimary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    }
                                )
                        )
                    }
                }
                Spacer(Modifier.width(16.dp))
            }
            MetaLine(
                text = when {
                    target > 0 && repsDone >= target -> "$repsDone/$target done"
                    target > 0 -> "$repsDone/$target"
                    step.reps.isNotBlank() -> step.reps
                    else -> "$repsDone reps"
                },
                modifier = Modifier.weight(1f)
            )
            if (repsDone > 0) {
                Text(
                    text = "Undo",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clickable(role = Role.Button) {
                            haptics.performHapticFeedback(
                                HapticFeedbackType.TextHandleMove
                            )
                            onUndo()
                        }
                        .semantics { contentDescription = "Remove one rep" }
                        .padding(horizontal = 8.dp, vertical = 12.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        // The treat-pouch moment: one big Click per good rep.
        PrimaryButton(
            text = "Click",
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .semantics {
                    contentDescription = "Click, mark one good rep"
                },
            icon = PawIconName.Sound,
            onClick = onClick
        )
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
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        ScenePackImage(
            sceneKey = "breed_jack_russell_agility",
            modifier = Modifier.size(104.dp),
            seed = artSeedFor(dogName),
            mood = DogMood.Focused,
            context = ArtContext.Profile
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "How did $dogName do?",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(8.dp))
        Spacer(Modifier.height(16.dp))
        listOf("Too easy", "Just right", "Too hard").forEach { value ->
            OptionRow(
                text = value,
                selected = feedback == value,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onFeedback(value)
                }
            )
            Spacer(Modifier.height(8.dp))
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
    lessonsDone: Int,
    streak: Int,
    burst: Int,
    nextLesson: Lesson?,
    nextCourse: Programme?,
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
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ScenePackImage(
                sceneKey = "celebration_puppy_golden",
                modifier = Modifier.size(132.dp),
                seed = artSeedFor(lesson.id),
                mood = DogMood.Joyful,
                context = ArtContext.Celebration
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = if (wasCompleted) "Logged" else "$dogName did it",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(20.dp))
            // Counts, not currency (P2-4) — same count Dog shows.
            MetaLine(
                listOf(
                    if (lessonsDone == 1) "1 lesson done"
                    else "$lessonsDone lessons done",
                    if (streak <= 1) "day 1" else "$streak days",
                    formatDuration(seconds)
                ).joinToString(" · ")
            )
            Spacer(Modifier.height(32.dp))
            if (nextLesson != null) {
                NextCoverThumb(
                    lessonId = nextLesson.id,
                    programmeId = nextLesson.programmeId,
                    title = nextLesson.title
                )
                PrimaryButton(
                    text = "Next: ${nextLesson.title}",
                    modifier = Modifier.fillMaxWidth(),
                    icon = PawIconName.Play
                ) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    nav(Route.Session(nextLesson.id))
                }
                Spacer(Modifier.height(12.dp))
                SecondaryButton(text = "Done", modifier = Modifier.fillMaxWidth()) {
                    nav(Route.Main(Tab.Today))
                }
            } else if (nextCourse != null) {
                val nextCourseTitle = CourseGuide.programme(nextCourse.id)
                    ?.ownerTitle?.ifBlank { null } ?: nextCourse.title
                ProgrammeCoverPackImage(
                    programmeId = nextCourse.id,
                    lessonIds = nextCourse.lessonIds,
                    contentDescription = null,
                    title = nextCourseTitle,
                    boostOnMissing = false,
                    modifier = Modifier.size(56.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
                Spacer(Modifier.height(12.dp))
                // ADDED (PawCoach) hand-off copy.
                PrimaryButton(
                    text = "Next course: $nextCourseTitle",
                    modifier = Modifier.fillMaxWidth(),
                    icon = PawIconName.Play
                ) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    nav(Route.ProgrammeDetail(nextCourse.id))
                }
                Spacer(Modifier.height(12.dp))
                SecondaryButton(text = "Done", modifier = Modifier.fillMaxWidth()) {
                    nav(Route.Main(Tab.Today))
                }
            } else {
                PrimaryButton(
                    text = "Done",
                    modifier = Modifier.fillMaxWidth(),
                    icon = PawIconName.Check
                ) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    nav(Route.Main(Tab.Today))
                }
            }
        }
        CelebrationBurst(trigger = burst, modifier = Modifier.fillMaxSize())
    }
}

/** Next-door cover thumb above a Next button; nothing when no cover. */
@Composable
private fun NextCoverThumb(lessonId: String, programmeId: String, title: String) {
    if (MediaWiring.coverForLesson(lessonId, programmeId) == null) return
    LessonOrProgrammeCoverPackImage(
        lessonId = lessonId,
        programmeId = programmeId,
        contentDescription = null,
        title = title,
        boostOnMissing = false,
        modifier = Modifier.size(56.dp).clip(RoundedCornerShape(14.dp))
    )
    Spacer(Modifier.height(12.dp))
}

/**
 * Placeholder lesson page (P0-6): the source lesson is not in the app yet.
 * No practise flow, no completion, no points, and no download promise —
 * no Woofz video pack exists. Added text is marked "PawCoach note:".
 */
@Composable
private fun PlaceholderLessonScreen(
    lesson: Lesson,
    nextLesson: Lesson?,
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
        ScreenHeader(
            title = lesson.category,
            subtitle = "Day ${lesson.day} · ${PlaceholderLessons.NOT_READY_LABEL}",
            onBack = back
        )
        Spacer(Modifier.height(24.dp))
        if (MediaWiring.coverForLesson(lesson.id, lesson.programmeId) != null) {
            LessonOrProgrammeCoverPackImage(
                lessonId = lesson.id,
                programmeId = lesson.programmeId,
                contentDescription = null,
                title = lesson.title,
                boostOnMissing = false,
                modifier = Modifier.size(120.dp)
                    .clip(RoundedCornerShape(16.dp))
            )
        } else {
            DogIllustration(
                modifier = Modifier.size(120.dp).alpha(0.55f),
                seed = artSeedFor(lesson.id),
                context = ArtContext.Lesson,
                title = lesson.title
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = lesson.title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(8.dp))
        Spacer(Modifier.height(12.dp))
        ChunkedBody(PlaceholderLessons.notReadyNote(lesson))
        Spacer(Modifier.height(32.dp))
        if (nextLesson != null) {
            NextCoverThumb(
                lessonId = nextLesson.id,
                programmeId = nextLesson.programmeId,
                title = nextLesson.title
            )
            PrimaryButton(
                text = "Next ready: ${nextLesson.title}",
                modifier = Modifier.fillMaxWidth(),
                icon = PawIconName.Play
            ) {
                nav(Route.Session(nextLesson.id))
            }
            Spacer(Modifier.height(12.dp))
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
        DogIllustration(modifier = Modifier.size(96.dp), seed = 5, mood = DogMood.Resting, context = ArtContext.Empty)
        Spacer(Modifier.height(16.dp))
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text(
            text = "…",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// ------------------------------------------------------- video-first row
//
// GoDog lessons are taught on video (one video per lesson; the text steps
// are captions/recap for what the video shows), so Session surfaces the
// video above the steps as ONE compact row. Videos auto-download in the
// background; ready means Watch, not ready means one quiet status line.
// Mapping (verified 40/40, see VIDEO-MAPPING.md):
// lesson.programmeId gd-prog-<slug> -> pack gd-video.<slug>
// (PackManager.packIdForProgramme), file inside the pack is
// video/<lessonId>.mp4, resolved on device by
// MediaEngine.resolveLessonVideo(context, lessonId, packId).

/**
 * Caption-only lessons whose "steps" describe what the video shows rather
 * than something to drill (Emotions). UNDERSTAND lessons (Don't Bite,
 * Stop Chewing, Dog Meeting) are owner-behaviour reads — they are NOT
 * caption recaps and must not be framed as "watch first / what you'll
 * see"; there is no such video lesson for them.
 */
private fun isCaptionRecapLesson(lessonId: String): Boolean =
    CourseGuide.lesson(lessonId)?.kind == LessonKind.VIDEO_REQUIRED

@Composable
private fun LessonVideoRow(lesson: Lesson, nav: (Route) -> Unit) {
    val context = LocalContext.current
    val packId = remember(lesson.programmeId) {
        PackManager.packIdForProgramme(lesson.programmeId)
    }

    if (packId == null) {
        // No published video pack for this programme (Woofz lessons):
        // no video row at all. A "Watch video" row here led to a
        // player with no file and an "Arriving" state that could
        // never resolve. Steps below are the lesson. (A local file,
        // if one ever exists, still gets its row.)
        val hasLocalVideo = remember(lesson.id) {
            MediaEngine.resolveLessonVideo(context, lesson.id) != null
        }
        if (!MediaWiring.showLessonVideoRow(lesson.programmeId, hasLocalVideo)) {
            return
        }
        VideoRowShell(
            lesson = lesson,
            title = "Watch video",
            actionLabel = "Watch",
            onAction = { nav(Route.LessonVideo(lesson.id)) }
        )
        return
    }

    // Videos auto-download. Ready: just play. Not yet: one quiet line.
    val autoWorks by remember(context) {
        WorkManager.getInstance(context.applicationContext)
            .getWorkInfosForUniqueWorkFlow(AutoDownloads.UNIQUE_WORK_NAME)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val autoWork = autoWorks.firstOrNull()
    val finishedCount = autoWorks.count { it.state.isFinished }
    val currentPackId = autoWork?.progress?.getString(PackManager.KEY_PACK_ID)
    var hasVideo by remember(lesson.id, packId) {
        mutableStateOf(MediaEngine.resolveLessonVideo(context, lesson.id, packId) != null)
    }
    var packInstalled by remember(packId) {
        mutableStateOf(PackManager.isInstalled(context, packId))
    }
    var packFailed by remember(packId) { mutableStateOf(false) }

    // Re-check disk as the queue moves, so the row flips to Watch live.
    LaunchedEffect(lesson.id, packId, finishedCount, currentPackId) {
        withContext(Dispatchers.IO) {
            hasVideo = MediaEngine.resolveLessonVideo(context, lesson.id, packId) != null
            packInstalled = PackManager.isInstalled(context, packId)
            packFailed = packId in AutoDownloads.failedPackIds(context)
        }
    }
    // Owner opened this lesson: its pack jumps the queue.
    LaunchedEffect(lesson.id, packId, hasVideo, packInstalled) {
        if (!hasVideo && !packInstalled) {
            withContext(Dispatchers.IO) { AutoDownloads.boost(context, packId) }
        }
    }

    val captionRecap = isCaptionRecapLesson(lesson.id)
    if (hasVideo) {
        VideoRowShell(
            lesson = lesson,
            title = "Watch video",
            actionLabel = "Watch",
            onAction = { nav(Route.LessonVideo(lesson.id)) }
        )
        return
    }

    val downloadingThisPack = autoWork?.state == WorkInfo.State.RUNNING &&
        currentPackId == packId
    val queueActive = autoWork?.state == WorkInfo.State.RUNNING ||
        autoWork?.state == WorkInfo.State.ENQUEUED ||
        autoWork?.state == WorkInfo.State.BLOCKED
    val (connected, unmetered) = remember(finishedCount, queueActive) {
        AutoDownloads.networkState(context)
    }
    val status = AutoDownloadPlanner.lessonVideoStatus(
        hasPack = true,
        hasVideoFile = false,
        packInstalled = packInstalled,
        mode = remember(finishedCount) { AutoDownloads.mode(context) },
        paused = remember(finishedCount) { AutoDownloads.isPaused(context) },
        failed = packFailed,
        downloadingThisPack = downloadingThisPack,
        queueActive = queueActive,
        connected = connected,
        unmetered = unmetered
    )
    // One quiet line only because this lesson's video isn't here yet
    // (P2-6): no percent, no progress bar — status lives in Settings.
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(vertical = 8.dp)
        ) {
            VideoCoverThumb(lesson)
            Spacer(Modifier.width(12.dp))
            Text(
                text = when (status) {
                    LessonVideoStatus.MISSING_FILE ->
                        "Video missing — practise the steps below."
                    LessonVideoStatus.PAUSED ->
                        "Video paused in Settings — practise the steps below."
                    LessonVideoStatus.OFF ->
                        "Video off in Settings — practise the steps below."
                    LessonVideoStatus.FAILED ->
                        "Video couldn't arrive — check Settings, or practise below."
                    else -> "Video on its way — practise the steps below."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
        }
        NotebookRule()
    }
}

/** Lesson cover as the video thumbnail, play badge on its corner. */
@Composable
private fun VideoCoverThumb(lesson: Lesson) {
    Box {
        LessonCoverPackImage(
            lessonId = lesson.id,
            programmeId = lesson.programmeId,
            contentDescription = null,
            title = lesson.title,
            // Session already boosts this pack for the video itself.
            boostOnMissing = false,
            modifier = Modifier.size(56.dp)
                .clip(RoundedCornerShape(12.dp))
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(22.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center
        ) {
            PawIcon(
                PawIconName.Play,
                modifier = Modifier.size(13.dp),
                tint = MaterialTheme.colorScheme.onPrimary
            )
        }
    }
}

/** One compact video row: cover thumbnail, title, one action. */
@Composable
private fun VideoRowShell(
    lesson: Lesson,
    title: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (MediaWiring.hasPublishedLessonMedia(lesson.programmeId)) {
                VideoCoverThumb(lesson)
            } else {
                PawIcon(
                    PawIconName.Play,
                    modifier = Modifier.size(24.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Button, onClick = onAction)
                    .semantics { contentDescription = "$actionLabel: $title" }
                    .padding(horizontal = 8.dp, vertical = 12.dp)
            )
        }
        NotebookRule()
    }
}

private fun nextLessonAfter(lessons: List<Lesson>, lesson: Lesson): Lesson? =
    PlaceholderLessons.nextRealLessonAfter(lessons, lesson)

private fun formatDuration(totalSeconds: Int): String {
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
