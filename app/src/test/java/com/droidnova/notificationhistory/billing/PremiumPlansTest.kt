package com.droidnova.notificationhistory.billing

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PremiumPlansTest {
    private val lifetime = OwnedPurchase(listOf(BillingProducts.LIFETIME), purchased = true)
    private val subscription = OwnedPurchase(listOf(BillingProducts.PRO_SUBSCRIPTION), purchased = true)

    private fun resolve(vararg owned: OwnedPurchase, oneTimeOk: Boolean = true, subscriptionsOk: Boolean = true) =
        PremiumResolver.resolve(oneTimeOk, subscriptionsOk, owned.toList())

    @Test
    fun oldLifetimeBuyersStayPremium() {
        assertEquals("one_time_remove_ads", BillingProducts.LIFETIME)
        assertEquals(true, resolve(lifetime))
    }

    @Test
    fun anActiveSubscriptionIsPremium() {
        assertEquals(true, resolve(subscription))
        assertEquals(true, resolve(subscription, oneTimeOk = false))
    }

    @Test
    fun aRefundOrAnEndedSubscriptionTakesItAway() = assertEquals(false, resolve())

    @Test
    fun aPendingPaymentOrAnotherProductDoesNotCount() {
        assertEquals(false, resolve(lifetime.copy(purchased = false)))
        assertEquals(false, resolve(OwnedPurchase(listOf("something_else"), purchased = true)))
    }

    @Test
    fun aFailedQueryChangesNothing() {
        assertNull(resolve(oneTimeOk = false))
        assertNull(resolve(subscriptionsOk = false))
    }

    @Test
    fun planMaths() {
        assertEquals(62, PlanMath.yearlySavingPercent(449_000_000, 99_000_000))
        assertNull(PlanMath.yearlySavingPercent(1_200_000_000, 99_000_000))
        assertEquals("$3.75", PlanMath.perMonth(45_000_000, "USD", Locale.US))
        assertEquals(3, BillingPeriods.days("P3D"))
        assertEquals(7, BillingPeriods.days("P1W"))
        assertNull(BillingPeriods.days("P1M"))
    }
}
