package com.krish.pawcoach.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.krish.pawcoach.data.MediaWiring
import com.krish.pawcoach.data.PackImagePaths
import com.krish.pawcoach.data.SceneMedia
import com.krish.pawcoach.platform.AutoDownloads
import com.krish.pawcoach.platform.MediaEngine
import com.krish.pawcoach.platform.PackManager
import com.krish.pawcoach.platform.PackReady
import com.krish.pawcoach.ui.art.ArtContext
import com.krish.pawcoach.ui.art.DogAvatar
import com.krish.pawcoach.ui.art.DogIllustration
import com.krish.pawcoach.ui.art.DogMood
import com.krish.pawcoach.ui.art.artSeedFor
import com.krish.pawcoach.ui.art.PackImageFallback
import com.krish.pawcoach.ui.art.PawIcon
import com.krish.pawcoach.ui.art.PawIconName
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.krish.pawcoach.ui.theme.LocalPawTokens
import com.krish.pawcoach.ui.theme.PawIcons
import com.krish.pawcoach.ui.theme.PawMotion
import com.krish.pawcoach.ui.theme.PawRadius
import com.krish.pawcoach.ui.theme.PawSpacing
import com.krish.pawcoach.ui.theme.toSentenceCase
import java.util.Locale
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------
// Quiet chrome for the field-notebook direction (Lane A tokens, Biscuit &
// Berry default). Rules held in every component below:
//   * flat fills, hairline borders, no shadow, no glow, no gradients
//   * radius 10 controls / 16 cards, spacing on the 4dp grid, icons 18dp
//   * weights 400/500 only, sentence case, no emoji, no green/teal
//   * the one accent (berry signal) is spent on the lead line, the clip
//     dot and stamps — chrome itself stays ink and paper
// Public signatures are unchanged from the pre-unslop file, so every screen
// call site keeps compiling; LeadLine / AboutSection / MetaChipRow /
// HairlineDivider are new.
// ---------------------------------------------------------------------------

/** Press feedback: a 0.98 settle on the one easing curve. No bounce. */
@Composable
private fun rememberPressScale(interactionSource: MutableInteractionSource): Float {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) PawMotion.PRESS_SCALE else 1f,
        animationSpec = PawMotion.press(),
        label = "pressScale"
    )
    return scale
}

private fun Modifier.pressScale(scale: Float): Modifier =
    graphicsLayer { scaleX = scale; scaleY = scale }

/**
 * The signature lead line: a thin hairline track, the berry fill, and one
 * clip dot at the head. [progress] null draws the full line (a rule with
 * its dot at the end). Used sparingly — progress and next step only.
 */
@Composable
fun LeadLine(
    progress: Float? = null,
    modifier: Modifier = Modifier,
    fill: Color? = null
) {
    val tokens = LocalPawTokens.current
    val fraction = (progress ?: 1f).coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = fraction,
        animationSpec = PawMotion.entrance(),
        label = "leadLine"
    )
    BoxWithConstraints(modifier = modifier.fillMaxWidth().height(8.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .align(Alignment.CenterStart)
                .background(tokens.hairline)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(animated)
                .height(2.dp)
                .align(Alignment.CenterStart)
                .background(fill ?: tokens.signal)
        )
        Box(
            modifier = Modifier
                .offset(x = (maxWidth - 8.dp) * animated)
                .size(8.dp)
                .clip(CircleShape)
                .background(fill ?: tokens.signal)
                .align(Alignment.CenterStart)
        )
    }
}

/** Hairline between notebook rows. */
@Composable
fun HairlineDivider(modifier: Modifier = Modifier) {
    val tokens = LocalPawTokens.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(tokens.hairline)
    )
}

/**
 * Quiet meta chips: "12 lessons", "40 min", "Beginner". Flat, hairline
 * border, radius 10 — a label, not a pill. Prefer one meta text line where
 * the items read as a sentence; use this where they are separate facts.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MetaChipRow(
    items: List<String>,
    modifier: Modifier = Modifier
) {
    val tokens = LocalPawTokens.current
    val shape = RoundedCornerShape(PawRadius.control)
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(PawSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(PawSpacing.sm)
    ) {
        items.filter { it.isNotBlank() }.forEach { item ->
            Box(
                modifier = Modifier
                    .clip(shape)
                    .border(1.dp, tokens.hairline, shape)
                    .padding(horizontal = PawSpacing.md, vertical = PawSpacing.xs)
            ) {
                Text(
                    text = item.toSentenceCase(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Normal,
                    color = tokens.inkSoft,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * One expandable notebook entry: the header is always visible, the body is
 * one tap deeper. For About text and long source copy — collapsed by
 * default, never deleted.
 */
