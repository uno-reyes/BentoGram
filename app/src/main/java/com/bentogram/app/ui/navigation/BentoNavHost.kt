package com.bentogram.app.ui.navigation

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.bentogram.app.domain.audio.BentoSound
import com.bentogram.app.ui.MainViewModel
import com.bentogram.app.ui.components.BentoLogoIcon
import com.bentogram.app.ui.screens.eatnow.EatNowScreen
import com.bentogram.app.ui.screens.log.ScanLogHubScreen
import com.bentogram.app.ui.screens.onboarding.OnboardingScreen
import com.bentogram.app.ui.screens.settings.SettingsScreen
import com.bentogram.app.ui.screens.supps.SupplementsScreen
import com.bentogram.app.ui.screens.today.TodayScreen
import com.bentogram.app.ui.screens.trends.GhostCameraScreen
import com.bentogram.app.ui.screens.trends.TrendsScreen
import com.bentogram.app.ui.theme.LocalBentoColors
import com.bentogram.app.ui.theme.LocalReduceMotion

enum class BentoTab(val route: String, val label: String, val icon: ImageVector) {
    TODAY("today", "Today", Icons.Rounded.Home),
    LOG("log", "Scale", Icons.Rounded.QrCodeScanner),
    EAT_NOW("eat_now", "Eat Now", Icons.Rounded.RestaurantMenu),
    SUPPS("supps", "Supps", Icons.Rounded.Medication),
    TRENDS("trends", "Trends", Icons.AutoMirrored.Rounded.ShowChart)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BentoNavHost(viewModel: MainViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: BentoTab.TODAY.route
    val todayState by viewModel.todayUiState.collectAsState()
    val profile by viewModel.profileFlow.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val reduceMotion = LocalReduceMotion.current
    val bento = LocalBentoColors.current

    // Show First-Time Onboarding automatically until user completes setup (or loads demo)
    if (!profile.hasCompletedOnboarding && profile.startDateEpochDay != 0L) {
        OnboardingScreen(
            viewModel = viewModel,
            onFinished = { /* Reactive profileFlow flips hasCompletedOnboarding = true */ }
        )
        return
    }

    LaunchedEffect(todayState.statusBanner) {
        val msg = todayState.statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
            viewModel.clearStatusBanner()
        }
    }

    val isMainTab = BentoTab.entries.any { it.route == currentRoute }

    fun navigateToTab(tab: BentoTab) {
        viewModel.soundEngine.play(BentoSound.SOFT_TAP)
        if (tab == BentoTab.TODAY) {
            val popped = navController.popBackStack(BentoTab.TODAY.route, inclusive = false)
            if (!popped) {
                navController.navigate(BentoTab.TODAY.route) {
                    launchSingleTop = true
                }
            }
        } else {
            navController.navigate(tab.route) {
                popUpTo(BentoTab.TODAY.route) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (isMainTab) {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            BentoLogoIcon(size = 30.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("BentoGram", fontWeight = FontWeight.Bold)
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                            navController.navigate("settings")
                        }) {
                            Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            }
        },
        bottomBar = {
            if (isMainTab) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp
                ) {
                    BentoTab.entries.forEach { tab ->
                        val selected = currentRoute == tab.route
                        val iconScale by animateFloatAsState(
                            targetValue = if (selected && !reduceMotion) 1.15f else 1.0f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "tab_bounce_${tab.route}"
                        )
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (!selected) {
                                    navigateToTab(tab)
                                }
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = bento.matcha,
                                selectedTextColor = bento.matcha,
                                indicatorColor = bento.matchaContainer
                            ),
                            icon = {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.label,
                                    modifier = Modifier.scale(iconScale)
                                )
                            },
                            label = { Text(tab.label, maxLines = 1, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = BentoTab.TODAY.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(BentoTab.TODAY.route) {
                TodayScreen(
                    viewModel = viewModel,
                    onNavigateToLog = { navigateToTab(BentoTab.LOG) },
                    onNavigateToEatNow = { navigateToTab(BentoTab.EAT_NOW) }
                )
            }
            composable(BentoTab.LOG.route) {
                ScanLogHubScreen(viewModel = viewModel)
            }
            composable(BentoTab.EAT_NOW.route) {
                EatNowScreen(viewModel = viewModel)
            }
            composable(BentoTab.SUPPS.route) {
                SupplementsScreen(viewModel = viewModel)
            }
            composable(BentoTab.TRENDS.route) {
                TrendsScreen(
                    viewModel = viewModel,
                    onOpenGhostCamera = { navController.navigate("ghost_camera") }
                )
            }
            composable("ghost_camera") {
                GhostCameraScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() }
                )
            }
            composable("settings") {
                SettingsScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onOpenProfileSetup = { navController.navigate("onboarding") }
                )
            }
            composable("onboarding") {
                OnboardingScreen(
                    viewModel = viewModel,
                    onFinished = { navController.popBackStack() }
                )
            }
        }
    }
}
