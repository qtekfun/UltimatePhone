package com.alforjadigital.ultimatephone.feature.contacts

import android.Manifest
import android.net.Uri
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.alforjadigital.ultimatephone.core.designsystem.EmptyState
import com.alforjadigital.ultimatephone.core.designsystem.PermissionGate
import com.alforjadigital.ultimatephone.core.designsystem.ScreenScaffold
import com.alforjadigital.ultimatephone.core.designsystem.motionEffectsSpec
import kotlinx.coroutines.launch

private const val REQUEST_ROUTE = "request"
private const val REQUEST_DETAIL_ROUTE = "request/detail/{lookupKey}"
private const val REQUEST_EDIT_ROUTE = "request/edit?lookupKey={lookupKey}&prefill={prefill}"

private fun requestDetailRoute(lookupKey: String) = "request/detail/${Uri.encode(lookupKey)}"

private fun requestEditRoute(lookupKey: String?, prefill: ContactPrefill) =
    "request/edit?lookupKey=${Uri.encode(lookupKey.orEmpty())}&prefill=${Uri.encode(prefill.encode())}"

/** The whole contacts app: the contacts graph on its own, without the phone's bottom bar. */
@Composable
fun ContactsHost(onDial: (String) -> Unit) = ContactsNavHost(CONTACTS_ROUTE, onDial) {}

/**
 * Carries out what another app asked for. [onFinish] closes the screen: with the address of the contact, number or e-mail
 * that was chosen, created or edited, or with null when the user went back.
 */
@Composable
fun ContactRequestHost(request: ContactRequest, onDial: (String) -> Unit, onFinish: (Uri?) -> Unit) {
    ContactsNavHost(REQUEST_ROUTE, onDial) { navController ->
        composable(REQUEST_ROUTE) {
            when (request) {
                is ContactRequest.Import -> VCardImportScreen(onClose = { onFinish(null) }, file = Uri.parse(request.uri))
                is ContactRequest.Pick -> PickRequestScreen(request.kind, onBack = { onFinish(null) }, onResult = onFinish)
                is ContactRequest.AddTo -> ContactPickScreen(
                    title = stringResource(R.string.contacts_add_to_title),
                    onBack = { onFinish(null) },
                    onPicked = { navController.navigate(requestEditRoute(it, request.prefill)) },
                    snackbar = remember { SnackbarHostState() },
                    onNew = { navController.navigate(requestEditRoute(null, request.prefill)) }
                )
                else -> ContactsPermission { ResolvedRequest(request, navController, onFinish) }
            }
        }
        composable(REQUEST_DETAIL_ROUTE, listOf(textArgument(ContactDetailViewModel.ARG_LOOKUP_KEY))) {
            ContactDetailScreen(
                onBack = { onFinish(null) },
                onEdit = { navController.navigate(contactEditRoute(lookupKey = it)) },
                onDialFallback = onDial
            )
        }
        composable(REQUEST_EDIT_ROUTE, listOf(textArgument(ContactEditViewModel.ARG_LOOKUP_KEY), textArgument(ContactEditViewModel.ARG_PREFILL))) {
            val scope = rememberCoroutineScope()
            val viewModel: ContactRequestViewModel = hiltViewModel()
            ContactEditScreen(
                onClose = { if (navController.previousBackStackEntry == null) onFinish(null) else navController.popBackStack() },
                onSaved = { key -> scope.launch { onFinish(viewModel.contactUri(key)) } }
            )
        }
    }
}

private fun textArgument(name: String) = navArgument(name) {
    type = NavType.StringType
    defaultValue = ""
}

@Composable
private fun ContactsNavHost(startDestination: String, onDial: (String) -> Unit, extra: NavGraphBuilder.(NavController) -> Unit) {
    val navController = rememberNavController()
    val enter = fadeIn(motionEffectsSpec())
    val exit = fadeOut(motionEffectsSpec())
    NavHost(navController, startDestination, enterTransition = { enter }, exitTransition = { exit }) {
        extra(navController)
        contactsGraph(navController, onDial)
    }
}

@Composable
private fun ContactsPermission(content: @Composable () -> Unit) = PermissionGate(
    permissions = listOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS),
    rationale = stringResource(R.string.contacts_permission_rationale),
    buttonLabel = stringResource(R.string.contacts_permission_button),
    icon = Icons.Filled.Contacts,
    content = content
)

/** The screen a request leads to once its contact has been looked up; null when that contact does not exist. */
private suspend fun ContactRequestViewModel.routeFor(request: ContactRequest): String? = when (request) {
    is ContactRequest.Show -> keyOf(request.uri)?.let(::requestDetailRoute)
    is ContactRequest.Edit -> keyOf(request.uri)?.let { requestEditRoute(it, request.prefill) }
    is ContactRequest.ShowOrCreate -> find(request)?.let(::requestDetailRoute) ?: requestEditRoute(null, request.prefill)
    is ContactRequest.Create -> requestEditRoute(null, request.prefill)
    is ContactRequest.AddTo, is ContactRequest.Import, is ContactRequest.Pick -> null
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ResolvedRequest(
    request: ContactRequest,
    navController: NavController,
    onFinish: (Uri?) -> Unit,
    viewModel: ContactRequestViewModel = hiltViewModel()
) {
    var missing by remember { mutableStateOf(false) }
    LaunchedEffect(request) {
        val route = viewModel.routeFor(request)
        if (route == null) missing = true else navController.navigate(route) { popUpTo(REQUEST_ROUTE) { inclusive = true } }
    }
    if (missing) {
        ScreenScaffold(title = "", onBack = { onFinish(null) }) { padding ->
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(
                    icon = Icons.Filled.PersonOff,
                    title = stringResource(R.string.contact_not_found),
                    body = stringResource(R.string.design2_contact_missing_body)
                )
            }
        }
    } else {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
    }
}