@Composable
fun AboutSection(
    title: String,
    modifier: Modifier = Modifier,
    meta: String? = null,
    initiallyExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = LocalPawTokens.current
    var expanded by remember(title) { mutableStateOf(initiallyExpanded) }
    val chevron by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = PawMotion.menu(),
        label = "aboutChevron"
    )
    Column(modifier = modifier) {
        HairlineDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button) { expanded = !expanded }
                .semantics {
                    contentDescription =
                        if (expanded) "Collapse $title" else "Expand $title"
                }
                .padding(vertical = PawSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title.toSentenceCase(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                color = tokens.ink,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!meta.isNullOrBlank()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.quiet,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.width(PawSpacing.sm))
            }
            PawIcon(
                name = PawIconName.ChevronRight,
                modifier = Modifier.size(PawIcons.size).rotate(chevron),
                tint = tokens.quiet
            )
        }
        if (expanded) {
            Column(
                modifier = Modifier.padding(top = PawSpacing.xs, bottom = PawSpacing.md),
                content = content
            )
        }
    }
}

/** Flat paper card: hairline border, radius 16, no shadow. */
@Composable
fun PawCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = LocalPawTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interactionSource)
    val shape = RoundedCornerShape(PawRadius.card)
    Surface(
        modifier = modifier.pressScale(if (onClick != null) scale else 1f),
        shape = shape,
        color = tokens.surface,
        contentColor = tokens.ink,
        border = BorderStroke(1.dp, tokens.hairline),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        val inner = if (onClick != null) {
            Modifier.clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
        } else {
            Modifier
        }
        Column(modifier = inner.padding(PawSpacing.lg), content = content)
    }
}

/**
 * Primary call to action: ink fill, paper label, one berry clip dot,
 * radius 10, 48dp tall. The accent is the dot, not the whole block.
 */
