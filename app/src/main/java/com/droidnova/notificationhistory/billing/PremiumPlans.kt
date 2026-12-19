package com.droidnova.notificationhistory.billing

import com.android.billingclient.api.ProductDetails
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/** The Premium products, as set up in the Play Console. */
object BillingProducts {
    /** Lifetime Premium: the one-time product sold since before the subscription, so its buyers keep Premium for life. */
    const val LIFETIME = "one_time_remove_ads"

    /** Premium as a subscription, with a yearly and a monthly base plan. */
    const val PRO_SUBSCRIPTION = "notification_history_pro"
    const val BASE_PLAN_YEARLY = "yearly"
    const val BASE_PLAN_MONTHLY = "monthly"

    /** Every product that makes the user Premium. */
    val PREMIUM_PRODUCTS = setOf(LIFETIME, PRO_SUBSCRIPTION)
}

/** The parts of a Play purchase that decide Premium; free of Billing classes so it can be unit tested. */
data class OwnedPurchase(val products: List<String>, val purchased: Boolean)

object PremiumResolver {
    /**
     * Premium after asking Play what this account owns: true when Lifetime or an active subscription is
     * owned and paid (Play lists a subscription only while it is active, in a trial or in a grace
     * period), false when neither is, and null when a list is missing: a failed query never takes
     * Premium away. A pending payment doesn't count yet.
     */
    fun resolve(oneTimeOk: Boolean, subscriptionsOk: Boolean, owned: List<OwnedPurchase>): Boolean? = when {
        owned.any { it.purchased && it.products.any(BillingProducts.PREMIUM_PRODUCTS::contains) } -> true
        oneTimeOk && subscriptionsOk -> false
        else -> null
    }
}

/** How long a plan runs before it renews. */
enum class PlanPeriod { Year, Month, Lifetime }

/**
 * One choice on the Premium page, priced by Play for this user. [price] is charged each [period]
 * (once, for Lifetime). [trialDays] is set only when Play offers this user a free trial on the plan
 * (Play leaves it out for anyone who has had one).
 */
class PremiumPlan internal constructor(
    val period: PlanPeriod,
    val price: String,
    val priceMicros: Long,
    val currencyCode: String,
    val trialDays: Int?,
    internal val details: ProductDetails,
    /** What is bought with this choice: the free trial, the plain base plan, or Lifetime's offer. */
    internal val offerToken: String?,
)

/** What Play offers this user; a plan is missing until it is set up in the Play Console. */
data class PremiumPlans(val yearly: PremiumPlan?, val monthly: PremiumPlan?, val lifetime: PremiumPlan?) {
    /** Best first. */
    val all: List<PremiumPlan> get() = listOfNotNull(yearly, monthly, lifetime)
}

/** Play's ISO-8601 billing periods ("P3D", "P1W") as days; null for anything else. */
object BillingPeriods {
    fun days(isoPeriod: String?): Int? {
        val match = Regex("^P(\\d+)([DW])$").find(isoPeriod ?: return null) ?: return null
        val count = match.groupValues[1].toIntOrNull() ?: return null
        return if (match.groupValues[2] == "W") count * 7 else count
    }
}

/** Plan maths for the page, free of Billing classes so it can be unit tested. */
object PlanMath {
    /** Whole percent a year saves against twelve months, rounded down; null when it saves nothing. */
    fun yearlySavingPercent(yearlyMicros: Long, monthlyMicros: Long): Int? {
        if (yearlyMicros <= 0L || monthlyMicros <= 0L) return null
        val twelveMonths = monthlyMicros * 12
        if (yearlyMicros >= twelveMonths) return null
        return (((twelveMonths - yearlyMicros) * 100) / twelveMonths).toInt().takeIf { it > 0 }
    }

    /** The yearly price per month, in the plan's currency and the user's number format. */
    fun perMonth(yearlyMicros: Long, currencyCode: String, locale: Locale = Locale.getDefault()): String? {
        if (yearlyMicros <= 0L || currencyCode.isBlank()) return null
        val currency = runCatching { Currency.getInstance(currencyCode) }.getOrNull() ?: return null
        val format = NumberFormat.getCurrencyInstance(locale).apply { this.currency = currency }
        return format.format(BigDecimal(yearlyMicros).divide(BigDecimal(12_000_000), 2, RoundingMode.HALF_UP))
    }
}
