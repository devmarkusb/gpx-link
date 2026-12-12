package org.cismypa.gpxlink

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

/**
 * One-time in-app purchase to remove ads. [prefsName] should match the app preferences name
 * so [isAdFreeCached] stays consistent with the rest of the app.
 */
class RemoveAdsBilling(
    private val activity: Activity,
    private val productId: String,
    private val prefsName: String,
    private val onCheckoutError: () -> Unit,
    private val onAdFreeChanged: (Boolean) -> Unit,
) : PurchasesUpdatedListener {

    companion object {
        const val PREF_KEY_AD_FREE = "ad_free_owned_v1"
    }

    private var billingClient: BillingClient? = null
    private var pendingProductDetails: ProductDetails? = null

    private var checkoutRequested = false
    private var queryingProduct = false
    private var connecting = false

    private val ProductDetails.selectedOffer
        get() = oneTimePurchaseOfferDetailsList?.firstOrNull() ?: oneTimePurchaseOfferDetails

    val formattedPrice: String?
        get() = pendingProductDetails?.selectedOffer?.formattedPrice

    private fun prefs() = activity.getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    fun isAdFreeCached(): Boolean = prefs().getBoolean(PREF_KEY_AD_FREE, false)

    fun start() {
        if (billingClient?.isReady == true) {
            syncOwnedPurchases()
            return
        }
        val client =
            BillingClient.newBuilder(activity)
                .setListener(this)
                .enablePendingPurchases(
                    PendingPurchasesParams.newBuilder().enableOneTimeProducts().build(),
                )
                .enableAutoServiceReconnection()
                .build()
        billingClient = client
        connect(client)
    }

    private fun connect(client: BillingClient) {
        if (connecting) return
        connecting = true
        client.startConnection(
            object : BillingClientStateListener {
                override fun onBillingSetupFinished(billingResult: BillingResult) {
                    activity.runOnUiThread {
                        if (billingClient !== client) return@runOnUiThread
                        connecting = false
                        if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                            syncOwnedPurchases()
                            queryProduct(client)
                        } else if (checkoutRequested) {
                            checkoutFailed()
                        }
                    }
                }

                override fun onBillingServiceDisconnected() {
                    activity.runOnUiThread { pendingProductDetails = null }
                }
            },
        )
    }

    fun close() {
        billingClient?.endConnection()
        billingClient = null
        pendingProductDetails = null
    }

    fun refreshOwnedPurchases() {
        syncOwnedPurchases()
    }

    private fun queryProduct(client: BillingClient) {
        if (queryingProduct) return
        queryingProduct = true
        val product =
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(productId)
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        val params = QueryProductDetailsParams.newBuilder().setProductList(listOf(product)).build()
        client.queryProductDetailsAsync(params) { result, queryProductDetailsResult ->
            activity.runOnUiThread {
                if (billingClient !== client || activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                queryingProduct = false
                val details = queryProductDetailsResult.productDetailsList.firstOrNull { it.productId == productId }
                    ?.takeIf { result.responseCode == BillingClient.BillingResponseCode.OK && it.selectedOffer != null }
                pendingProductDetails = details
                if (checkoutRequested) {
                    if (details == null) checkoutFailed() else launchWithDetails(client, details)
                }
            }
        }
    }

    fun launchRemoveAdsPurchase() {
        val client = billingClient ?: return
        if (checkoutRequested || isAdFreeCached()) return
        checkoutRequested = true
        val details = pendingProductDetails
        when {
            !client.isReady -> connect(client)
            details == null -> queryProduct(client)
            else -> launchWithDetails(client, details)
        }
    }

    private fun checkoutFailed() {
        if (!checkoutRequested) return
        checkoutRequested = false
        pendingProductDetails = null
        if (!activity.isFinishing && !activity.isDestroyed && billingClient != null) onCheckoutError()
    }

    private fun launchWithDetails(client: BillingClient, details: ProductDetails) {
        val offerToken = details.selectedOffer?.offerToken
        val productParamsBuilder =
            BillingFlowParams.ProductDetailsParams.newBuilder()
                .setProductDetails(details)
        if (offerToken != null) {
            productParamsBuilder.setOfferToken(offerToken)
        }
        val flowParams =
            BillingFlowParams.newBuilder()
                .setProductDetailsParamsList(listOf(productParamsBuilder.build()))
                .build()
        val result = client.launchBillingFlow(activity, flowParams)
        if (result.responseCode != BillingClient.BillingResponseCode.OK) handleCheckoutResult(result)
    }

    private fun handleCheckoutResult(result: BillingResult) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.USER_CANCELED -> checkoutRequested = false
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                checkoutRequested = false
                syncOwnedPurchases()
            }
            else -> checkoutFailed()
        }
    }

    private fun syncOwnedPurchases() {
        val client = billingClient ?: return
        client.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build(),
        ) { billingResult, purchases ->
            if (billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
                return@queryPurchasesAsync
            }
            applyPurchasesList(purchases)
        }
    }

    private fun applyPurchasesList(purchases: List<Purchase>) {
        val owned =
            purchases.any { purchase ->
                purchase.products.contains(productId) &&
                    purchase.purchaseState == Purchase.PurchaseState.PURCHASED
            }
        if (owned) {
            purchases
                .filter { it.products.contains(productId) && !it.isAcknowledged }
                .forEach { acknowledgeIfNeeded(it) }
        }
        persistAndNotify(owned)
    }

    private fun acknowledgeIfNeeded(purchase: Purchase) {
        val client = billingClient ?: return
        val params = AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()
        client.acknowledgePurchase(params) { result ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                syncOwnedPurchases()
            }
        }
    }

    private fun persistAndNotify(adFree: Boolean) {
        prefs().edit().putBoolean(PREF_KEY_AD_FREE, adFree).apply()
        activity.runOnUiThread { onAdFreeChanged(adFree) }
    }

    override fun onPurchasesUpdated(billingResult: BillingResult, purchases: MutableList<Purchase>?) {
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                activity.runOnUiThread { checkoutRequested = false }
                if (purchases != null) {
                    applyPurchasesList(purchases)
                } else {
                    syncOwnedPurchases()
                }
            }
            else -> activity.runOnUiThread { handleCheckoutResult(billingResult) }
        }
    }
}
