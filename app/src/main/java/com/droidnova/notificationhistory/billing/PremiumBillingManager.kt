package com.droidnova.notificationhistory.billing

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.StringRes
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
import com.droidnova.notificationhistory.BuildConfig
import com.droidnova.notificationhistory.R
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

class PremiumBillingManager(
    context: Context,
    private val onPremiumStatusChanged: (Boolean) -> Unit,
    private val onError: (String) -> Unit = {},
) : PurchasesUpdatedListener {

    enum class ConnectionState {
        DISCONNECTED,
        CONNECTING,
        CONNECTED
    }

    private val appContext: Context = context.applicationContext

    private val billingClient: BillingClient = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()
        )
        .enableAutoServiceReconnection()
        .build()

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _plans = MutableStateFlow<PremiumPlans?>(null)

    /** The plans as Play prices them for this user; null until Play has answered. */
    val plans: StateFlow<PremiumPlans?> = _plans.asStateFlow()

    private val _subscribed = MutableStateFlow(false)

    /** Premium comes from an active subscription: Settings offers to manage it in Google Play. */
    val subscribed: StateFlow<Boolean> = _subscribed.asStateFlow()

    private val _isFetchingProductDetails = MutableStateFlow(false)
    val isFetchingProductDetails: StateFlow<Boolean> = _isFetchingProductDetails.asStateFlow()

    private val _isPurchaseInProgress = MutableStateFlow(false)
    val isPurchaseInProgress: StateFlow<Boolean> = _isPurchaseInProgress.asStateFlow()

    private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val errors: SharedFlow<String> = _errors.asSharedFlow()

    private val readyCallbacks = mutableListOf<() -> Unit>()

    fun startConnection(onReady: (() -> Unit)? = null) {
        if (billingClient.isReady) {
            onReady?.invoke()
            return
        }

        onReady?.let { readyCallbacks.add(it) }

        if (_connectionState.value == ConnectionState.CONNECTING) {
            return
        }

        _connectionState.value = ConnectionState.CONNECTING
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    _connectionState.value = ConnectionState.CONNECTED
                    val callbacks = readyCallbacks.toList()
                    readyCallbacks.clear()
                    callbacks.forEach { it() }
                } else {
                    _connectionState.value = ConnectionState.DISCONNECTED
                    readyCallbacks.clear()
                    emitError(R.string.billing_error_unavailable)
                }
            }

            override fun onBillingServiceDisconnected() {
                _connectionState.value = ConnectionState.DISCONNECTED
                emitError(R.string.billing_error_disconnected_retry)
            }
        })
    }

    /** Asks Play for every plan; one query per type, as Play doesn't mix them in one call. */
    fun queryProductDetails() {
        startConnection {
            _isFetchingProductDetails.value = true
            queryDetails(BillingProducts.LIFETIME, BillingClient.ProductType.INAPP) { oneTimeOk, oneTime ->
                queryDetails(BillingProducts.PRO_SUBSCRIPTION, BillingClient.ProductType.SUBS) { subscriptionsOk, subscription ->
                    val found = PremiumPlans(
                        yearly = subscription?.plan(BillingProducts.BASE_PLAN_YEARLY, PlanPeriod.Year),
                        monthly = subscription?.plan(BillingProducts.BASE_PLAN_MONTHLY, PlanPeriod.Month),
                        lifetime = oneTime?.lifetimePlan()
                    )
                    // A failed refresh keeps the prices already on screen.
                    if (found.all.isNotEmpty() && (_plans.value == null || (oneTimeOk && subscriptionsOk))) {
                        _plans.value = found
                    }
                    _isFetchingProductDetails.value = false
                    if (_plans.value == null) {
                        emitError(
                            if (oneTimeOk && subscriptionsOk) R.string.billing_error_product_unavailable
                            else R.string.billing_error_load_details
                        )
                    }
                }
            }
        }
    }

    private fun queryDetails(productId: String, type: String, onResult: (ok: Boolean, details: ProductDetails?) -> Unit) {
        val product = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(productId)
            .setProductType(type)
            .build()
        val params = QueryProductDetailsParams.newBuilder().setProductList(listOf(product)).build()
        billingClient.queryProductDetailsAsync(params) { billingResult, queryResult ->
            val ok = billingResult.responseCode == BillingClient.BillingResponseCode.OK
            onResult(ok, if (ok) queryResult.productDetailsList.firstOrNull { it.productId == productId } else null)
        }
    }

    private fun ProductDetails.lifetimePlan(): PremiumPlan? {
        val offer = oneTimePurchaseOfferDetailsList?.firstOrNull() ?: return null
        return PremiumPlan(
            PlanPeriod.Lifetime, offer.formattedPrice, offer.priceAmountMicros, offer.priceCurrencyCode,
            trialDays = null, details = this, offerToken = offer.offerToken
        )
    }

    /** The offer bought for [basePlanId]: its free trial when Play lists one for this user, else the plain base plan. */
    private fun ProductDetails.plan(basePlanId: String, period: PlanPeriod): PremiumPlan? {
        val offers = subscriptionOfferDetails?.filter { it.basePlanId == basePlanId }.orEmpty()
        val trial = offers.firstOrNull { it.pricingPhases.pricingPhaseList.firstOrNull()?.priceAmountMicros == 0L }
        val offer = trial ?: offers.firstOrNull { it.offerId == null } ?: offers.firstOrNull() ?: return null
        val phases = offer.pricingPhases.pricingPhaseList
        val recurring = phases.lastOrNull() ?: return null
        return PremiumPlan(
            period, recurring.formattedPrice, recurring.priceAmountMicros, recurring.priceCurrencyCode,
            trialDays = if (trial != null) BillingPeriods.days(phases.first().billingPeriod) else null,
            details = this, offerToken = offer.offerToken
        )
    }

    fun launchPurchaseFlow(activity: Activity, period: PlanPeriod) {
        startConnection {
            val plan = _plans.value?.all?.firstOrNull { it.period == period }
            if (plan == null) {
                emitError(R.string.billing_error_product_not_ready)
                queryProductDetails()
                return@startConnection
            }

            val params = BillingFlowParams.newBuilder()
                .setProductDetailsParamsList(
                    listOf(
                        BillingFlowParams.ProductDetailsParams.newBuilder()
                            .setProductDetails(plan.details)
                            .apply { plan.offerToken?.let(::setOfferToken) }
                            .build()
                    )
                )
                .build()

            _isPurchaseInProgress.value = true
            val billingResult = billingClient.launchBillingFlow(activity, params)
            if (billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
                _isPurchaseInProgress.value = false
                if (billingResult.responseCode == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) {
                    queryActivePurchases()
                } else {
                    emitError(R.string.billing_error_start_purchase)
                }
            }
        }
    }

    /**
     * Brings Premium in line with what Play says this account owns: Lifetime or a subscription.
     * [onNothingFound] is for "Restore purchases": Play answered, and this account has none.
     */
    fun queryActivePurchases(onNothingFound: (() -> Unit)? = null) {
        startConnection {
            queryOwned(BillingClient.ProductType.INAPP) { oneTimeOk, oneTime ->
                queryOwned(BillingClient.ProductType.SUBS) { subscriptionsOk, subscriptions ->
                    val owned = oneTime + subscriptions
                    val premium = PremiumResolver.resolve(
                        oneTimeOk,
                        subscriptionsOk,
                        owned.map { OwnedPurchase(it.products, it.purchaseState == Purchase.PurchaseState.PURCHASED) }
                    )
                    if (subscriptionsOk) {
                        _subscribed.value = subscriptions.any { it.isPaidSubscription }
                    }
                    when (premium) {
                        true -> owned.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }.forEach(::handlePurchase)
                        false -> {
                            onPremiumStatusChanged(false)
                            onNothingFound?.let { Handler(Looper.getMainLooper()).post(it) }
                        }
                        null -> emitError(R.string.billing_error_verify_unavailable)
                    }
                }
            }
        }
    }

    private fun queryOwned(type: String, onResult: (ok: Boolean, purchases: List<Purchase>) -> Unit) {
        val params = QueryPurchasesParams.newBuilder().setProductType(type).build()
        billingClient.queryPurchasesAsync(params) { billingResult, purchases ->
            val ok = billingResult.responseCode == BillingClient.BillingResponseCode.OK
            onResult(ok, if (ok) purchases else emptyList())
        }
    }

    private val Purchase.isPaidSubscription: Boolean
        get() = purchaseState == Purchase.PurchaseState.PURCHASED && BillingProducts.PRO_SUBSCRIPTION in products

    override fun onPurchasesUpdated(billingResult: BillingResult, purchases: List<Purchase>?) {
        _isPurchaseInProgress.value = false
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                purchases?.forEach { purchase -> handlePurchase(purchase) }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                emitError(R.string.billing_error_canceled)
            }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                // Restore the owned item through the normal verification path rather than granting
                // entitlement solely from the launch response.
                queryActivePurchases()
            }
            BillingClient.BillingResponseCode.SERVICE_DISCONNECTED -> {
                emitError(R.string.billing_error_disconnected)
            }
            else -> {
                emitError(R.string.billing_error_failed, billingResult.debugMessage)
            }
        }
    }

    fun endConnection() {
        billingClient.endConnection()
        _connectionState.value = ConnectionState.DISCONNECTED
    }

    private fun handlePurchase(purchase: Purchase) {
        if (purchase.products.none(BillingProducts.PREMIUM_PRODUCTS::contains)) return
        when (purchase.purchaseState) {
            Purchase.PurchaseState.PURCHASED -> {
                if (!isSignatureValid(purchase.originalJson, purchase.signature)) {
                    emitError(R.string.billing_error_verification_failed)
                    return
                }

                if (purchase.isPaidSubscription) _subscribed.value = true
                if (!purchase.isAcknowledged) {
                    // Grant the verified purchase now; querying purchases on a later app start will
                    // retry acknowledgement if this request is interrupted.
                    onPremiumStatusChanged(true)
                    acknowledgePurchase(purchase)
                } else {
                    onPremiumStatusChanged(true)
                }
            }
            Purchase.PurchaseState.PENDING -> {
                emitError(R.string.billing_error_pending)
            }
            else -> Unit
        }
    }

    private fun isSignatureValid(signedData: String, signature: String): Boolean {
        if (BuildConfig.PLAY_STORE_LICENSE_KEY.isBlank()) {
            return true
        }
        return Security.verifyPurchase(BuildConfig.PLAY_STORE_LICENSE_KEY, signedData, signature)
    }

    private fun acknowledgePurchase(purchase: Purchase) {
        val params = AcknowledgePurchaseParams.newBuilder()
            .setPurchaseToken(purchase.purchaseToken)
            .build()

        billingClient.acknowledgePurchase(params) { billingResult ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                onPremiumStatusChanged(true)
            } else {
                emitError(R.string.billing_error_acknowledge)
            }
        }
    }

    private fun emitError(@StringRes messageRes: Int, vararg formatArgs: Any) {
        val message = appContext.getString(messageRes, *formatArgs)
        _errors.tryEmit(message)
        onError(message)
    }
}
