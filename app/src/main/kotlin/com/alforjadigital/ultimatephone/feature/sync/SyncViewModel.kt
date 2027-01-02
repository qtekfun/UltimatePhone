package com.alforjadigital.ultimatephone.feature.sync

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alforjadigital.ultimatephone.core.sync.SyncCounters
import com.alforjadigital.ultimatephone.core.sync.SyncError
import com.alforjadigital.ultimatephone.sync.SignInStep
import com.alforjadigital.ultimatephone.sync.SyncRepository
import com.alforjadigital.ultimatephone.sync.SyncUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Outcome of the last sync the user asked for on the screen. */
sealed interface SyncAction {
    data object None : SyncAction

    data object Syncing : SyncAction

    data class Done(val counters: SyncCounters) : SyncAction

    data class Failed(val error: SyncError) : SyncAction
}

data class SyncScreenState(
    val sync: SyncUiState = SyncUiState(),
    val server: String = "",
    /** The login in progress, or how the last one ended; null when there is none. */
    val login: SignInStep? = null,
    val action: SyncAction = SyncAction.None
) {
    val loggingIn: Boolean get() = login == SignInStep.CheckingServer || login is SignInStep.WaitingForBrowser
}

@HiltViewModel
class SyncViewModel @Inject constructor(private val repository: SyncRepository) : ViewModel() {
    private val server = MutableStateFlow("")
    private val login = MutableStateFlow<SignInStep?>(null)
    private val action = MutableStateFlow<SyncAction>(SyncAction.None)
    private var loginJob: Job? = null

    val state: StateFlow<SyncScreenState> = combine(repository.state, server, login, action, ::SyncScreenState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SyncScreenState())

    fun setServer(value: String) {
        server.value = value
        login.value = null
    }

    /** Logs in to the typed server, or again to [serverUrl]. The first sync follows. */
    fun signIn(serverUrl: String = server.value) {
        loginJob?.cancel()
        action.value = SyncAction.None
        loginJob = viewModelScope.launch {
            repository.signIn(serverUrl).collect { step ->
                login.value = step
                if (step == SignInStep.SignedIn) {
                    server.value = ""
                    syncNow()
                }
            }
        }
    }

    /** Stops waiting for the browser; the login page expires by itself. */
    fun cancelSignIn() {
        loginJob?.cancel()
        login.value = null
    }

    /** The screen has acted on the login that ended well. */
    fun signInSeen() {
        login.value = null
    }

    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setEnabled(enabled) }
    }

    fun syncNow() {
        action.value = SyncAction.Syncing
        viewModelScope.launch {
            val result = repository.syncNow()
            action.value = if (result.isSuccess) SyncAction.Done(result.counters) else SyncAction.Failed(result.error ?: SyncError.UNKNOWN)
        }
    }

    fun forget() {
        cancelSignIn()
        viewModelScope.launch {
            repository.forget()
            action.value = SyncAction.None
        }
    }

    fun refreshPending() {
        viewModelScope.launch { repository.refreshPending() }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
