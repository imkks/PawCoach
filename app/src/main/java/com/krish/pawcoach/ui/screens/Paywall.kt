package com.krish.pawcoach.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.krish.pawcoach.PawViewModel
import com.krish.pawcoach.platform.BillingManager
import com.krish.pawcoach.ui.Route
import com.krish.pawcoach.ui.art.DogIllustration
import com.krish.pawcoach.ui.art.PawIcon
import com.krish.pawcoach.ui.art.PawIconName
import com.krish.pawcoach.ui.components.HairlineDivider
import com.krish.pawcoach.ui.components.PrimaryButton
import com.krish.pawcoach.ui.components.ScreenHeader
import com.krish.pawcoach.ui.components.SecondaryButton
import com.krish.pawcoach.ui.components.SelectableCard
import com.krish.pawcoach.ui.theme.LocalPawTokens
import com.krish.pawcoach.ui.theme.PawIcons

private data class PlanOption(
    val productId: String,
    val title: String,
    val priceLine: String,
    val detail: String,
    val badge: String? = null
)

private val Plans = listOf(
    PlanOption(
        productId = BillingManager.PRODUCT_ANNUAL,
        title = "Annual",
        priceLine = "₹1,499 / year",
        detail = "About ₹125 a month · 7-day free trial",
        badge = "Best value"
    ),
    PlanOption(
        productId = BillingManager.PRODUCT_MONTHLY,
        title = "Monthly",
        priceLine = "₹299 / month",
        detail = "Flexible · 7-day free trial · cancel anytime"
    ),
    PlanOption(
        productId = BillingManager.PRODUCT_LIFETIME,
        title = "Lifetime",
        priceLine = "₹3,999 once",
        detail = "One payment, yours forever · no trial"
    )
)

private val PremiumFeatures = listOf(
    Triple(
        PawIconName.Train,
        "Every training programme",
        "The full library — foundations, recall, calm walks, tricks and more."
    ),
    Triple(
        PawIconName.Target,
        "Problem solvers",
        "Step-by-step protocols for barking, pulling, jumping, chewing and more."
    ),
    Triple(
        PawIconName.Trophy,
        "Good Dog Exam & certificates",
        "Prove it, print it, frame it — passport stamps included."
    ),
    Triple(
        PawIconName.Book,
        "Breed guides & care library",
        "Honest breed notes and deep-dive articles, all offline."
    ),
    Triple(
        PawIconName.Heart,
        "Works fully offline",
        "No account, no internet, no tracking. Your dog's data stays on your phone."
    )
)

/**
 * Paywall: honest before/after, clear trial terms, real Play Billing when
 * products exist, graceful "not configured" otherwise, and a clearly
 * labelled prototype unlock for testing.
 */
