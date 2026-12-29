package com.alforjadigital.ultimatephone.navigation

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailDefaults
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.alforjadigital.ultimatephone.core.designsystem.LocalReduceMotion
import com.alforjadigital.ultimatephone.feature.contacts.contactsGraph
import com.alforjadigital.ultimatephone.feature.dialer.dialerGraph
import com.alforjadigital.ultimatephone.feature.onboarding.OnboardingGateViewModel
import com.alforjadigital.ultimatephone.feature.onboarding.OnboardingRoute
import com.alforjadigital.ultimatephone.feature.recents.recentsGraph
import com.alforjadigital.ultimatephone.feature.settings.settingsGraph
import com.alforjadigital.ultimatephone.feature.spam.spamWhyRoute

/**
 * The app's navigation. Until the first-run flow (onboarding) has been completed, it is the only thing shown; it works
 * without an account or a network and its steps can be skipped.
 */
@Composable
fun AppNavHost(
    initialDialNumber: String?,
    dialRequests: Int = 0,
    whyFlaggedNumber: String? = null,
    onWhyFlaggedHandled: () -> Unit = {},
    historyRequests: Int = 0
) {
    val gate: OnboardingGateViewModel = hiltViewModel()
    val onboardingCompleted by gate.completed.collectAsStateWithLifecycle()
    when (onboardingCompleted) {
        null -> Box(Modifier.fillMaxSize())
        false -> OnboardingRoute(onFinished = {})
        true -> MainContent(initialDialNumber, dialRequests, whyFlaggedNumber, onWhyFlaggedHandled, historyRequests)
    }
}

@Composable
private fun MainContent(initialDialNumber: String?, dialRequests: Int, whyFlaggedNumber: String?, onWhyFlaggedHandled: () -> Unit, historyRequests: Int) {
    val navController = rememberNavController()
    val roleViewModel: RoleViewModel = hiltViewModel()
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}
    val requestPhoneRole = { roleViewModel.phoneRoleIntent()?.let { roleLauncher.launch(it) } ?: Unit }
    // A new tel: link while the app is already open must reach the keypad too, not only the first one.
    LaunchedEffect(initialDialNumber, dialRequests) {
        if (!initialDialNumber.isNullOrBlank()) navController.openDialer(initialDialNumber)
    }
    // Asked for by the missed-call notification: open the history tab, as the bottom bar would.
    LaunchedEffect(historyRequests) {
        if (historyRequests > 0) {
            navController.navigate(TopLevelDestination.RECENTS.route) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }
    // Asked for by the call screen: open the explanation of its spam warning. Until the setup guide is done this is not reached.
    LaunchedEffect(whyFlaggedNumber) {
        if (whyFlaggedNumber != null) {
            navController.navigate(spamWhyRoute(whyFlaggedNumber)) { launchSingleTop = true }
            onWhyFlaggedHandled()
        }
    }
    val backStack by navController.currentBackStackEntryAsState()
    val hierarchy = backStack?.destination?.hierarchy
    val inSetupGuide = backStack?.destination?.route == ONBOARDING_ROUTE
    val wide = LocalConfiguration.current.screenWidthDp >= RAIL_MIN_WIDTH_DP
    val isSelected = { destination: TopLevelDestination -> hierarchy?.any { it.route?.startsWith(destination.route) == true } == true }
    val open = { destination: TopLevelDestination ->
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    Row(Modifier.background(MaterialTheme.colorScheme.surface)) {
        if (wide && !inSetupGuide) AppNavigationRail(isSelected, open)
        // The rail already keeps clear of the side it is on.
        val beside = if (wide &&
            !inSetupGuide
        ) {
            Modifier.consumeWindowInsets(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Start))
        } else {
            Modifier
        }
        Scaffold(modifier = Modifier.weight(1f).then(beside), bottomBar = { if (!wide && !inSetupGuide) AppNavigationBar(isSelected, open) }) { padding ->
            // The scaffold only pads for the bottom bar. Everything else the system draws over (status bar, cutout, side bars, the
            // keyboard) is applied once here and consumed, so screens with their own top bar never pad twice. The setup guide
            // is not padded here: it handles every inset itself.
            val containerInsets = if (inSetupGuide) {
                Modifier
            } else {
                Modifier
                    .padding(padding)
                    .consumeWindowInsets(padding)
                    .windowInsetsPadding(
                        WindowInsets.systemBars.union(WindowInsets.displayCutout)
                            .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                    )
                    .imePadding()
            }
            val transitions = rememberScreenTransitions()
            NavHost(
                navController = navController,
                startDestination = dialerRoute(initialDialNumber),
                modifier = containerInsets,
                enterTransition = { transitions.enter(this, forward = true) },
                exitTransition = { transitions.exit(this, forward = true) },
                popEnterTransition = { transitions.enter(this, forward = false) },
                popExitTransition = { transitions.exit(this, forward = false) }
            ) {
                dialerGraph(navController, requestPhoneRole)
                recentsGraph(navController)
                contactsGraph(navController, onDial = { navController.openDialer(it) })
                settingsGraph(navController, requestPhoneRole)
                composable(ONBOARDING_ROUTE) { OnboardingRoute(onFinished = { navController.popBackStack() }) }
            }
        }
    }
}

