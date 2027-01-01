package com.alforjadigital.ultimatephone.feature.sync

import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alforjadigital.ultimatephone.R
import com.alforjadigital.ultimatephone.core.designsystem.BannerKind
import com.alforjadigital.ultimatephone.core.designsystem.ConfirmDialog
import com.alforjadigital.ultimatephone.core.designsystem.InfoBanner
import com.alforjadigital.ultimatephone.core.designsystem.ScreenScaffold
import com.alforjadigital.ultimatephone.core.designsystem.SettingsGroup
import com.alforjadigital.ultimatephone.core.designsystem.SettingsRow
import com.alforjadigital.ultimatephone.core.designsystem.Spacing
import com.alforjadigital.ultimatephone.core.designsystem.SwitchRow
import com.alforjadigital.ultimatephone.core.designsystem.UiAction
import com.alforjadigital.ultimatephone.core.sync.SyncError
import com.alforjadigital.ultimatephone.sync.SignInStep
import com.alforjadigital.ultimatephone.sync.SyncPhase

private val GroupModifier = Modifier.padding(horizontal = Spacing.Medium)

@StringRes
internal fun syncErrorText(error: SyncError): Int = when (error) {
    SyncError.NOT_CONFIGURED -> R.string.sync_error_not_configured
    SyncError.INVALID_URL -> R.string.sync_error_invalid_url
    SyncError.INSECURE_URL -> R.string.sync_error_insecure_url
    SyncError.AUTH -> R.string.sync_error_auth
    SyncError.NETWORK -> R.string.sync_error_network
    SyncError.TLS -> R.string.sync_error_tls
    SyncError.CONFLICT_EXHAUSTED -> R.string.sync_error_conflict
    SyncError.SERVER_TOO_OLD -> R.string.sync_error_server_old
    SyncError.REMOTE_CORRUPT -> R.string.sync_error_remote_corrupt
    SyncError.CREDENTIALS_UNAVAILABLE -> R.string.sync_error_credentials
    SyncError.NOT_NEXTCLOUD -> R.string.sync_error_not_nextcloud
    SyncError.LOGIN_EXPIRED -> R.string.sync_error_login_expired
    SyncError.UNKNOWN -> R.string.sync_error_unknown
}

/** Settings > Nextcloud sync. */
@Composable
fun SyncRoute(onBack: () -> Unit, viewModel: SyncViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.refreshPending() }
    var confirmForget by remember { mutableStateOf(false) }

    ScreenScaffold(title = stringResource(R.string.sync_title), onBack = onBack) { padding ->
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(padding).padding(bottom = Spacing.Medium),
            verticalArrangement = Arrangement.spacedBy(Spacing.Medium)
        ) {
            InfoBanner(kind = BannerKind.Info, title = stringResource(R.string.sync_intro), modifier = GroupModifier)
            if (state.sync.isConfigured) {
                AccountSection(state, viewModel)
                ActionMessage(state.action, GroupModifier)
                StatusSection(state, viewModel)
                SettingsGroup(modifier = GroupModifier) {
                    SettingsRow(
                        title = stringResource(R.string.sync_forget),
                        icon = Icons.Filled.LinkOff,
                        onClick = { confirmForget = true },
                        trailing = {}
                    )
                }
            } else {
                SettingsGroup(modifier = GroupModifier) {
                    Column(Modifier.padding(Spacing.Medium), verticalArrangement = Arrangement.spacedBy(Spacing.Small)) { SignIn(state, viewModel) }
                }
            }
        }
    }

    if (confirmForget) {
        ConfirmDialog(
            title = stringResource(R.string.sync_forget_title),
            body = stringResource(R.string.sync_forget_message),
            confirmLabel = stringResource(R.string.sync_forget_confirm),
            dismissLabel = stringResource(R.string.sync_cancel),
            onConfirm = viewModel::forget,
            onDismiss = { confirmForget = false },
            destructive = true
        )
    }
}

/**
 * Connects a Nextcloud account in the first-run guide, and calls [onDone] once the user has logged in. "Not now" calls
 * [onSkip] (by default [onDone]). [scrollable] is false when a parent already scrolls (a nested scroll would crash on
 * unbounded height).
 */
@Composable
fun NextcloudSetupContent(
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    onSkip: () -> Unit = onDone,
    scrollable: Boolean = true,
    viewModel: SyncViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(state.login) {
        if (state.login == SignInStep.SignedIn) {
            viewModel.signInSeen() // Coming back to this step must not leave it again.
            done()
        }
    }
    val scrollModifier = if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier
    Column(modifier = modifier.then(scrollModifier), verticalArrangement = Arrangement.spacedBy(Spacing.Medium)) {
        Text(stringResource(R.string.sync_setup_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        Text(stringResource(R.string.sync_setup_intro), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.sync_intro), style = MaterialTheme.typography.bodyMedium)
        SignIn(state, viewModel)
        if (!state.loggingIn) TextButton(onClick = onSkip) { Text(stringResource(R.string.sync_skip)) }
    }
}

/** The address of the server and the button that opens its login page. */
@Composable
private fun SignIn(state: SyncScreenState, viewModel: SyncViewModel) {
    OutlinedTextField(
        value = state.server,
        onValueChange = viewModel::setServer,
        label = { Text(stringResource(R.string.sync_server_label)) },
        placeholder = { Text(stringResource(R.string.sync_server_placeholder)) },
        supportingText = { Text(stringResource(R.string.sync_server_help)) },
        singleLine = true,
        enabled = !state.loggingIn,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { if (state.server.isNotBlank()) viewModel.signIn() }),
        modifier = Modifier.fillMaxWidth()
    )
    LoginProgress(state.login, viewModel, Modifier)
    if (!state.loggingIn) {
        Button(onClick = { viewModel.signIn() }, enabled = state.server.isNotBlank(), modifier = Modifier.heightIn(min = Spacing.MinTarget)) {
            Text(stringResource(R.string.sync_sign_in))
        }
    }
}

