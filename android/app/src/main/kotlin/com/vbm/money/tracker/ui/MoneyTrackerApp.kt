package com.vbm.money.tracker.ui

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.vbm.money.tracker.R
import com.vbm.money.tracker.core.designsystem.component.EmptyState
import com.vbm.money.tracker.core.designsystem.icon.DrawInScribbleIcon
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcon
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcons
import com.vbm.money.tracker.core.designsystem.theme.Motion
import com.vbm.money.tracker.core.designsystem.theme.MoneyTheme
import com.vbm.money.tracker.core.designsystem.theme.Spacing
import com.vbm.money.tracker.feature.dashboard.dashboardScreen
import com.vbm.money.tracker.feature.home.HomeRoute
import com.vbm.money.tracker.feature.home.homeScreen
import com.vbm.money.tracker.feature.more.moreScreen
import com.vbm.money.tracker.feature.reports.reportsScreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoneyTrackerApp(navController: NavHostController = rememberNavController()) {
    var showAddSheet by rememberSaveable { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val openAdd = {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        showAddSheet = true
    }
    val reduced = MoneyTheme.reducedMotion
    val fade = if (reduced) 0 else Motion.SHORT_MS

    Scaffold(
        bottomBar = { BottomBar(navController, onAddClick = openAdd) },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = HomeRoute,
            modifier = Modifier.padding(padding),
            enterTransition = { fadeIn(tween(fade)) + scaleIn(tween(fade), initialScale = 0.98f) },
            exitTransition = { fadeOut(tween(fade)) },
        ) {
            homeScreen(onAddClick = { openAdd() })
            dashboardScreen()
            reportsScreen()
            moreScreen()
        }
    }

    if (showAddSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAddSheet = false },
            sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden),
        ) {
            AddTransactionPlaceholder()
        }
    }
}

@Composable
private fun BottomBar(navController: NavHostController, onAddClick: () -> Unit) {
    val backStack by navController.currentBackStackEntryAsState()
    val current = backStack?.destination
    val tabs = TopLevelDestination.entries

    NavigationBar {
        tabs.forEachIndexed { index, tab ->
            if (index == 2) AddButton(onAddClick)
            val selected = current?.hierarchy?.any { it.hasRoute(tab.route::class) } == true
            NavigationBarItem(
                selected = selected,
                onClick = {
                    navController.navigate(tab.route) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                icon = { DrawInScribbleIcon(tab.glyph, contentDescription = null, trigger = selected) },
                label = { Text(stringResource(tab.label)) },
            )
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.AddButton(onClick: () -> Unit) {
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

/** M0 stand-in for the add sheet: the type tabs are real, the form arrives in M1. */
@Composable
private fun AddTransactionPlaceholder() {
    var type by rememberSaveable { mutableIntStateOf(0) }
    val types = listOf(R.string.add_expense, R.string.add_income, R.string.add_transfer)
    Column(
        Modifier.fillMaxWidth().padding(bottom = Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Text(
            stringResource(R.string.add_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = Spacing.lg),
        )
        SecondaryTabRow(selectedTabIndex = type) {
            types.forEachIndexed { i, label ->
                Tab(selected = type == i, onClick = { type = i }, text = { Text(stringResource(label)) })
            }
        }
        EmptyState(
            glyph = listOf(ScribbleIcons.Shopping, ScribbleIcons.Cash, ScribbleIcons.Bank)[type],
            title = stringResource(types[type]),
            message = stringResource(R.string.add_coming_soon),
        )
    }
}
