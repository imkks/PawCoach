package com.krish.pawcoach.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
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
import com.krish.pawcoach.data.Logic
import com.krish.pawcoach.ui.Route
import com.krish.pawcoach.ui.Tab
import com.krish.pawcoach.ui.art.CelebrationBurst
import com.krish.pawcoach.ui.art.DogAvatar
import com.krish.pawcoach.ui.art.DogIllustration
import com.krish.pawcoach.ui.art.PawIcon
import com.krish.pawcoach.ui.art.PawIconName
import com.krish.pawcoach.ui.art.PawPrint
import com.krish.pawcoach.ui.components.EmptyState
import com.krish.pawcoach.ui.components.LockBadge
import com.krish.pawcoach.ui.components.PawCard
import com.krish.pawcoach.ui.components.PawProgressBar
import com.krish.pawcoach.ui.components.PrimaryButton
import com.krish.pawcoach.ui.components.ProgressRing
import com.krish.pawcoach.ui.components.ScreenHeader
import com.krish.pawcoach.ui.components.SecondaryButton
import com.krish.pawcoach.ui.components.SectionTitle
import com.krish.pawcoach.ui.components.SelectableCard
import com.krish.pawcoach.ui.components.StatPill
import com.krish.pawcoach.ui.components.TraitBar
import java.time.LocalDate
import java.time.format.DateTimeFormatter

// ---------------------------------------------------------------- Solver

