package com.alforjadigital.ultimatephone.feature.contacts

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.FloatingActionButtonMenuScope
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.ToggleFloatingActionButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alforjadigital.ultimatephone.core.contacts.ContactGroup
import com.alforjadigital.ultimatephone.core.contacts.ContactSummary
import com.alforjadigital.ultimatephone.core.designsystem.ChoiceChip
import com.alforjadigital.ultimatephone.core.designsystem.ConfirmDialog
import com.alforjadigital.ultimatephone.core.designsystem.EmptyState
import com.alforjadigital.ultimatephone.core.designsystem.GroupedItem
import com.alforjadigital.ultimatephone.core.designsystem.PermissionGate
import com.alforjadigital.ultimatephone.core.designsystem.ScreenScaffold
import com.alforjadigital.ultimatephone.core.designsystem.SearchPill
import com.alforjadigital.ultimatephone.core.designsystem.SectionHeader
import com.alforjadigital.ultimatephone.core.designsystem.Spacing
import com.alforjadigital.ultimatephone.core.designsystem.UiAction
import kotlinx.coroutines.launch

/** Wide enough to be a comfortable touch target (48dp) along the edge of the list. */
private val IndexWidth = 48.dp

/** Space the letter index takes at the end of the list, minus the margin the cards already have. */
private val IndexReserve = IndexWidth - Spacing.Small

/** Keeps the last rows clear of the "new contact" button. */
private val FabClearance = 88.dp

@Composable
fun ContactsListScreen(
    onOpenContact: (String) -> Unit,
    onAddContact: () -> Unit,
    onOpenGroups: () -> Unit = {},
    onAddGroup: () -> Unit = {},
    onOpenDuplicates: () -> Unit = {},
    onOpenImport: () -> Unit = {},
    onOpenSimImport: () -> Unit = {}
) {
    PermissionGate(
        permissions = listOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS),
        rationale = stringResource(R.string.contacts_permission_rationale),
        buttonLabel = stringResource(R.string.contacts_permission_button),
        icon = Icons.Filled.Contacts
    ) {
        ContactsListContentScreen(onOpenContact, onAddContact, onOpenGroups, onAddGroup, onOpenDuplicates, onOpenImport, onOpenSimImport)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ContactsListContentScreen(
    onOpenContact: (String) -> Unit,
    onAddContact: () -> Unit,
    onOpenGroups: () -> Unit,
    onAddGroup: () -> Unit,
    onOpenDuplicates: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenSimImport: () -> Unit,
    viewModel: ContactsListViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    val activeGroup by viewModel.activeGroup.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val selecting = selection.isNotEmpty()

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(VCARD_MIME)) { uri ->
        if (uri != null) viewModel.exportTo(uri)
    }
    val resources = LocalContext.current.resources
    val exportFailed = stringResource(R.string.contactsadv_export_failed)
    val deleteFailed = stringResource(R.string.contacts_delete_failed)
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { result ->
            snackbar.showSnackbar(
                when (result) {
                    is ListMessage.Exported -> resources.getQuantityString(R.plurals.contactsadv_export_done, result.count, result.count)
                    ListMessage.ExportFailed -> exportFailed
                    is ListMessage.Deleted -> resources.getQuantityString(R.plurals.contacts_deleted, result.count, result.count)
                    ListMessage.DeleteFailed -> deleteFailed
                }
            )
        }
    }
    BackHandler(enabled = selecting) { viewModel.clearSelection() }

    ScreenScaffold(
        title = if (selecting) {
            pluralStringResource(R.plurals.contactsadv_selection_count, selection.size, selection.size)
        } else {
            stringResource(R.string.contacts_title)
        },
        subtitle = (state as? ContactsListState.Ready)?.totalContacts?.takeIf {
            it > 0 && !selecting
        }?.let { pluralStringResource(R.plurals.contacts_people, it, it) },
        actions = {
            if (selecting) {
                IconButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.contacts_delete_selected))
                }
                IconButton(onClick = { exportLauncher.launch(viewModel.prepareExport(all = false)) }) {
                    Icon(Icons.Outlined.FileDownload, contentDescription = stringResource(R.string.contactsadv_export_selected))
                }
                IconButton(onClick = viewModel::clearSelection) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.contactsadv_selection_clear))
                }
            } else {
                MoreMenu(
                    onOpenGroups = onOpenGroups,
                    onOpenDuplicates = onOpenDuplicates,
                    onOpenImport = onOpenImport,
                    onOpenSimImport = onOpenSimImport,
                    onExportAll = { exportLauncher.launch(viewModel.prepareExport(all = true)) }
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            if (!selecting) {
                AddMenu(onAddContact = onAddContact, onAddGroup = onAddGroup, onOpenImport = onOpenImport)
            }
        }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            SearchPill(
                value = query,
                onValueChange = viewModel::onQueryChange,
                placeholder = stringResource(R.string.contacts_search_hint),
                clearLabel = stringResource(R.string.contacts_search_clear)
            )
            if (groups.isNotEmpty()) GroupChips(groups, activeGroup, viewModel::chooseGroup)
            when (val current = state) {
                ContactsListState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
                is ContactsListState.Ready -> when {
                    current.content.isEmpty -> {
                        val noContacts = current.totalContacts == 0 && activeGroup == null
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            EmptyState(
                                icon = if (noContacts) Icons.Filled.Contacts else Icons.Filled.SearchOff,
                                title = stringResource(if (noContacts) R.string.design2_contacts_empty_title else R.string.design2_contacts_noresult_title),
                                body = stringResource(if (noContacts) R.string.contacts_empty else R.string.contacts_no_results),
                                action = if (noContacts) UiAction(stringResource(R.string.contacts_add), onAddContact) else null
                            )
                        }
                    }
                    else -> ContactRows(
                        content = current.content,
                        showIndex = query.isBlank(),
                        selection = selection,
                        onOpenContact = { key -> if (selecting) viewModel.toggleSelection(key) else onOpenContact(key) },
                        onSelect = viewModel::toggleSelection
                    )
                }
            }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = pluralStringResource(R.plurals.contacts_delete_title, selection.size, selection.size),
            body = stringResource(R.string.contacts_delete_message),
            confirmLabel = stringResource(R.string.contact_delete),
            dismissLabel = stringResource(R.string.contact_cancel),
            onConfirm = viewModel::deleteSelected,
            onDismiss = { confirmDelete = false },
            destructive = true
        )
    }
}

