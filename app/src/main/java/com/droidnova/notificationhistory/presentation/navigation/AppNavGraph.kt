package com.droidnova.notificationhistory.presentation.navigation

import com.droidnova.notificationhistory.BuildConfig
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.indication
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.ripple
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.droidnova.notificationhistory.presentation.components.pressScale
import com.droidnova.notificationhistory.presentation.dialogs.PremiumUpsell
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.droidnova.notificationhistory.MainViewModel
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.ads.CollapsibleAdBanner
import com.droidnova.notificationhistory.ads.rememberShowAds
import com.droidnova.notificationhistory.presentation.screens.about.AboutScreen
import com.droidnova.notificationhistory.presentation.screens.alerts.KeywordAlertsScreen
import com.droidnova.notificationhistory.presentation.screens.alerts.KeywordMatchesScreen
import com.droidnova.notificationhistory.presentation.screens.alerts.KeywordRuleScreen
import com.droidnova.notificationhistory.presentation.components.NotificationDetailsDialog
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.droidnova.notificationhistory.presentation.components.PetalFall
import com.droidnova.notificationhistory.presentation.screens.deleted.DeletedMessagesScreen
import com.droidnova.notificationhistory.presentation.screens.media.SavedMediaScreen
import com.droidnova.notificationhistory.presentation.screens.auto_reply.AutoReplyScreen
import com.droidnova.notificationhistory.presentation.screens.notes.NoteEditorSheet
import com.droidnova.notificationhistory.presentation.screens.notes.NotesWallScreen
import com.droidnova.notificationhistory.presentation.screens.hidden.HiddenAppsScreen
import com.droidnova.notificationhistory.presentation.screens.debug.DeletionLogScreen
import com.droidnova.notificationhistory.presentation.screens.app_history.AppHistoryScreen
import com.droidnova.notificationhistory.presentation.screens.app_settings.AppSettingsScreen
import com.droidnova.notificationhistory.presentation.screens.conversations.ConversationDetailScreen
import com.droidnova.notificationhistory.presentation.screens.history.HistoryScreen
import com.droidnova.notificationhistory.presentation.screens.home.HomeScreen
import com.droidnova.notificationhistory.presentation.screens.home.HomeViewModel
import com.droidnova.notificationhistory.presentation.screens.insights.InsightsScreen
import com.droidnova.notificationhistory.presentation.screens.insights.InsightsViewModel
import com.droidnova.notificationhistory.presentation.screens.lock.AppLockSettingsScreen
import com.droidnova.notificationhistory.presentation.screens.onboarding.OnboardingScreen
import com.droidnova.notificationhistory.presentation.screens.select_app.SelectAppScreen
import com.droidnova.notificationhistory.presentation.screens.setting.SettingScreen
import com.droidnova.notificationhistory.presentation.screens.trash.TrashScreen
import com.droidnova.notificationhistory.presentation.screens.reliability.ReliabilitySetupScreen

private const val TRANSITION_MS = 300
// Material "fade through" for tab switches: the old tab fades out quickly, then the new one
// fades in while scaling up slightly, so the swap reads as one motion instead of a cross-dissolve.
private const val TAB_FADE_OUT_MS = 90
private const val TAB_FADE_IN_MS = 210
private const val TAB_SCALE_FROM = 0.96f

/**
 * Switches to a bottom-navigation tab: single instance, state saved/restored per tab, back
 * always returns to Home. [restoreState] = false forces fresh arguments (Insights → filtered History).
 */
fun NavController.navigateToTab(route: String, restoreState: Boolean = true) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        this.restoreState = restoreState
    }
}

