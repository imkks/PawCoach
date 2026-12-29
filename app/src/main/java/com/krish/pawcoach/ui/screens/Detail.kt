package com.krish.pawcoach.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.krish.pawcoach.PawViewModel
import com.krish.pawcoach.data.ContentPack
import com.krish.pawcoach.data.CourseGuide
import com.krish.pawcoach.data.Exams
import com.krish.pawcoach.data.Logic
import com.krish.pawcoach.data.MediaWiring
import com.krish.pawcoach.data.Programme
import com.krish.pawcoach.data.ProtocolDay
import com.krish.pawcoach.data.SolverGate
import com.krish.pawcoach.data.SolverRoute
import com.krish.pawcoach.data.SolverSafety
import com.krish.pawcoach.platform.MediaEngine
import com.krish.pawcoach.ui.Route
import com.krish.pawcoach.ui.Tab
import com.krish.pawcoach.ui.art.CelebrationBurst
import com.krish.pawcoach.ui.art.ArtContext
import com.krish.pawcoach.ui.art.DogIllustration
import com.krish.pawcoach.ui.art.artSeedFor
import com.krish.pawcoach.ui.art.PawIcon
import com.krish.pawcoach.ui.art.PawIconName
import com.krish.pawcoach.ui.art.PawPrint
import com.krish.pawcoach.ui.components.EmptyState
import com.krish.pawcoach.ui.components.ArticlePackImage
import com.krish.pawcoach.ui.components.BreedPackImage
import com.krish.pawcoach.ui.components.ChipPill
import com.krish.pawcoach.ui.components.CommandPackImage
import com.krish.pawcoach.ui.components.LessonOrProgrammeCoverPackImage
import com.krish.pawcoach.ui.components.ProgrammeCoverPackImage
import com.krish.pawcoach.ui.components.ScenePackImage
import com.krish.pawcoach.ui.components.SolverPackImage
import com.krish.pawcoach.ui.components.PrimaryButton
import com.krish.pawcoach.ui.components.ScreenHeader
import com.krish.pawcoach.ui.components.SecondaryButton
import com.krish.pawcoach.ui.components.TraitBar
import java.time.LocalDate
import java.time.format.DateTimeFormatter

// ------------------------------------------------------- notebook helpers
//
// Lane C presentation system, shared by Detail / Session / V2Screens /
// VideoPlayer (same package). Field-notebook rules: no cards, no pills,
// rows separated by hairlines, one signature lead line, weights 400/500,
// sentence case, radius 10/16, spacing on the 4dp grid. Colours come from
// MaterialTheme only, so Lane A's Biscuit & Berry theme carries through.
//
// Content locks held here: source order/titles/body are preserved, safety
// copy is always rendered complete (chunked, never collapsed or cut), and
// long source text goes one tap deeper via expandables — never deleted.

/**
 * The signature lead line: a thin track, the berry fill, and one treat dot
 * at the head. [progress] null draws the full line (section tick / rule).
 */
@Composable
internal fun LeadLine(
    progress: Float? = null,
    modifier: Modifier = Modifier,
    fill: Color = MaterialTheme.colorScheme.inversePrimary
) {
    val fraction = (progress ?: 1f).coerceIn(0f, 1f)
    BoxWithConstraints(modifier = modifier.fillMaxWidth().height(8.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .align(Alignment.CenterStart)
                .background(MaterialTheme.colorScheme.outlineVariant)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .height(2.dp)
                .align(Alignment.CenterStart)
                .background(fill)
        )
        Box(
            modifier = Modifier
                .offset(x = (maxWidth - 8.dp) * fraction)
                .size(8.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.inversePrimary)
                .align(Alignment.CenterStart)
        )
    }
}

/** Quiet meta text — replaces every pill: "12 lessons · 40 min · Beginner". */
@Composable
internal fun MetaLine(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
    )
}

/** Section head: short lead tick, title, optional meta on the right. */
@Composable
internal fun NotebookHead(title: String, meta: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .width(24.dp)
                .height(2.dp)
                .background(MaterialTheme.colorScheme.inversePrimary)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        if (!meta.isNullOrBlank()) MetaLine(meta)
    }
}

/** Hairline between notebook rows. */
@Composable
internal fun NotebookRule(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant)
    )
}

/**
 * One expandable notebook entry. The header is always visible; the body is
 * one tap deeper. Used for About-this-course, tips, long source text.
 */
@Composable
internal fun ExpandableNote(
    title: String,
    meta: String? = null,
    initiallyExpanded: Boolean = false,
    content: @Composable () -> Unit
) {
    var expanded by remember(title) { mutableStateOf(initiallyExpanded) }
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button) { expanded = !expanded }
                .semantics {
                    contentDescription =
                        if (expanded) "Collapse $title" else "Expand $title"
                },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            if (!meta.isNullOrBlank()) {
                MetaLine(meta)
                Spacer(Modifier.width(8.dp))
            }
            PawIcon(
                PawIconName.ChevronRight,
                modifier = Modifier
                    .size(20.dp)
                    .rotate(if (expanded) 90f else 0f),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)) {
                content()
            }
        }
    }
}

/** First sentence of [text] and everything after it ("" if none). */
internal fun firstSentenceOf(text: String): Pair<String, String> {
    val clean = text.trim()
    val match = Regex("""(?<=[.!?])\s+(?=[A-Z0-9"“])""").find(clean)
        ?: return clean to ""
    return clean.substring(0, match.range.first).trim() to
        clean.substring(match.range.last + 1).trim()
}

/** Paragraph chunks; a long paragraph becomes two-sentence chunks. */
internal fun textChunks(text: String): List<String> =
    text.split(Regex("""\n+""")).map { it.trim() }.filter { it.isNotEmpty() }
        .flatMap { paragraph ->
            if (paragraph.split(Regex("""\s+""")).size <= 55) {
                listOf(paragraph)
            } else {
                paragraph.split(Regex("""(?<=[.!?])\s+(?=[A-Z0-9"“])"""))
                    .map { it.trim() }.filter { it.isNotEmpty() }
                    .chunked(2).map { it.joinToString(" ") }
            }
        }

/**
 * Source body in readable chunks instead of a paragraph wall. Beyond
 * [maxVisibleChunks] the rest sits behind one "Keep reading" tap; the
 * words themselves are never cut. Safety copy passes the default (all).
 */
