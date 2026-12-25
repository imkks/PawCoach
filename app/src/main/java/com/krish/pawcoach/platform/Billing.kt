package com.krish.pawcoach.platform

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Google Play Billing (billing-ktx 7.1.1) wrapper for PawCoach Premium.
 *
 * Products expected in Play Console (not configured yet in this prototype):
 *  - [PRODUCT_ANNUAL]  — subscription
 *  - [PRODUCT_MONTHLY] — subscription
 *  - [PRODUCT_LIFETIME] — one-time in-app product
 *
 * Everything degrades gracefully: when Play is unavailable or the products
 * do not exist yet, [status] explains that in plain language and
 * [launchPurchase] returns false instead of crashing or hanging.
 *
 * Entitlement itself lives in the app state (ViewModel.setPremium); set
 * [onPurchaseSuccess] to be told when a purchase/restore succeeds.
 */
class BillingManager(context: Context) : PurchasesUpdatedListener {

    private val appContext: Context = context.applicationContext

    private val _status = MutableStateFlow(
        "Checking Google Play billing…"
    )

    /** Human-readable billing state for the paywall. Never empty. */
    val status: StateFlow<String> = _status.asStateFlow()

    private val _productDetails = MutableStateFlow<List<ProductDetails>>(emptyList())

    /** Product details actually returned by Play (empty until configured). */
    val productDetails: StateFlow<List<ProductDetails>> = _productDetails.asStateFlow()

    /** Called on the main thread after a successful purchase. */
    var onPurchaseSuccess: ((List<Purchase>) -> Unit)? = null

    private var client: BillingClient? = null
    private val productsById: MutableMap<String, ProductDetails> = mutableMapOf()