@Composable
fun SolverScreen(
    vm: PawViewModel,
    id: String,
    nav: (Route) -> Unit,
    back: () -> Unit
) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    val answers = remember(id) { mutableStateMapOf<Int, Int>() }

    if (!ui.loaded) {
        LoadingState("Fetching your solver…")
        return
    }

    val solver = ui.content.solver(id)
    if (solver == null) {
        NotFound(title = "Solver", body = "This solver may have been removed from the content pack.", back = back)
        return
    }

    val dog = ui.user.activeDog()
    val dogName = dog?.name ?: "your dog"
    val progress = ui.user.activeProgress()
    val checkedDays = progress.solverDays[solver.id] ?: emptySet()
    val locked = solver.premium && !com.krish.pawcoach.platform.FeatureFlags.isPremiumUnlocked(ui.user.premium)
    val isFavourite = solver.id in progress.favourites

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item(key = "header") {
            ScreenHeader(
                title = "Problem solver",
                subtitle = "${solver.protocol.size}-day protocol",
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
        }

        item(key = "hero") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(22.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    DogIllustration(
                        modifier = Modifier
                            .size(130.dp)
                            .alpha(if (locked) 0.55f else 1f),
                        seed = solver.id.hashCode(),
                        happy = !locked
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MetaPill("${solver.assessment.size} questions")
                        Spacer(Modifier.size(8.dp))
                        MetaPill("${solver.protocol.size} days")
                        Spacer(Modifier.size(8.dp))
                        LockBadge(solver.premium)
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        solver.title,
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (locked) {
                            "A guided assessment and day-by-day protocol for $dogName, part of PawCoach Premium."
                        } else {
                            "First, a quick assessment. Then one small, kind step a day for $dogName."
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.alpha(if (locked) 0.7f else 1f)
                    )
                }
            }
        }

        if (locked) {
            item(key = "locked") {
                Column {
                    PawCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PawIcon(
                                PawIconName.Lock,
                                modifier = Modifier.size(26.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.size(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Premium solver",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Unlock the assessment, the full ${solver.protocol.size}-day protocol and safety guidance.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    PrimaryButton(
                        text = "Unlock Premium",
                        modifier = Modifier.fillMaxWidth(),
                        icon = PawIconName.Sparkle
                    ) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        nav(Route.Paywall)
                    }
                    Spacer(Modifier.height(12.dp))
                    SecondaryButton(text = "Back", modifier = Modifier.fillMaxWidth(), onClick = back)
                }
            }
        } else {
            if (solver.assessment.isNotEmpty()) {
                item(key = "assessment-title") {
                    SectionTitle(title = "Quick assessment")
                }
                item(key = "assessment-progress") {
                    Column {
                        PawProgressBar(
                            progress = answers.size.toFloat() / solver.assessment.size.toFloat(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = if (answers.size == solver.assessment.size) {
                                "Assessment complete — your protocol is below."
                            } else {
                                "${answers.size} of ${solver.assessment.size} answered"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                items(
                    solver.assessment.indices.toList(),
                    key = { "assessment-$it" }
                ) { questionIndex ->
                    val question = solver.assessment[questionIndex]
                    PawCard(modifier = Modifier.fillMaxWidth().animateItem()) {
                        Text(
                            "Question ${questionIndex + 1}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            question.q.replace("Milo", dogName),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(14.dp))
                        question.options.forEachIndexed { optionIndex, option ->
                            SelectableCard(
                                title = option,
                                selected = answers[questionIndex] == optionIndex,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    answers[questionIndex] = optionIndex
                                }
                            )
                            if (optionIndex < question.options.lastIndex) {
                                Spacer(Modifier.height(10.dp))
                            }
                        }
                    }
                }
                if (answers.size == solver.assessment.size) {
                    item(key = "assessment-insight") {
                        PawCard(modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.Top) {
                                PawIcon(
                                    PawIconName.Sparkle,
                                    modifier = Modifier.size(26.dp),
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                                Spacer(Modifier.size(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "What this tells us",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "Behaviour is information, not naughtiness. The protocol below starts below $dogName's threshold and builds up in tiny steps — if a day feels too hard, repeat the previous one. That is progress, not failure.",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "protocol-title") {
                SectionTitle(title = "Your ${solver.protocol.size}-day protocol")
            }
            item(key = "protocol-progress") {
                PawCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (solver.protocol.isEmpty()) {
                                    "Protocol coming with the full content pack"
                                } else {
                                    "${checkedDays.size} of ${solver.protocol.size} days done"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Tick each day for +5 points. Missed a day? Just pick up where you left off.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (solver.protocol.isNotEmpty()) {
                            Text(
                                "${(checkedDays.size * 100) / solver.protocol.size}%",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (solver.protocol.isNotEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        PawProgressBar(
                            progress = checkedDays.size.toFloat() / solver.protocol.size.toFloat(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            items(solver.protocol, key = { "protocol-${it.day}" }) { protocolDay ->
                val checked = protocolDay.day in checkedDays
                PawCard(
                    modifier = Modifier.fillMaxWidth().animateItem(),
                    onClick = {
                        haptics.performHapticFeedback(
                            if (checked) {
                                HapticFeedbackType.TextHandleMove
                            } else {
                                HapticFeedbackType.LongPress
                            }
                        )
                        vm.toggleSolverDay(solver.id, protocolDay.day)
                    }
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(
                                    if (checked) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    }
                                )
                                .semantics {
                                    contentDescription = if (checked) {
                                        "Day ${protocolDay.day} complete, tap to undo"
                                    } else {
                                        "Mark day ${protocolDay.day} complete"
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (checked) {
                                PawIcon(
                                    PawIconName.Check,
                                    modifier = Modifier.size(26.dp),
                                    tint = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Text(
                                    "${protocolDay.day}",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.size(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    protocolDay.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Spacer(Modifier.size(8.dp))
                                MetaPill(if (checked) "Done" else "+5 pts")
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                protocolDay.task.replace("Milo", dogName),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (solver.safety.isNotBlank()) {
                item(key = "safety") {
                    PawCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.Top) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.errorContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                PawIcon(
                                    PawIconName.Heart,
                                    modifier = Modifier.size(24.dp),
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            Spacer(Modifier.size(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Safety first",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    solver.safety.replace("Milo", dogName),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Article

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
        LoadingState("Fetching your article…")
        return
    }

    val article = ui.content.article(id)
    if (article == null) {
        NotFound(title = "Article", body = "This article may have been removed from the content pack.", back = back)
        return
    }

    val dog = ui.user.activeDog()
    val dogName = dog?.name ?: "your dog"
    val progress = ui.user.activeProgress()
    val locked = article.premium && !com.krish.pawcoach.platform.FeatureFlags.isPremiumUnlocked(ui.user.premium)
    val isFavourite = article.id in progress.favourites
    val related = ui.content.articles
        .filter { it.id != article.id }
        .sortedByDescending { it.category == article.category }
        .take(3)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item(key = "header") {
            ScreenHeader(
                title = article.category,
                subtitle = "${article.minutes} min read",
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
        }

        item(key = "hero") {
            val context = LocalContext.current
            val packBitmap = remember(article.id) {
                MediaEngine.resolveArticleImage(context, article.id)
                    ?.let { runCatching { BitmapFactory.decodeFile(it.absolutePath)?.asImageBitmap() }.getOrNull() }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .padding(22.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (packBitmap != null) {
                        Image(
                            bitmap = packBitmap,
                            contentDescription = article.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .alpha(if (locked) 0.55f else 1f)
                        )
                    } else {
                        DogIllustration(
                            modifier = Modifier
                                .size(130.dp)
                                .alpha(if (locked) 0.55f else 1f),
                            seed = article.id.hashCode(),
                            happy = true
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MetaPill(article.category)
                        Spacer(Modifier.size(8.dp))
                        MetaPill("${article.minutes} min")
                        Spacer(Modifier.size(8.dp))
                        LockBadge(article.premium)
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        article.title,
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        if (article.takeaways.isNotEmpty()) {
            item(key = "takeaways") {
                PawCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PawIcon(
                            PawIconName.Sparkle,
                            modifier = Modifier.size(24.dp),
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Spacer(Modifier.size(10.dp))
                        Text(
                            "Key takeaways",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    val visibleTakeaways = if (locked) article.takeaways.take(1) else article.takeaways
                    visibleTakeaways.forEachIndexed { index, takeaway ->
                        Row(verticalAlignment = Alignment.Top) {
                            PawIcon(
                                PawIconName.Check,
                                modifier = Modifier.size(22.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.size(10.dp))
                            Text(
                                takeaway.replace("Milo", dogName),
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (index < visibleTakeaways.lastIndex) Spacer(Modifier.height(12.dp))
                    }
                    if (locked && article.takeaways.size > 1) {
                        Spacer(Modifier.height(14.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PawIcon(
                                PawIconName.Lock,
                                modifier = Modifier.size(22.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.size(10.dp))
                            Text(
                                "+${article.takeaways.size - 1} more takeaways with Premium",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        if (locked) {
            item(key = "locked") {
                Column {
                    article.body.firstOrNull()?.let { firstParagraph ->
                        Text(
                            firstParagraph.replace("Milo", dogName),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.alpha(0.65f)
                        )
                        Spacer(Modifier.height(18.dp))
                    }
                    PrimaryButton(
                        text = "Unlock Premium to keep reading",
                        modifier = Modifier.fillMaxWidth(),
                        icon = PawIconName.Sparkle
                    ) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        nav(Route.Paywall)
                    }
                }
            }
        } else {
            items(article.body.indices.toList(), key = { "paragraph-$it" }) { index ->
                Text(
                    article.body[index].replace("Milo", dogName),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            item(key = "bookmark") {
                SecondaryButton(
                    text = if (isFavourite) "Bookmarked — tap to remove" else "Bookmark for later",
                    modifier = Modifier.fillMaxWidth()
                ) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    vm.toggleFavourite(article.id)
                }
            }
        }

        if (related.isNotEmpty()) {
            item(key = "related-title") {
                SectionTitle(title = "Keep learning")
            }
            items(related, key = { "related-${it.id}" }) { relatedArticle ->
                val relatedLocked = relatedArticle.premium && !com.krish.pawcoach.platform.FeatureFlags.isPremiumUnlocked(ui.user.premium)
                PawCard(
                    modifier = Modifier.fillMaxWidth().animateItem(),
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (relatedLocked) {
                            nav(Route.Paywall)
                        } else {
                            nav(Route.ArticleDetail(relatedArticle.id))
                        }
                    }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            PawIcon(
                                if (relatedLocked) PawIconName.Lock else PawIconName.Book,
                                modifier = Modifier.size(24.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Spacer(Modifier.size(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    relatedArticle.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Spacer(Modifier.size(8.dp))
                                LockBadge(relatedArticle.premium)
                            }
                            Text(
                                "${relatedArticle.category}  •  ${relatedArticle.minutes} min read",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        PawIcon(PawIconName.ChevronRight, modifier = Modifier.size(24.dp))
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Breed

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
        LoadingState("Fetching the breed guide…")
        return
    }

    val breed = ui.content.breed(id)
    if (breed == null) {
        NotFound(title = "Breed guide", body = "This breed may have been removed from the content pack.", back = back)
        return
    }

    val progress = ui.user.activeProgress()
    val isFavourite = breed.id in progress.favourites
    val programme = ui.content.programme(breed.programmeId)
    val programmeLocked = programme?.premium == true && !com.krish.pawcoach.platform.FeatureFlags.isPremiumUnlocked(ui.user.premium)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item(key = "header") {
            ScreenHeader(
                title = "Breed guide",
                subtitle = breed.size,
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
        }

        item(key = "hero") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(22.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    DogIllustration(modifier = Modifier.size(150.dp), seed = breed.id.hashCode(), happy = true)
                    Spacer(Modifier.height(10.dp))
                    DogAvatar(name = breed.name, size = 52.dp)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        breed.name,
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        breed.temperament,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        val breedStats = listOfNotNull(
            breed.size.takeIf { it.isNotBlank() }?.let { Triple(PawIconName.Target, it, "Size") },
            breed.weight.takeIf { it.isNotBlank() }?.let { Triple(PawIconName.Chart, it, "Weight") },
            breed.lifespan.takeIf { it.isNotBlank() }?.let { Triple(PawIconName.Heart, it, "Lifespan") }
        )
        if (breedStats.isNotEmpty()) {
            item(key = "stats") {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    breedStats.forEach { (icon, value, label) ->
                        StatPill(
                            icon = icon,
                            value = value,
                            label = label,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        item(key = "traits-title") {
            SectionTitle(title = "Breed traits")
        }

        item(key = "traits") {
            PawCard(modifier = Modifier.fillMaxWidth()) {
                TraitBar(label = "Energy", value = breed.energy, max = 5)
                Spacer(Modifier.height(16.dp))
                TraitBar(label = "Trainability", value = breed.trainability, max = 5)
                Spacer(Modifier.height(16.dp))
                TraitBar(label = "Grooming needs", value = breed.grooming, max = 5)
                Spacer(Modifier.height(16.dp))
                TraitBar(label = "Barking tendency", value = breed.barking, max = 5)
                Spacer(Modifier.height(16.dp))
                Text(
                    "Traits are tendencies, not destiny — your individual dog always has the final say.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item(key = "care-title") {
            SectionTitle(title = "Care notes")
        }

        item(key = "care") {
            PawCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.Top) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        PawIcon(
                            PawIconName.Heart,
                            modifier = Modifier.size(24.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    Spacer(Modifier.size(14.dp))
                    Text(
                        breed.care,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (programme != null) {
            item(key = "programme-title") {
                SectionTitle(title = "Train for this breed")
            }
            item(key = "programme") {
                Column {
                    PawCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (programmeLocked) {
                                nav(Route.Paywall)
                            } else {
                                nav(Route.ProgrammeDetail(programme.id))
                            }
                        }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            DogIllustration(
                                modifier = Modifier
                                    .size(76.dp)
                                    .alpha(if (programmeLocked) 0.55f else 1f),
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
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "${programme.days} days  •  ${programme.level}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    programme.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.alpha(if (programmeLocked) 0.55f else 1f)
                                )
                            }
                            PawIcon(PawIconName.ChevronRight, modifier = Modifier.size(24.dp))
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    PrimaryButton(
                        text = if (programmeLocked) {
                            "Unlock ${programme.title}"
                        } else {
                            "Start ${programme.title}"
                        },
                        modifier = Modifier.fillMaxWidth(),
                        icon = if (programmeLocked) PawIconName.Lock else PawIconName.Play
                    ) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (programmeLocked) {
                            nav(Route.Paywall)
                        } else {
                            nav(Route.ProgrammeDetail(programme.id))
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Exam

@Composable
fun ExamScreen(
    vm: PawViewModel,
    nav: (Route) -> Unit,
    back: () -> Unit
) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current

    if (!ui.loaded) {
        LoadingState("Preparing the exam…")
        return
    }

    val questions = ui.content.examQuestions
    if (questions.isEmpty()) {
        NotFound(
            title = "Trainer exam",
            body = "Exam questions will appear here when the full content pack is added.",
            back = back
        )
        return
    }

    val dog = ui.user.activeDog()
    val dogName = dog?.name ?: "your dog"
    val progress = ui.user.activeProgress()

    var index by remember { mutableIntStateOf(0) }
    var finished by remember { mutableStateOf(false) }
    var recorded by remember { mutableStateOf(false) }
    var burst by remember { mutableIntStateOf(0) }
    val answers = remember(questions.size) {
        mutableStateListOf<Int>().apply { repeat(questions.size) { add(-1) } }
    }
    val score = Logic.examScorePercent(answers.toList(), questions)
    val passed = Logic.examPassed(score)

    AnimatedContent(
        targetState = finished,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "examFinished"
    ) { isFinished ->
        if (isFinished) {
            ExamResult(
                dogName = dogName,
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
                onTrain = { nav(Route.Main(Tab.Train)) },
                back = back
            )
        } else {
            val question = questions[index]
            val selected = answers.getOrElse(index) { -1 }
            val answered = selected >= 0
            val isCorrect = answered && selected == question.answerIndex

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .statusBarsPadding()
            ) {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                    ScreenHeader(
                        title = "Trainer exam",
                        subtitle = if (progress.examBest > 0) {
                            "Best ${progress.examBest}%  •  pass at 80%"
                        } else {
                            "Pass at 80% for your certificate"
                        },
                        onBack = back
                    )
                    Spacer(Modifier.height(16.dp))
                    PawProgressBar(
                        progress = (index + 1).toFloat() / questions.size.toFloat(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Question ${index + 1} of ${questions.size}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        MetaPill(
                            "${answers.indices.count { answers[it] == questions[it].answerIndex }} correct so far"
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                ) {
                    PawCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            DogIllustration(
                                modifier = Modifier.size(72.dp),
                                seed = index * 11 + 4,
                                happy = !answered || isCorrect
                            )
                            Spacer(Modifier.size(14.dp))
                            Text(
                                question.q.replace("Milo", dogName),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    question.options.forEachIndexed { optionIndex, option ->
                        val isSelected = selected == optionIndex
                        val isAnswer = optionIndex == question.answerIndex
                        ExamOption(
                            text = option.replace("Milo", dogName),
                            state = when {
                                !answered -> ExamOptionState.Idle
                                isAnswer -> ExamOptionState.Correct
                                isSelected -> ExamOptionState.Wrong
                                else -> ExamOptionState.Dimmed
                            },
                            enabled = !answered,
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
                        Spacer(Modifier.height(12.dp))
                    }

                    AnimatedVisibility(visible = answered, enter = fadeIn(), exit = fadeOut()) {
                        PawCard(modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.Top) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isCorrect) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.errorContainer
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    PawIcon(
                                        if (isCorrect) PawIconName.Check else PawIconName.Sparkle,
                                        modifier = Modifier.size(24.dp),
                                        tint = if (isCorrect) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        }
                                    )
                                }
                                Spacer(Modifier.size(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        if (isCorrect) "Exactly right" else "Not quite — here's why",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        question.explanation.replace("Milo", dogName),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }

                Column(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    PrimaryButton(
                        text = if (index == questions.lastIndex) "See my result" else "Next question",
                        modifier = Modifier.fillMaxWidth(),
                        enabled = answered,
                        icon = if (index == questions.lastIndex) PawIconName.Trophy else PawIconName.ChevronRight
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
                    if (!answered) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Pick an answer — feedback is instant, and there's no timer.",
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

private enum class ExamOptionState { Idle, Correct, Wrong, Dimmed }

@Composable
private fun ExamOption(
    text: String,
    state: ExamOptionState,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val container = when (state) {
        ExamOptionState.Correct -> MaterialTheme.colorScheme.primaryContainer
        ExamOptionState.Wrong -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val content = when (state) {
        ExamOptionState.Correct -> MaterialTheme.colorScheme.onPrimaryContainer
        ExamOptionState.Wrong -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(20.dp),
        color = container,
        contentColor = content,
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (state == ExamOptionState.Dimmed) 0.55f else 1f)
            .border(
                width = if (state == ExamOptionState.Correct || state == ExamOptionState.Wrong) 2.dp else 1.dp,
                color = when (state) {
                    ExamOptionState.Correct -> MaterialTheme.colorScheme.primary
                    ExamOptionState.Wrong -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.outlineVariant
                },
                shape = RoundedCornerShape(20.dp)
            )
            .semantics {
                contentDescription = when (state) {
                    ExamOptionState.Correct -> "Correct answer: $text"
                    ExamOptionState.Wrong -> "Your answer, incorrect: $text"
                    else -> text
                }
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (state == ExamOptionState.Correct || state == ExamOptionState.Wrong) {
                    FontWeight.Bold
                } else {
                    FontWeight.Normal
                },
                modifier = Modifier.weight(1f)
            )
            when (state) {
                ExamOptionState.Correct -> PawIcon(
                    PawIconName.Check,
                    modifier = Modifier.size(24.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                ExamOptionState.Wrong -> PawIcon(
                    PawIconName.Close,
                    modifier = Modifier.size(24.dp),
                    tint = MaterialTheme.colorScheme.error
                )
                else -> Unit
            }
        }
    }
}

@Composable
private fun ExamResult(
    dogName: String,
    score: Int,
    passed: Boolean,
    correctCount: Int,
    questionCount: Int,
    best: Int,
    burst: Int,
    onRetry: () -> Unit,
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
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            DogIllustration(modifier = Modifier.size(150.dp), seed = 9, happy = passed)
            Spacer(Modifier.height(16.dp))
            Text(
                text = if (passed) "Certificate earned" else "So close",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (passed) {
                    "$dogName has a certified trainer now. Frame it, brag about it, then go train."
                } else {
                    "You need 80% to pass. Review the explanations in training and try again — $dogName believes in you."
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(22.dp))
            ProgressRing(
                progress = score / 100f,
                size = 150.dp,
                stroke = 14.dp,
                centerTop = "$score%",
                centerBottom = "$correctCount of $questionCount"
            )
            Spacer(Modifier.height(22.dp))

            if (passed) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .border(
                            width = 2.dp,
                            color = MaterialTheme.colorScheme.secondary,
                            shape = RoundedCornerShape(24.dp)
                        )
                        .padding(24.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        PawPrint(
                            modifier = Modifier.size(44.dp),
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "PAWCOACH CERTIFICATE",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Certified trainer of $dogName",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Trainer exam passed with $score%  •  " +
                                LocalDate.now().format(DateTimeFormatter.ofPattern("d MMMM yyyy")),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(16.dp))
                        Box(
                            modifier = Modifier
                                .rotate(-6f)
                                .border(
                                    width = 2.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                PawIcon(
                                    PawIconName.Trophy,
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.size(8.dp))
                                Text(
                                    "PASSED",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatPill(
                    icon = PawIconName.Check,
                    value = "$correctCount/$questionCount",
                    label = "Correct",
                    modifier = Modifier.weight(1f)
                )
                StatPill(
                    icon = PawIconName.Trophy,
                    value = "$best%",
                    label = "Best score",
                    modifier = Modifier.weight(1f)
                )
                StatPill(
                    icon = PawIconName.Target,
                    value = "80%",
                    label = "Pass mark",
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(26.dp))
            PrimaryButton(
                text = if (passed) "Back to training" else "Try again",
                modifier = Modifier.fillMaxWidth(),
                icon = if (passed) PawIconName.Train else PawIconName.Play
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                if (passed) onTrain() else onRetry()
            }
            Spacer(Modifier.height(12.dp))
            SecondaryButton(
                text = if (passed) "Retake exam" else "Review training first",
                modifier = Modifier.fillMaxWidth()
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (passed) onRetry() else onTrain()
            }
            Spacer(Modifier.height(12.dp))
            SecondaryButton(text = "Done", modifier = Modifier.fillMaxWidth(), onClick = back)
            Spacer(Modifier.height(12.dp))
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
                MaterialTheme.colorScheme.error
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
        DogIllustration(modifier = Modifier.size(150.dp), seed = 6, happy = true)
        Spacer(Modifier.height(20.dp))
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text(
            message,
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
