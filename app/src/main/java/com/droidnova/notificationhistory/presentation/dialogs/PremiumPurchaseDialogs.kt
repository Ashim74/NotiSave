package com.droidnova.notificationhistory.presentation.dialogs

import android.text.format.DateFormat
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.AllInclusive
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Celebration
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.ads.findActivity
import com.droidnova.notificationhistory.ads.rememberAdFreeUntil
import com.droidnova.notificationhistory.ads.rememberRewardedAdFree
import com.droidnova.notificationhistory.billing.LocalPremiumBillingManager
import com.droidnova.notificationhistory.billing.PlanMath
import com.droidnova.notificationhistory.billing.PlanPeriod
import com.droidnova.notificationhistory.billing.PremiumPlans
import com.droidnova.notificationhistory.presentation.components.IconBadge
import com.droidnova.notificationhistory.presentation.components.floating
import com.droidnova.notificationhistory.presentation.components.rememberSoftHaptic
import com.droidnova.notificationhistory.presentation.ui.theme.AccentColors
import java.util.Date
import kotlinx.coroutines.delay

/**
 * The Premium page, laid out like Clipboard History's: crown, title, the main reasons to buy with
 * "See all", the Yearly, Monthly and Lifetime plans as Play prices them, and a breathing button
 * pinned below with exactly what the picked plan charges.
 */
@Composable
fun PremiumPurchaseBottomSheet(onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val billingManager = LocalPremiumBillingManager.current
    val haptic = rememberSoftHaptic()
    val offered = billingManager?.plans?.collectAsState()?.value
    val plans = remember(offered) { offered?.let(::planOptions).orEmpty() }
    val isFetchingPrice = billingManager?.isFetchingProductDetails?.collectAsState()?.value ?: false
    val isPurchaseInProgress = billingManager?.isPurchaseInProgress?.collectAsState()?.value ?: false
    // Null keeps the default: the best plan Play offers.
    var picked by rememberSaveable { mutableStateOf<PlanPeriod?>(null) }
    val selected = plans.firstOrNull { it.period == picked } ?: plans.firstOrNull()
    // Play needs a moment to answer; only then is a missing price an error.
    var waited by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(PRICE_WAIT_MS)
        waited = true
    }
    val unavailable = plans.isEmpty() && !isFetchingPrice && waited

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val view = LocalView.current
        val light = colors.background.luminance() > 0.5f
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.let { window ->
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = light
                    isAppearanceLightNavigationBars = light
                }
            }
        }
        Surface(color = colors.background, contentColor = colors.onBackground, modifier = Modifier.fillMaxSize()) {
            BoxWithConstraints(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(0f to colors.primary.copy(alpha = 0.14f), 0.45f to Color.Transparent)
                    )
            ) {
                val compact = maxHeight < 880.dp || maxWidth < 380.dp
                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    // Above the scrolling part, so nothing slides under it.
                    IconButton(onClick = onDismiss, modifier = Modifier.padding(start = 4.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.paywall_back))
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Column(
                            modifier = Modifier
                                .widthIn(max = 560.dp)
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                // Room for the crown's glow.
                                .padding(top = 10.dp, bottom = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            HeroCrown(Modifier.size(if (compact) 60.dp else 76.dp))
                            Text(
                                text = stringResource(R.string.paywall_title, stringResource(R.string.app_name)),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Black,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .semantics { heading() }
                            )
                            Text(
                                text = stringResource(R.string.premium_sheet_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                            Spacer(Modifier.height(if (compact) 12.dp else 18.dp))
                            BenefitList(compact)
                            Text(
                                text = stringResource(R.string.paywall_choose_plan),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp, bottom = 8.dp)
                                    .semantics { heading() }
                            )
                            when {
                                plans.isNotEmpty() -> Column(
                                    modifier = Modifier.selectableGroup(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    plans.forEach { plan ->
                                        PlanCard(plan, selected = plan.period == selected?.period) {
                                            haptic()
                                            picked = plan.period
                                        }
                                    }
                                }
                                unavailable -> Text(
                                    text = stringResource(R.string.paywall_price_unavailable),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 16.dp)
                                )
                                else -> {
                                    val loading = stringResource(R.string.premium_sheet_button_loading)
                                    CircularProgressIndicator(
                                        modifier = Modifier
                                            .padding(vertical = 20.dp)
                                            .size(28.dp)
                                            .semantics { contentDescription = loading },
                                        strokeWidth = 3.dp
                                    )
                                }
                            }
                            TextButton(
                                onClick = {
                                    billingManager?.queryActivePurchases(onNothingFound = {
                                        Toast.makeText(context, R.string.paywall_msg_nothing_found, Toast.LENGTH_LONG).show()
                                    })
                                },
                                modifier = Modifier.padding(top = 4.dp)
                            ) { Text(stringResource(R.string.paywall_restore)) }
                            Row {
                                Icon(
                                    Icons.Outlined.Lock,
                                    contentDescription = null,
                                    tint = colors.onSurfaceVariant,
                                    modifier = Modifier
                                        .padding(top = 1.dp)
                                        .size(14.dp)
                                )
                                Spacer(Modifier.size(6.dp))
                                Text(
                                    text = stringResource(R.string.paywall_footer),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            RewardedAdFreeOption()
                        }
                    }
                    BuyBar(selected, isLoading = isFetchingPrice || isPurchaseInProgress, unavailable) {
                        val activity = context.findActivity()
                        when {
                            selected == null -> billingManager?.queryProductDetails()
                            activity == null ->
                                Toast.makeText(context, R.string.purchase_unavailable, Toast.LENGTH_LONG).show()
                            else -> billingManager?.launchPurchaseFlow(activity, selected.period)
                        }
                    }
                }
            }
        }
    }
}