/** The button to add something. Open, it offers a contact, a group or a contacts file. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AddMenu(onAddContact: () -> Unit, onAddGroup: () -> Unit, onOpenImport: () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = open) { open = false }
    val label = stringResource(R.string.contacts_add_menu)
    val openState = stringResource(if (open) R.string.contacts_add_menu_open else R.string.contacts_add_menu_closed)
    val choose = { action: () -> Unit ->
        open = false
        action()
    }
    FloatingActionButtonMenu(
        expanded = open,
        // The menu keeps its own distance to the edges and so does the slot of the scaffold: one of the two is enough.
        modifier = Modifier.offset(x = Spacing.Medium, y = Spacing.Medium),
        button = {
            ToggleFloatingActionButton(
                checked = open,
                onCheckedChange = { open = it },
                containerSize = ToggleFloatingActionButtonDefaults.containerSizeMedium(),
                containerCornerRadius = ToggleFloatingActionButtonDefaults.containerCornerRadiusMedium(),
                modifier = Modifier.semantics {
                    traversalIndex = -1f
                    contentDescription = label
                    stateDescription = openState
                }
            ) {
                val icon by remember { derivedStateOf { if (checkedProgress > HALF_WAY) Icons.Filled.Close else Icons.Filled.Add } }
                with(ToggleFloatingActionButtonDefaults) {
                    Icon(icon, contentDescription = null, modifier = Modifier.animateIcon({ checkedProgress }, size = iconSizeMedium()))
                }
            }
        }
    ) {
        AddMenuEntry(Icons.Filled.PersonAdd, R.string.contacts_add) { choose(onAddContact) }
        AddMenuEntry(Icons.Filled.GroupAdd, R.string.contactsadv_groups_add) { choose(onAddGroup) }
        AddMenuEntry(Icons.Filled.UploadFile, R.string.contacts_import_file) { choose(onOpenImport) }
    }
}

private const val HALF_WAY = 0.5f

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FloatingActionButtonMenuScope.AddMenuEntry(icon: ImageVector, label: Int, onClick: () -> Unit) {
    FloatingActionButtonMenuItem(onClick = onClick, icon = { Icon(icon, contentDescription = null) }, text = { Text(stringResource(label)) })
}

@Composable
private fun MoreMenu(onOpenGroups: () -> Unit, onOpenDuplicates: () -> Unit, onOpenImport: () -> Unit, onOpenSimImport: () -> Unit, onExportAll: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.contactsadv_menu_more)) }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, shape = MaterialTheme.shapes.medium) {
            MenuItem(R.string.contactsadv_menu_groups, onClick = { menu = false }, action = onOpenGroups)
            MenuItem(R.string.contactsadv_menu_duplicates, onClick = { menu = false }, action = onOpenDuplicates)
            MenuItem(R.string.contactsadv_menu_import, onClick = { menu = false }, action = onOpenImport)
            MenuItem(R.string.contacts_import_sim, onClick = { menu = false }, action = onOpenSimImport)
            MenuItem(R.string.contactsadv_menu_export_all, onClick = { menu = false }, action = onExportAll)
        }
    }
}

@Composable
private fun MenuItem(label: Int, onClick: () -> Unit, action: () -> Unit) {
    DropdownMenuItem(
        text = { Text(stringResource(label)) },
        onClick = {
            onClick()
            action()
        }
    )
}

@Composable
private fun GroupChips(groups: List<ContactGroup>, active: Long?, onChoose: (Long?) -> Unit) {
    val label = stringResource(R.string.contactsadv_filter_label)
    LazyRow(
        contentPadding = PaddingValues(horizontal = Spacing.Medium),
        horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = label }
    ) {
        item(key = "all") {
            ChoiceChip(label = stringResource(R.string.contactsadv_filter_all), selected = active == null, onClick = { onChoose(null) })
        }
        items(groups, key = { it.id }) { group ->
            ChoiceChip(label = group.title, selected = active == group.id, onClick = { onChoose(if (active == group.id) null else group.id) })
        }
    }
}

/** Position of every contact row inside its run of contacts (one letter), to round only the run's ends. */
private fun runPositions(rows: List<ListRow>): List<Pair<Int, Int>> {
    val result = MutableList(rows.size) { 0 to 1 }
    var start = 0
    while (start < rows.size) {
        if (rows[start] !is ListRow.Item) {
            start++
            continue
        }
        var end = start
        while (end < rows.size && rows[end] is ListRow.Item) end++
        for (i in start until end) result[i] = (i - start) to (end - start)
        start = end
    }
    return result
}

