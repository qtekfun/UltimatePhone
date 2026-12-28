package com.alforjadigital.ultimatephone.feature.contacts

import android.Manifest
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alforjadigital.ultimatephone.core.contacts.ContactAccount
import com.alforjadigital.ultimatephone.core.contacts.ContactGroup
import com.alforjadigital.ultimatephone.core.designsystem.ConfirmDialog
import com.alforjadigital.ultimatephone.core.designsystem.EmptyState
import com.alforjadigital.ultimatephone.core.designsystem.GroupedItem
import com.alforjadigital.ultimatephone.core.designsystem.PermissionGate
import com.alforjadigital.ultimatephone.core.designsystem.ScreenScaffold
import com.alforjadigital.ultimatephone.core.designsystem.Spacing

/** The groups; [createNow] opens it with the dialog for a new one. */
@Composable
fun GroupsScreen(onBack: () -> Unit, createNow: Boolean = false) {
    PermissionGate(
        permissions = listOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS),
        rationale = stringResource(R.string.contacts_permission_rationale),
        buttonLabel = stringResource(R.string.contacts_permission_button)
    ) {
        GroupsContentScreen(onBack, createNow)
    }
}

/** What the group dialog is doing. */
private sealed interface GroupDialog {
    data object Create : GroupDialog

    data class Rename(val group: ContactGroup) : GroupDialog

    data class Delete(val group: ContactGroup) : GroupDialog
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GroupsContentScreen(onBack: () -> Unit, createNow: Boolean, viewModel: GroupsViewModel = hiltViewModel()) {
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<GroupDialog?>(null) }
    var askNow by rememberSaveable { mutableStateOf(createNow) }
    LaunchedEffect(Unit) {
        if (askNow) dialog = GroupDialog.Create
        askNow = false
    }
    val snackbar = remember { SnackbarHostState() }
    val failedText = stringResource(R.string.contactsadv_groups_failed)
    LaunchedEffect(state.failed) {
        if (state.failed) {
            snackbar.showSnackbar(failedText)
            viewModel.failureShown()
        }
    }

    ScreenScaffold(
        title = stringResource(R.string.contactsadv_groups_title),
        onBack = onBack,
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { dialog = GroupDialog.Create },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.contactsadv_groups_add))
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            val list = groups
            when {
                list == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
                list.isEmpty() -> EmptyState(
                    icon = Icons.Filled.Groups,
                    title = stringResource(R.string.design2_groups_empty_title),
                    body = stringResource(R.string.contactsadv_groups_empty),
                    modifier = Modifier.align(Alignment.Center)
                )
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = FabClearance)) {
                    items(list.size, key = { list[it].id }) { index ->
                        val group = list[index]
                        GroupedItem(index = index, count = list.size) {
                            GroupRow(group, onRename = { dialog = GroupDialog.Rename(group) }, onDelete = { dialog = GroupDialog.Delete(group) })
                        }
                    }
                }
            }
        }
    }

    when (val current = dialog) {
        null -> Unit
        GroupDialog.Create -> GroupNameDialog(
            title = R.string.contactsadv_groups_create_title,
            confirm = R.string.contactsadv_groups_create,
            initial = "",
            accounts = state.accounts,
            onDismiss = { dialog = null },
            onConfirm = { name, account ->
                dialog = null
                viewModel.create(name, account)
            }
        )
        is GroupDialog.Rename -> GroupNameDialog(
            title = R.string.contactsadv_groups_rename_title,
            confirm = R.string.contactsadv_groups_rename,
            initial = current.group.title,
            accounts = null,
            onDismiss = { dialog = null },
            onConfirm = { name, _ ->
                dialog = null
                viewModel.rename(current.group, name)
            }
        )
        is GroupDialog.Delete -> ConfirmDialog(
            title = stringResource(R.string.contactsadv_groups_delete_title),
            body = stringResource(R.string.contactsadv_groups_delete_message, current.group.title),
            confirmLabel = stringResource(R.string.contact_delete),
            dismissLabel = stringResource(R.string.contact_cancel),
            onConfirm = { viewModel.delete(current.group) },
            onDismiss = { dialog = null },
            destructive = true
        )
    }
}

private val FabClearance = 88.dp

@Composable
private fun GroupRow(group: ContactGroup, onRename: () -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    val account = if (group.account.isLocal) "" else accountText(context, group.account) + " · "
    val readOnly = if (group.editable) "" else " · " + stringResource(R.string.contactsadv_groups_read_only)
    Row(
        Modifier.fillMaxWidth().heightIn(
            min = Spacing.RowHeight
        ).padding(start = Spacing.Medium, top = Spacing.Small, bottom = Spacing.Small, end = Spacing.Small),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.Medium)
    ) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
            Text(group.title, style = MaterialTheme.typography.titleMedium)
            Text(
                account + pluralStringResource(R.plurals.contactsadv_groups_members, group.memberCount, group.memberCount) + readOnly,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (group.editable) {
            IconButton(onClick = onRename) {
                Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.contactsadv_groups_rename_desc, group.title))
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.contactsadv_groups_delete_desc, group.title))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GroupNameDialog(
    title: Int,
    confirm: Int,
    initial: String,
    accounts: List<ContactAccount>?,
    onDismiss: () -> Unit,
    onConfirm: (String, ContactAccount) -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(initial) }
    var account by remember { mutableStateOf(ContactAccount.LOCAL) }
    var expanded by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(stringResource(title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.contactsadv_groups_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (accounts != null && accounts.size > 1) {
                    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = Modifier.padding(top = Spacing.Medium)) {
                        OutlinedTextField(
                            value = accountText(context, account),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(stringResource(R.string.contactsadv_groups_account_label)) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, shape = MaterialTheme.shapes.medium) {
                            accounts.forEach { candidate ->
                                DropdownMenuItem(
                                    text = { Text(accountText(context, candidate)) },
                                    onClick = {
                                        expanded = false
                                        account = candidate
                                    }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(name, account) }, enabled = name.isNotBlank()) { Text(stringResource(confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.contact_cancel)) } }
    )
}
