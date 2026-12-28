package com.alforjadigital.ultimatephone.feature.settings

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.alforjadigital.ultimatephone.feature.backup.backupGraph
import com.alforjadigital.ultimatephone.feature.data.dataGraph
import com.alforjadigital.ultimatephone.feature.recording.recordingGraph
import com.alforjadigital.ultimatephone.feature.spam.spamGraph
import com.alforjadigital.ultimatephone.feature.sync.syncGraph

fun NavGraphBuilder.settingsGraph(navController: NavController, onRequestPhoneRole: () -> Unit) {
    composable("settings") {
        SettingsScreen(onRequestPhoneRole = onRequestPhoneRole, onOpen = { route -> navController.navigate(route) })
    }
    spamGraph(navController)
    dataGraph(navController)
    syncGraph(navController)
    backupGraph(navController)
    recordingGraph(navController)
}
