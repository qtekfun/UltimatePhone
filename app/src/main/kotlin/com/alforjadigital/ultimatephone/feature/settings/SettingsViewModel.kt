package com.alforjadigital.ultimatephone.feature.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alforjadigital.ultimatephone.contacts.ContactsIcon
import com.alforjadigital.ultimatephone.core.designsystem.ThemeMode
import com.alforjadigital.ultimatephone.core.recording.RecordingCapability
import com.alforjadigital.ultimatephone.core.telecom.CapabilityProbe
import com.alforjadigital.ultimatephone.core.telecom.DeviceCapabilities
import com.alforjadigital.ultimatephone.core.telecom.RegionProvider
import com.alforjadigital.ultimatephone.core.telecom.RoleController
import com.alforjadigital.ultimatephone.core.telecom.SimAccount
import com.alforjadigital.ultimatephone.core.telecom.SimRepository
import com.alforjadigital.ultimatephone.recording.RecordingSettings
import com.alforjadigital.ultimatephone.settings.SettingsRepository
import com.alforjadigital.ultimatephone.settings.UserSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SettingsUiState(
    val settings: UserSettings = UserSettings(),
    val sims: List<SimAccount> = emptyList(),
    val isDefaultPhoneApp: Boolean = false,
    val phoneRoleAvailable: Boolean = true,
    val effectiveRegion: String = "",
    val capabilities: DeviceCapabilities? = null,
    /** Whether this phone can record calls at all; false hides the recording feature so the user is not misled. */
    val recordingAvailable: Boolean = true,
    /** Whether Contacts has its own icon on the home screen. */
    val contactsIconShown: Boolean = true
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: SettingsRepository,
    private val recordingSettings: RecordingSettings,
    private val simRepository: SimRepository,
    private val roles: RoleController,
    private val regions: RegionProvider,
    private val contactsIcon: ContactsIcon
) : ViewModel() {
    private val _state = MutableStateFlow(SettingsUiState())
    val state: StateFlow<SettingsUiState> get() = _state

    init {
        viewModelScope.launch {
            repository.settings.collect { refresh(it) }
        }
        viewModelScope.launch {
            // The recording feature is hidden once the phone is known to block recording (capability unavailable).
            recordingSettings.config.collect { config ->
                _state.value = _state.value.copy(recordingAvailable = config.capability != RecordingCapability.UNAVAILABLE)
            }
        }
    }

    /** Re-reads what can change while the app is away (role, SIMs, permissions). */
    fun refresh(settings: UserSettings = repository.settings.value) {
        _state.value = SettingsUiState(
            settings = settings,
            sims = simRepository.accounts(),
            isDefaultPhoneApp = roles.isDefaultDialer(),
            phoneRoleAvailable = roles.isDialerRoleAvailable(),
            effectiveRegion = regions.defaultRegion(),
            capabilities = _state.value.capabilities,
            recordingAvailable = _state.value.recordingAvailable,
            contactsIconShown = contactsIcon.isShown()
        )
    }

    fun runDiagnostics() {
        viewModelScope.launch {
            val caps = withContext(Dispatchers.Default) { CapabilityProbe.run(context, simRepository) }
            _state.value = _state.value.copy(capabilities = caps)
        }
    }

    fun setTheme(mode: ThemeMode) = viewModelScope.launch { repository.setThemeMode(mode) }

    fun setUseSystemColors(enabled: Boolean) = viewModelScope.launch { repository.setUseSystemColors(enabled) }

    fun setLockPortrait(enabled: Boolean) = viewModelScope.launch { repository.setLockPortrait(enabled) }

    fun setSlideToAnswer(enabled: Boolean) = viewModelScope.launch { repository.setSlideToAnswer(enabled) }

    fun setContactsIconShown(shown: Boolean) {
        contactsIcon.setShown(shown)
        _state.value = _state.value.copy(contactsIconShown = shown)
    }

    fun setDefaultSim(key: String?) = viewModelScope.launch { repository.setDefaultSim(key) }

    fun setRegion(region: String?) = viewModelScope.launch { repository.setRegionOverride(region) }
}
