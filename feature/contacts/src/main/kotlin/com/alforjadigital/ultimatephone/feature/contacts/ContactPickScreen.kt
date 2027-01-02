package com.alforjadigital.ultimatephone.feature.contacts

import android.Manifest
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alforjadigital.ultimatephone.core.designsystem.EmptyState
import com.alforjadigital.ultimatephone.core.designsystem.PermissionGate
import com.alforjadigital.ultimatephone.core.designsystem.ScreenScaffold
import com.alforjadigital.ultimatephone.core.designsystem.SearchPill
import com.alforjadigital.ultimatephone.core.designsystem.SettingsGroup
import com.alforjadigital.ultimatephone.core.designsystem.SettingsRow
import com.alforjadigital.ultimatephone.core.designsystem.Spacing
import kotlinx.coroutines.launch

/** Lets the user choose a contact for another app. [onNew], when set, offers a new contact above the list. */
@Composable
fun ContactPickScreen(title: String, onBack: () -> Unit, onPicked: (String) -> Unit, snackbar: SnackbarHostState, onNew: (() -> Unit)? = null) {
    PermissionGate(
        permissions = listOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS),
        rationale = stringResource(R.string.contacts_permission_rationale),
        buttonLabel = stringResource(R.string.contacts_permission_button),
        icon = Icons.Filled.Contacts
    ) {
        PickContent(title, onBack, onPicked, snackbar, onNew)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PickContent(
    title: String,
    onBack: () -> Unit,
    onPicked: (String) -> Unit,
    snackbar: SnackbarHostState,
    onNew: (() -> Unit)?,
    viewModel: ContactsListViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    ScreenScaffold(title = title, onBack = onBack, snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            SearchPill(
                value = query,
                onValueChange = viewModel::onQueryChange,
                placeholder = stringResource(R.string.contacts_search_hint),
                clearLabel = stringResource(R.string.contacts_search_clear)
            )
            if (onNew != null) {
                SettingsGroup(modifier = Modifier.padding(horizontal = Spacing.Medium, vertical = Spacing.Small)) {
                    SettingsRow(title = stringResource(R.string.contacts_pick_new), icon = Icons.Filled.PersonAdd, onClick = onNew)
                }
            }
            when (val current = state) {
                ContactsListState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
                is ContactsListState.Ready -> if (current.content.isEmpty) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        EmptyState(
                            icon = Icons.Filled.Contacts,
                            title = stringResource(if (query.isBlank()) R.string.design2_contacts_empty_title else R.string.design2_contacts_noresult_title),
                            body = stringResource(if (query.isBlank()) R.string.contacts_empty else R.string.contacts_no_results)
                        )
                    }
                } else {
                    ContactRows(current.content, showIndex = query.isBlank(), selection = emptySet(), onOpenContact = onPicked, onSelect = onPicked)
                }
            }
        }
    }
}

/** Chooses a contact, and then which of its numbers or addresses when [kind] asks for one and there are several. */
@Composable
internal fun PickRequestScreen(kind: PickKind, onBack: () -> Unit, onResult: (Uri) -> Unit, viewModel: ContactRequestViewModel = hiltViewModel()) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var options by remember { mutableStateOf<List<PickOption>>(emptyList()) }
    val nothing = stringResource(if (kind == PickKind.EMAIL) R.string.contacts_pick_no_email else R.string.contacts_pick_no_phone)
    val title = when (kind) {
        PickKind.CONTACT -> R.string.contacts_pick_title
        PickKind.PHONE -> R.string.contacts_pick_phone_title
        PickKind.EMAIL -> R.string.contacts_pick_email_title
    }
    ContactPickScreen(
        title = stringResource(title),
        onBack = onBack,
        onPicked = { key ->
            scope.launch {
                if (kind == PickKind.CONTACT) {
                    viewModel.contactUri(key)?.let(onResult)
                } else {
                    val found = viewModel.options(key, kind)
                    when (found.size) {
                        0 -> snackbar.showSnackbar(nothing)
                        1 -> onResult(found.single().uri)
                        else -> options = found
                    }
                }
            }
        },
        snackbar = snackbar
    )
    if (options.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { options = emptyList() },
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text(stringResource(title)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    options.forEach { option -> SettingsRow(title = option.value, summary = option.label, onClick = { onResult(option.uri) }) }
                }
            },
            confirmButton = { TextButton(onClick = { options = emptyList() }) { Text(stringResource(R.string.contact_cancel)) } }
        )
    }
}
