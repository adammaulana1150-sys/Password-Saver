package com.personal.passwordsaver.ui.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.personal.passwordsaver.ui.screens.AddEditEntryScreen
import com.personal.passwordsaver.ui.screens.EntryDetailScreen
import com.personal.passwordsaver.ui.screens.LockScreen
import com.personal.passwordsaver.ui.screens.SettingsScreen
import com.personal.passwordsaver.ui.screens.VaultScreen
import com.personal.passwordsaver.ui.viewmodel.AddEditViewModel
import com.personal.passwordsaver.ui.viewmodel.AppViewModelFactory
import com.personal.passwordsaver.ui.viewmodel.EntryDetailViewModel
import com.personal.passwordsaver.ui.viewmodel.LockState
import com.personal.passwordsaver.ui.viewmodel.PinViewModel
import com.personal.passwordsaver.ui.viewmodel.VaultViewModel

@Composable
fun AppNavigation(pinViewModel: PinViewModel) {
    val lockState by pinViewModel.lockState.collectAsState()

    if (lockState is LockState.Locked) {
        LockScreen(pinViewModel = pinViewModel)
    } else {
        AuthenticatedNavigation(pinViewModel = pinViewModel)
    }
}

@Composable
fun AuthenticatedNavigation(pinViewModel: PinViewModel) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val context = LocalContext.current
    val hasPin = pinViewModel.hasPin()
    val hasRecoveryCode = pinViewModel.hasRecoveryCode()

    val isBottomBarVisible = currentRoute in Screen.bottomNavItems.map { it.route }

    Scaffold(
        bottomBar = {
            if (isBottomBarVisible) {
                NavigationBar {
                    Screen.bottomNavItems.forEach { screen ->
                        NavigationBarItem(
                            selected = currentRoute == screen.route,
                            onClick = {
                                navController.navigate(screen.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                screen.icon?.let { iconVector ->
                                    Icon(iconVector, contentDescription = screen.title)
                                }
                            },
                            label = {
                                screen.title?.let { Text(it) }
                            }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Vault.route,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            composable(Screen.Vault.route) {
                val vaultViewModel: VaultViewModel = viewModel(
                    factory = AppViewModelFactory.getInstance(context)
                )
                VaultScreen(
                    viewModel = vaultViewModel,
                    hasPin = hasPin,
                    hasRecoveryCode = hasRecoveryCode,
                    onNavigateToSettings = {
                        navController.navigate(Screen.Settings.route)
                    },
                    onNavigateToDetail = { entryId ->
                        navController.navigate(Screen.EntryDetail.createRoute(entryId.toString()))
                    },
                    onNavigateToAddEdit = { entryId ->
                        navController.navigate(Screen.AddEditEntry.createRoute(entryId?.toString()))
                    }
                )
            }
            composable(Screen.Settings.route) {
                SettingsScreen(
                    pinViewModel = pinViewModel,
                    onNavigateToLock = {
                        pinViewModel.lockApp()
                    }
                )
            }
            composable(
                route = Screen.EntryDetail.route,
                arguments = listOf(navArgument("entryId") { type = NavType.StringType })
            ) { backStackEntry ->
                val entryIdString = backStackEntry.arguments?.getString("entryId") ?: "0"
                val entryId = entryIdString.toLongOrNull() ?: 0L
                val detailViewModel: EntryDetailViewModel = viewModel(
                    factory = AppViewModelFactory.getInstance(context, entryId)
                )
                EntryDetailScreen(
                    viewModel = detailViewModel,
                    onNavigateToEdit = { id ->
                        navController.navigate(Screen.AddEditEntry.createRoute(id.toString()))
                    },
                    onBack = {
                        navController.popBackStack()
                    }
                )
            }
            composable(
                route = Screen.AddEditEntry.route,
                arguments = listOf(navArgument("entryId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                })
            ) { backStackEntry ->
                val entryIdString = backStackEntry.arguments?.getString("entryId")
                val entryId = entryIdString?.toLongOrNull()
                val addEditViewModel: AddEditViewModel = viewModel(
                    factory = AppViewModelFactory.getInstance(context, entryId)
                )
                AddEditEntryScreen(
                    viewModel = addEditViewModel,
                    isEditMode = entryId != null,
                    onBack = {
                        navController.popBackStack()
                    }
                )
            }
            composable(Screen.Lock.route) {
                pinViewModel.lockApp()
            }
        }
    }
}
