package com.alforjadigital.ultimatephone.sync

import com.alforjadigital.ultimatephone.core.sync.BrowserLogin
import com.alforjadigital.ultimatephone.core.sync.Credentials
import com.alforjadigital.ultimatephone.core.sync.ListMerge
import com.alforjadigital.ultimatephone.core.sync.ListSyncer
import com.alforjadigital.ultimatephone.core.sync.LocalLists
import com.alforjadigital.ultimatephone.core.sync.LoginStep
import com.alforjadigital.ultimatephone.core.sync.NextcloudEndpoint
import com.alforjadigital.ultimatephone.core.sync.SecretVault
import com.alforjadigital.ultimatephone.core.sync.SyncError
import com.alforjadigital.ultimatephone.core.sync.SyncException
import com.alforjadigital.ultimatephone.core.sync.SyncResult
import com.alforjadigital.ultimatephone.core.sync.WebDav
import com.alforjadigital.ultimatephone.core.sync.hasPendingChanges
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.HttpUrl

enum class SyncPhase { IDLE, SYNCING }

/** What the Sync screen shows. Never holds the password, not even sealed. */
data class SyncUiState(
    val enabled: Boolean = false,
    val serverUrl: String = "",
    val username: String = "",
    val hasPassword: Boolean = false,
    val phase: SyncPhase = SyncPhase.IDLE,
    val lastSyncAt: Long? = null,
    val lastError: SyncError? = null,
    /** Local changes not uploaded yet (made offline, or waiting for the debounce). */
    val pendingChanges: Boolean = false
) {
    val isConfigured: Boolean get() = serverUrl.isNotBlank() && username.isNotBlank() && hasPassword
}

/** Progress of a login, for the screen. The password is not in it. */
sealed interface SignInStep {
    data object CheckingServer : SignInStep

    data class WaitingForBrowser(val page: String) : SignInStep

    data object SignedIn : SignInStep

    data class Failed(val error: SyncError) : SignInStep
}

interface SyncRepository {
    val state: Flow<SyncUiState>

    /** Logs in to [serverUrl] in the browser. Once logged in, the account is saved and sync is on. Stops when not collected. */
    fun signIn(serverUrl: String): Flow<SignInStep>

    /** Saves an account that comes from a backup. Fails with a typed error when the address is not https. */
    suspend fun saveAccount(account: Credentials): SyncResult

    suspend fun setEnabled(enabled: Boolean)

    suspend fun isEnabled(): Boolean

    /** Syncs now, whether or not background sync is on. */
    suspend fun syncNow(): SyncResult

    /** Background entry point: does nothing unless sync is on and set up. */
    suspend fun syncIfEnabled(): SyncResult?

    /** Recomputes [SyncUiState.pendingChanges]. */
    suspend fun refreshPending(): Boolean

    /** Forgets the account and closes its session on the server, if this phone opened it. */
    suspend fun forget()

    /** Credentials for the backup section; null when none are saved or the password cannot be read. */
    suspend fun credentials(): Credentials?
}

fun interface WebDavFactory {
    fun create(root: HttpUrl, credentials: Credentials): WebDav
}

class DefaultSyncRepository(
    private val settings: SyncSettings,
    private val vault: SecretVault,
    private val lists: LocalLists,
    private val davFactory: WebDavFactory,
    private val login: BrowserLogin,
    private val clock: () -> Long = System::currentTimeMillis,
    private val retentionMs: Long = ListMerge.DEFAULT_TOMBSTONE_RETENTION_MS
) : SyncRepository {
    private val mutex = Mutex()
    private val syncing = MutableStateFlow(false)
    private val pending = MutableStateFlow(false)

    override val state: Flow<SyncUiState> = combine(settings.stored, syncing, pending) { s, busy, dirty ->
        SyncUiState(
            enabled = s.enabled,
            serverUrl = s.serverUrl,
            username = s.username,
            hasPassword = s.sealedPassword != null,
            phase = if (busy) SyncPhase.SYNCING else SyncPhase.IDLE,
            lastSyncAt = s.lastSyncAt,
            lastError = s.lastError,
            pendingChanges = dirty
        )
    }

    override fun signIn(serverUrl: String): Flow<SignInStep> = login.logIn(serverUrl).map { step ->
        when (step) {
            LoginStep.CheckingServer -> SignInStep.CheckingServer
            is LoginStep.WaitingForBrowser -> SignInStep.WaitingForBrowser(step.page)
            is LoginStep.Failed -> SignInStep.Failed(step.error)
            is LoginStep.LoggedIn -> signedIn(step.credentials)
        }
    }

    private suspend fun signedIn(account: Credentials): SignInStep {
        val previous = ownSession()
        val saved = save(account, ownSession = true)
        saved.error?.let {
            login.logOut(account)
            return SignInStep.Failed(it)
        }
        settings.setEnabled(true)
        previous?.let { login.logOut(it) }
        return SignInStep.SignedIn
    }

    override suspend fun saveAccount(account: Credentials): SyncResult = save(account, ownSession = false)

    private suspend fun save(account: Credentials, ownSession: Boolean): SyncResult = try {
        NextcloudEndpoint.davRoot(account.serverUrl, account.userId)
        val sealed = vault.seal(account.password)
        settings.saveAccount(account.serverUrl.trim(), account.username.trim(), account.userId.trim(), sealed, ownSession)
        SyncResult()
    } catch (e: SyncException) {
        SyncResult(error = e.error, detail = e.message)
    }

    /** The saved account if its session was opened by this phone. */
    private suspend fun ownSession(): Credentials? = if (settings.stored.first().ownSession) credentials() else null

    override suspend fun setEnabled(enabled: Boolean) = settings.setEnabled(enabled)

    override suspend fun isEnabled(): Boolean = settings.stored.first().enabled

    override suspend fun syncNow(): SyncResult = mutex.withLock {
        syncing.value = true
        try {
            val result = runSync()
            if (result.isSuccess) settings.recordSuccess(clock()) else settings.recordError(result.error!!, result.detail)
            result
        } finally {
            syncing.value = false
            refreshPending()
        }
    }

    override suspend fun syncIfEnabled(): SyncResult? {
        val s = settings.stored.first()
        return if (s.enabled && s.isConfigured) syncNow() else null
    }

    override suspend fun refreshPending(): Boolean {
        val dirty = hasPendingChanges(lists, settings)
        pending.value = dirty
        return dirty
    }

    override suspend fun forget() {
        val session = ownSession()
        mutex.withLock {
            settings.clear()
            pending.value = false
        }
        session?.let { login.logOut(it) }
    }

    override suspend fun credentials(): Credentials? {
        val s = settings.stored.first()
        val password = s.sealedPassword?.let(vault::open) ?: return null
        return Credentials(s.serverUrl, s.username, password, s.userId ?: s.username)
    }

    private suspend fun runSync(): SyncResult {
        val syncer = try {
            syncer() ?: return SyncResult(error = SyncError.NOT_CONFIGURED)
        } catch (e: SyncException) {
            return SyncResult(error = e.error, detail = e.message)
        }
        return syncer.syncAll()
    }

    /** A syncer for the saved account, or null when there is none. Throws [SyncException] for an unusable address or password. */
    private suspend fun syncer(): ListSyncer? {
        val s = settings.stored.first()
        if (!s.isConfigured) return null
        val account = credentials() ?: throw SyncException(SyncError.CREDENTIALS_UNAVAILABLE)
        val dav = davFactory.create(NextcloudEndpoint.davRoot(account.serverUrl, account.userId), account)
        return ListSyncer(dav, lists, settings, clock = clock, tombstoneRetentionMs = retentionMs)
    }
}