/** The crown on the theme's gradient, with a soft glow. */
@Composable
private fun HeroCrown(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier.drawBehind {
            val reach = size.minDimension * 0.6f
            drawCircle(
                Brush.radialGradient(
                    listOf(colors.tertiary.copy(alpha = 0.45f), colors.tertiary.copy(alpha = 0.12f), Color.Transparent),
                    center = center,
                    radius = reach
                ),
                radius = reach
            )
        },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize(0.78f)
                .shadow(12.dp, CircleShape, ambientColor = colors.primary, spotColor = colors.primary)
                .background(Brush.linearGradient(listOf(colors.primary, colors.tertiary)), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.WorkspacePremium,
                contentDescription = null,
                tint = colors.onPrimary,
                modifier = Modifier.fillMaxSize(0.6f)
            )
        }
    }
}

/** One plan card, ready to show. */
private class PlanOption(
    val period: PlanPeriod,
    /** Play's price for one [period] (once, for Lifetime). */
    val price: String,
    /** Free trial days Play offers this user on the plan; null without one. */
    val trialDays: Int? = null,
    /** Yearly only: the price per month, and what it saves against twelve monthly payments. */
    val perMonth: String? = null,
    val savingPercent: Int? = null,
)

private fun planOptions(plans: PremiumPlans): List<PlanOption> = plans.all.map { plan ->
    val yearly = plan.period == PlanPeriod.Year
    PlanOption(
        period = plan.period,
        price = plan.price,
        trialDays = plan.trialDays,
        perMonth = if (yearly) PlanMath.perMonth(plan.priceMicros, plan.currencyCode) else null,
        savingPercent = plans.monthly?.takeIf { yearly }
            ?.let { PlanMath.yearlySavingPercent(plan.priceMicros, it.priceMicros) }
    )
}

