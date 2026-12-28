package com.alforjadigital.ultimatephone.feature.contacts

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.navArgument

private const val LIST_ROUTE = "contacts/list"
private const val GROUPS_ROUTE = "contacts/groups"
private const val NEW_GROUP_ROUTE = "contacts/groups/new"
private const val DUPLICATES_ROUTE = "contacts/duplicates"
private const val IMPORT_ROUTE = "contacts/import"
private const val IMPORT_SIM_ROUTE = "contacts/import/sim"

/**
 * Contacts graph: list, detail, create/edit, groups, duplicates and imports. [onDial] opens the keypad with a number, for
 * when a call cannot be placed directly.
 */
fun NavGraphBuilder.contactsGraph(navController: NavController, onDial: (String) -> Unit) {
    navigation(startDestination = LIST_ROUTE, route = CONTACTS_ROUTE) {
        composable(LIST_ROUTE) {
            ContactsListScreen(
                onOpenContact = { navController.navigate(contactDetailRoute(it)) },
                onAddContact = { navController.navigate(contactEditRoute()) },
                onOpenGroups = { navController.navigate(GROUPS_ROUTE) },
                onAddGroup = { navController.navigate(NEW_GROUP_ROUTE) },
                onOpenDuplicates = { navController.navigate(DUPLICATES_ROUTE) },
                onOpenImport = { navController.navigate(IMPORT_ROUTE) },
                onOpenSimImport = { navController.navigate(IMPORT_SIM_ROUTE) }
            )
        }
        composable(GROUPS_ROUTE) { GroupsScreen(onBack = { navController.popBackStack() }) }
        composable(NEW_GROUP_ROUTE) { GroupsScreen(onBack = { navController.popBackStack() }, createNow = true) }
        composable(DUPLICATES_ROUTE) { DuplicatesScreen(onBack = { navController.popBackStack() }) }
        composable(IMPORT_ROUTE) { VCardImportScreen(onClose = { navController.popBackStack() }) }
        composable(IMPORT_SIM_ROUTE) { VCardImportScreen(onClose = { navController.popBackStack() }, fromSim = true) }
        composable(
            route = CONTACT_DETAIL_ROUTE,
            arguments = listOf(navArgument(ContactDetailViewModel.ARG_LOOKUP_KEY) { type = NavType.StringType })
        ) {
            ContactDetailScreen(
                onBack = { navController.popBackStack() },
                onEdit = { navController.navigate(contactEditRoute(lookupKey = it)) },
                onDialFallback = onDial
            )
        }
        composable(
            route = CONTACT_EDIT_ROUTE,
            arguments = listOf(
                navArgument(ContactEditViewModel.ARG_LOOKUP_KEY) {
                    type = NavType.StringType
                    defaultValue = ""
                },
                navArgument(ContactEditViewModel.ARG_NUMBER) {
                    type = NavType.StringType
                    defaultValue = ""
                },
                navArgument(ContactEditViewModel.ARG_PREFILL) {
                    type = NavType.StringType
                    defaultValue = ""
                }
            )
        ) {
            ContactEditScreen(onClose = { navController.popBackStack() })
        }
    }
}