/** From this width on (tablets, unfolded phones, landscape) the tabs go in a rail at the side. */
private const val RAIL_MIN_WIDTH_DP = 600

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AppNavigationBar(isSelected: (TopLevelDestination) -> Boolean, open: (TopLevelDestination) -> Unit) {
    ShortNavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        TopLevelDestination.entries.forEach { destination ->
            ShortNavigationBarItem(
                selected = isSelected(destination),
                onClick = { open(destination) },
                icon = { Icon(destination.icon, contentDescription = null) },
                label = { Text(stringResource(destination.label), style = MaterialTheme.typography.labelMedium) }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AppNavigationRail(isSelected: (TopLevelDestination) -> Boolean, open: (TopLevelDestination) -> Unit) {
    WideNavigationRail(
        colors = WideNavigationRailDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        arrangement = Arrangement.Center
    ) {
        TopLevelDestination.entries.forEach { destination ->
            WideNavigationRailItem(
                selected = isSelected(destination),
                onClick = { open(destination) },
                icon = { Icon(destination.icon, contentDescription = null) },
                label = { Text(stringResource(destination.label), style = MaterialTheme.typography.labelMedium) },
                railExpanded = false
            )
        }
    }
}

// ---- Transitions ---------------------------------------------------------------------------------------------------------

private const val SLIDE_DIVISOR = 10
private const val TAB_START_SCALE = 0.96f

/** The top-level graph a destination belongs to, or null (the setup guide). */
private fun NavBackStackEntry.topLevelRoute(): String? =
    destination.hierarchy.mapNotNull { it.route }.firstOrNull { route -> TopLevelDestination.entries.any { it.route == route } }

private typealias ScreenChange = AnimatedContentTransitionScope<NavBackStackEntry>

/**
 * How screens replace each other, on the springs of the theme: switching between tabs fades through; going deeper or back
 * inside a tab slides a little and fades. With reduced motion there is no animation at all.
 */
private class ScreenTransitions(
    private val reduced: Boolean,
    private val slide: FiniteAnimationSpec<IntOffset>,
    private val scale: FiniteAnimationSpec<Float>,
    private val fade: FiniteAnimationSpec<Float>
) {
    private fun switchesTab(change: ScreenChange) = change.initialState.topLevelRoute() != change.targetState.topLevelRoute()

    private fun shift(width: Int, forward: Boolean) = if (forward) width / SLIDE_DIVISOR else -width / SLIDE_DIVISOR

    fun enter(change: ScreenChange, forward: Boolean): EnterTransition = when {
        reduced -> EnterTransition.None
        switchesTab(change) -> fadeIn(fade) + scaleIn(scale, TAB_START_SCALE)
        else -> slideInHorizontally(slide) { shift(it, forward) } + fadeIn(fade)
    }

    fun exit(change: ScreenChange, forward: Boolean): ExitTransition = when {
        reduced -> ExitTransition.None
        switchesTab(change) -> fadeOut(fade)
        else -> slideOutHorizontally(slide) { -shift(it, forward) } + fadeOut(fade)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun rememberScreenTransitions(): ScreenTransitions {
    val reduced = LocalReduceMotion.current
    val motion = MaterialTheme.motionScheme
    return remember(reduced, motion) { ScreenTransitions(reduced, motion.defaultSpatialSpec(), motion.defaultSpatialSpec(), motion.fastEffectsSpec()) }
}