/** What the login is doing. It opens the page of the server once; the button opens it again. */
@Composable
private fun LoginProgress(step: SignInStep?, viewModel: SyncViewModel, modifier: Modifier) {
    val browser = LocalUriHandler.current
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    val page = (step as? SignInStep.WaitingForBrowser)?.page
    LaunchedEffect(page) {
        if (page != null && page != opened) {
            opened = page
            runCatching { browser.openUri(page) }
        }
    }
    val cancel = UiAction(stringResource(R.string.sync_cancel), viewModel::cancelSignIn)
    when (step) {
        null, SignInStep.SignedIn -> Unit
        SignInStep.CheckingServer ->
            InfoBanner(kind = BannerKind.Info, title = stringResource(R.string.sync_checking), action = cancel, modifier = modifier, liveRegion = true)
        is SignInStep.WaitingForBrowser -> InfoBanner(
            kind = BannerKind.Info,
            title = stringResource(R.string.sync_waiting_title),
            body = stringResource(R.string.sync_waiting_body),
            action = UiAction(stringResource(R.string.sync_open_browser)) { runCatching { browser.openUri(step.page) } },
            secondaryAction = cancel,
            modifier = modifier,
            liveRegion = true
        )
        is SignInStep.Failed ->
            InfoBanner(kind = BannerKind.Error, title = stringResource(syncErrorText(step.error)), modifier = modifier, liveRegion = true)
    }
}

/** Who is connected, and the way back in when the server no longer accepts this phone. */
@Composable
private fun AccountSection(state: SyncScreenState, viewModel: SyncViewModel) {
    val sync = state.sync
    SettingsGroup(modifier = GroupModifier) {
        SettingsRow(title = sync.username, summary = sync.serverUrl, icon = Icons.Filled.AccountCircle)
    }
    LoginProgress(state.login, viewModel, GroupModifier)
    if (!state.loggingIn && (sync.lastError == SyncError.AUTH || sync.lastError == SyncError.CREDENTIALS_UNAVAILABLE)) {
        Button(onClick = { viewModel.signIn(sync.serverUrl) }, modifier = GroupModifier.heightIn(min = Spacing.MinTarget)) {
            Text(stringResource(R.string.sync_sign_in_again))
        }
    }
}

@Composable
private fun ActionMessage(action: SyncAction, modifier: Modifier) {
    // Progress, success and failure appear under the buttons: TalkBack announces them by itself.
    when (action) {
        SyncAction.None -> Unit
        SyncAction.Syncing -> InfoBanner(kind = BannerKind.Info, title = stringResource(R.string.sync_syncing), modifier = modifier, liveRegion = true)
        is SyncAction.Done -> InfoBanner(
            kind = BannerKind.Success,
            title = stringResource(R.string.sync_result, action.counters.pulled, action.counters.pushed),
            body = if (action.counters.badLines > 0) {
                pluralStringResource(R.plurals.sync_bad_lines, action.counters.badLines, action.counters.badLines)
            } else {
                null
            },
            modifier = modifier,
            liveRegion = true
        )
        // The "last problem" under the status says why.
        is SyncAction.Failed -> Unit
    }
}

@Composable
private fun StatusSection(state: SyncScreenState, viewModel: SyncViewModel) {
    val sync = state.sync
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.Medium)) {
        SettingsGroup(modifier = GroupModifier) {
            SwitchRow(
                title = stringResource(R.string.sync_enable),
                summary = stringResource(R.string.sync_enable_summary),
                icon = Icons.Filled.Sync,
                checked = sync.enabled,
                onCheckedChange = viewModel::setEnabled,
                enabled = sync.isConfigured
            )
            val last = sync.lastSyncAt
            SettingsRow(
                title = if (last == null) {
                    stringResource(R.string.sync_never)
                } else {
                    stringResource(R.string.sync_last_sync, DateUtils.getRelativeTimeSpanString(last, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS))
                },
                icon = Icons.Filled.Schedule
            )
            if (sync.pendingChanges) SettingsRow(title = stringResource(R.string.sync_pending), icon = Icons.Filled.PendingActions)
            SettingsRow(
                title = stringResource(if (sync.phase == SyncPhase.SYNCING) R.string.sync_syncing else R.string.sync_now),
                icon = Icons.Filled.Refresh,
                enabled = sync.isConfigured && sync.phase == SyncPhase.IDLE,
                onClick = viewModel::syncNow,
                trailing = {}
            )
        }
        sync.lastError?.let { error ->
            InfoBanner(
                kind = BannerKind.Error,
                title = stringResource(R.string.sync_error_title),
                body = stringResource(syncErrorText(error)),
                modifier = GroupModifier,
                liveRegion = true
            )
        }
    }
}
