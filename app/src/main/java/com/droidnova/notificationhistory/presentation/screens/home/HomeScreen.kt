package com.droidnova.notificationhistory.presentation.screens.home

import android.app.Activity
import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.unit.dp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavController
import com.droidnova.notificationhistory.MainViewModel
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.billing.LocalPremiumBillingManager
import com.droidnova.notificationhistory.presentation.components.BellMascot
import com.droidnova.notificationhistory.presentation.components.MediaStorageDialog
import android.text.format.Formatter
import com.droidnova.notificationhistory.presentation.components.ScreenTopBar
import com.droidnova.notificationhistory.presentation.components.ButterflyPerches
import com.droidnova.notificationhistory.presentation.components.HeaderButton
import com.droidnova.notificationhistory.presentation.components.HomeButterfly
import com.droidnova.notificationhistory.presentation.components.PetalFall
import com.droidnova.notificationhistory.presentation.components.oemReliabilityStep
import com.droidnova.notificationhistory.presentation.components.shouldShowOemStep
import com.droidnova.notificationhistory.presentation.components.oemAutostartAllowed
import com.droidnova.notificationhistory.presentation.screens.reliability.reliabilitySetupPending
import com.droidnova.notificationhistory.presentation.components.rememberBatteryOptimizationState
import com.droidnova.notificationhistory.presentation.dialogs.PremiumPurchaseBottomSheet
import com.droidnova.notificationhistory.presentation.dialogs.PremiumWelcomeDialog
import com.droidnova.notificationhistory.presentation.navigation.Screens
import com.droidnova.notificationhistory.presentation.navigation.navigateToTab
import com.droidnova.notificationhistory.service.ListenerReconnector
import com.droidnova.notificationhistory.service.ListenerWatchdog
import com.droidnova.notificationhistory.utils.Analytics
import com.droidnova.notificationhistory.utils.about_utils.IntentUtil
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