private enum class TopLevelDestination(
    val route: String,
    @param:StringRes val labelRes: Int,
    val iconVector: ImageVector? = null,
    @param:DrawableRes val iconRes: Int? = null
) {
    Home(Screens.Home.route, R.string.nav_home, iconVector = Icons.Default.Home),
    History(Screens.History.ROUTE_PATTERN, R.string.history_title, iconRes = R.drawable.ic_nh_history),
    Insights(Screens.Insights.route, R.string.insights_title, iconRes = R.drawable.ic_nh_insights),
    Settings(Screens.AppSettings.route, R.string.settings_title, iconVector = Icons.Default.Settings);

    /** The route to navigate to; History's pattern must be navigated without its arg. */
    val navigateRoute: String
        get() = if (this == History) Screens.History.route else route
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.isTabSwitch(): Boolean =
    initialState.destination.route in Screens.TOP_LEVEL_ROUTES &&
        targetState.destination.route in Screens.TOP_LEVEL_ROUTES

private fun AnimatedContentTransitionScope<NavBackStackEntry>.enter(forward: Boolean): EnterTransition =
    if (isTabSwitch()) {
        val spec = tween<Float>(TAB_FADE_IN_MS, delayMillis = TAB_FADE_OUT_MS, easing = LinearOutSlowInEasing)
        fadeIn(spec) + scaleIn(spec, initialScale = TAB_SCALE_FROM)
    } else {
        slideInHorizontally(
            initialOffsetX = { if (forward) it else -it },
            animationSpec = tween(TRANSITION_MS)
        )
    }

private fun AnimatedContentTransitionScope<NavBackStackEntry>.exit(forward: Boolean): ExitTransition =
    if (isTabSwitch()) {
        fadeOut(tween(TAB_FADE_OUT_MS, easing = FastOutLinearInEasing))
    } else {
        slideOutHorizontally(
            targetOffsetX = { if (forward) -it else it },
            animationSpec = tween(TRANSITION_MS)
        )
    }

@Composable
fun AppNavGraph(launchAction: LaunchAction = LaunchAction.None) {
    val mainViewModel: MainViewModel = viewModel()
    // null: DataStore not read yet (splash is still covering the window).
    val onboardingComplete by mainViewModel.onboardingComplete.collectAsState()
    when (onboardingComplete) {
        null -> return
        false -> OnboardingScreen(
            mainViewModel = mainViewModel,
            onFinished = mainViewModel::completeOnboarding
        )
        // Completing onboarding flips the flag, which composes the main shell fresh with Home
        // as its start destination; no cross-graph navigation needed.
        true -> MainShell(mainViewModel, launchAction)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MainShell(mainViewModel: MainViewModel, launchAction: LaunchAction) {
    val navController = rememberNavController()
    val isPremium by mainViewModel.isPremium.collectAsState()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val isTopLevel = currentRoute in Screens.TOP_LEVEL_ROUTES
    // The keyboard covers the tab bar anyway, so it steps aside while typing.
    val showTabBar = isTopLevel && !WindowInsets.isImeVisible
    // The keyboard also covers the ad banner; screens using imePadding() (the chat reply bar)
    // must not pad for that part again. Reported by the ad itself, not measured in layout.
    var adBannerHeight by remember { mutableStateOf(0.dp) }

    // Shortcut / alert intents are honored once per process, after the graph exists.
    var launchHandled by rememberSaveable { mutableStateOf(false) }
    // The widget's "Unlock Premium" opens the Premium sheet over Home.
    var showLaunchPremium by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(launchAction) {
        if (launchHandled) return@LaunchedEffect
        launchHandled = true
        when (launchAction) {
            LaunchAction.OpenHistory -> navController.navigateToTab(Screens.History.route)
            LaunchAction.OpenInsights -> navController.navigateToTab(Screens.Insights.route)
            LaunchAction.OpenSearch -> {
                mainViewModel.requestHistorySearchFocus()
                navController.navigateToTab(Screens.History.route)
            }
            LaunchAction.OpenDeleted -> navController.navigate(Screens.DeletedMessages.route)
            LaunchAction.OpenPremium -> showLaunchPremium = true
            LaunchAction.Reconnect, LaunchAction.None -> Unit
        }
    }
    PremiumUpsell(mainViewModel, visible = showLaunchPremium, onDismiss = { showLaunchPremium = false })

    // The sticky note editor opens over whichever screen asked for it.
    val openNote by mainViewModel.openNote.collectAsState()
    var showNotePremium by rememberSaveable { mutableStateOf(false) }
    openNote?.let { note ->
        NoteEditorSheet(
            note = note,
            isPremium = isPremium,
            onSave = mainViewModel::saveNote,
            onDelete = { mainViewModel.deleteNote(note) },
            onPremium = { showNotePremium = true },
            onDismiss = mainViewModel::closeNote
        )
    }
    val noteLimitHit by mainViewModel.noteLimitHit.collectAsState()
    PremiumUpsell(
        mainViewModel,
        visible = showNotePremium || noteLimitHit,
        onDismiss = {
            showNotePremium = false
            mainViewModel.noteLimitShown()
        }
    )

    // The first note a user makes opens the wall once, so they see where notes live.
    val showFirstNote by mainViewModel.showFirstNote.collectAsState()
    LaunchedEffect(showFirstNote) {
        if (!showFirstNote) return@LaunchedEffect
        mainViewModel.firstNoteShown()
        if (navController.currentDestination?.route != Screens.NotesWall.route) {
            navController.navigate(Screens.NotesWall.route)
        }
    }

    // A tapped keyword alert: its message opens over History.
    val openedFromAlert by mainViewModel.openedFromAlert.collectAsState()
    LaunchedEffect(openedFromAlert?.id) {
        if (openedFromAlert != null) navController.navigateToTab(Screens.History.route)
    }
    openedFromAlert?.let { notification ->
        NotificationDetailsDialog(
            notification = notification,
            onDismiss = mainViewModel::closeOpenedFromAlert,
            mainViewModel = mainViewModel
        )
    }

    val showAds = rememberShowAds(isPremium)
    // A chat's wallpaper reaches the bottom edge, and the chat pads its own reply bar. Not with an ad
    // below it: the ad must stay above the system buttons.
    val chatToEdge = currentRoute == Screens.ConversationDetail.route && (!showAds || adBannerHeight == 0.dp)
    Column(
        // The NavigationBar pads itself for the gesture bar; without it the column must.
        modifier = if (showTabBar || chatToEdge) Modifier else Modifier.windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                // Screens below sit above the bar/banner, so they must not pad for the inset again.
                .then(if (chatToEdge) Modifier else Modifier.consumeWindowInsets(WindowInsets.navigationBars))
                .consumeWindowInsets(PaddingValues(bottom = adBannerHeight))
        ) {
            NavHost(
                navController = navController,
                startDestination = Screens.Home.route,
                enterTransition = { enter(forward = true) },
                exitTransition = { exit(forward = true) },
                popEnterTransition = { enter(forward = false) },
                popExitTransition = { exit(forward = false) }
            ) {
                composable(Screens.Home.route) {
                    val homeViewModel: HomeViewModel = viewModel()
                    HomeScreen(mainViewModel, homeViewModel, navController)
                }
                composable(
                    route = Screens.History.ROUTE_PATTERN,
                    arguments = listOf(
                        navArgument(Screens.History.PACKAGE_ARG) {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        }
                    )
                ) { entry ->
                    val homeViewModel: HomeViewModel = viewModel()
                    val today by homeViewModel.todaySummary.collectAsState()
                    LifecycleResumeEffect(Unit) {
                        homeViewModel.refresh()
                        onPauseOrDispose { }
                    }
                    Box {
                        HistoryScreen(
                            mainViewmodel = mainViewModel,
                            navController = navController,
                            initialPackageFilter = entry.arguments?.getString(Screens.History.PACKAGE_ARG)
                        )
                        PetalFall(savedToday = today.total)
                    }
                }
                composable(Screens.Insights.route) {
                    val insightsViewModel: InsightsViewModel = viewModel()
                    InsightsScreen(insightsViewModel, navController, mainViewModel)
                }
                composable(Screens.AppSettings.route) {
                    AppSettingsScreen(mainViewModel, navController)
                }

                composable(Screens.ManageNotifications.route) {
                    SelectAppScreen(mainViewModel, navController)
                }
                composable(Screens.Trash.route) {
                    TrashScreen(mainViewModel, navController)
                }
                composable(Screens.ReliabilitySetup.route) {
                    val homeViewModel: HomeViewModel = viewModel()
                    ReliabilitySetupScreen(mainViewModel, homeViewModel, navController)
                }
                composable(Screens.AboutScreen.route) {
                    AboutScreen(navController)
                }
                composable(Screens.AppLock.route) {
                    AppLockSettingsScreen(navController, mainViewModel)
                }
                composable(Screens.DeletedMessages.route) {
                    DeletedMessagesScreen(navController, mainViewModel)
                }
                composable(Screens.SavedMedia.route) {
                    SavedMediaScreen(navController, mainViewModel)
                }
                composable(Screens.KeywordAlerts.route) {
                    KeywordAlertsScreen(navController, mainViewModel)
                }
                composable(Screens.KeywordMatches.route) {
                    KeywordMatchesScreen(navController, mainViewModel)
                }
                composable(
                    route = Screens.KeywordRule.route,
                    arguments = listOf(navArgument(Screens.KeywordRule.ENTRY_ARG) { type = NavType.StringType })
                ) { entry ->
                    val keyword = entry.arguments?.getString(Screens.KeywordRule.ENTRY_ARG) ?: return@composable
                    KeywordRuleScreen(keyword, navController, mainViewModel)
                }
                composable(Screens.NotesWall.route) {
                    NotesWallScreen(navController, mainViewModel)
                }
                composable(Screens.AutoReply.route) {
                    AutoReplyScreen(navController, mainViewModel)
                }
                composable(Screens.HiddenApps.route) {
                    HiddenAppsScreen(navController, mainViewModel)
                }
                if (BuildConfig.DEBUG) {
                    composable(Screens.DeletionLog.route) { DeletionLogScreen(navController) }
                }
                composable(
                    route = Screens.AppsNotificationListScreen.route,
                    arguments = listOf(navArgument("packageName") { type = NavType.StringType })
                ) { entry ->
                    val packageName = entry.arguments?.getString("packageName") ?: return@composable
                    AppHistoryScreen(mainViewModel, packageName, navController)
                }
                composable(
                    route = Screens.ConversationDetail.route,
                    arguments = listOf(navArgument("conversationKey") { type = NavType.StringType })
                ) { entry ->
                    val conversationKey =
                        entry.arguments?.getString("conversationKey") ?: return@composable
                    ConversationDetailScreen(mainViewModel, conversationKey, navController)
                }
                composable(
                    route = Screens.SettingScreen.route,
                    arguments = listOf(navArgument("packageName") { type = NavType.StringType })
                ) { entry ->
                    SettingScreen(
                        navController = navController,
                        packageName = entry.arguments?.getString("packageName").orEmpty(),
                        mainViewModel = mainViewModel
                    )
                }
            }
        }
        // Hidden for premium users and during an ad-free period earned from a rewarded ad
        if (showAds) {
            CollapsibleAdBanner(onHeightChange = { adBannerHeight = it })
        }
        if (showTabBar) {
            AppNavigationBar(
                currentRoute = currentRoute,
                onNavigate = { route ->
                    // Settings always opens at the top, not where it was last left.
                    navController.navigateToTab(route, restoreState = route != Screens.AppSettings.route)
                }
            )
        }
    }
}

/**
 * Bottom bar: four tabs, each an icon with its full name always written below it, so nobody has
 * to guess what a tab is. The selected tab's icon sits in a soft tinted pill.
 */
@Composable
private fun AppNavigationBar(currentRoute: String?, onNavigate: (String) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .height(72.dp)
                .padding(horizontal = 8.dp)
                .selectableGroup(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TopLevelDestination.entries.forEach { destination ->
                NavTab(
                    destination = destination,
                    selected = currentRoute == destination.route,
                    onClick = { onNavigate(destination.navigateRoute) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun NavTab(
    destination: TopLevelDestination,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val label = stringResource(destination.labelRes)
    val interaction = remember { MutableInteractionSource() }
    val pill by animateColorAsState(
        if (selected) colors.primaryContainer.copy(alpha = 0.75f) else Color.Transparent,
        label = "navPill"
    )
    val iconTint by animateColorAsState(
        if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
        label = "navIcon"
    )
    val labelColor by animateColorAsState(
        if (selected) colors.primary else colors.onSurfaceVariant,
        label = "navLabel"
    )
    val pillWidth by animateDpAsState(
        targetValue = if (selected) 56.dp else 40.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "navPillWidth"
    )
    Column(
        modifier = modifier
            .fillMaxHeight()
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.Tab,
                interactionSource = interaction,
                indication = null
            )
            .pressScale(interaction, 0.92f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = pillWidth, height = 32.dp)
                .clip(RoundedCornerShape(50))
                .background(pill)
                .indication(interaction, ripple(bounded = true)),
            contentAlignment = Alignment.Center
        ) {
            val iconModifier = Modifier.size(22.dp)
            when {
                destination.iconVector != null ->
                    Icon(destination.iconVector, contentDescription = null, tint = iconTint, modifier = iconModifier)
                destination.iconRes != null ->
                    Icon(painterResource(destination.iconRes), contentDescription = null, tint = iconTint, modifier = iconModifier)
            }
        }
        Text(
            text = label,
            modifier = Modifier.padding(top = 4.dp, start = 2.dp, end = 2.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
