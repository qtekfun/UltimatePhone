package com.alforjadigital.ultimatephone.feature.dialer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alforjadigital.ultimatephone.core.contacts.ContactsRepository
import com.alforjadigital.ultimatephone.core.contacts.DialerSuggestion
import com.alforjadigital.ultimatephone.core.phonenumber.PhoneNormalizer
import com.alforjadigital.ultimatephone.core.phonenumber.e164OrNull
import com.alforjadigital.ultimatephone.core.telecom.CallPlacer
import com.alforjadigital.ultimatephone.core.telecom.EmergencyNumbers
import com.alforjadigital.ultimatephone.core.telecom.PostDial
import com.alforjadigital.ultimatephone.core.telecom.RegionProvider
import com.alforjadigital.ultimatephone.core.telecom.RoleController
import com.alforjadigital.ultimatephone.core.telecom.SecretCodes
import com.alforjadigital.ultimatephone.core.telecom.SimAccount
import com.alforjadigital.ultimatephone.core.telecom.SimRepository
import com.alforjadigital.ultimatephone.data.BusinessHit
import com.alforjadigital.ultimatephone.data.BusinessNameSearch
import com.alforjadigital.ultimatephone.data.BusinessSuggestions
import com.alforjadigital.ultimatephone.settings.SettingsRepository
import com.alforjadigital.ultimatephone.settings.SimChooser
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DialerUiState(
    val number: String = "",
    val displayNumber: String = "",
    val suggestions: List<DialerSuggestion> = emptyList(),
    /** Businesses whose name matches what is typed; shown after the contacts. */
    val businessSuggestions: List<BusinessHit> = emptyList(),
    val sims: List<SimAccount> = emptyList(),
    /** The SIM the next call will use; null when the system decides. */
    val selectedSimKey: String? = null,
    val needsDefaultPhoneApp: Boolean = false
)