@Composable
internal fun ContactRows(content: ContactListContent, showIndex: Boolean, selection: Set<String>, onOpenContact: (String) -> Unit, onSelect: (String) -> Unit) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val withIndex = showIndex && content.indexLetters.size > 1
    val positions = remember(content.rows) { runPositions(content.rows) }
    val reserve = if (withIndex) IndexReserve else 0.dp
    Box(Modifier.fillMaxSize()) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = FabClearance)) {
            items(content.rows.size, key = { content.rows[it].key }) { i ->
                when (val row = content.rows[i]) {
                    is ListRow.Favorites -> FavoritesStrip(row.contacts, selection, onOpenContact, onSelect)
                    is ListRow.LetterHeader -> SectionHeader(row.letter, Modifier.padding(end = reserve))
                    is ListRow.Item -> ContactRow(
                        row = row,
                        position = positions[i],
                        selected = row.contact.lookupKey in selection,
                        endReserve = reserve,
                        onOpenContact = onOpenContact,
                        onSelect = onSelect
                    )
                }
            }
        }
        if (withIndex) {
            LetterIndex(
                letters = content.indexLetters,
                onSelect = { letter -> content.positions[letter]?.let { index -> scope.launch { listState.scrollToItem(index) } } },
                modifier = Modifier.align(Alignment.CenterEnd)
            )
        }
    }
}

