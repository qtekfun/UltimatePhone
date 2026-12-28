package com.alforjadigital.ultimatephone.feature.contacts

import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alforjadigital.ultimatephone.core.designsystem.BannerKind
import com.alforjadigital.ultimatephone.core.designsystem.EmptyState
import com.alforjadigital.ultimatephone.core.designsystem.InfoBanner
import com.alforjadigital.ultimatephone.core.designsystem.PermissionGate
import com.alforjadigital.ultimatephone.core.designsystem.RadioRow
import com.alforjadigital.ultimatephone.core.designsystem.ScreenScaffold
import com.alforjadigital.ultimatephone.core.designsystem.SettingsGroup
import com.alforjadigital.ultimatephone.core.designsystem.Spacing
import com.alforjadigital.ultimatephone.core.designsystem.SwitchRow
import com.alforjadigital.ultimatephone.core.designsystem.UiAction

/** What the import screen says about where the contacts come from. */
private class ImportTexts(val title: Int, val again: Int, val idle: Int, val reading: Int, val unreadable: Int, val none: Int, val failed: Int)

private val FileTexts = ImportTexts(
    title = R.string.contactsadv_import_title,
    again = R.string.contactsadv_import_pick,
    idle = R.string.design2_import_idle_body,
    reading = R.string.contactsadv_import_reading,
    unreadable = R.string.contactsadv_import_read_failed,
    none = R.string.contactsadv_import_none,
    failed = R.string.design2_import_failed_body
)

private val SimTexts = ImportTexts(
    title = R.string.contacts_import_sim,
    again = R.string.contacts_import_sim_again,
    idle = R.string.contacts_import_sim_failed_body,
    reading = R.string.contacts_import_sim_reading,
    unreadable = R.string.contacts_import_sim_unreadable,
    none = R.string.contacts_import_sim_none,
    failed = R.string.contacts_import_sim_failed_body
)

/** Adds the contacts of a file, [file] or the one the user chooses, or with [fromSim] those of the SIM cards. */
@Composable
fun VCardImportScreen(onClose: () -> Unit, file: Uri? = null, fromSim: Boolean = false) {
    PermissionGate(
        permissions = listOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS),
        rationale = stringResource(R.string.contacts_permission_rationale),
        buttonLabel = stringResource(R.string.contacts_permission_button),
        icon = Icons.Filled.UploadFile
    ) {
        VCardImportContentScreen(onClose, file, fromSim)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun VCardImportContentScreen(onClose: () -> Unit, file: Uri?, fromSim: Boolean, viewModel: VCardImportViewModel = hiltViewModel()) {
    val texts = if (fromSim) SimTexts else FileTexts
    val state by viewModel.state.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.load(uri)
    }
    val start = { if (fromSim) viewModel.loadSim() else picker.launch(VCARD_PICKER_TYPES) }
    val pick = UiAction(stringResource(texts.again)) { start() }
    // Read the SIM or the file another app gave, or open the picker straight away the first time; the buttons below reopen it.
    LaunchedEffect(Unit) {
        if (!viewModel.pickerOpened) {
            viewModel.pickerOpened = true
            if (file != null) viewModel.load(file) else start()
        }
    }

    ScreenScaffold(title = stringResource(texts.title), onBack = onClose) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (val current = state) {
                ImportState.Idle -> Centered {
                    EmptyState(
                        icon = Icons.Filled.UploadFile,
                        title = stringResource(texts.title),
                        body = stringResource(texts.idle),
                        action = pick
                    )
                }
                ImportState.Reading -> Centered { Busy(texts.reading) }
                ImportState.Importing -> Centered { Busy(R.string.contactsadv_import_importing) }
                is ImportState.Failed -> Centered {
                    EmptyState(
                        icon = Icons.Filled.ErrorOutline,
                        title = stringResource(if (current.unreadable) texts.unreadable else texts.none),
                        body = stringResource(texts.failed),
                        action = pick
                    )
                }
                is ImportState.Preview -> PreviewBody(current.preview, viewModel)
                is ImportState.Done -> Centered {
                    EmptyState(
                        icon = Icons.Filled.CheckCircle,
                        title = stringResource(R.string.contactsadv_import_done_title),
                        body = summaryText(current.summary),
                        action = UiAction(stringResource(R.string.contactsadv_import_close), onClose),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
            }
        }
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.Medium),
        verticalArrangement = Arrangement.spacedBy(Spacing.Medium, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        content()
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Busy(label: Int) {
    LoadingIndicator()
    Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

/** One line per figure, as before; the ones that are zero are left out. */
@Composable
private fun summaryText(summary: ImportSummary): String = buildList {
    add(stringResource(R.string.contactsadv_import_done_imported, summary.imported))
    if (summary.skippedDuplicates > 0) add(stringResource(R.string.contactsadv_import_done_dups, summary.skippedDuplicates))
    if (summary.invalid > 0) add(stringResource(R.string.contactsadv_import_done_invalid, summary.invalid))
    if (summary.failed > 0) add(stringResource(R.string.contactsadv_import_done_failed, summary.failed))
}.joinToString("\n")

@Composable
private fun PreviewBody(preview: ImportPreview, viewModel: VCardImportViewModel) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = Spacing.Large),
        verticalArrangement = Arrangement.spacedBy(Spacing.Medium)
    ) {
        val notes = buildList {
            if (preview.invalid > 0) add(pluralStringResource(R.plurals.contactsadv_import_invalid, preview.invalid, preview.invalid))
            if (preview.duplicates.isNotEmpty()) {
                add(pluralStringResource(R.plurals.contactsadv_import_dups, preview.duplicates.size, preview.duplicates.size))
            }
        }
        InfoBanner(
            kind = BannerKind.Info,
            title = pluralStringResource(R.plurals.contactsadv_import_found, preview.contacts.size, preview.contacts.size),
            body = notes.joinToString("\n").ifEmpty { null },
            modifier = Modifier.padding(horizontal = Spacing.Medium)
        )
        if (preview.duplicates.isNotEmpty()) {
            SettingsGroup(modifier = Modifier.padding(horizontal = Spacing.Medium)) {
                SwitchRow(
                    title = stringResource(R.string.contactsadv_import_skip_dups),
                    checked = preview.skipDuplicates,
                    onCheckedChange = viewModel::setSkipDuplicates
                )
            }
        }
        if (preview.accounts.size > 1) {
            SettingsGroup(title = stringResource(R.string.contactsadv_import_account), modifier = Modifier.padding(horizontal = Spacing.Medium)) {
                preview.accounts.forEach { account ->
                    RadioRow(
                        title = accountText(context, account),
                        selected = account == preview.account,
                        onClick = { viewModel.chooseAccount(account) }
                    )
                }
            }
        }
        Button(
            onClick = viewModel::import,
            enabled = preview.toImport.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.Medium).heightIn(min = Spacing.MinTarget)
        ) {
            Text(pluralStringResource(R.plurals.contactsadv_import_action, preview.toImport.size, preview.toImport.size))
        }
    }
}