@Composable
fun PrimaryButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: PawIconName? = null,
    /** On the deep hero surface: berry fill, the treat-pouch moment. */
    onDeep: Boolean = false,
    onClick: () -> Unit
) {
    val tokens = LocalPawTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interactionSource)
    val haptics = LocalHapticFeedback.current
    val shape = RoundedCornerShape(PawRadius.control)
    Box(
        modifier = modifier
            .heightIn(min = PawSpacing.actionHeight)
            .pressScale(scale)
            .clip(shape)
            .background(if (!enabled) tokens.quietSoft else if (onDeep) tokens.signal else tokens.primaryFill)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            }
            .padding(horizontal = PawSpacing.lg, vertical = PawSpacing.md),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(
                        if (!enabled) tokens.quiet else if (onDeep) tokens.onSignal else tokens.accentOnPrimaryFill
                    )
            )
            Spacer(modifier = Modifier.width(PawSpacing.sm))
            if (icon != null) {
                PawIcon(
                    name = icon,
                    modifier = Modifier.size(PawIcons.size),
                    tint = if (!enabled) tokens.quiet else if (onDeep) tokens.onSignal else tokens.onPrimaryFill
                )
                Spacer(modifier = Modifier.width(PawSpacing.sm))
            }
            Text(
                text = text.toSentenceCase(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = if (!enabled) tokens.quiet else if (onDeep) tokens.onSignal else tokens.onPrimaryFill,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Quiet companion to [PrimaryButton]: flat surface, hairline outline. */
@Composable
fun SecondaryButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val tokens = LocalPawTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interactionSource)
    val shape = RoundedCornerShape(PawRadius.control)
    Box(
        modifier = modifier
            .heightIn(min = PawSpacing.actionHeight)
            .pressScale(scale)
            .clip(shape)
            .background(tokens.surface)
            .border(
                width = 1.dp,
                color = if (enabled) tokens.outline else tokens.hairline,
                shape = shape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = PawSpacing.lg, vertical = PawSpacing.md),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text.toSentenceCase(),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = if (enabled) tokens.ink else tokens.quiet,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Selectable choice chip. Selected is berry-soft with a check; unselected
 * is flat surface with a hairline. Radius 10, 48dp target.
 */
@Composable
fun ChipPill(
    text: String,
    selected: Boolean,
    /** Optional leading image (health topic icon, breed photo). */
    leading: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    val tokens = LocalPawTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interactionSource)
    val container by animateColorAsState(
        targetValue = if (selected) tokens.signalSoft else tokens.surface,
        animationSpec = PawMotion.menu(),
        label = "chipContainer"
    )
    val content by animateColorAsState(
        targetValue = if (selected) tokens.onSignalSoft else tokens.inkSoft,
        animationSpec = PawMotion.menu(),
        label = "chipContent"
    )
    val shape = RoundedCornerShape(PawRadius.control)
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .pressScale(scale)
            .clip(shape)
            .background(container)
            .border(
                width = 1.dp,
                color = if (selected) tokens.signal else tokens.hairline,
                shape = shape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .semantics(mergeDescendants = true) {
                contentDescription = if (selected) "$text, selected" else text
                role = Role.Button
            }
            .padding(horizontal = PawSpacing.lg, vertical = PawSpacing.sm),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (leading != null) {
                // Image carries the chip; selected still reads from the
                // berry fill/border + semantics, no width jump for a check.
                leading()
                Spacer(modifier = Modifier.width(PawSpacing.sm))
            } else if (selected) {
                PawIcon(
                    name = PawIconName.Check,
                    modifier = Modifier.size(PawIcons.size),
                    tint = content
                )
                Spacer(modifier = Modifier.width(PawSpacing.sm))
            }
            Text(
                text = text.toSentenceCase(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                color = content,
                maxLines = 1
            )
        }
    }
}

/**
 * Section header: title, optional count, optional quiet action ("See all").
 * [count] is a trailing optional so existing positional call sites keep
 * compiling — pass it by name: `SectionTitle(title, count = 12, ...)`.
 */
@Composable
fun SectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
    count: Int? = null,
    /** Scene illustration key (scene-media.all); quiet paw until upload. */
    sceneKey: String? = null
) {
    val tokens = LocalPawTokens.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (sceneKey != null) {
            ScenePackImage(
                sceneKey = sceneKey,
                contentDescription = null,
                modifier = Modifier.size(40.dp)
                    .clip(RoundedCornerShape(PawRadius.control)),
                boostOnMissing = false,
                quietFallback = true
            )
            Spacer(modifier = Modifier.width(PawSpacing.md))
        }
        Text(
            text = title.toSentenceCase(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            color = tokens.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (count != null) {
            Spacer(modifier = Modifier.width(PawSpacing.sm))
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.quiet,
                maxLines = 1
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        if (actionText != null && onAction != null) {
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(PawRadius.control))
                    .clickable(role = Role.Button, onClick = onAction)
                    .padding(horizontal = PawSpacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = actionText.toSentenceCase(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = tokens.inkSoft
                )
                Spacer(modifier = Modifier.width(PawSpacing.xs))
                PawIcon(
                    name = PawIconName.ChevronRight,
                    modifier = Modifier.size(PawIcons.size),
                    tint = tokens.quiet
                )
            }
        }
    }
}

/**
 * Goal ring: flat berry arc on a hairline track, rounded cap.
 * Centre text is supplied by the caller ("40%" / "of goal").
 */
@Composable
fun ProgressRing(
    progress: Float,
    modifier: Modifier = Modifier,
    size: Dp = 120.dp,
    stroke: Dp = 12.dp,
    centerTop: String = "",
    centerBottom: String = ""
) {
    val tokens = LocalPawTokens.current
    val target = progress.coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = target,
        animationSpec = PawMotion.entrance(),
        label = "ringProgress"
    )
    val percent = (target * 100).roundToInt()
    Box(
        modifier = modifier
            .size(size)
            .semantics(mergeDescendants = true) {
                contentDescription = buildString {
                    append("$percent percent")
                    if (centerTop.isNotBlank()) append(", $centerTop")
                    if (centerBottom.isNotBlank()) append(" $centerBottom")
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val strokePx = stroke.toPx()
            val inset = strokePx / 2f + 2.dp.toPx()
            val arcSize = Size(this.size.width - inset * 2f, this.size.height - inset * 2f)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = tokens.hairline,
                startAngle = 0f, sweepAngle = 360f, useCenter = false,
                topLeft = topLeft, size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            if (animated > 0.001f) {
                drawArc(
                    color = tokens.signal,
                    startAngle = -90f,
                    sweepAngle = 360f * animated.coerceIn(0f, 1f),
                    useCenter = false,
                    topLeft = topLeft, size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (centerTop.isNotBlank()) {
                Text(
                    text = centerTop,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Medium,
                    color = tokens.ink,
                    textAlign = TextAlign.Center
                )
            }
            if (centerBottom.isNotBlank()) {
                Text(
                    text = centerBottom.toSentenceCase(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Normal,
                    color = tokens.quiet,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/** Progress as the lead line: berry fill, clip dot at the head. */
@Composable
fun PawProgressBar(
    progress: Float,
    modifier: Modifier = Modifier
) {
    val target = progress.coerceIn(0f, 1f)
    val percent = (target * 100).roundToInt()
    LeadLine(
        progress = target,
        modifier = modifier.semantics {
            contentDescription = "$percent percent complete"
        }
    )
}

/**
 * Quiet stat: icon, number, label on one line. No card, no tile —
 * e.g. star / 1,240 / points.
 */
@Composable
fun StatPill(
    icon: PawIconName,
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    val tokens = LocalPawTokens.current
    Row(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "$label: $value"
        },
        verticalAlignment = Alignment.CenterVertically
    ) {
        PawIcon(
            name = icon,
            modifier = Modifier.size(PawIcons.size),
            tint = tokens.quiet
        )
        Spacer(modifier = Modifier.width(PawSpacing.sm))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            color = tokens.ink,
            maxLines = 1
        )
        Spacer(modifier = Modifier.width(PawSpacing.sm))
        Text(
            text = label.toSentenceCase(),
            style = MaterialTheme.typography.bodySmall,
            color = tokens.quiet,
            maxLines = 1
        )
    }
}

/**
 * Empty state: the dog, one headline, one line, one next step.
 * The dog reads the state it is in — a ribbon and a grin for
 * "Course complete", a magnifier for a search miss, a heart for
 * no favourites, a camera for no moments — instead of the same
 * resting dog under every headline. Mood/motif derive from the
 * title and body the call site already wrote; no call-site change.
 */
@Composable
fun EmptyState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionText: String? = null,
    onAction: (() -> Unit)? = null
) {
    val tokens = LocalPawTokens.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PawSpacing.xl, vertical = PawSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // solver-media.all empty/<name>.webp when the copy maps to
        // one (upload pending: Canvas dog until it lands, and for
        // unmapped copy forever — never a blank slot).
        val emptyAsset = MediaWiring.emptyAssetFor(title, body)
        if (emptyAsset != null) {
            EmptyPackImage(
                name = emptyAsset,
                title = title,
                body = body,
                modifier = Modifier.size(128.dp)
            )
        } else {
            DogIllustration(
                seed = artSeedFor(title),
                context = ArtContext.Empty,
                title = "$title. $body",
                modifier = Modifier.size(128.dp)
            )
        }
        Spacer(modifier = Modifier.height(PawSpacing.lg))
        Text(
            text = title.toSentenceCase(),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Medium,
            color = tokens.ink,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(PawSpacing.sm))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.inkSoft,
            textAlign = TextAlign.Center
        )
        if (actionText != null && onAction != null) {
            Spacer(modifier = Modifier.height(PawSpacing.lg))
            PrimaryButton(text = actionText, onClick = onAction)
        }
    }
}

// ---------------------------------------------------------------------------
// Pack images (v5 Lane 2) — every image slot in the app goes through here.
//
// The v4 failure this replaces: screens resolved a file once inside
// remember{} on the main thread and cached the null, so an image whose
// pack landed mid-session never appeared, and the article slot simply
// vanished when the file was missing. PackImage instead:
//   * resolves + decodes (downsampled) off the main thread,
//   * re-resolves whenever PackReady reports a pack install/delete, so
//     the real image swaps in live over the fallback,
//   * boosts its pack to the front of the auto-download queue the
//     moment the slot is seen and the file is missing (no download
//     button, Wi-Fi default and pause/off settings still honoured by
//     AutoDownloads.boost),
//   * always renders something: real image or the designed fallback.
// ---------------------------------------------------------------------------

@Composable
fun PackImage(
    /** Stable identity of this image, e.g. "step:<lessonId>:2". */
    imageKey: String,
    /** Pack carrying the image, or null when none ever will. */
    packId: String?,
    /** File lookup inside installed packs. Runs on Dispatchers.IO. */
    resolve: (Context) -> File?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    seed: Int = artSeedFor(imageKey),
    maxDimensionPx: Int = 1080,
    boostOnMissing: Boolean = true,
    /** Extra packs a visible slot may boost (scene + published chain). */
    boostPackIds: List<String> = emptyList(),
    /** Fallback specificity: what this image is of, in the owner's words. */
    context: ArtContext = ArtContext.Lesson,
    title: String = "",
    breedName: String = "",
    fallback: @Composable (Modifier) -> Unit = { slotModifier ->
        PackImageFallback(
            modifier = slotModifier,
            seed = seed,
            contentDescription = contentDescription,
            context = context,
            title = title,
            breedName = breedName
        )
    }
) {
    val context = LocalContext.current
    val packVersion by PackReady.version.collectAsState()
    var bitmap by remember(imageKey) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(imageKey, packId, boostPackIds, packVersion) {
        val decoded = withContext(Dispatchers.IO) {
            PackReady.ensureRefreshed(context)
            val file = resolve(context)
            if (file == null && boostOnMissing) {
                // Needed now, not after the rest of the queue. No-op if
                // already queued first / downloading / paused / off, and
                // a no-op for placeholder packs (scene-media.all until
                // upload: AutoDownloads.boost refuses unpublished packs).
                (listOfNotNull(packId) + boostPackIds).distinct()
                    .filter { !PackManager.isInstalled(context, it) }
                    .forEach { AutoDownloads.boost(context, it) }
            }
            file?.let { MediaEngine.decodeImageFile(it, maxDimensionPx) }
        }
        // Keep showing the previous bitmap for this same slot if a
        // re-resolve transiently fails; a new imageKey starts at null.
        if (decoded != null) bitmap = decoded.asImageBitmap()
    }

    val current = bitmap
    if (current != null) {
        Image(
            bitmap = current,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
    } else {
        fallback(modifier)
    }
}

/**
 * Scene illustration from scene-media.all (`scene/<key>.webp`, 168
 * keys: mapped covers, category shelves, heroes/spots). Upload
 * pending: [quietFallback] slots (shelf/section thumbs that had no
 * art before) show a quiet paw tile, hero slots keep the exact
 * Canvas dog they replace, until the pack publishes.
 */
@Composable
fun ScenePackImage(
    sceneKey: String,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    seed: Int = artSeedFor(sceneKey),
    title: String = "",
    context: ArtContext = ArtContext.Lesson,
    boostOnMissing: Boolean = true,
    quietFallback: Boolean = false,
    /** Canvas fallback mood, matching the slot this replaces. */
    happy: Boolean = true,
    mood: DogMood? = null,
    fallback: (@Composable (Modifier) -> Unit)? = null
) {
    PackImage(
        imageKey = "scene:$sceneKey",
        packId = PackImagePaths.SCENE_PACK_ID,
        resolve = { ctx -> MediaEngine.resolveSceneImage(ctx, sceneKey) },
        contentDescription = contentDescription,
        modifier = modifier,
        seed = seed,
        maxDimensionPx = 720,
        boostOnMissing = boostOnMissing,
        context = context,
        title = title,
        fallback = fallback ?: { slotModifier ->
            if (quietFallback) {
                Box(
                    modifier = slotModifier
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    PawIcon(
                        name = PawIconName.Dog,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                DogIllustration(
                    modifier = slotModifier,
                    seed = seed,
                    happy = happy,
                    mood = mood,
                    context = context,
                    title = title
                )
            }
        }
    )
}

/** Step illustration for a lesson page (Session). Boosts its course pack. */
@Composable
fun StepPackImage(
    lessonId: String,
    stepNumber: Int,
    programmeId: String? = null,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    seed: Int = artSeedFor("$lessonId:$stepNumber"),
    /** Lesson + step titles: a biting step never gets a grinning dog. */
    title: String = ""
) {
    val packId = programmeId?.let { PackManager.packIdForProgramme(it) }
    PackImage(
        imageKey = "step:$lessonId:$stepNumber",
        packId = packId,
        resolve = { context -> MediaEngine.resolveStepImage(context, lessonId, stepNumber, packId) },
        contentDescription = contentDescription,
        modifier = modifier,
        seed = seed,
        context = ArtContext.Lesson,
        title = title
    )
}

/**
 * Article cover (Detail header, Care/reading/search rows): mapped
 * scene cover first (122/122), then the published health/certificate
 * cover, then the designed Canvas fallback.
 */
@Composable
fun ArticlePackImage(
    articleId: String,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    thumb: Boolean = false,
    seed: Int = artSeedFor(articleId),
    title: String = "",
    /** List rows pass false: the queue already fronts health media. */
    boostOnMissing: Boolean = true
) {
    val sceneKey = SceneMedia.articleCoverKey(articleId)
    PackImage(
        imageKey = if (thumb) "article-thumb:$articleId" else "article:$articleId",
        packId = PackImagePaths.packIdForArticle(articleId),
        boostPackIds = if (sceneKey != null) {
            listOf(PackImagePaths.SCENE_PACK_ID)
        } else emptyList(),
        resolve = { context ->
            sceneKey?.let { MediaEngine.resolveSceneImage(context, it) }
                ?: if (thumb) MediaEngine.resolveArticleThumb(context, articleId)
                else MediaEngine.resolveArticleImage(context, articleId)
        },
        contentDescription = contentDescription,
        modifier = modifier,
        seed = seed,
        maxDimensionPx = if (thumb) 480 else 1080,
        boostOnMissing = boostOnMissing,
        context = ArtContext.Article,
        title = title.ifBlank { contentDescription ?: "" }
    )
}

/** Lesson cover: mapped scene cover first (1,107/1,107), then the
 * published GoDog cover, then Canvas. */
@Composable
fun LessonCoverPackImage(
    lessonId: String,
    programmeId: String? = null,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    seed: Int = artSeedFor(lessonId),
    title: String = "",
    /**
     * List rows (path/search/library) pass false: many visible rows
     * boosting different packs would thrash the queue and jump ahead
     * of health + the owner's current course. Detail/session slots
     * keep the boost — the owner is looking at that lesson now.
     */
    boostOnMissing: Boolean = true
) {
    val packId = programmeId?.let { PackManager.packIdForProgramme(it) }
    val sceneKey = SceneMedia.lessonCoverKey(lessonId)
    PackImage(
        imageKey = "lesson-cover:$lessonId",
        packId = packId,
        boostPackIds = if (sceneKey != null) {
            listOf(PackImagePaths.SCENE_PACK_ID)
        } else emptyList(),
        resolve = { context ->
            sceneKey?.let { MediaEngine.resolveSceneImage(context, it) }
                ?: MediaEngine.resolveLessonImage(context, lessonId, packId)
        },
        contentDescription = contentDescription,
        modifier = modifier,
        seed = seed,
        maxDimensionPx = 720,
        boostOnMissing = boostOnMissing,
        context = ArtContext.Lesson,
        title = title.ifBlank { contentDescription ?: "" }
    )
}

/**
 * Programme cover: mapped scene cover first (88/88, orphan buckets
 * included), then the published cover (GoDog first-lesson cover or
 * woofz-media programme cover), then the animated course dog.
 */
@Composable
fun ProgrammeCoverPackImage(
    programmeId: String,
    lessonIds: List<String>,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    title: String = "",
    boostOnMissing: Boolean = true
) {
    val sceneKey = SceneMedia.programmeCoverKey(programmeId)
    val coverLessonId = MediaWiring.programmeCoverLessonId(programmeId, lessonIds)
    val publishedPackId = when {
        coverLessonId != null -> PackManager.packIdForProgramme(programmeId)
        MediaWiring.hasPublishedWoofzProgrammeCover(programmeId) ->
            PackImagePaths.WOOFZ_PACK_ID
        else -> null
    }
    PackImage(
        imageKey = "programme-cover:$programmeId",
        packId = publishedPackId,
        boostPackIds = if (sceneKey != null) {
            listOf(PackImagePaths.SCENE_PACK_ID)
        } else emptyList(),
        resolve = { context ->
            sceneKey?.let { MediaEngine.resolveSceneImage(context, it) }
                ?: coverLessonId?.let {
                    MediaEngine.resolveLessonImage(context, it, publishedPackId)
                }
                ?: if (publishedPackId == PackImagePaths.WOOFZ_PACK_ID) {
                    MediaEngine.resolveProgrammeImage(context, programmeId)
                } else null
        },
        contentDescription = contentDescription,
        modifier = modifier,
        seed = artSeedFor(programmeId),
        maxDimensionPx = 720,
        boostOnMissing = boostOnMissing,
        context = ArtContext.Course,
        title = title.ifBlank { contentDescription ?: "" }
    )
}

/**
 * Command cover/icon: the 22 screens-only commands use their scene
 * cover (`scene/commands/<id>.webp`, dialog/rows/search); the 48
 * published commands keep woofz-media cover/icon. Canvas fallback.
 */
@Composable
fun CommandPackImage(
    commandId: String,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    icon: Boolean = false,
    seed: Int = artSeedFor(commandId),
    title: String = "",
    boostOnMissing: Boolean = true
) {
    val scene = SceneMedia.hasCommandCover(commandId)
    PackImage(
        imageKey = if (icon) "command-icon:$commandId" else "command:$commandId",
        packId = if (scene) PackImagePaths.SCENE_PACK_ID
            else if (MediaWiring.hasPublishedCommandMedia(commandId)) {
                PackImagePaths.WOOFZ_PACK_ID
            } else null,
        resolve = { context ->
            if (scene) MediaEngine.resolveSceneCommandImage(context, commandId)
            else if (icon) MediaEngine.resolveCommandIcon(context, commandId)
            else MediaEngine.resolveCommandImage(context, commandId)
        },
        contentDescription = contentDescription,
        modifier = modifier,
        seed = seed,
        maxDimensionPx = if (icon) 256 else 720,
        boostOnMissing = boostOnMissing,
        context = ArtContext.Lesson,
        title = title.ifBlank { contentDescription ?: "" }
    )
}

/** Health topic icon (vaccination / ticks / worms) from health-media.all. */
@Composable
fun HealthTopicPackImage(
    topic: String,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    seed: Int = artSeedFor(topic),
    boostOnMissing: Boolean = true
) {
    PackImage(
        imageKey = "health-topic:${topic.lowercase()}",
        packId = PackImagePaths.HEALTH_PACK_ID,
        resolve = { context -> MediaEngine.resolveHealthTopicImage(context, topic) },
        contentDescription = contentDescription,
        modifier = modifier,
        seed = seed,
        maxDimensionPx = 512,
        boostOnMissing = boostOnMissing,
        context = ArtContext.Health,
        title = topic
    )
}

/**
 * Breed photo slot (adult, or puppy with [puppy] = true; a missing
 * puppy file falls back to the adult photo). breed-media.all is
 * published (815 breeds, adult + puppy). Detail/hero slots boost so
 * a visible breed pulls the pack forward; list rows pass
 * boostOnMissing = false — the queue already fronts image packs,
 * and many rows must not thrash it.
 */
@Composable
fun BreedPackImage(
    breedId: String,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    seed: Int = artSeedFor(breedId),
    breedName: String = "",
    puppy: Boolean = false,
    boostOnMissing: Boolean = true,
    /** Small slots pass the breed avatar instead of the full fallback. */
    fallback: (@Composable (Modifier) -> Unit)? = null
) {
    PackImage(
        imageKey = if (puppy) "breed-puppy:$breedId" else "breed:$breedId",
        packId = PackImagePaths.BREED_PACK_ID,
        resolve = { context -> MediaEngine.resolveBreedImage(context, breedId, puppy) },
        contentDescription = contentDescription,
        modifier = modifier,
        seed = seed,
        maxDimensionPx = 720,
        boostOnMissing = boostOnMissing,
        context = ArtContext.Breed,
        breedName = breedName.ifBlank { contentDescription ?: "" },
        fallback = fallback ?: { slotModifier ->
            PackImageFallback(
                modifier = slotModifier,
                seed = seed,
                contentDescription = contentDescription,
                context = ArtContext.Breed,
                breedName = breedName.ifBlank { contentDescription ?: "" }
            )
        }
    )
}

/**
 * Solver illustration from solver-media.all (`solver/<id>.webp`,
 * 23/23 solvers). The pack is built but upload-pending, so today
 * every slot shows the Canvas solver dog; once published the real
 * art swaps in live. Detail hero keeps the boost (a no-op while
 * the pack is a placeholder — AutoDownloads.boost refuses
 * unpublished packs); list/search/urgent rows pass false.
 */
@Composable
fun SolverPackImage(
    solverId: String,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    seed: Int = artSeedFor(solverId),
    title: String = "",
    boostOnMissing: Boolean = true
) {
    PackImage(
        imageKey = "solver:$solverId",
        packId = if (MediaWiring.hasSolverMedia(solverId)) {
            PackImagePaths.SOLVER_PACK_ID
        } else null,
        resolve = { context -> MediaEngine.resolveSolverImage(context, solverId) },
        contentDescription = contentDescription,
        modifier = modifier,
        seed = seed,
        maxDimensionPx = 720,
        boostOnMissing = boostOnMissing,
        context = ArtContext.Solver,
        title = title.ifBlank { contentDescription ?: "" }
    )
}

/**
 * Empty-state illustration from solver-media.all
 * (`empty/<name>.webp`, 6 assets; see MediaWiring.emptyAssetFor).
 * Never boosts: an empty state must not pull downloads forward —
 * the queue fronts this tiny pack once published anyway. Canvas
 * dog fallback carries the same title/body mood as before.
 */
@Composable
fun EmptyPackImage(
    name: String,
    title: String = "",
    body: String = "",
    contentDescription: String? = null,
    modifier: Modifier = Modifier
) {
    PackImage(
        imageKey = "empty:$name",
        packId = PackImagePaths.SOLVER_PACK_ID,
        resolve = { context -> MediaEngine.resolveEmptyImage(context, name) },
        contentDescription = contentDescription,
        modifier = modifier,
        seed = artSeedFor(title.ifBlank { name }),
        maxDimensionPx = 512,
        boostOnMissing = false,
        context = ArtContext.Empty,
        title = "$title. $body",
        fallback = { slotModifier ->
            DogIllustration(
                seed = artSeedFor(title.ifBlank { name }),
                context = ArtContext.Empty,
                title = "$title. $body",
                modifier = slotModifier
            )
        }
    )
}

/**
 * Cover for a lesson slot: its mapped scene cover (all lessons;
 * published GoDog/programme cover then Canvas until scene-media.all
 * publishes). Renders the animated lesson dog only for an unmapped
 * id, so the slot is never blank. Rule: [MediaWiring.coverForLesson].
 * Hero/detail slots keep the boost; list rows pass false.
 */
@Composable
fun LessonOrProgrammeCoverPackImage(
    lessonId: String,
    programmeId: String?,
    lessonIds: List<String> = emptyList(),
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    title: String = "",
    boostOnMissing: Boolean = true
) {
    when (val cover = MediaWiring.coverForLesson(lessonId, programmeId)) {
        null -> DogIllustration(
            modifier = modifier,
            seed = artSeedFor(lessonId),
            context = ArtContext.Lesson,
            title = title
        )
        else -> when (cover.kind) {
            MediaWiring.SearchMediaKind.SCENE_COVER,
            MediaWiring.SearchMediaKind.LESSON_COVER -> LessonCoverPackImage(
                lessonId = cover.mediaId,
                programmeId = cover.programmeId,
                contentDescription = contentDescription,
                modifier = modifier,
                title = title,
                boostOnMissing = boostOnMissing
            )
            else -> ProgrammeCoverPackImage(
                programmeId = cover.mediaId,
                lessonIds = lessonIds,
                contentDescription = contentDescription,
                modifier = modifier,
                title = title,
                boostOnMissing = boostOnMissing
            )
        }
    }
}

/**
 * The owner's own dog: breed photo (puppy-aware) when the stored
 * breed name resolves to a breed id, Canvas [DogAvatar] otherwise
 * (Mixed/Other/custom) and while the breed pack downloads.
 */
@Composable
fun OwnDogBreedAvatar(
    breedId: String?,
    dogName: String,
    breedName: String = "",
    puppy: Boolean = false,
    size: Dp = 44.dp,
    boostOnMissing: Boolean = true
) {
    if (breedId == null) {
        // Mixed/Other dogs get the mixed-terrier scene spot (Canvas
        // avatar until upload); a custom breed name keeps the avatar,
        // never a wrong breed's picture.
        val mixed = breedName.isBlank() ||
            listOf("mixed", "mix", "other").any {
                breedName.contains(it, ignoreCase = true)
            }
        if (mixed) {
            ScenePackImage(
                sceneKey = "breed_mixed_terrier_bandana",
                contentDescription = null,
                modifier = Modifier.size(size).clip(CircleShape),
                boostOnMissing = boostOnMissing,
                fallback = { DogAvatar(name = dogName, size = size) }
            )
        } else {
            DogAvatar(name = dogName, size = size)
        }
    } else {
        BreedPackImage(
            breedId = breedId,
            breedName = breedName,
            puppy = puppy,
            boostOnMissing = boostOnMissing,
            contentDescription = null,
            modifier = Modifier.size(size).clip(CircleShape),
            fallback = { DogAvatar(name = dogName, size = size) }
        )
    }
}

/** Count-up number (points, minutes) with thousands separators. */
@Composable
fun AnimatedCount(
    value: Int,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.headlineMedium
) {
    val tokens = LocalPawTokens.current
    val animated by animateIntAsState(
        targetValue = value,
        animationSpec = PawMotion.entrance(),
        label = "countUp"
    )
    Text(
        text = String.format(Locale.US, "%,d", animated),
        modifier = modifier,
        style = style,
        fontWeight = FontWeight.Medium,
        color = tokens.ink,
        maxLines = 1
    )
}

/** Screen title block with optional back button (48dp) and trailing slot. */
@Composable
fun ScreenHeader(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    val tokens = LocalPawTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = PawSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            val interactionSource = remember { MutableInteractionSource() }
            val scale = rememberPressScale(interactionSource)
            val shape = RoundedCornerShape(PawRadius.control)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .pressScale(scale)
                    .clip(shape)
                    .background(tokens.surface)
                    .border(1.dp, tokens.hairline, shape)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = onBack
                    )
                    .semantics { contentDescription = "Back" },
                contentAlignment = Alignment.Center
            ) {
                PawIcon(
                    name = PawIconName.Back,
                    modifier = Modifier.size(PawIcons.size),
                    tint = tokens.ink
                )
            }
            Spacer(modifier = Modifier.width(PawSpacing.md))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Medium,
                color = tokens.ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(PawSpacing.xs))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.inkSoft,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(PawSpacing.md))
            trailing()
        }
    }
}

/**
 * Large tappable choice row (onboarding, plan picker, settings).
 * Selected is berry-soft with a berry border and an ink check disc;
 * unselected is flat surface with a hairline. No shadow either way.
 */
@Composable
fun SelectableCard(
    title: String,
    subtitle: String? = null,
    selected: Boolean,
    modifier: Modifier = Modifier,
    icon: PawIconName? = null,
    onClick: () -> Unit
) {
    val tokens = LocalPawTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interactionSource)
    val container by animateColorAsState(
        targetValue = if (selected) tokens.signalSoft else tokens.surface,
        animationSpec = PawMotion.menu(),
        label = "selectableContainer"
    )
    val shape = RoundedCornerShape(PawRadius.card)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .pressScale(scale)
            .clip(shape)
            .background(container)
            .border(
                width = 1.dp,
                color = if (selected) tokens.signal else tokens.hairline,
                shape = shape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .semantics(mergeDescendants = true) {
                contentDescription = buildString {
                    append(title)
                    if (!subtitle.isNullOrBlank()) append(". $subtitle")
                    if (selected) append(". Selected")
                }
                role = Role.Button
            }
            .padding(horizontal = PawSpacing.lg, vertical = PawSpacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            PawIcon(
                name = icon,
                modifier = Modifier.size(PawIcons.size),
                tint = if (selected) tokens.signal else tokens.quiet
            )
            Spacer(modifier = Modifier.width(PawSpacing.md))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                color = tokens.ink
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(PawSpacing.xs))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.inkSoft
                )
            }
        }
        Spacer(modifier = Modifier.width(PawSpacing.md))
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(if (selected) tokens.primaryFill else Color.Transparent)
                .border(
                    width = 1.dp,
                    color = if (selected) tokens.primaryFill else tokens.outline,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                PawIcon(
                    name = PawIconName.Check,
                    modifier = Modifier.size(PawIcons.size),
                    tint = tokens.onPrimaryFill
                )
            }
        }
    }
}

/** Trait rating as quiet dots, e.g. Energy 4 of 5 (breed rows). */
@Composable
fun TraitBar(
    label: String,
    value: Int,
    max: Int = 5
) {
    val tokens = LocalPawTokens.current
    val safeMax = max.coerceAtLeast(1)
    val safeValue = value.coerceIn(0, safeMax)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 36.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "$label: $safeValue out of $safeMax"
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label.toSentenceCase(),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Normal,
            color = tokens.ink,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(horizontalArrangement = Arrangement.spacedBy(PawSpacing.xs)) {
            for (i in 1..safeMax) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            if (i <= safeValue) tokens.signal else tokens.hairline
                        )
                )
            }
        }
        Spacer(modifier = Modifier.width(PawSpacing.md))
        Text(
            text = "$safeValue/$safeMax",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Normal,
            color = tokens.quiet
        )
    }
}