/** The favourites, side by side with a large avatar each, above everybody else. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavoritesStrip(contacts: List<ContactSummary>, selection: Set<String>, onOpenContact: (String) -> Unit, onSelect: (String) -> Unit) {
    val selectLabel = stringResource(R.string.contactsadv_select_action)
    Column {
        SectionHeader(stringResource(R.string.contacts_favorites))
        LazyRow(contentPadding = PaddingValues(horizontal = Spacing.Small)) {
            items(contacts, key = { it.lookupKey }) { contact ->
                val name = contact.displayName.ifBlank { stringResource(R.string.contact_unnamed) }
                val picked = contact.lookupKey in selection
                Column(
                    modifier = Modifier
                        .width(FavoriteWidth)
                        .clip(MaterialTheme.shapes.medium)
                        .background(if (picked) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                        .semantics { selected = picked }
                        .combinedClickable(
                            role = Role.Button,
                            onLongClickLabel = selectLabel,
                            onLongClick = { onSelect(contact.lookupKey) },
                            onClick = { onOpenContact(contact.lookupKey) }
                        )
                        .padding(Spacing.Small),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Spacing.Small)
                ) {
                    ContactAvatar(name = name, photoUri = contact.photoThumbUri, size = FavoriteAvatar)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (picked) Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(Spacing.Medium))
                        Text(name, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

private val FavoriteWidth = 96.dp
private val FavoriteAvatar = 72.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContactRow(
    row: ListRow.Item,
    position: Pair<Int, Int>,
    selected: Boolean,
    endReserve: Dp,
    onOpenContact: (String) -> Unit,
    onSelect: (String) -> Unit
) {
    val contact = row.contact
    val name = contact.displayName.ifBlank { stringResource(R.string.contact_unnamed) }
    val selectLabel = stringResource(R.string.contactsadv_select_action)
    val favoriteState = stringResource(R.string.contactsadv_field_favorite)
    val color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer
    GroupedItem(index = position.first, count = position.second, color = color, modifier = Modifier.padding(end = endReserve)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = Spacing.RowHeight)
                .semantics {
                    this.selected = selected
                    if (contact.starred) stateDescription = favoriteState
                }
                .combinedClickable(
                    role = Role.Button,
                    onLongClickLabel = selectLabel,
                    onLongClick = { onSelect(contact.lookupKey) },
                    onClick = { onOpenContact(contact.lookupKey) }
                )
                .padding(horizontal = Spacing.Medium, vertical = Spacing.Small),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.Medium)
        ) {
            ContactAvatar(name = name, photoUri = contact.photoThumbUri, size = Spacing.MinTarget)
            Text(
                name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            when {
                selected -> Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                contact.starred -> Icon(Icons.Filled.Star, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
            }
        }
    }
}

/** Fast scroller: tap or drag over the letters to jump to that section. */
@Composable
private fun LetterIndex(letters: List<String>, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    // A touch shortcut only: TalkBack users scroll the list itself, so the strip is hidden from the accessibility tree.
    // Its letters ignore the font scale, otherwise 26 of them could never fit the screen height at large text sizes.
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1f)) {
        Column(
            modifier = modifier
                .fillMaxHeight()
                .width(IndexWidth)
                .clearAndSetSemantics {}
                .pointerInput(letters) {
                    detectTapGestures(onTap = { offset -> pickLetter(offset.y, size.height, letters, onSelect) })
                }
                .pointerInput(letters) {
                    detectVerticalDragGestures(
                        onDragStart = { offset -> pickLetter(offset.y, size.height, letters, onSelect) },
                        onVerticalDrag = { change, _ -> pickLetter(change.position.y, size.height, letters, onSelect) }
                    )
                },
            verticalArrangement = Arrangement.SpaceEvenly,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            letters.forEach { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) }
        }
    }
}

private fun pickLetter(y: Float, height: Int, letters: List<String>, onSelect: (String) -> Unit) {
    onSelect(letters[(y / height * letters.size).toInt().coerceIn(0, letters.lastIndex)])
}