@Composable
internal fun ChunkedBody(
    text: String,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    color: Color = MaterialTheme.colorScheme.onSurface,
    maxVisibleChunks: Int = Int.MAX_VALUE,
    expandLabel: String = "Keep reading"
) {
    val chunks = remember(text) { textChunks(text) }
    var expanded by remember(text) { mutableStateOf(false) }
    val visible = if (expanded) chunks else chunks.take(maxVisibleChunks)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        visible.forEach { chunk ->
            Text(text = chunk, style = style, color = color)
        }
        if (!expanded && chunks.size > maxVisibleChunks) {
            Text(
                text = expandLabel,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Button) { expanded = true }
                    .padding(vertical = 12.dp)
            )
        }
    }
}

/**
 * Lead-bar note: a 2dp rule down the left, heading, then the full text.
 * Safety and referral copy use this — complete, first, never collapsed.
 */
@Composable
internal fun LeadNote(
    title: String,
    barColor: Color,
    content: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
    ) {
        Box(
            modifier = Modifier
                .width(2.dp)
                .fillMaxHeight()
                .background(barColor)
        )
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

/** One selectable answer row (assessment, feedback, exam options). */
@Composable
internal fun OptionRow(
    text: String,
    selected: Boolean,
    enabled: Boolean = true,
    subtitle: String? = null,
    trailingIcon: PawIconName? = null,
    container: Color? = null,
    contentDescription: String = text,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                container ?: if (selected) {
                    MaterialTheme.colorScheme.surfaceVariant
                } else {
                    Color.Transparent
                }
            )
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .semantics { this.contentDescription = contentDescription }
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .border(
                    width = 2.dp,
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outline
                    },
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (trailingIcon != null) {
            Spacer(Modifier.width(8.dp))
            PawIcon(trailingIcon, modifier = Modifier.size(20.dp))
        }
    }
}

/** Text tab with a lead underline — replaces filter/speed pill rows. */
@Composable
internal fun FilterTab(text: String, selected: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = if (selected) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1
        )
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(
                    if (selected) MaterialTheme.colorScheme.inversePrimary
                    else Color.Transparent
                )
        )
    }
}

// ---------------------------------------------------------------- Solver
//
// Order is fixed: title, safety (complete, always free), tonight's
// step, quick check, outcome, protocol days as numbered rows. Tonight is
// the first unchecked protocol day; it is withheld when the assessment
// routes to safety-first. Both marking
// and doing are gated behind the red-flag check (SolverSafety.gate,
// P1-2): before the check is answered — and, professional-first (e.g.
// biting), until the referral is acknowledged — protocol days are titles
// only, no task text and no lesson link. Completion stays paused
// professional-first even after acknowledgement; undo is never gated.

