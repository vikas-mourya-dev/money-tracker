package com.vbm.money.tracker.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.vbm.money.tracker.R
import com.vbm.money.tracker.core.designsystem.icon.DrawInScribbleIcon
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcon
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcons
import com.vbm.money.tracker.core.designsystem.theme.Motion
import com.vbm.money.tracker.core.designsystem.theme.MoneyTheme
import com.vbm.money.tracker.core.designsystem.theme.Spacing
import com.vbm.money.tracker.feature.auth.AuthRoute
import com.vbm.money.tracker.feature.auth.GuestDataRoute
import com.vbm.money.tracker.feature.auth.authScreens
import com.vbm.money.tracker.feature.categories.CategoriesRoute
import com.vbm.money.tracker.feature.categories.categoriesScreen
import com.vbm.money.tracker.feature.dashboard.dashboardScreen
import com.vbm.money.tracker.feature.home.HomeRoute
import com.vbm.money.tracker.feature.home.homeScreen
import com.vbm.money.tracker.feature.more.moreScreen
import com.vbm.money.tracker.feature.planning.BudgetsRoute
import com.vbm.money.tracker.feature.planning.RecurringRoute
import com.vbm.money.tracker.feature.planning.planningScreens
import com.vbm.money.tracker.feature.settings.SettingsRoute
import com.vbm.money.tracker.feature.settings.settingsScreen
import com.vbm.money.tracker.feature.support.ContactRoute
import com.vbm.money.tracker.feature.support.SupportRoute
import com.vbm.money.tracker.feature.support.supportScreens
import com.vbm.money.tracker.feature.onboarding.OnboardingRoute
import com.vbm.money.tracker.feature.onboarding.onboardingScreen
import com.vbm.money.tracker.feature.reports.ReportsRoute
import com.vbm.money.tracker.feature.reports.reportsScreen
import com.vbm.money.tracker.feature.sources.SourcesRoute
import com.vbm.money.tracker.feature.sources.sourcesScreen
import com.vbm.money.tracker.feature.transactions.AddTransactionContent
import com.vbm.money.tracker.feature.debts.DebtsRoute
import com.vbm.money.tracker.feature.debts.debtsScreen
import androidx.compose.runtime.LaunchedEffect
import com.vbm.money.tracker.core.model.TransactionType
import java.util.UUID


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoneyTrackerApp(
    startWithOnboarding: Boolean,
    startWithGuestDataChoice: Boolean,
    googleWebClientId: String,
    navController: NavHostController = rememberNavController(),
    /** + Expense or + Income from a notification: open the add form on that type. */
    quickAdd: TransactionType? = null,
    onQuickAddHandled: () -> Unit = {},
) {
    var sheetOpen by rememberSaveable { mutableStateOf(false) }
    var sheetTransaction by rememberSaveable { mutableStateOf<String?>(null) }
    var sheetCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var sheetType by rememberSaveable { mutableStateOf<TransactionType?>(null) }
    // A new number each time the sheet opens, so it starts empty instead of showing the last entry.
    var sheetSession by rememberSaveable { mutableStateOf(0) }
    val haptics = LocalHapticFeedback.current
    fun openSheet(transactionId: UUID? = null, categoryId: UUID? = null, type: TransactionType? = null) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        sheetTransaction = transactionId?.toString()
        sheetCategory = categoryId?.toString()
        sheetType = type
        sheetSession++
        sheetOpen = true
    }

    LaunchedEffect(quickAdd) {
        if (quickAdd != null) {
            openSheet(type = quickAdd)
            onQuickAddHandled()
        }
    }

    val reduced = MoneyTheme.reducedMotion
    val fade = if (reduced) 0 else Motion.SHORT_MS
    val backStack by navController.currentBackStackEntryAsState()
    val showBar = backStack?.destination.isTopLevel()

    Scaffold(
        bottomBar = {
            AnimatedVisibility(showBar, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
                BottomBar(navController, backStack?.destination, onAddClick = { openSheet() })
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = when {
                startWithGuestDataChoice -> GuestDataRoute
                startWithOnboarding -> OnboardingRoute
                else -> HomeRoute
            },
            modifier = Modifier.padding(padding),
            enterTransition = { fadeIn(tween(fade)) + scaleIn(tween(fade), initialScale = 0.98f) },
            exitTransition = { fadeOut(tween(fade)) },
        ) {
            onboardingScreen(
                onFinished = { navController.startOver(HomeRoute) },
                onSignIn = { navController.navigate(AuthRoute()) },
            )
            authScreens(
                googleWebClientId = googleWebClientId,
                onBack = navController::popBackStack,
                onSignedIn = { outcome ->
                    navController.startOver(if (outcome.guestDataWaiting) GuestDataRoute else HomeRoute)
                },
                onGuestDataDone = { navController.startOver(HomeRoute) },
            )
            homeScreen(
                onAdd = { openSheet(categoryId = it) },
                onEdit = { openSheet(transactionId = it) },
                onSignIn = { navController.navigate(AuthRoute()) },
                onOpenDebt = { navController.navigate(DebtsRoute(openId = it.toString())) },
            )
            dashboardScreen(
                onAdd = { openSheet() },
                onOpenReports = { navController.navigateToTab(ReportsRoute) },
                onOpenBudgets = { navController.navigate(BudgetsRoute) },
                onOpenRecurring = { navController.navigate(RecurringRoute) },
                onOpenDebts = { navController.navigate(DebtsRoute()) },
            )
            debtsScreen(
                onBack = navController::popBackStack,
                onAddSource = { navController.navigate(SourcesRoute(addNew = true)) },
            )
            reportsScreen()
            moreScreen(
                onOpenSources = { navController.navigate(SourcesRoute()) },
                onOpenCategories = { navController.navigate(CategoriesRoute) },
                onSignIn = { signUp -> navController.navigate(AuthRoute(signUp)) },
                onSignedOut = { navController.startOver(OnboardingRoute) },
                onOpenSettings = { navController.navigate(SettingsRoute) },
                onOpenSupport = { navController.navigate(SupportRoute) },
                onOpenBudgets = { navController.navigate(BudgetsRoute) },
                onOpenRecurring = { navController.navigate(RecurringRoute) },
                onOpenDebts = { navController.navigate(DebtsRoute()) },
            )
            planningScreens(
                onBack = navController::popBackStack,
                onSignIn = { navController.navigate(AuthRoute()) },
            )
            settingsScreen(
                onBack = navController::popBackStack,
                onStartOver = { navController.startOver(OnboardingRoute) },
            )
            supportScreens(
                onBack = navController::popBackStack,
                onContact = { kind -> navController.navigate(ContactRoute(kind)) },
                onSignIn = { navController.navigate(AuthRoute()) },
            )
            sourcesScreen(onBack = navController::popBackStack)
            categoriesScreen(onBack = navController::popBackStack)
        }
    }

    if (sheetOpen) {
        ModalBottomSheet(
            onDismissRequest = { sheetOpen = false },
            // Open all the way: half-way hid the keypad and Save on small screens.
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            AddTransactionContent(
                transactionId = sheetTransaction?.let(UUID::fromString),
                presetCategoryId = sheetCategory?.let(UUID::fromString),
                presetType = sheetType,
                session = sheetSession,
                onDone = { sheetOpen = false },
                onAddSource = {
                    sheetOpen = false
                    navController.navigate(SourcesRoute(addNew = true))
                },
            )
        }
    }
}