    /** Connects to Play and queries the premium products. Safe to call twice. */
    fun start() {
        if (client != null) return
        val billingClient = BillingClient.newBuilder(appContext)
            .setListener(this)
            .enablePendingPurchases(
                PendingPurchasesParams.newBuilder()
                    .enableOneTimeProducts()
                    .build()
            )
            .build()
        client = billingClient
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    queryProducts()
                } else {
                    _status.value =
                        "Google Play billing is unavailable on this device right now. " +
                            "Premium products are not configured yet — " +
                            "you can still explore everything else."
                }
            }

            override fun onBillingServiceDisconnected() {
                _status.value =
                    "Lost the connection to Google Play. " +
                        "Reopen this screen to try again."
                // Allow a later start() to reconnect.
                client = null
            }
        })
    }

    private fun queryProducts() {
        val billingClient = client ?: return
        val productList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PRODUCT_ANNUAL)
                .setProductType(BillingClient.ProductType.SUBS)
                .build(),
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PRODUCT_MONTHLY)
                .setProductType(BillingClient.ProductType.SUBS)
                .build(),
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PRODUCT_LIFETIME)
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        )
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()
        billingClient.queryProductDetailsAsync(params) { result, detailsList ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK &&
                detailsList.isNotEmpty()
            ) {
                productsById.clear()
                detailsList.forEach { productsById[it.productId] = it }
                _productDetails.value = detailsList
                _status.value = "Prices are billed securely through Google Play."
            } else {
                _productDetails.value = emptyList()
                _status.value =
                    "Premium products are not configured in Google Play yet. " +
                        "Prices shown are placeholders for this prototype."
            }
        }
    }

    /**
     * Launches the Play purchase flow for [productId].
     * Returns false (and updates [status]) when billing or the product is
     * unavailable, so the UI can explain instead of failing silently.
     */
    fun launchPurchase(activity: Activity, productId: String): Boolean {
        val billingClient = client
        if (billingClient == null || !billingClient.isReady) {
            _status.value =
                "Google Play billing is not ready yet. " +
                    "Premium products are not configured in this prototype."
            return false
        }
        val details = productsById[productId]
        if (details == null) {
            _status.value =
                "This plan is not configured in Google Play yet, " +
                    "so checkout cannot start. Prices shown are placeholders."
            return false
        }
        val productParamsBuilder = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
        // Subscriptions need an offer token; one-time products do not.
        val offerToken = details.subscriptionOfferDetails?.firstOrNull()?.offerToken
        if (offerToken != null) {
            productParamsBuilder.setOfferToken(offerToken)
        }
        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParamsBuilder.build()))
            .build()
        val result = billingClient.launchBillingFlow(activity, flowParams)
        return if (result.responseCode == BillingClient.BillingResponseCode.OK) {
            true
        } else {
            _status.value =
                "Google Play could not start checkout (${result.debugMessage}). " +
                    "Please try again in a moment."
            false
        }
    }

    /**
     * Checks Play for an existing premium purchase (subscriptions first,
     * then the lifetime product) and reports via [onResult].
     */
    fun restorePurchases(onResult: (Boolean) -> Unit) {
        val billingClient = client
        if (billingClient == null || !billingClient.isReady) {
            _status.value =
                "Google Play billing is not ready, so there is nothing to restore yet."
            onResult(false)
            return
        }
        val subsParams = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        billingClient.queryPurchasesAsync(subsParams) { result, purchases ->
            val owned = result.responseCode == BillingClient.BillingResponseCode.OK &&
                purchases.any { it.purchaseState == Purchase.PurchaseState.PURCHASED }
            if (owned) {
                _status.value = "Premium restored from Google Play. Welcome back."
                onResult(true)
            } else {
                val inAppParams = QueryPurchasesParams.newBuilder()
                    .setProductType(BillingClient.ProductType.INAPP)
                    .build()
                billingClient.queryPurchasesAsync(inAppParams) { result2, purchases2 ->
                    val ownedLifetime =
                        result2.responseCode == BillingClient.BillingResponseCode.OK &&
                            purchases2.any {
                                it.purchaseState == Purchase.PurchaseState.PURCHASED
                            }
                    _status.value = if (ownedLifetime) {
                        "Lifetime Premium restored from Google Play. Welcome back."
                    } else {
                        "No previous Premium purchase was found on this Google account."
                    }
                    onResult(ownedLifetime)
                }
            }
        }
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: List<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                val bought = purchases.orEmpty().filter {
                    it.purchaseState == Purchase.PurchaseState.PURCHASED
                }
                bought.forEach { acknowledgeIfNeeded(it) }
                if (bought.isNotEmpty()) {
                    _status.value = "Premium unlocked. Thank you for supporting PawCoach."
                    onPurchaseSuccess?.invoke(bought)
                } else {
                    _status.value =
                        "Your purchase is pending. Premium unlocks as soon as " +
                            "Google Play confirms payment."
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _status.value = "Checkout cancelled — no charge was made."
            }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                _status.value = "You already own Premium on this Google account."
                restorePurchases { found ->
                    if (found) onPurchaseSuccess?.invoke(emptyList())
                }
            }
            else -> {
                _status.value =
                    "Google Play could not complete that purchase " +
                        "(${result.debugMessage}). No charge was made."
            }
        }
    }

    private fun acknowledgeIfNeeded(purchase: Purchase) {
        if (purchase.isAcknowledged) return
        val billingClient = client ?: return
        val params = AcknowledgePurchaseParams.newBuilder()
            .setPurchaseToken(purchase.purchaseToken)
            .build()
        billingClient.acknowledgePurchase(params) { /* best effort */ }
    }

    /** Disconnects from Play. Call when the paywall leaves composition. */
    fun release() {
        try {
            client?.endConnection()
        } catch (_: Exception) {
        }
        client = null
    }

    companion object {
        const val PRODUCT_ANNUAL = "pawcoach_annual"
        const val PRODUCT_MONTHLY = "pawcoach_monthly"
        const val PRODUCT_LIFETIME = "pawcoach_lifetime"
    }
}