@Composable
fun SolverScreen(
    vm: PawViewModel,
    id: String,
    nav: (Route) -> Unit,
    back: () -> Unit
) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    // Acknowledging the professional-first referral is a per-visit choice;
    // the answers themselves are persisted (see below), so the pause
    // returns next visit. Until acknowledged, protocol days are titles
    // only — no task text, no lesson link (P1-2).
    var referralAcknowledged by remember(id) { mutableStateOf(false) }

    if (!ui.loaded) {
        LoadingState("…")
        return
    }

    val solver = ui.content.solver(id)
    if (solver == null) {
        NotFound(title = "Solver", body = "This solver isn't in the pack. Go back and pick another problem.", back = back)
        return
    }

    val dog = ui.user.activeDog()
    val dogName = dog?.name ?: "your dog"
    val progress = ui.user.activeProgress()
    val checkedDays = progress.solverDays[solver.id] ?: emptySet()
    // Unlock-all: protocol days are free. Safety + assessment triage stay
    // paywall-exempt regardless (SolverSafety, P0 safety lane).
    val safetyVisible = SolverSafety.isSafetyVisible(solver, premiumUnlocked = true)
    // Persisted answers (DogProgress.solverAnswers), not remember-only:
    // leaving mid-crisis and returning keeps the safety branching.
    val answers: Map<Int, Int> = (progress.solverAnswers[solver.id] ?: emptyList())
        .mapIndexedNotNull { index, option -> if (option >= 0) index to option else null }
        .toMap()
    val outcome = SolverSafety.evaluate(solver, answers)
    val isFavourite = solver.id in progress.favourites
    val tonight = solver.protocol.firstOrNull { it.day !in checkedDays }
    val gate = SolverSafety.gate(solver, answers)
    val canMarkDone = gate == SolverGate.OPEN
    val showTonight = canMarkDone &&
        outcome.route != SolverRoute.SAFETY_FIRST && tonight != null
    // Behaviour gate, not just marking gate (P1-2): task text and the
    // linked-lesson door stay withheld until the check is answered
    // clear, or — professional-first — until the referral above is
    // explicitly acknowledged. Marking stays paused either way
    // (SolverSafety.gate); undo is never gated.
    val protocolDetailsVisible = SolverSafety.protocolDetailsVisible(
        solver, answers, referralAcknowledged
    )

    LazyColumn(
        state = androidx.compose.foundation.lazy.rememberLazyListState(),
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        item(key = "header") {
            Column {
                ScreenHeader(
                    title = solver.title,
                    subtitle = "${solver.protocol.size} days",
                    onBack = back,
                    trailing = {
                        FavouriteButton(
                            isFavourite = isFavourite,
                            label = if (isFavourite) "Remove solver from favourites" else "Add solver to favourites",
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                vm.toggleFavourite(solver.id)
                            }
                        )
                    }
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Solver art from solver-media.all (upload pending:
                    // Canvas dog until it lands — mood/motif from the
                    // solver's own title, so biting and reactivity get
                    // a calm, serious dog and a shield, never the
                    // grinning poster dog). Hero keeps the boost,
                    // which no-ops while the pack is a placeholder.
                    SolverPackImage(
                        solverId = solver.id,
                        title = solver.title,
                        modifier = Modifier
                            .size(104.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                }
            }
        }

        // Safety copy renders BEFORE tonight, the assessment and the
        // protocol, complete and never paywalled (safetyPaywallExempt).
        if (safetyVisible && solver.safety.isNotBlank()) {
            item(key = "safety") {
                LeadNote(
                    title = "Safety first",
                    barColor = MaterialTheme.colorScheme.error
                ) {
                    ChunkedBody(solver.safety.replace("Milo", dogName))
                }
            }
        }

        if (showTonight && tonight != null) {
            item(key = "tonight") {
                val (firstLine, rest) = firstSentenceOf(
                    tonight.task.replace("Milo", dogName)
                )
                Column {
                    NotebookHead(
                        title = "Tonight",
                        meta = "Day ${tonight.day} of ${solver.protocol.size}"
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = tonight.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = firstLine,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    if (rest.isNotBlank()) {
                        ExpandableNote(title = "Full step") {
                            ChunkedBody(rest)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    PrimaryButton(
                        text = "Mark Day ${tonight.day} done",
                        modifier = Modifier.fillMaxWidth(),
                        enabled = canMarkDone,
                        icon = PawIconName.Check
                    ) {
                        if (canMarkDone) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            vm.toggleSolverDay(solver.id, tonight.day)
                        }
                    }
                    val linkedLesson = ui.content.lesson(tonight.lessonId)
                    if (linkedLesson != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable(role = Role.Button) {
                                    haptics.performHapticFeedback(
                                        HapticFeedbackType.TextHandleMove
                                    )
                                    nav(Route.Session(linkedLesson.id))
                                }
                                .padding(vertical = 8.dp)
                        ) {
                            if (MediaWiring.coverForLesson(
                                    linkedLesson.id, linkedLesson.programmeId
                                ) != null
                            ) {
                                LessonOrProgrammeCoverPackImage(
                                    lessonId = linkedLesson.id,
                                    programmeId = linkedLesson.programmeId,
                                    contentDescription = null,
                                    title = linkedLesson.title,
                                    boostOnMissing = false,
                                    modifier = Modifier.size(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                                Spacer(Modifier.width(12.dp))
                            }
                            Text(
                                text = linkedLesson.title,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Check not answered yet: Tonight's task and Mark-done stay
        // withheld; the check below is the only next step. (A
        // professional-first red flag needs no placeholder here — the
        // safety referral and paused protocol below carry it.)
        if (gate == SolverGate.ANSWER_CHECK_FIRST &&
            tonight != null
        ) {
            item(key = "tonight-gated") {
                Column {
                    NotebookHead(
                        title = "Tonight",
                        meta = "Day ${tonight.day} of ${solver.protocol.size}"
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Check first.",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(8.dp))
                    MetaLine(
                        "${answers.size}/${solver.assessment.size} answered"
                    )
                }
            }
        }

        if (solver.assessment.isNotEmpty()) {
            item(key = "assessment-head") {
                Column {
                    NotebookHead(
                        title = "Check",
                        meta = "${answers.size} of ${solver.assessment.size}"
                    )
                    Spacer(Modifier.height(12.dp))
                    LeadLine(
                        progress = answers.size.toFloat() /
                            solver.assessment.size.toFloat()
                    )
                }
            }
            items(
                solver.assessment.indices.toList(),
                key = { "assessment-$it" }
            ) { questionIndex ->
                val question = solver.assessment[questionIndex]
                Column(modifier = Modifier.animateItem()) {
                    Text(
                        text = "${questionIndex + 1}. ${question.q.replace("Milo", dogName)}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(8.dp))
                    question.options.forEachIndexed { optionIndex, option ->
                        OptionRow(
                            text = option,
                            selected = answers[questionIndex] == optionIndex,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                vm.setSolverAnswer(
                                    solver.id, questionIndex, optionIndex,
                                    solver.assessment.size
                                )
                            }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    NotebookRule()
                }
            }
            if (outcome.route == SolverRoute.SAFETY_FIRST) {
                // Red-flag / caution answers branch here, BEFORE any
                // protocol day is shown.
                item(key = "safety-referral") {
                    LeadNote(
                        title = if (outcome.professionalFirst) {
                            "Get professional help first"
                        } else {
                            "Safety before protocol"
                        },
                        barColor = MaterialTheme.colorScheme.error
                    ) {
                        ChunkedBody(SolverSafety.guidance(solver, outcome))
                    }
                }
            } else if (answers.size == solver.assessment.size) {
                item(key = "assessment-insight") {
                    LeadNote(
                        title = "Clear",
                        barColor = MaterialTheme.colorScheme.inversePrimary
                    ) {
                        Text(
text = "Start Day 1.",
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }
        }

        // Demo video (demo-video.all, placeholder until upload):
        // cover art until the pack lands, then muted looping demo.
        // Gated with the protocol details — a technique demo must
        // not bypass the red-flag check / referral acknowledgement.
        if (protocolDetailsVisible) {
            MediaWiring.demoVideoForSolver(solver.id)?.let { demo ->
                item(key = "demo-video") {
                    DemoVideoSlot(
                        kind = demo.kind,
                        id = demo.id,
                        title = solver.title,
                        modifier = Modifier.fillMaxWidth().height(200.dp)
                            .clip(RoundedCornerShape(16.dp)),
                        fallback = { slotModifier ->
                            SolverPackImage(
                                solverId = solver.id,
                                title = solver.title,
                                boostOnMissing = false,
                                modifier = slotModifier
                            )
                        }
                    )
                }
            }
        }

        item(key = "protocol-head") {
            Column {
                NotebookHead(
                    title = "Protocol",
                    meta = if (solver.protocol.isEmpty()) {
                        null
                    } else {
                        "${checkedDays.size}/${solver.protocol.size}"
                    }
                )
                if (!canMarkDone && solver.protocol.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    MetaLine(
                        if (gate == SolverGate.PROFESSIONAL_FIRST) {
                            "Paused. Professional help first."
                        } else {
                            "Check first."
                        }
                    )
                }
                if (solver.protocol.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    LeadLine(
                        progress = checkedDays.size.toFloat() /
                            solver.protocol.size.toFloat()
                    )
                } else {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "No days in this pack yet. " +
                            "Use the safety guidance above, or go back " +
                            "and pick another problem.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (gate == SolverGate.PROFESSIONAL_FIRST &&
                    !referralAcknowledged && solver.protocol.isNotEmpty()
                ) {
                    Spacer(Modifier.height(16.dp))
                    SecondaryButton(
                        text = "I understand — show the steps",
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        haptics.performHapticFeedback(
                            HapticFeedbackType.TextHandleMove
                        )
                        referralAcknowledged = true
                    }
                }
            }
        }
        items(solver.protocol, key = { "protocol-${it.day}" }) { protocolDay ->
            val linkedLesson = if (protocolDetailsVisible) {
                ui.content.lesson(protocolDay.lessonId)
            } else {
                null
            }
            ProtocolDayRow(
                detailsVisible = protocolDetailsVisible,
                protocolDay = protocolDay,
                dogName = dogName,
                checked = protocolDay.day in checkedDays,
                isTonight = showTonight && tonight?.day == protocolDay.day,
                // Undo is never gated; checking on is (SolverSafety).
                toggleEnabled = SolverSafety.canToggleDay(
                    solver, answers,
                    currentlyChecked = protocolDay.day in checkedDays
                ),
                gate = gate,
                linkedLessonTitle = linkedLesson?.title,
                linkedLessonId = linkedLesson?.id,
                linkedProgrammeId = linkedLesson?.programmeId,
                onToggle = {
                    if (SolverSafety.canToggleDay(
                            solver, answers,
                            currentlyChecked = protocolDay.day in checkedDays
                        )
                    ) {
                        haptics.performHapticFeedback(
                            if (protocolDay.day in checkedDays) {
                                HapticFeedbackType.TextHandleMove
                            } else {
                                HapticFeedbackType.LongPress
                            }
                        )
                        vm.toggleSolverDay(solver.id, protocolDay.day)
                    }
                },
                onOpenLesson = linkedLesson?.let { lesson ->
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        nav(Route.Session(lesson.id))
                    }
                }
            )
        }
    }
}

/**
 * One protocol day as a numbered notebook row. Collapsed it shows the day
 * and title; the full task and lesson link are one tap deeper. Tonight's
 * row starts open. The number circle ticks the day. When
 * [detailsVisible] is false (check unanswered, or professional-first
 * referral not yet acknowledged) the row is title only: no expand, no
 * task text, no lesson link.
 */
@Composable
private fun ProtocolDayRow(
    detailsVisible: Boolean,
    protocolDay: ProtocolDay,
    dogName: String,
    checked: Boolean,
    isTonight: Boolean,
    toggleEnabled: Boolean,
    gate: SolverGate,
    linkedLessonTitle: String?,
    linkedLessonId: String? = null,
    linkedProgrammeId: String? = null,
    onToggle: () -> Unit,
    onOpenLesson: (() -> Unit)?
) {
    var expanded by remember(protocolDay.day, isTonight, detailsVisible) {
        mutableStateOf(detailsVisible && isTonight && !checked)
    }
    val task = protocolDay.task.replace("Milo", dogName)
    val (firstLine, rest) = firstSentenceOf(task)
    Column {
        Row(verticalAlignment = Alignment.Top) {
            // 48dp hit area, 40dp visual circle unchanged (P1-5):
            // one hand, leash in the other.
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clickable(
                        role = Role.Checkbox,
                        enabled = toggleEnabled,
                        onClick = onToggle
                    )
                    .semantics {
                        contentDescription = when {
                            checked ->
                                "Day ${protocolDay.day} complete, tap to undo"
                            !toggleEnabled &&
                                gate == SolverGate.PROFESSIONAL_FIRST ->
                                "Day ${protocolDay.day} paused, professional help first"
                            !toggleEnabled ->
                                "Day ${protocolDay.day} locked, answer the check first"
                            else -> "Mark day ${protocolDay.day} complete"
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .alpha(if (toggleEnabled) 1f else 0.45f)
                        .clip(CircleShape)
                        .background(
                            if (checked) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (checked) {
                        PawIcon(
                            PawIconName.Check,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text(
                            text = "${protocolDay.day}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            // 48 + 8 keeps the title column where 40 + 16 put it.
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        // 48dp expand hit area, visual size unchanged.
                        .heightIn(min = 48.dp)
                        .then(
                            if (detailsVisible) {
                                Modifier
                                    .clickable(role = Role.Button) {
                                        expanded = !expanded
                                    }
                                    .semantics {
                                        contentDescription = if (expanded) {
                                            "Collapse day ${protocolDay.day}"
                                        } else {
                                            "Expand day ${protocolDay.day}"
                                        }
                                    }
                            } else {
                                Modifier
                            }
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = protocolDay.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        color = if (checked) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.weight(1f)
                    )
                    MetaLine(
                        when {
                            checked -> "Done"
                            isTonight -> "Tonight"
                            else -> ""
                        }
                    )
                    if (detailsVisible) {
                        Spacer(Modifier.width(8.dp))
                        PawIcon(
                            PawIconName.ChevronRight,
                            modifier = Modifier
                                .size(20.dp)
                                .rotate(if (expanded) 90f else 0f),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                AnimatedVisibility(visible = detailsVisible && expanded) {
                    Column(modifier = Modifier.padding(top = 4.dp)) {
                        ChunkedBody(task)
                        if (linkedLessonTitle != null && onOpenLesson != null) {
                            Spacer(Modifier.height(12.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable(
                                        role = Role.Button, onClick = onOpenLesson
                                    )
                                    .padding(vertical = 8.dp)
                            ) {
                                if (linkedLessonId != null &&
                                    linkedProgrammeId != null &&
                                    MediaWiring.coverForLesson(
                                        linkedLessonId, linkedProgrammeId
                                    ) != null
                                ) {
                                    LessonOrProgrammeCoverPackImage(
                                        lessonId = linkedLessonId,
                                        programmeId = linkedProgrammeId,
                                        contentDescription = null,
                                        title = linkedLessonTitle,
                                        boostOnMissing = false,
                                        modifier = Modifier.size(48.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                    Spacer(Modifier.width(12.dp))
                                }
                                Text(
                                    text = linkedLessonTitle,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        NotebookRule()
    }
}

// ---------------------------------------------------------------- Article
//
// Title, one-line outcome (first takeaway), meta, then the body in chunks.
// The hero image is the one bright moment; nothing sits in a card.

@Composable
fun ArticleScreen(
    vm: PawViewModel,
    id: String,
    nav: (Route) -> Unit,
    back: () -> Unit
) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current

    if (!ui.loaded) {
        LoadingState("Loading…")
        return
    }

    val article = ui.content.article(id)
    if (article == null) {
        NotFound(title = "Article", body = "Not in this pack. Go back and pick another guide.", back = back)
        return
    }

    val dog = ui.user.activeDog()
    val dogName = dog?.name ?: "your dog"
    val progress = ui.user.activeProgress()
    val isFavourite = article.id in progress.favourites
    // Certificate templates are not reading material — never recommend them.
    val related = ui.content.readingArticles()
        .filter { it.id != article.id }
        .sortedByDescending { it.category == article.category }
        .take(3)

    LazyColumn(
        state = androidx.compose.foundation.lazy.rememberLazyListState(),
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        item(key = "header") {
            Column {
                ScreenHeader(
                    title = article.category,
                    subtitle = "${article.minutes} min",
                    onBack = back,
                    trailing = {
                        FavouriteButton(
                            isFavourite = isFavourite,
                            label = if (isFavourite) "Remove bookmark" else "Bookmark article",
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                vm.toggleFavourite(article.id)
                            }
                        )
                    }
                )
                Spacer(Modifier.height(8.dp))
                ArticlePackImage(
                    articleId = article.id,
                    contentDescription = article.title,
                    title = article.title,
                    modifier = Modifier.fillMaxWidth().height(200.dp)
                        .clip(RoundedCornerShape(16.dp))
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = article.title,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Medium
                )
                article.takeaways.firstOrNull()?.let { outcome ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = outcome.replace("Milo", dogName),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (article.takeaways.size > 1) {
            item(key = "takeaways") {
                Column {
                    ExpandableNote(title = "Short version") {
                    Spacer(Modifier.height(12.dp))
                    val rest = article.takeaways.drop(1)
                    rest.forEach { takeaway ->
                        Row(verticalAlignment = Alignment.Top) {
                            PawIcon(
                                PawIconName.Check,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = takeaway.replace("Milo", dogName),
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                    }
                }
            }
        }

        item(key = "body") {
            // Source paragraphs in order, chunked; past three chunks
            // the rest is one tap deeper, never deleted.
            ChunkedBody(
                text = article.body.joinToString("\n\n") {
                    it.replace("Milo", dogName)
                },
                maxVisibleChunks = 1
            )
        }

        if (related.isNotEmpty()) {
            item(key = "related-head") {
                NotebookHead(title = "Read next")
            }
            items(related, key = { "related-${it.id}" }) { relatedArticle ->
                Column(modifier = Modifier.animateItem()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clickable(role = Role.Button) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                nav(Route.ArticleDetail(relatedArticle.id))
                            }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (MediaWiring.hasPublishedArticleMedia(
                                relatedArticle.id
                            )
                        ) {
                            ArticlePackImage(
                                articleId = relatedArticle.id,
                                contentDescription = null,
                                thumb = true,
                                title = relatedArticle.title,
                                boostOnMissing = false,
                                modifier = Modifier.size(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            Spacer(Modifier.width(12.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = relatedArticle.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            MetaLine(
                                "${relatedArticle.minutes} min"
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        PawIcon(
                            PawIconName.ChevronRight,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    NotebookRule()
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Breed
//
// Name, temperament in one line, meta line, traits as bars, care notes one
// tap deeper, then the breed's course as a compact row + start action.

@Composable
fun BreedScreen(
    vm: PawViewModel,
    id: String,
    nav: (Route) -> Unit,
    back: () -> Unit
) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current

    if (!ui.loaded) {
        LoadingState("Loading…")
        return
    }

    val breed = ui.content.breed(id)
    if (breed == null) {
        NotFound(title = "Breed guide", body = "Not in this pack. Go back and pick another breed.", back = back)
        return
    }

    val progress = ui.user.activeProgress()
    val isFavourite = breed.id in progress.favourites
    val programme = ui.content.programme(breed.programmeId)
    // Puppy slot: defaults to puppy when this is the owner's own
    // puppy breed; toggle reaches both published photos either way.
    val ownDog = ui.user.activeDog()
    var showPuppy by remember(breed.id) {
        mutableStateOf(
            ownDog != null &&
                MediaWiring.breedPhotoPuppy(ownDog.ageGroup) &&
                MediaWiring.breedIdForName(ownDog.breed, ui.content.breeds) == breed.id
        )
    }

    LazyColumn(
        state = androidx.compose.foundation.lazy.rememberLazyListState(),
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        item(key = "header") {
            Column {
                ScreenHeader(
                    title = "Breed guide",
                    onBack = back,
                    trailing = {
                        FavouriteButton(
                            isFavourite = isFavourite,
                            label = if (isFavourite) "Remove breed from favourites" else "Add breed to favourites",
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                vm.toggleFavourite(breed.id)
                            }
                        )
                    }
                )
                Spacer(Modifier.height(8.dp))
                // Real breed photo (adult/puppy, breed-media.all);
                // until the pack lands, a dog with this breed's coat,
                // ears and snout — not a seed.
                BreedPackImage(
                    breedId = breed.id,
                    breedName = breed.name,
                    puppy = showPuppy,
                    contentDescription = if (showPuppy) {
                        "${breed.name} puppy"
                    } else breed.name,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(208.dp)
                        .clip(RoundedCornerShape(20.dp))
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChipPill(
                        text = "Adult",
                        selected = !showPuppy,
                        onClick = { showPuppy = false }
                    )
                    ChipPill(
                        text = "Puppy",
                        selected = showPuppy,
                        onClick = { showPuppy = true }
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = breed.name,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(8.dp))
                if (breed.temperament.isNotBlank()) {
                    val (firstLine, rest) = firstSentenceOf(breed.temperament)
                    Text(
                        text = firstLine,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (rest.isNotBlank()) {
                        ExpandableNote(title = "Temperament") {
                            ChunkedBody(rest)
                        }
                    }
                }
                val stats = listOfNotNull(
                    breed.size.takeIf { it.isNotBlank() },
                    breed.weight.takeIf { it.isNotBlank() },
                    breed.lifespan.takeIf { it.isNotBlank() }
                        ?.let { "$it years" }
                )
                if (stats.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    MetaLine(stats.joinToString(" · "))
                }
            }
        }

        item(key = "traits") {
            Column {
                NotebookHead(title = "Traits", meta = "/5")
                Spacer(Modifier.height(12.dp))
                if (breed.hasEnrichedTraits) {
                    TraitBar(label = "Energy", value = breed.energy, max = 5)
                    Spacer(Modifier.height(12.dp))
                    TraitBar(label = "Trainability", value = breed.trainability, max = 5)
                    Spacer(Modifier.height(12.dp))
                    TraitBar(label = "Grooming", value = breed.grooming, max = 5)
                    Spacer(Modifier.height(12.dp))
                    TraitBar(label = "Barking", value = breed.barking, max = 5)
                } else {
                    // Unenriched breeds ship fake 3/5 defaults — do not
                    // present them as data.
                    Text(
                        text = "No ratings.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Care text for unenriched breeds is a placeholder string — omit it.
        if (breed.hasEnrichedTraits && breed.care.isNotBlank()) {
            item(key = "care") {
                ExpandableNote(title = "Care") {
                    ChunkedBody(breed.care)
                }
            }
        }

        if (programme != null) {
            item(key = "programme") {
                val ownerTitle = CourseGuide.programme(programme.id)?.ownerTitle
                    ?: programme.title
                Column {
                    NotebookHead(title = "Course")
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ProgrammeCoverPackImage(
                            programmeId = programme.id,
                            lessonIds = programme.lessonIds,
                            contentDescription = null,
                            title = programme.title + " " + programme.category,
                            boostOnMissing = false,
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ownerTitle,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Medium
                            )
                            MetaLine(
                                listOf(
                                    programme.category,
                                    "${programme.days} days",
                                    programme.level
                                ).filter { it.isNotBlank() }.joinToString(" · ")
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        PawIcon(
                            PawIconName.ChevronRight,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    PrimaryButton(
                        text = "Start",
                        modifier = Modifier.fillMaxWidth(),
                        icon = PawIconName.Play
                    ) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        nav(Route.ProgrammeDetail(programme.id))
                    }
                }
            }
        }
    }
}

// ------------------------------------------------- Owner-words course guide
//
// CourseGuide (data/CourseGuide.kt) is the single owner-language source.
// Every field rendered below comes from the guide, with the pack's
// original titles kept as secondary text. Added PawCoach wording is
// never presented as source copy; safety boundaries in the guide are
// marked "(PawCoach note: …)" there.

/** Plain-English subtitle for trainer-jargon lesson titles, or null. */
fun plainLessonSubtitle(lessonId: String): String? =
    CourseGuide.lesson(lessonId)?.let { it.subtitle.ifBlank { it.outcome } }

/** Owner title for a programme, falling back to the pack title. */
fun plainProgrammeTitle(programmeId: String, packTitle: String): String =
    CourseGuide.programme(programmeId)?.ownerTitle?.ifBlank { null } ?: packTitle

/** Owner title for a lesson, falling back to the pack title. */
fun plainLessonTitle(lessonId: String, packTitle: String): String =
    CourseGuide.lesson(lessonId)?.plainTitle?.ifBlank { null } ?: packTitle

/**
 * "About this course": whoFor / whyNow / needs / before-after and the
 * lessons in plain words collapse into ONE expandable, so programme
 * detail leads with outcome, meta, Continue and the lessons list (Train
 * lane) instead of an essay card. Nothing is deleted — every guide field
 * is inside, in guide order. Programmes without a guide entry get an
 * honest fallback, never the pack's template description as owner copy.
 */
@Composable
fun ProgrammeOwnerSummary(
    content: ContentPack,
    programme: Programme,
    showLessons: Boolean = true
) {
    val guide = CourseGuide.programme(programme.id)
    val needs = guide?.needs.orEmpty()
    val contentNote = guide?.contentNote.orEmpty()
    if (needs.isEmpty() && contentNote.isBlank()) return
    Column {
        NotebookRule()
        ExpandableNote(title = "About") {
            if (needs.isNotEmpty()) {
                OwnerSummaryRow("Need", needs.joinToString("\n") { "• $it" })
            }
            if (contentNote.isNotBlank()) {
                OwnerSummaryRow("Content", contentNote)
            }
        }
        NotebookRule()
    }
}

@Composable
private fun OwnerSummaryRow(label: String, body: String) {
    Text(
        text = label,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.primary
    )
    Spacer(Modifier.height(4.dp))
    ChunkedBody(body)
    Spacer(Modifier.height(16.dp))
}

/**
 * "Go deeper" links from a GoDog (gd-*) course to the matching Woofz
 * command guides / programmes, so the two catalogues read as one
 * curriculum (start here → go deeper there) instead of duplicates.
 * Command guides have no detail route yet, so they are named as static
 * rows; programme matches navigate. Renders nothing for non-GoDog
 * programmes or no matches.
 */
@Composable
fun GoDeeperSection(content: ContentPack, programme: Programme, nav: (Route) -> Unit) {
    if (!programme.id.startsWith("gd-")) return
    // GoDog lesson title -> Woofz command guide name (exact names in core-pack).
    val commandByLessonTitle = mapOf(
        "Sit" to "Sit", "Sit & Stay" to "Sit & Stay with 3Ds", "Stay" to "Stay",
        "Come" to "Come", "Come on Leash" to "Come", "Down (Part 1)" to "Down",
        "Down (Part 2)" to "Down & Stay with 3Ds", "Leave it" to "Leave it",
        "Take It & Drop It" to "Drop it", "Don't jump" to "Sit to Greet Practice",
        "Heel" to "The \"Easy Heel\" Game"
    )
    val lessons = content.lessonsOf(programme)
    val commandMatches = lessons.mapNotNull { lesson ->
        val commandName = commandByLessonTitle[lesson.title] ?: return@mapNotNull null
        val command = content.commands.firstOrNull { it.name == commandName }
            ?: return@mapNotNull null
        lesson.title to command
    }.distinctBy { it.second.id }
    // Heel also has a full Woofz programme (4 lessons) — that one can navigate.
    val heelProgramme = if (lessons.any { it.title == "Heel" }) {
        content.programmes.firstOrNull { it.title == "Heel Training" && it.lessonIds.isNotEmpty() }
    } else null
    if (commandMatches.isEmpty() && heelProgramme == null) return
    var selectedCommand by remember {
        mutableStateOf<com.krish.pawcoach.data.CommandItem?>(null)
    }

    Column {
        Spacer(Modifier.height(16.dp))
        NotebookHead(title = "Go deeper")
        // Command rows: published icon (48 commands) + how-to dialog
        // with the command cover; screens-only commands keep the
        // motif fallback inside the same slot.
        commandMatches.forEach { (_, command) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable(role = Role.Button) {
                        selectedCommand = command
                    }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CommandPackImage(
                    commandId = command.id,
                    icon = true,
                    contentDescription = null,
                    title = command.name,
                    boostOnMissing = false,
                    modifier = Modifier.size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = command.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                PawIcon(
                    PawIconName.ChevronRight,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (commandMatches.isNotEmpty()) NotebookRule()
        if (heelProgramme != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable(role = Role.Button) {
                        nav(Route.ProgrammeDetail(heelProgramme.id))
                    }
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProgrammeCoverPackImage(
                    programmeId = heelProgramme.id,
                    lessonIds = heelProgramme.lessonIds,
                    contentDescription = null,
                    title = heelProgramme.title,
                    boostOnMissing = false,
                    modifier = Modifier.size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Heel → ${heelProgramme.title}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium
                    )
                    MetaLine(
                        "${heelProgramme.lessonIds.size} lessons"
                    )
                }
                PawIcon(
                    PawIconName.ChevronRight,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            NotebookRule()
        }
    }
    CommandHowToDialog(
        command = selectedCommand,
        onDismiss = { selectedCommand = null }
    )
}

// ---------------------------------------------------------------- Exam
//
// Short exams (P0-5). Woofz never had one 1,290-question exam: it had
// 145 short exams attached to plan steps / programmes. This screen
// therefore opens either the catalogue of short quizzes, one programme's
// linked mini quiz, or one source exam — a sitting is always a single
// intact source exam (see data/Exams.kt). Image questions whose
// illustrations are not in the pack are held back, never shown
// imageless, and a certificate is shown only for the programmes Woofz
// actually certificated, once completed.
//
// Presentation: question, options, progress numbers. Nothing else.

@Composable
fun ExamScreen(
    vm: PawViewModel,
    nav: (Route) -> Unit,
    back: () -> Unit,
    programmeId: String? = null,
    examId: String? = null
) {
    val ui by vm.state.collectAsStateWithLifecycle()

    if (!ui.loaded) {
        LoadingState("…")
        return
    }

    val programme = programmeId?.let { ui.content.programme(it) }
    var chosenExamId by remember(examId, programmeId) { mutableStateOf(examId) }

    val examSet = when {
        chosenExamId != null -> Exams.examById(ui.content, chosenExamId)
        programme != null -> Exams.examForProgramme(ui.content, programme)
        else -> null
    }

    if (examSet == null) {
        if (programme != null) {
            // No source exam for this programme: say so honestly instead
            // of dropping the owner into an unrelated mega-exam.
            val certificate = Exams.certificateTitle(programme)
            NotFound(
                title = programme.title,
                body = if (certificate != null) "No quiz. Finish sessions: \"$certificate\"." else "No quiz here. Finish this course's sessions first.",
                back = back
            )
        } else {
            ExamCatalogue(
                exams = Exams.availableExams(ui.content),
                onPick = { chosenExamId = it },
                back = back
            )
        }
        return
    }

    ExamSitting(
        vm = vm,
        nav = nav,
        back = back,
        examSet = examSet,
        programme = programme,
        onChooseAnother = if (programme == null) {
            { chosenExamId = null }
        } else {
            null
        }
    )
}

@Composable
private fun ExamCatalogue(
    exams: List<Exams.ExamSet>,
    onPick: (String) -> Unit,
    back: () -> Unit
) {
    val heldBack = exams.sumOf { it.excludedImageCount }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
            ScreenHeader(
                title = "Quizzes",
                subtitle = null,
                onBack = back
            )
        }
        if (exams.isEmpty()) {
            EmptyState(
                title = "No quizzes yet",
                body = "No quizzes in this pack yet. Train a course first, then come back.",
                actionText = "Back",
                onAction = back
            )
        } else {
            LazyColumn(
                state = androidx.compose.foundation.lazy.rememberLazyListState(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(exams, key = { it.id }) { exam ->
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clickable(role = Role.Button) { onPick(exam.id) }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = exam.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                MetaLine(
                                    buildString {
                                        append("${exam.questions.size} questions")
                                        if (!exam.isSourceExam) append(" · practice set")
                                        if (exam.excludedImageCount > 0) {
                                            append(
                                                " · ${exam.excludedImageCount} picture " +
                                                    if (exam.excludedImageCount == 1) {
                                                        "question held back"
                                                    } else {
                                                        "questions held back"
                                                    }
                                            )
                                        }
                                    }
                                )
                            }
                            PawIcon(
                                PawIconName.ChevronRight,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        NotebookRule()
                    }
                }
            }
        }
    }
}

@Composable
private fun ExamSitting(
    vm: PawViewModel,
    nav: (Route) -> Unit,
    back: () -> Unit,
    examSet: Exams.ExamSet,
    programme: Programme?,
    onChooseAnother: (() -> Unit)?
) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    val questions = examSet.questions

    val dog = ui.user.activeDog()
    val dogName = dog?.name ?: "your dog"
    val progress = ui.user.activeProgress()

    var index by remember(examSet.id) { mutableIntStateOf(0) }
    var finished by remember(examSet.id) { mutableStateOf(false) }
    var recorded by remember(examSet.id) { mutableStateOf(false) }
    var burst by remember(examSet.id) { mutableIntStateOf(0) }
    val answers = remember(examSet.id) {
        mutableStateListOf<Int>().apply { repeat(questions.size) { add(-1) } }
    }
    val score = Logic.examScorePercent(answers.toList(), questions)
    val passed = Logic.examPassed(score)
    // Certificate only where the source had one AND the programme is
    // complete; a quiz pass alone never mints one (P0-5).
    val earnedCertificate = programme
        ?.takeIf { Exams.certificateEarned(it, progress.completedLessons) }
        ?.let { Exams.certificateTitle(it) }

    AnimatedContent(
        targetState = finished,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "examFinished"
    ) { isFinished ->
        if (isFinished) {
            ExamResult(
                dogName = dogName,
                examTitle = examSet.title,
                isSourceExam = examSet.isSourceExam,
                certificateTitle = if (passed) earnedCertificate else null,
                programmeTitle = programme?.title,
                score = score,
                passed = passed,
                correctCount = answers.indices.count { answers[it] == questions[it].answerIndex },
                questionCount = questions.size,
                best = maxOf(progress.examBest, score),
                burst = burst,
                onRetry = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    for (i in answers.indices) answers[i] = -1
                    index = 0
                    recorded = false
                    finished = false
                },
                onChooseAnother = onChooseAnother,
                onTrain = { nav(Route.Main(Tab.Train)) },
                back = back
            )
        } else {
            val question = questions[index]
            val selected = answers.getOrElse(index) { -1 }
            val answered = selected >= 0
            val isCorrect = answered && selected == question.answerIndex
            // Pack explanations for Woofz questions are just provenance
            // ("From exam: X"), not a rationale — don't present them as one.
            val rationale = question.explanation
                .takeUnless { it.startsWith("From exam:", ignoreCase = true) }
                ?.replace("Milo", dogName)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .statusBarsPadding()
            ) {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                    ScreenHeader(title = examSet.title, onBack = back)
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MetaLine(
                            "${index + 1}/${questions.size} · pass 80%" +
                                if (!examSet.isSourceExam) " · practice" else "",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    LeadLine(
                        progress = (index + 1).toFloat() / questions.size.toFloat()
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = question.q.replace("Milo", dogName),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(24.dp))
                    question.options.forEachIndexed { optionIndex, option ->
                        val isSelected = selected == optionIndex
                        val isAnswer = optionIndex == question.answerIndex
                        val state = when {
                            !answered -> ExamOptionState.Idle
                            isAnswer -> ExamOptionState.Correct
                            isSelected -> ExamOptionState.Wrong
                            else -> ExamOptionState.Dimmed
                        }
                        Box(
                            modifier = Modifier.alpha(
                                if (state == ExamOptionState.Dimmed) 0.55f else 1f
                            )
                        ) {
                            OptionRow(
                                text = option.replace("Milo", dogName),
                                selected = isSelected || (answered && isAnswer),
                                enabled = !answered,
                                trailingIcon = when (state) {
                                    ExamOptionState.Correct -> PawIconName.Check
                                    ExamOptionState.Wrong -> PawIconName.Close
                                    else -> null
                                },
                                container = when (state) {
                                    ExamOptionState.Correct ->
                                        MaterialTheme.colorScheme.primaryContainer
                                    ExamOptionState.Wrong ->
                                        MaterialTheme.colorScheme.errorContainer
                                    else -> null
                                },
                                contentDescription = when (state) {
                                    ExamOptionState.Correct ->
                                        "Correct answer: ${option.replace("Milo", dogName)}"
                                    ExamOptionState.Wrong ->
                                        "Your answer, incorrect: ${option.replace("Milo", dogName)}"
                                    else -> option.replace("Milo", dogName)
                                },
                                onClick = {
                                    if (!answered) {
                                        answers[index] = optionIndex
                                        haptics.performHapticFeedback(
                                            if (optionIndex == question.answerIndex) {
                                                HapticFeedbackType.LongPress
                                            } else {
                                                HapticFeedbackType.TextHandleMove
                                            }
                                        )
                                    }
                                }
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                    }

                    AnimatedVisibility(visible = answered, enter = fadeIn(), exit = fadeOut()) {
                        Column {
                            Spacer(Modifier.height(16.dp))
                            LeadNote(
                                title = if (isCorrect) "Right" else "Not quite",
                                barColor = if (isCorrect) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.error
                                }
                            ) {
                                if (rationale != null) {
                                    ChunkedBody(rationale)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }

                Column(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    PrimaryButton(
                        text = if (index == questions.lastIndex) "See result" else "Next",
                        modifier = Modifier.fillMaxWidth(),
                        enabled = answered,
                        icon = if (index == questions.lastIndex) {
                            PawIconName.Trophy
                        } else {
                            PawIconName.ChevronRight
                        }
                    ) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (index == questions.lastIndex) {
                            if (!recorded) {
                                vm.recordExam(score)
                                recorded = true
                            }
                            if (passed) burst += 1
                            finished = true
                        } else {
                            index += 1
                        }
                    }
                }
            }
        }
    }
}

private enum class ExamOptionState { Idle, Correct, Wrong, Dimmed }

@Composable
private fun ExamResult(
    dogName: String,
    examTitle: String,
    isSourceExam: Boolean,
    // Non-null only when the linked programme had a source certificate
    // and is complete; a quiz pass alone never shows a certificate.
    certificateTitle: String?,
    programmeTitle: String?,
    score: Int,
    passed: Boolean,
    correctCount: Int,
    questionCount: Int,
    best: Int,
    burst: Int,
    onRetry: () -> Unit,
    onChooseAnother: (() -> Unit)?,
    onTrain: () -> Unit,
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
                sceneKey = if (passed) "celebration_graduation_collie"
                    else "exam_quiz_boxer",
                modifier = Modifier.size(120.dp), seed = 9, happy = passed
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = when {
                    passed && certificateTitle != null -> "Certificate earned"
                    passed -> "Quiz passed"
                    else -> "So close"
                },
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = when {
                    passed && certificateTitle != null ->
                        "$examTitle passed."
                    passed && !isSourceExam ->
                        "Practice only."
                    passed ->
                        "$examTitle passed."
                    else ->
                        "Pass: 80%."
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))
            Text(
                text = "$score%",
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(4.dp))
            MetaLine(
                "$correctCount/$questionCount · best $best%"
            )

            if (passed && certificateTitle != null) {
                Spacer(Modifier.height(24.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.inversePrimary,
                            shape = RoundedCornerShape(16.dp)
                        )
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "$certificateTitle — $dogName",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "$examTitle passed with $score% · " +
                            LocalDate.now().format(DateTimeFormatter.ofPattern("d MMMM yyyy")),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(Modifier.height(32.dp))
            PrimaryButton(
                text = if (passed) "Train" else "Retry",
                modifier = Modifier.fillMaxWidth(),
                icon = if (passed) PawIconName.Train else PawIconName.Play
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                if (passed) onTrain() else onRetry()
            }
            Spacer(Modifier.height(12.dp))
            SecondaryButton(
                text = when {
                    passed && onChooseAnother != null -> "Another quiz"
                    passed -> "Retake"
                    else -> "Train"
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                when {
                    passed && onChooseAnother != null -> onChooseAnother()
                    passed -> onRetry()
                    else -> onTrain()
                }
            }
        }
        if (passed) {
            CelebrationBurst(trigger = burst, modifier = Modifier.fillMaxSize())
        }
    }
}

// ---------------------------------------------------------------- Shared

@Composable
private fun FavouriteButton(isFavourite: Boolean, label: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .semantics { contentDescription = label }
    ) {
        PawIcon(
            PawIconName.Heart,
            modifier = Modifier.size(24.dp),
            tint = if (isFavourite) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}

@Composable
private fun NotFound(title: String, body: String, back: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(20.dp)
    ) {
        ScreenHeader(title = title, onBack = back)
        Spacer(Modifier.height(24.dp))
        EmptyState(
            title = "Not found",
            body = body,
            actionText = "Back",
            onAction = back
        )
    }
}

@Composable
private fun LoadingState(message: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        DogIllustration(modifier = Modifier.size(96.dp), seed = 6, happy = true)
        Spacer(Modifier.height(16.dp))
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