private fun NavDestination?.isTopLevel(): Boolean =
    this != null && TopLevelDestination.entries.any { tab -> hierarchy.any { it.hasRoute(tab.route::class) } }

@Composable
private fun BottomBar(navController: NavHostController, current: NavDestination?, onAddClick: () -> Unit) {
    NavigationBar {
        TopLevelDestination.entries.forEachIndexed { index, tab ->
            if (index == 2) AddButton(onAddClick)
            val selected = current?.hierarchy?.any { it.hasRoute(tab.route::class) } == true
            NavigationBarItem(
                selected = selected,
                onClick = {
                    navController.navigateToTab(tab.route)
                },
                icon = { DrawInScribbleIcon(tab.glyph, contentDescription = null, trigger = selected) },
                label = { Text(stringResource(tab.label)) },
            )
        }
    }
}

@Composable
private fun RowScope.AddButton(onClick: () -> Unit) {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        FloatingActionButton(
            onClick = onClick,
            modifier = Modifier.padding(top = Spacing.xs).size(56.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 2.dp),
        ) {
            ScribbleIcon(ScribbleIcons.Add, contentDescription = stringResource(R.string.nav_add), size = 28.dp, strokeWidth = 2.4.dp)
        }
    }
}

private fun NavHostController.navigateToTab(route: Any) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

/** Clears the back stack and opens [route], for moments like signing in or out. */
private fun NavHostController.startOver(route: Any) = navigate(route) {
    popUpTo(graph.id) { inclusive = true }
    launchSingleTop = true
}
