package com.krish.pawcoach.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.krish.pawcoach.PawViewModel
import com.krish.pawcoach.data.Logic
import com.krish.pawcoach.platform.PackManager
import com.krish.pawcoach.platform.PawAudio
import com.krish.pawcoach.platform.WalkEngine
import com.krish.pawcoach.platform.WalkUiState
import com.krish.pawcoach.ui.Route
import com.krish.pawcoach.ui.art.CelebrationBurst
import com.krish.pawcoach.ui.art.PawIcon
import com.krish.pawcoach.ui.art.PawIconName
import com.krish.pawcoach.ui.art.PawPrint
import com.krish.pawcoach.ui.components.AnimatedCount
import com.krish.pawcoach.ui.components.ChipPill
import com.krish.pawcoach.ui.components.PawProgressBar
import com.krish.pawcoach.ui.components.PrimaryButton
import com.krish.pawcoach.ui.components.ProgressRing
import com.krish.pawcoach.ui.components.ScenePackImage
import com.krish.pawcoach.ui.components.ScreenHeader
import com.krish.pawcoach.ui.components.SecondaryButton
import com.krish.pawcoach.ui.components.SectionTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext


/**
 * Tools tab: the giant clicker, press-and-hold whistle, generated soothing
 * sound, walk launcher and a session rep counter. Everything is generated
 * or counted on-device — no assets, no network.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ToolsScreen(vm: PawViewModel, nav: (Route) -> Unit) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val dog = ui.user.activeDog()
    val progress = ui.user.activeProgress()
    val dogWalks = ui.user.walks.filter { it.dogId == dog?.id }
    val walkState by WalkEngine.state.collectAsStateWithLifecycle()

    var whistleFreqKhz by remember { mutableIntStateOf(16) }
    var whistleHeld by remember { mutableStateOf(false) }
    var soothingPlaying by remember { mutableStateOf(false) }

    // Preload real clicker audio sample on entry and stop streaming tones on exit.
    DisposableEffect(context) {
        PawAudio.preloadClicker(context)
        onDispose { PawAudio.release() }
    }

    LazyColumn(
        state = androidx.compose.foundation.lazy.rememberLazyListState(),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Tools",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // ---- clicker: big quiet button + counter -----------------------------
        item {
            Column {
                SectionTitle(title = "Clicker", sceneKey = "tool_clicker_beagle")
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Click, treat.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(18.dp))
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    ClickerButton(onClick = {
                        PawAudio.click(context)
                        vibrateShort(context)
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        vm.incrementClicker()
                    })
                }
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    AnimatedCount(value = progress.clickerCount)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "clicks",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (progress.clickerCount > 0) {
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = { vm.resetClicker() }) { Text("Reset") }
                    }
                }
            }
        }

        // ---- walk: numbers row -------------------------------------------------
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { nav(Route.Walk) }
                    .padding(vertical = 8.dp)
            ) {
                ScenePackImage(
                    sceneKey = "tool_walk_harness_shiba",
                    contentDescription = null,
                    modifier = Modifier.size(56.dp).clip(CircleShape),
                    boostOnMissing = false,
                    fallback = { slotModifier ->
                        Box(
                            modifier = slotModifier
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            PawIcon(
                                name = PawIconName.Walk,
                                modifier = Modifier.size(30.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                )
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (walkState.running) {
                            "Walk · ${formatElapsed(walkState.seconds)}"
                        } else {
                            "Walk"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = when {
                            walkState.running && walkState.paused -> "Paused"
                            walkState.running -> formatDistance(walkState.distanceMeters)
                            dogWalks.isEmpty() -> "—"
                            else -> "${dogWalks.size} walks  •  " +
                                formatDistance(dogWalks.sumOf { it.distanceMeters })
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                PawIcon(
                    name = PawIconName.ChevronRight,
                    modifier = Modifier.size(24.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // ---- whistle ----------------------------------------------------------
        item {
            Column {
                SectionTitle(title = "Whistle", sceneKey = "tool_whistle_husky")
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Hold.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(14.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(14, 16, 18, 20).forEach { khz ->
                        ChipPill(
                            text = "$khz kHz",
                            selected = whistleFreqKhz == khz,
                            onClick = { whistleFreqKhz = khz }
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                val whistleScale by animateFloatAsState(
                    targetValue = if (whistleHeld) 0.96f else 1f,
                    animationSpec = spring(),
                    label = "whistleScale"
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(96.dp)
                        .scale(whistleScale)
                        .clip(MaterialTheme.shapes.extraLarge)
                        .background(if (whistleHeld) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.primary)
                        .semantics {
                            contentDescription =
                                "Whistle button, press and hold to sound $whistleFreqKhz kilohertz"
                            role = Role.Button
                        }
                        .pointerInput(whistleFreqKhz) {
                            detectTapGestures(
                                onPress = {
                                    whistleHeld = true
                                    haptics.performHapticFeedback(
                                        HapticFeedbackType.LongPress
                                    )
                                    PawAudio.whistleStart(whistleFreqKhz * 1_000)
                                    try {
                                        tryAwaitRelease()
                                    } finally {
                                        PawAudio.whistleStop()
                                        whistleHeld = false
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PawIcon(
                            name = PawIconName.Whistle,
                            modifier = Modifier.size(30.dp),
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = if (whistleHeld) {
                                "$whistleFreqKhz kHz…"
                            } else {
                                "Hold to whistle"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "No flick? Change kHz.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // ---- soothing sound ------------------------------------------------------
        item {
            Column {
                SectionTitle(title = "Settle", sceneKey = "breed_bulldog_sleep")
                Spacer(Modifier.height(14.dp))
                if (soothingPlaying) {
                    SecondaryButton(
                        text = "Stop",
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        PawAudio.soothingStop()
                        soothingPlaying = false
                    }
                } else {
                    SecondaryButton(
                        text = "Play",
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        PawAudio.soothingStart()
                        soothingPlaying = true
                    }
                }
            }
        }

        // ---- session rep counter ---------------------------------------------------
        item {
            RepCounterCard(dogName = dog?.name ?: "your dog")
        }

    }
}

@Composable
private fun ClickerButton(onClick: () -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = spring(),
        label = "clickerScale"
    )
    // A deliberately huge thumb target: owners click while holding treats,
    // a lead, and possibly a wriggling puppy.
    Box(
        modifier = Modifier
            .size(228.dp)
            .scale(scale)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .semantics {
                contentDescription = "Clicker button. Tap to click."
                role = Role.Button
            }
            .pointerInput(Unit) {
                // Fire on press-down, not release: clicker timing must mark
                // the exact moment the dog did the right thing.
                detectTapGestures(
                    onPress = {
                        pressed = true
                        onClick()
                        try {
                            tryAwaitRelease()
                        } finally {
                            pressed = false
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            PawIcon(PawIconName.Sound, modifier = Modifier.size(56.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Click",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RepCounterCard(dogName: String) {
    var reps by remember { mutableIntStateOf(0) }
    var target by remember { mutableIntStateOf(10) }
    val haptics = LocalHapticFeedback.current
    Column(modifier = Modifier.fillMaxWidth()) {
        SectionTitle(title = "Reps")
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Stop keen.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(14.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(5, 10, 15, 20).forEach { option ->
                ChipPill(
                    text = "$option",
                    selected = target == option,
                    onClick = { target = option }
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SecondaryButton(text = "−", enabled = reps > 0) {
                reps = (reps - 1).coerceAtLeast(0)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AnimatedCount(
                    value = reps,
                    style = MaterialTheme.typography.displayMedium
                )
                Text(
                    text = "of $target",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            PrimaryButton(text = "+  Rep") {
                reps++
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            repeat(target) { i ->
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(
                            if (i < reps) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant
                        )
                )
            }
        }
        if (reps >= target) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = if (reps == target) "Jackpot." else "One more.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium
            )
        }
        if (reps > 0) {
            TextButton(onClick = { reps = 0 }) { Text("Reset") }
        }
    }
}

// ---------------------------------------------------------------------------
// Walk
// ---------------------------------------------------------------------------

/**
 * Walk screen: permission-aware start, live time/distance/pace, pee/poo
 * logging, pause/resume, and a finish summary that saves via the ViewModel.
 * The foreground service keeps recording if the user leaves this screen.
 */
