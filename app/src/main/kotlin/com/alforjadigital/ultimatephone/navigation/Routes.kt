package com.alforjadigital.ultimatephone.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavController
import com.alforjadigital.ultimatephone.R

/** The four top-level destinations. Each owns a navigation graph whose route is [route]. */
enum class TopLevelDestination(val route: String, @StringRes val label: Int, val icon: ImageVector) {
    DIALER("dialer", R.string.nav_dialer, Icons.Filled.Dialpad),
    RECENTS("recents", R.string.nav_recents, Icons.Filled.History),
    CONTACTS("contacts", R.string.nav_contacts, Icons.Filled.People),
    SETTINGS("settings", R.string.nav_settings, Icons.Filled.Settings)
}

/** Route of the dialer with an optional number already typed in. */
const val DIALER_ROUTE_PATTERN = "dialer?number={number}"
const val DIALER_NUMBER_ARG = "number"

fun dialerRoute(number: String? = null): String = if (number.isNullOrBlank()) "dialer" else "dialer?number=${android.net.Uri.encode(number)}"

/** Opens the dialer with [number] typed in, for example from "Call" buttons that want to confirm the SIM. */
fun NavController.openDialer(number: String?) {
    // On the keypad already, a new one takes its place: the same number again would otherwise change nothing.
    val onKeypad = currentDestination?.route == DIALER_ROUTE_PATTERN
    navigate(dialerRoute(number)) {
        if (onKeypad) popUpTo(DIALER_ROUTE_PATTERN) { inclusive = true }
        launchSingleTop = true
    }
}

/** Call history detail for one number (owned by the recents feature). */
const val CALL_DETAIL_ROUTE = "recents/detail/{number}"

fun callDetailRoute(number: String): String = "recents/detail/${android.net.Uri.encode(number)}"

/** Sub-screens of Settings. Each owns a nested graph registered from `settingsGraph`. */
const val SETTINGS_SPAM_ROUTE = "settings/spam"
const val SETTINGS_DATA_ROUTE = "settings/data"
const val SETTINGS_SYNC_ROUTE = "settings/sync"
const val SETTINGS_BACKUP_ROUTE = "settings/backup"
const val SETTINGS_RECORDING_ROUTE = "settings/recording"

/** The setup guide (onboarding), re-run from Settings. The first run is shown by `AppNavHost` before any other screen. */
const val ONBOARDING_ROUTE = "onboarding"