@Composable
fun PaywallScreen(vm: PawViewModel, nav: (Route) -> Unit, back: () -> Unit) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val dogName = ui.user.activeDog()?.name ?: "your dog"
    val tokens = LocalPawTokens.current
    val premium = ui.user.premium

    val billing = remember { BillingManager(context) }
    val billingStatus by billing.status.collectAsStateWithLifecycle()
    var selectedPlan by remember { mutableStateOf(Plans.first()) }
    var message by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(billing) {
        billing.onPurchaseSuccess = {
            vm.setPremium(true)
            message = "Premium unlocked. Happy training!"
        }
        billing.start()
    }
    DisposableEffect(billing) {
        onDispose { billing.release() }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            ScreenHeader(
                title = "PawCoach Premium",
                subtitle = "Everything, offline, for $dogName",
                onBack = back,
                trailing = {
                    if (!premium) {
                        TextButton(onClick = back) { Text("Skip") }
                    }
                }
            )
        }

        if (premium) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    DogIllustration(
                        modifier = Modifier.size(128.dp),
                        seed = dogName.hashCode(),
                        happy = true
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Premium is active",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Every programme, solver, breed guide and " +
                            "article is unlocked for $dogName. " +
                            "Now go earn that next passport stamp.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(16.dp))
                    PrimaryButton(
                        text = "Continue training",
                        modifier = Modifier.fillMaxWidth(),
                        icon = PawIconName.Train
                    ) { back() }
                }
            }
            return@LazyColumn
        }

        // ---- hero ---------------------------------------------------------
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                DogIllustration(
                    modifier = Modifier.size(144.dp),
                    seed = dogName.hashCode(),
                    happy = true
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Unlock $dogName's full journey",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "The free plan builds the habits. Premium opens " +
                        "the whole library — still fully offline, still no account.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // ---- before / after -------------------------------------------------
        item {
            Row(
                modifier = Modifier.height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Free now",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(8.dp))
                    BeforeAfterRow("Starter programme", included = true)
                    BeforeAfterRow("Today plan & streak", included = true)
                    BeforeAfterRow("Clicker, whistle, walks", included = true)
                    BeforeAfterRow("Care basics", included = true)
                    BeforeAfterRow("Full library", included = false)
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(tokens.hairline)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Premium",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(tokens.signal)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    BeforeAfterRow("Every programme", included = true)
                    BeforeAfterRow("Problem solvers", included = true)
                    BeforeAfterRow("Exam & certificates", included = true)
                    BeforeAfterRow("Breed & care library", included = true)
                    BeforeAfterRow("All future content packs", included = true)
                }
            }
        }

        // ---- features ---------------------------------------------------------
        item {
            Column {
                PremiumFeatures.forEachIndexed { index, (icon, title, body) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PawIcon(
                            name = icon,
                            modifier = Modifier.size(PawIcons.size),
                            tint = tokens.inkSoft
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = body,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (index < PremiumFeatures.lastIndex) {
                        Spacer(Modifier.height(12.dp))
                        HairlineDivider()
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
        }

        // ---- plans --------------------------------------------------------------
        item {
            Column {
                Text(
                    text = "Choose your plan",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Prototype prices — final local prices are set in " +
                        "Google Play and shown before you pay.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Plans.forEach { plan ->
                    SelectableCard(
                        title = "${plan.title}  ·  ${plan.priceLine}" +
                            (plan.badge?.let { "  ·  $it" } ?: ""),
                        subtitle = plan.detail,
                        selected = selectedPlan.productId == plan.productId,
                        modifier = Modifier.fillMaxWidth(),
                        icon = if (plan.badge != null) PawIconName.Star else null,
                        onClick = { selectedPlan = plan }
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
        }

        // ---- billing status + CTA --------------------------------------------------
        item {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PawIcon(
                        name = PawIconName.Lock,
                        modifier = Modifier.size(PawIcons.size),
                        tint = tokens.quiet
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = billingStatus,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (message != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = message!!,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(Modifier.height(16.dp))
                PrimaryButton(
                    text = if (selectedPlan.productId == BillingManager.PRODUCT_LIFETIME) {
                        "Unlock lifetime Premium"
                    } else {
                        "Start 7-day free trial"
                    },
                    modifier = Modifier.fillMaxWidth(),
                    icon = PawIconName.Sparkle
                ) {
                    val activity = context.findActivity()
                    if (activity == null) {
                        message = "Checkout needs the app window — please reopen " +
                            "this screen and try again."
                    } else {
                        val launched = billing.launchPurchase(
                            activity, selectedPlan.productId
                        )
                        if (!launched) {
                            message = "Checkout isn't available yet in this " +
                                "prototype. Nothing was charged."
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Annual and monthly plans start with a 7-day free " +
                        "trial, then renew through Google Play at the price " +
                        "shown until cancelled. Cancel anytime in the Play " +
                        "Store — Premium stays active until the period ends. " +
                        "Lifetime is a one-time payment with no renewal. " +
                        "No PawCoach account is created; your data stays on " +
                        "this phone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SecondaryButton(
                        text = "Restore purchase",
                        modifier = Modifier.weight(1f)
                    ) {
                        billing.restorePurchases { found ->
                            if (found) {
                                vm.setPremium(true)
                                message = "Premium restored. Welcome back!"
                            } else {
                                message = "No previous Premium purchase found " +
                                    "on this Google account."
                            }
                        }
                    }
                    SecondaryButton(
                        text = "Skip for now",
                        modifier = Modifier.weight(1f)
                    ) { back() }
                }
            }
        }

        // ---- prototype unlock (clearly labelled) --------------------------------------
        item {
            Column {
                HairlineDivider()
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PawIcon(
                        name = PawIconName.Sparkle,
                        modifier = Modifier.size(PawIcons.size),
                        tint = tokens.signal
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Prototype testing",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Play products aren't configured yet, so this " +
                        "button unlocks Premium locally on this phone for " +
                        "testing. It is not a purchase and will be removed " +
                        "before release.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
                SecondaryButton(
                    text = "Prototype only: unlock Premium locally",
                    modifier = Modifier.fillMaxWidth()
                ) {
                    vm.setPremium(true)
                    message = "Premium unlocked locally (prototype)."
                }
            }
        }
    }
}

@Composable
private fun BeforeAfterRow(text: String, included: Boolean) {
    val tokens = LocalPawTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PawIcon(
            name = if (included) PawIconName.Check else PawIconName.Close,
            modifier = Modifier.size(PawIcons.size),
            tint = if (included) tokens.signal else tokens.quiet
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (included) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