@Composable
private fun PlanCard(plan: PlanOption, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val edge by animateColorAsState(if (selected) colors.primary else colors.outlineVariant, label = "planEdge")
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(shape)
            .background(if (selected) lerp(colors.surfaceContainer, colors.primary, 0.12f) else colors.surfaceContainer)
            .border(if (selected) 2.dp else 1.dp, edge, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(plan.period.title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (plan.period == PlanPeriod.Year) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.paywall_plan_popular),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.onPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(colors.primary)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = planDetail(plan),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp)
            )
            plan.savingPercent?.let {
                Text(
                    text = stringResource(R.string.paywall_plan_save, it),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    // Deep gold by day so it reads on a light card, bright at night.
                    color = if (colors.background.luminance() < 0.5f) Color(0xFFFFC94D) else Color(0xFFA86B00),
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            if (plan.trialDays != null) {
                // The real price struck through, then FREE; the line under the title says what follows.
                Text(
                    text = periodPrice(plan),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                    textDecoration = TextDecoration.LineThrough
                )
                Text(
                    text = stringResource(R.string.paywall_price_free),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Black,
                    color = colors.primary
                )
            } else {
                Text(
                    text = plan.price,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Black,
                    color = if (selected) colors.primary else colors.onSurface
                )
                Text(
                    text = when (plan.period) {
                        PlanPeriod.Year -> plan.perMonth?.let { stringResource(R.string.paywall_price_per_month, it) }
                            ?: stringResource(R.string.paywall_unit_year)
                        PlanPeriod.Month -> stringResource(R.string.paywall_unit_month)
                        PlanPeriod.Lifetime -> stringResource(R.string.paywall_unit_once)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant
                )
            }
        }
    }
}

@get:StringRes
private val PlanPeriod.title: Int
    get() = when (this) {
        PlanPeriod.Year -> R.string.paywall_plan_yearly
        PlanPeriod.Month -> R.string.paywall_plan_monthly
        PlanPeriod.Lifetime -> R.string.paywall_plan_lifetime
    }

@Composable
private fun planDetail(plan: PlanOption): String = when {
    plan.period == PlanPeriod.Lifetime -> stringResource(R.string.paywall_plan_lifetime_detail)
    plan.trialDays != null ->
        pluralStringResource(R.plurals.paywall_plan_trial_detail, plan.trialDays, plan.trialDays, periodPrice(plan))
    plan.period == PlanPeriod.Year -> stringResource(R.string.paywall_plan_yearly_detail)
    else -> stringResource(R.string.paywall_plan_monthly_detail)
}

@Composable
private fun periodPrice(plan: PlanOption): String = when (plan.period) {
    PlanPeriod.Year -> stringResource(R.string.paywall_price_per_year, plan.price)
    PlanPeriod.Month -> stringResource(R.string.paywall_price_per_month, plan.price)
    PlanPeriod.Lifetime -> plan.price
}

@Composable
private fun buyText(plan: PlanOption): String = when {
    plan.trialDays != null -> pluralStringResource(R.plurals.paywall_cta_trial, plan.trialDays, plan.trialDays)
    plan.period == PlanPeriod.Lifetime -> stringResource(R.string.paywall_cta_lifetime)
    else -> stringResource(R.string.paywall_cta_subscribe)
}

/** Exactly what is charged, and when: Play's subscription rules want it next to the button. */
@Composable
private fun chargeText(plan: PlanOption): String = when {
    plan.period == PlanPeriod.Lifetime -> stringResource(R.string.paywall_charge_lifetime)
    plan.trialDays != null ->
        pluralStringResource(R.plurals.paywall_charge_trial, plan.trialDays, plan.trialDays, periodPrice(plan))
    else -> stringResource(R.string.paywall_charge_subscription, periodPrice(plan))
}