/** One-off things the keypad has to tell the user. */
sealed interface DialerEvent {
    /** A secret code was typed but the system did not let the app pass it on. */
    data object SecretCodeRefused : DialerEvent
}

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class DialerViewModel @Inject constructor(
    private val contacts: ContactsRepository,
    private val simRepository: SimRepository,
    private val settings: SettingsRepository,
    private val callPlacer: CallPlacer,
    private val normalizer: PhoneNormalizer,
    private val regions: RegionProvider,
    private val roles: RoleController,
    private val businessSearch: BusinessNameSearch,
    private val emergency: EmergencyNumbers,
    private val secretCodes: SecretCodes
) : ViewModel() {
    private val eventChannel = Channel<DialerEvent>(Channel.BUFFERED)
    val events: Flow<DialerEvent> = eventChannel.receiveAsFlow()

    private val number = MutableStateFlow("")
    private val explicitSimKey = MutableStateFlow<String?>(null)
    private val sims = MutableStateFlow(emptyList<SimAccount>())
    private val needsRole = MutableStateFlow(false)

    private class Suggested(val contacts: List<DialerSuggestion> = emptyList(), val businesses: List<BusinessHit> = emptyList())

    // Typing is bursty: wait a moment so a fast burst of keys searches once, and a newer key cancels the search in flight
    // (mapLatest). The contacts index is built once and kept (SystemContactsRepository), the business search is one FTS
    // query per pack; both are bounded in size, and everything runs off the main thread.
    private val suggestions = number.debounce { if (it.isEmpty()) 0L else SUGGEST_DEBOUNCE_MS }.mapLatest { typed ->
        val digits = DialerInput.searchDigits(typed)
        if (digits.isEmpty() || typed.any { it == '*' || it == '#' } || PostDial.hasPostDial(typed)) {
            Suggested()
        } else {
            val found = contacts.suggest(digits)
            // Businesses come after the contacts, and never replace one.
            val businesses = BusinessSuggestions.withoutContacts(businessSearch.searchT9(digits, MAX_BUSINESS_SUGGESTIONS), found.map { it.number })
            Suggested(found, businesses)
        }
    }.flowOn(Dispatchers.Default)

    val state: StateFlow<DialerUiState> = combine(number, suggestions, sims, explicitSimKey, settings.settings) {
            typed,
            suggested,
            available,
            explicit,
            prefs
        ->
        val region = regions.defaultRegion()
        val remembered = normalizer.normalize(PostDial.networkPart(typed), region).e164OrNull()?.let { prefs.simByNumber[it] }
        DialerUiState(
            number = typed,
            displayNumber = displayOf(typed, region),
            suggestions = suggested.contacts,
            businessSuggestions = suggested.businesses,
            sims = available,
            selectedSimKey = if (available.size > 1) SimChooser.choose(explicit, remembered, prefs.defaultSimKey, available.map { it.key }.toSet()) else null
        )
    }.combine(needsRole) { ui, role -> ui.copy(needsDefaultPhoneApp = role) }
        // Normalising and formatting the typed number is libphonenumber work: not on the main thread.
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), DialerUiState())

    init {
        refresh()
    }

    /** Re-reads what can change while the app is away: SIMs (permission granted) and the phone role. */
    fun refresh() {
        // Both calls are binder round trips to system services, so they do not run on the main thread.
        viewModelScope.launch(Dispatchers.Default) {
            sims.value = simRepository.accounts()
            needsRole.value = roles.isDialerRoleAvailable() && !roles.isDefaultDialer()
        }
    }

    fun setNumber(value: String) {
        number.value = DialerInput.sanitizePaste(value)
    }

    /** The number formatted for reading; the pause and wait digits after it are shown as typed. */
    private fun displayOf(typed: String, region: String?): String {
        val network = PostDial.networkPart(typed)
        val formatted = if (network.length > MIN_FORMAT_LENGTH) normalizer.formatForDisplay(network, region) else network
        return formatted + typed.substring(network.length)
    }

    fun press(key: Char) {
        number.update { DialerInput.append(it, key) }
        // As in the stock keypad, a secret code is passed on as soon as its last key is typed, without calling.
        DialerInput.secretCode(number.value)?.let { code ->
            number.value = ""
            if (!secretCodes.send(code)) eventChannel.trySend(DialerEvent.SecretCodeRefused)
        }
    }

    /** Long press: "+", a pause or a wait (see [DialerInput.longPress]). @return true when it was 1 and should call the voicemail. */
    fun longPress(key: Char): Boolean {
        if (key == '1' && number.value.isEmpty()) return true
        number.update { DialerInput.longPress(it, key) }
        return false
    }

    /** Calls the voicemail on the SIM the keypad shows. */
    fun callVoicemail(): Boolean = callPlacer.callVoicemail(state.value.selectedSimKey?.let { key -> sims.value.firstOrNull { it.key == key } })

    fun backspace() = number.update { DialerInput.backspace(it) }

    fun clear() {
        number.value = ""
    }

    fun paste(text: String) {
        number.value = DialerInput.sanitizePaste(text)
    }

    fun selectSim(key: String) {
        explicitSimKey.value = key
    }

    /** Calls the typed number. @return false when there is nothing to call or the call could not be started. */
    fun call(): Boolean {
        val typed = number.value
        if (typed.isBlank()) return false
        val available = sims.value
        val sim = if (emergency.isEmergency(typed) || available.size < 2) {
            null
        } else {
            available.firstOrNull { it.key == state.value.selectedSimKey }
        }
        val explicit = explicitSimKey.value
        val e164 = normalizer.normalize(PostDial.networkPart(typed), regions.defaultRegion()).e164OrNull()
        if (explicit != null && e164 != null) viewModelScope.launch { settings.rememberSim(e164, explicit) }
        return callPlacer.placeCall(typed, sim)
    }

    fun callSuggestion(suggestion: DialerSuggestion): Boolean {
        number.value = DialerInput.sanitizePaste(suggestion.number)
        return call()
    }

    fun callBusiness(hit: BusinessHit): Boolean {
        number.value = DialerInput.sanitizePaste(hit.e164)
        return call()
    }

    private companion object {
        const val MAX_BUSINESS_SUGGESTIONS = 5
        const val STOP_TIMEOUT_MS = 5_000L
        const val SUGGEST_DEBOUNCE_MS = 60L
        const val MIN_FORMAT_LENGTH = 4
    }
}