@Composable
fun WalkScreen(vm: PawViewModel, nav: (Route) -> Unit, back: () -> Unit) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val dog = ui.user.activeDog()
    val walk by WalkEngine.state.collectAsStateWithLifecycle()

    var hasLocation by remember {
        mutableStateOf(WalkEngine.hasLocationPermission(context))
    }
    var hasNotifications by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(
                    context, Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionNote by remember { mutableStateOf<String?>(null) }
    var summary by remember { mutableStateOf<WalkUiState?>(null) }
    var showFinishConfirm by remember { mutableStateOf(false) }

    val locationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasLocation = granted
        permissionNote = if (granted) {
            "GPS on."
        } else {
            "Distance est."
        }
    }
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifications = granted
        permissionNote = if (granted) {
            "On."
        } else {
            "Off."
        }
    }

    fun finishAndSave() {
        val snapshot = WalkEngine.finish(context)
        vm.addWalk(
            seconds = snapshot.seconds,
            distanceMeters = snapshot.distanceMeters,
            pee = snapshot.pee,
            poo = snapshot.poo,
            simulated = snapshot.simulated
        )
        summary = snapshot
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    LazyColumn(
        state = androidx.compose.foundation.lazy.rememberLazyListState(),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            ScreenHeader(
                title = "Walk",
                subtitle = dog?.name ?: "",
                onBack = back
            )
        }

        val finished = summary
        when {
            finished != null -> {
                item {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            ScenePackImage(
                                sceneKey = "walk_route_dalmatian",
                                contentDescription = null,
                                modifier = Modifier.size(120.dp),
                                fallback = { slotModifier ->
                                    CelebrationBurst(
                                        trigger = finished.seconds +
                                            finished.distanceMeters,
                                        modifier = slotModifier
                                    )
                                }
                            )
                        }
                        Text(
                            text = "Done",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            WalkStat(value = formatElapsed(finished.seconds),
                                label = "time",
                                modifier = Modifier.weight(1f)
                            )
                            WalkStat(value = formatDistance(finished.distanceMeters),
                                label = if (finished.simulated) {
                                    "distance est."
                                } else {
                                    "distance"
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            WalkStat(value = "${finished.pee}",
                                label = "pee",
                                modifier = Modifier.weight(1f)
                            )
                            WalkStat(value = "${finished.poo}",
                                label = "poo",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(18.dp))
                        PrimaryButton(
                            text = "Done",
                            modifier = Modifier.fillMaxWidth()
                        ) { back() }
                    }
                }
            }

            !walk.running -> {
                item {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ScenePackImage(
                                sceneKey = "walk_tracker_pug",
                                contentDescription = null,
                                modifier = Modifier.size(72.dp).clip(CircleShape),
                                fallback = { slotModifier ->
                                    Box(
                                        modifier = slotModifier
                                            .background(MaterialTheme.colorScheme.primary),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        PawIcon(
                                            name = PawIconName.Walk,
                                            modifier = Modifier.size(40.dp),
                                            tint = MaterialTheme.colorScheme.onPrimary
                                        )
                                    }
                                }
                            )
                            Spacer(Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Ready",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Recording",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                        if (!hasLocation) PermissionRow(
                            title = "Location",
                            body = if (hasLocation) {
                                "On · GPS"
                            } else {
                                "Off · est."
                            },
                            granted = hasLocation,
                            actionText = "Allow",
                            onAction = {
                                locationPermission.launch(
                                    Manifest.permission.ACCESS_FINE_LOCATION
                                )
                            }
                        )
                        if (Build.VERSION.SDK_INT >= 33 && !hasNotifications) {
                            Spacer(Modifier.height(12.dp))
                            PermissionRow(
                                title = "Notifications",
                                body = if (hasNotifications) {
                                    "On"
                                } else {
                                    "Off"
                                },
                                granted = hasNotifications,
                                actionText = "Allow",
                                onAction = {
                                    notificationPermission.launch(
                                        Manifest.permission.POST_NOTIFICATIONS
                                    )
                                }
                            )
                        }
                        if (permissionNote != null) {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = permissionNote!!,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Spacer(Modifier.height(18.dp))
                        PrimaryButton(
                            text = "Start",
                            modifier = Modifier.fillMaxWidth(),
                            icon = PawIconName.Play
                        ) {
                            summary = null
                            WalkEngine.start(context)
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    }
                }
            }

            else -> {
                item {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = when {
                                    walk.paused -> "Paused"
                                    walk.simulated -> "Est. distance"
                                    else -> "GPS"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = if (walk.simulated && !walk.paused) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.height(14.dp))
                            ProgressRing(
                                progress = ((walk.seconds % 3600) / 3600f),
                                size = 196.dp,
                                stroke = 14.dp,
                                centerTop = formatElapsed(walk.seconds),
                                centerBottom = formatDistance(walk.distanceMeters)
                            )
                            Spacer(Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                WalkStat(value = paceLabel(walk.seconds, walk.distanceMeters),
                                    label = "pace / km",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ToiletButton(
                            label = "Pee",
                            count = walk.pee,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                WalkEngine.addPee()
                                haptics.performHapticFeedback(
                                    HapticFeedbackType.TextHandleMove
                                )
                            }
                        )
                        ToiletButton(
                            label = "Poo",
                            count = walk.poo,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                WalkEngine.addPoo()
                                haptics.performHapticFeedback(
                                    HapticFeedbackType.TextHandleMove
                                )
                            }
                        )
                    }
                }
                item {
                    Column {
                        if (walk.paused) {
                            SecondaryButton(
                                text = "Resume",
                                modifier = Modifier.fillMaxWidth()
                            ) { WalkEngine.resume(context) }
                        } else {
                            SecondaryButton(
                                text = "Pause",
                                modifier = Modifier.fillMaxWidth()
                            ) { WalkEngine.pause(context) }
                        }
                        Spacer(Modifier.height(12.dp))
                        PrimaryButton(
                            text = "Finish",
                            modifier = Modifier.fillMaxWidth(),
                            icon = PawIconName.Check
                        ) {
                            if (walk.seconds < 30) {
                                showFinishConfirm = true
                            } else {
                                finishAndSave()
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFinishConfirm) {
        AlertDialog(
            onDismissRequest = { showFinishConfirm = false },
            title = { Text("Finish?") },
            text = {
                Text(
                    "${formatElapsed(walk.seconds)} so far. Save or discard?"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showFinishConfirm = false
                    finishAndSave()
                }) { Text("Save") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        showFinishConfirm = false
                        WalkEngine.finish(context)
                        back()
                    }) { Text("Discard") }
                    TextButton(onClick = { showFinishConfirm = false }) {
                        Text("Keep")
                    }
                }
            }
        )
    }
}

@Composable
private fun WalkStat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Medium)
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PermissionRow(
    title: String,
    body: String,
    granted: Boolean,
    actionText: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PawIcon(
            name = if (granted) PawIconName.Check else PawIconName.Bell,
            modifier = Modifier.size(26.dp),
            tint = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (!granted) {
            Spacer(Modifier.width(10.dp))
            SecondaryButton(text = actionText, onClick = onAction)
        }
    }
}

@Composable
private fun ToiletButton(
    label: String,
    count: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "$count",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
    }
}

private fun vibrateShort(context: Context) {
    try {
        val vibrator = context.getSystemService(Vibrator::class.java) ?: return
        if (vibrator.hasVibrator()) {
            vibrator.vibrate(
                VibrationEffect.createOneShot(35L, VibrationEffect.DEFAULT_AMPLITUDE)
            )
        }
    } catch (_: Exception) {
        // Haptics are decoration; never break the click over them.
    }
}

private fun formatElapsed(totalSeconds: Int): String {
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return if (h > 0) String.format("%d:%02d:%02d", h, m, s)
    else String.format("%02d:%02d", m, s)
}

private fun formatDistance(meters: Int): String =
    if (meters >= 1_000) String.format("%.2f km", meters / 1_000.0) else "$meters m"

private fun paceLabel(seconds: Int, meters: Int): String {
    if (meters < 50 || seconds <= 0) return "—"
    val secondsPerKm = seconds * 1_000 / meters
    return String.format("%d:%02d", secondsPerKm / 60, secondsPerKm % 60)
}