/** The buy button, always on screen, with what it charges under it. */
@Composable
private fun BuyBar(plan: PlanOption?, isLoading: Boolean, unavailable: Boolean, onBuy: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val width = Modifier.widthIn(max = 560.dp).fillMaxWidth()
        when {
            plan != null -> BreathingButton(buyText(plan), !isLoading, width, onBuy)
            unavailable -> Button(onClick = onBuy, shape = RoundedCornerShape(50), modifier = width.height(58.dp)) {
                Text(
                    text = stringResource(R.string.paywall_retry),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            // Holds the space, so nothing jumps when the price arrives.
            else -> Spacer(Modifier.height(58.dp))
        }
        if (plan != null) {
            Text(
                text = chargeText(plan),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

/** The main action, breathing gently with a light sweeping across it. */
@Composable
private fun BreathingButton(text: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val haptic = rememberSoftHaptic()
    val transition = rememberInfiniteTransition(label = "premiumButton")
    val pulse by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.025f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse"
    )
    val sweep by transition.animateFloat(
        initialValue = -0.4f,
        targetValue = 1.4f,
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing)),
        label = "sweep"
    )
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .height(58.dp)
            .graphicsLayer {
                scaleX = pulse
                scaleY = pulse
            }
            .shadow(10.dp, shape, ambientColor = colors.primary, spotColor = colors.primary)
            .clip(shape)
            .clickable(enabled = enabled, role = Role.Button) {
                haptic()
                onClick()
            }
            .background(Brush.horizontalGradient(listOf(colors.primary, colors.tertiary)))
            .drawWithContent {
                drawContent()
                val x = size.width * sweep
                val half = 34.dp.toPx()
                drawRect(
                    Brush.linearGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.32f), Color.Transparent),
                        start = Offset(x - half, 0f),
                        end = Offset(x + half, size.height)
                    )
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (enabled) {
                Icon(Icons.Filled.WorkspacePremium, null, tint = colors.onPrimary, modifier = Modifier.size(22.dp))
            } else {
                CircularProgressIndicator(Modifier.size(20.dp), color = colors.onPrimary, strokeWidth = 2.dp)
            }
            Spacer(Modifier.width(8.dp))
            Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.onPrimary)
        }
    }
}

/**
 * The free alternative to buying: watch one rewarded ad for 24 hours without ads. While a
 * period is running it shows until when instead. Hidden when ads can't be requested.
 */
@Composable
private fun RewardedAdFreeOption() {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val earnedMessage = stringResource(R.string.ads_rewarded_earned)
    val rewarded = rememberRewardedAdFree(
        onEarned = { Toast.makeText(context, earnedMessage, Toast.LENGTH_LONG).show() }
    )
    val adFreeUntil = rememberAdFreeUntil()
    if (!rewarded.available && adFreeUntil == null) return

    AnimatedContent(targetState = adFreeUntil, label = "adFree") { until ->
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (until != null) {
                // Already ad-free: say until when, as a small teal pill
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(colors.primaryContainer.copy(alpha = 0.6f))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Timer, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = stringResource(
                            R.string.ads_ad_free_until,
                            DateFormat.getTimeFormat(context).format(Date(until))
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onPrimaryContainer
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.ads_rewarded_or),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = { context.findActivity()?.let(rewarded::show) },
                    enabled = rewarded.isReady,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    if (rewarded.isReady) {
                        Icon(Icons.Outlined.PlayCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(R.string.ads_rewarded_button), fontWeight = FontWeight.SemiBold)
                    } else {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(R.string.ads_rewarded_loading))
                    }
                }
            }
        }
    }
}

private const val PRICE_WAIT_MS = 2500L

/** The benefits with a [detail] line are the main reasons to buy; the rest wait behind "See all". */
private class Benefit(
    val icon: ImageVector,
    @StringRes val label: Int,
    val accent: Color,
    @StringRes val detail: Int? = null
)