/** How long saving must stay stopped on Home before the Auto-reconnect offer shows. */
private const val AUTO_RECONNECT_OFFER_DELAY_MS = 8_000L


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewmodel: MainViewModel,
    homeViewModel: HomeViewModel,
    navController: NavController
) {
    val state by viewmodel.settingState.collectAsState()
    val context = LocalContext.current
    val activity = context as? Activity
    val billingManager = LocalPremiumBillingManager.current
    val isPremium by viewmodel.isPremium.collectAsState()
    val showPremiumWelcome by viewmodel.showPremiumWelcome.collectAsState()
    val deletedMessages by viewmodel.deletedMessages.collectAsState()
    val savedMedia by viewmodel.savedMedia.collectAsState()
    val keywordAlerts by viewmodel.keywordAlerts.collectAsState()
    val hasPermission by viewmodel.hasNotificationAccess.collectAsState()
    val listenerConnected by viewmodel.listenerConnected.collectAsState()
    val todaySummary by homeViewModel.todaySummary.collectAsState()
    val productDetails = billingManager?.productDetails?.collectAsState()?.value
    val isFetchingPrice = billingManager?.isFetchingProductDetails?.collectAsState()?.value ?: false
    val isPurchaseInProgress = billingManager?.isPurchaseInProgress?.collectAsState()?.value ?: false
    val priceLabel = productDetails?.oneTimePurchaseOfferDetailsList
        ?.firstOrNull()
        ?.formattedPrice
    var showPurchaseSheet by remember { mutableStateOf(false) }
    val batteryOptimization = rememberBatteryOptimizationState()
    val oemStep = remember { oemReliabilityStep(context) }
    val oemGuidanceConfirmed by homeViewModel.oemGuidanceDismissed.collectAsState()
    // Read from the phone where it can be (Xiaomi), as the setup screen does: there it shows
    // as done with no button to confirm, so the confirmation alone would keep the card up.
    var oemAllowed by remember { mutableStateOf(oemAutostartAllowed(context)) }
    val oemGuidanceDismissed = oemAllowed ?: oemGuidanceConfirmed
    val reliabilitySetupShown by homeViewModel.reliabilitySetupShown.collectAsState()
    var autoOpenedSetup by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        viewmodel.getAllInstalledApps(context)
        Analytics.log(context, Analytics.HOME_OPEN)
    }
    LaunchedEffect(billingManager) {
        billingManager?.errors?.collect { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    }
    LaunchedEffect(isPremium) { if (isPremium) showPurchaseSheet = false }
    // Keep capture running is the one place that asks for permissions. Without notification
    // access nothing is saved, so it opens once per app start until access is granted; after
    // that, once ever if something else (battery, autostart) is still missing.
    val setupPending = reliabilitySetupPending(
        batteryIgnored = batteryOptimization.isIgnored,
        hasOemStep = oemStep != null,
        oemConfirmed = oemGuidanceDismissed
    )
    val captureReady = hasPermission && state.userToggleTracking && state.selectedAppsCount > 0
    LaunchedEffect(reliabilitySetupShown, captureReady, setupPending, hasPermission) {
        if (!autoOpenedSetup && !hasPermission) {
            autoOpenedSetup = true
            navController.navigate(Screens.ReliabilitySetup.route)
        } else if (!reliabilitySetupShown && !autoOpenedSetup && captureReady && setupPending) {
            autoOpenedSetup = true
            homeViewModel.markReliabilitySetupShown()
            navController.navigate(Screens.ReliabilitySetup.route)
        }
    }
    LaunchedEffect(viewmodel.events) {
        viewmodel.events.collect { event ->
            when (event) {
                HomeUiEvent.NavigateToSelectApps ->
                    navController.navigate(Screens.ManageNotifications.route)
                HomeUiEvent.ShowPermissionRequiredMessage ->
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.notification_permission_required_message)
                    )
                HomeUiEvent.ShowManageSelectedAppsMessage ->
                    Toast.makeText(
                        context,
                        context.getString(R.string.manage_selected_apps_message),
                        Toast.LENGTH_LONG
                    ).show()
            }
        }
    }

    // Auto-reconnect is opt-in. When saving has stopped and it is still off, Home's setup card
    // shows; Keep capture running is where it is turned on.
    var autoReconnectOn by remember { mutableStateOf(ListenerWatchdog.isEnabled(context)) }
    val captureStopped = hasPermission && state.userToggleTracking && !listenerConnected
    var captureStoppedConfirmed by remember { mutableStateOf(false) }
    LaunchedEffect(captureStopped) {
        captureStoppedConfirmed = false
        if (captureStopped) {
            // Opening the app reconnects on its own most of the time; only offer the switch
            // if saving is still stopped after that has had its chance.
            delay(AUTO_RECONNECT_OFFER_DELAY_MS)
            captureStoppedConfirmed = true
        }
    }
    val offerAutoReconnect = captureStoppedConfirmed && !autoReconnectOn

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewmodel.onResume()
                viewmodel.checkSavedMediaStorage()
                homeViewModel.refresh()
                // The switch can change in Settings or the setup screen while Home is away.
                autoReconnectOn = ListenerWatchdog.isEnabled(context)
                oemAllowed = oemAutostartAllowed(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun openPurchaseSheet() {
        if (isPremium) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar(context.getString(R.string.settings_premium_active))
            }
        } else if (billingManager != null) {
            viewmodel.onRemoveAdsClicked()
            showPurchaseSheet = true
            billingManager.queryProductDetails()
        } else {
            coroutineScope.launch {
                snackbarHostState.showSnackbar(context.getString(R.string.billing_unavailable))
            }
        }
    }

    val perches = remember { ButterflyPerches() }
    Box(Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                HomeTopBar(
                    isPremium = isPremium,
                    onAbout = { navController.navigate(Screens.AboutScreen.route) },
                    onRemoveAds = ::openPurchaseSheet
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { padding ->
            HomeDashboard(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                state = state,
                hasPermission = hasPermission,
                listenerConnected = listenerConnected,
                todaySummary = todaySummary,
                showBatteryWarning = !batteryOptimization.isIgnored,
                oemStepText = oemStep?.textRes?.takeIf {
                    shouldShowOemStep(
                        hasStep = true,
                        dismissed = oemGuidanceDismissed,
                        captureExpected = state.userToggleTracking && hasPermission,
                        listenerConnected = listenerConnected
                    )
                },
                deletedCount = deletedMessages?.size ?: 0,
                isPremium = isPremium,
                onDeletedMessages = { navController.navigate(Screens.DeletedMessages.route) },
                onTrackingChanged = { enabled ->
                    when {
                        !enabled -> viewmodel.setToggleTracking(false)
                        !hasPermission -> navController.navigate(Screens.ReliabilitySetup.route)
                        else -> viewmodel.onEnableClick()
                    }
                },
                onPermissionAction = { navController.navigate(Screens.ReliabilitySetup.route) },
                onReconnect = {
                    val action = ListenerReconnector.ensureConnected(context, userInitiated = true)
                    ListenerWatchdog.followUp(context, action)
                },
                onSeeAllHistory = { navController.navigateToTab(Screens.History.route) },
                onManageApps = { navController.navigate(Screens.ManageNotifications.route) },
                onInsights = { navController.navigateToTab(Screens.Insights.route) },
                onOpenSetup = { navController.navigate(Screens.ReliabilitySetup.route) },
                showAutoReconnectOffer = offerAutoReconnect,
                savedMediaCount = savedMedia?.size ?: 0,
                // Free accounts get the Premium sheet straight away; the gallery would be empty.
                onSavedMedia = {
                    if (isPremium) navController.navigate(Screens.SavedMedia.route) else openPurchaseSheet()
                },
                keywordCount = keywordAlerts.size,
                onKeywordAlerts = { navController.navigate(Screens.KeywordAlerts.route) },
                perches = perches
            )
        }
        HomeButterfly(perches)
        PetalFall(savedToday = todaySummary.total)
    }

    val savedMediaWarning by viewmodel.savedMediaWarning.collectAsState()
    savedMediaWarning?.let { usedBytes ->
        MediaStorageDialog(
            usedBytes = usedBytes,
            onDelete = {
                viewmodel.deleteSavedMedia { freed ->
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar(
                            context.getString(
                                R.string.media_storage_deleted,
                                Formatter.formatShortFileSize(context, freed)
                            )
                        )
                    }
                }
            },
            onKeepSaving = viewmodel::keepSavingMedia
        )
    }

    if (showPurchaseSheet && !isPremium) {
        PremiumPurchaseBottomSheet(
            priceLabel = priceLabel,
            isLoading = isFetchingPrice || isPurchaseInProgress,
            onPurchaseClick = {
                if (activity != null) {
                    billingManager?.launchPurchaseFlow(activity)
                } else {
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar(context.getString(R.string.purchase_unavailable))
                    }
                }
            },
            onDismiss = { showPurchaseSheet = false }
        )
    }

    if (showPremiumWelcome) {
        PremiumWelcomeDialog(
            onDismiss = viewmodel::dismissPremiumWelcome,
            onRestart = {
                viewmodel.dismissPremiumWelcome()
                IntentUtil.restartApp(context)
            },
            onOpenInstagram = { IntentUtil.openInstagram(context) },
            onOpenWhatsapp = { IntentUtil.openWhatsApp(context) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeTopBar(
    isPremium: Boolean,
    onAbout: () -> Unit,
    onRemoveAds: () -> Unit
) {
    val context = LocalContext.current
    var showMenu by remember { mutableStateOf(false) }
    ScreenTopBar(
        // Home greets by time of day instead of showing the app name.
        title = stringResource(greetingFor(remember { java.time.LocalTime.now().hour })),
        leading = { BellMascot(size = 44.dp, waving = true, decorated = false) },
        actions = {
            // Premium is one tap away, like the star in Secret Calculator's vault header
            if (!isPremium) {
                HeaderButton(
                    icon = Icons.Outlined.WorkspacePremium,
                    contentDescription = stringResource(R.string.premium_menu_remove_ads),
                    onClick = onRemoveAds
                )
            }
            Box {
                HeaderButton(
                    icon = Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.content_description_menu),
                    onClick = { showMenu = true },
                    modifier = Modifier.padding(end = 8.dp)
                )
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    if (!isPremium) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.premium_menu_remove_ads)) },
                            leadingIcon = { Icon(Icons.Outlined.WorkspacePremium, contentDescription = null) },
                            onClick = {
                                showMenu = false
                                onRemoveAds()
                            }
                        )
                    }
                    // Opens an email to support@hyronova.com with the device details filled in.
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_report_problem)) },
                        leadingIcon = { Icon(Icons.Outlined.BugReport, contentDescription = null) },
                        onClick = {
                            showMenu = false
                            IntentUtil.sendSupportMail(context, isBug = true)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.about_title)) },
                        leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
                        onClick = {
                            showMenu = false
                            onAbout()
                        }
                    )
                }
            }
        }
    )
}