/** What Premium unlocks, strongest first. */
private val premiumBenefits: List<Benefit> = listOf(
    Benefit(Icons.Outlined.DeleteForever, R.string.premium_sheet_benefit_deleted, AccentColors.Purple, R.string.paywall_deleted_desc),
    Benefit(Icons.Outlined.EditNote, R.string.premium_sheet_benefit_edited, AccentColors.Orange, R.string.paywall_edited_desc),
    Benefit(Icons.Outlined.PermMedia, R.string.premium_sheet_benefit_media, AccentColors.Blue, R.string.paywall_media_desc),
    Benefit(Icons.AutoMirrored.Outlined.Reply, R.string.premium_sheet_benefit_auto_reply, AccentColors.Green),
    Benefit(Icons.Outlined.Schedule, R.string.premium_sheet_benefit_schedule, AccentColors.Amber),
    Benefit(Icons.AutoMirrored.Outlined.StickyNote2, R.string.premium_sheet_benefit_notes, AccentColors.Orange),
    Benefit(Icons.Outlined.AllInclusive, R.string.premium_sheet_benefit_forever, AccentColors.Teal, R.string.paywall_forever_desc),
    Benefit(Icons.Outlined.Block, R.string.premium_sheet_benefit_no_ads, AccentColors.Rose, R.string.paywall_no_ads_desc),
    Benefit(Icons.Outlined.CloudUpload, R.string.premium_sheet_benefit_backup, AccentColors.Blue),
    Benefit(Icons.Outlined.Sell, R.string.premium_sheet_benefit_keywords, AccentColors.Amber),
    Benefit(Icons.Outlined.VisibilityOff, R.string.premium_sheet_benefit_hidden, AccentColors.Rose),
    Benefit(Icons.Outlined.Insights, R.string.premium_sheet_benefit_insights, AccentColors.Orange),
    Benefit(Icons.Outlined.Fingerprint, R.string.premium_sheet_benefit_fingerprint, AccentColors.Green),
    Benefit(Icons.Outlined.Palette, R.string.premium_sheet_benefit_themes, AccentColors.Purple),
)

@Composable
private fun BenefitList(compact: Boolean) {
    val haptic = rememberSoftHaptic()
    var all by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp)
    ) {
        premiumBenefits.filter { all || it.detail != null }.forEach { BenefitRow(it, compact) }
        TextButton(
            onClick = {
                haptic()
                all = !all
            },
            modifier = Modifier.align(Alignment.CenterHorizontally)
        ) {
            Text(
                if (all) stringResource(R.string.paywall_fewer_features)
                else stringResource(R.string.paywall_all_features, premiumBenefits.size)
            )
            Icon(
                if (all) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun BenefitRow(benefit: Benefit, compact: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconBadge(benefit.icon, accent = benefit.accent, size = if (compact) 34.dp else 38.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(benefit.label),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            if (benefit.detail != null) {
                Text(
                    text = stringResource(benefit.detail),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun PremiumWelcomeDialog(
    onDismiss: () -> Unit,
    onRestart: () -> Unit,
    onOpenInstagram: () -> Unit,
    onOpenWhatsapp: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            IconBadge(
                Icons.Outlined.Celebration,
                accent = AccentColors.Amber,
                size = 56.dp,
                modifier = Modifier.floating(distance = 3.dp)
            )
        },
        title = {
            Text(
                text = stringResource(R.string.premium_welcome_title),
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.premium_welcome_message),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = stringResource(R.string.premium_welcome_connect_label).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PremiumSocialButton(
                        iconRes = R.drawable.ic_instagram,
                        label = stringResource(R.string.set_instagram),
                        onClick = onOpenInstagram,
                        modifier = Modifier.weight(1f)
                    )
                    PremiumSocialButton(
                        iconRes = R.drawable.ic_whatsapp,
                        label = stringResource(R.string.set_whatsapp),
                        onClick = onOpenWhatsapp,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = onRestart) {
                Text(text = stringResource(R.string.premium_welcome_restart_button))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.premium_welcome_later_button))
            }
        }
    )
}

@Composable
private fun PremiumSocialButton(
    iconRes: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp)
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = Color.Unspecified
        )
        Spacer(modifier = Modifier.size(6.dp))
        Text(text = label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
