package com.alforjadigital.ultimatephone.feature.contacts

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alforjadigital.ultimatephone.core.contacts.ContactAccount
import com.alforjadigital.ultimatephone.core.contacts.ContactDate
import com.alforjadigital.ultimatephone.core.contacts.ContactDraft
import com.alforjadigital.ultimatephone.core.contacts.ContactsManager
import com.alforjadigital.ultimatephone.core.contacts.DraftError
import com.alforjadigital.ultimatephone.core.contacts.DraftValidation
import com.alforjadigital.ultimatephone.core.contacts.LabelTypes
import com.alforjadigital.ultimatephone.core.contacts.LabeledValue
import com.alforjadigital.ultimatephone.core.contacts.PhotoEdit
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ContactEditState(
    val draft: ContactDraft = ContactDraft(),
    /** What is stored, as it was when the editor opened: saving writes only what differs from it. */
    val original: ContactDraft = ContactDraft(),
    val isNew: Boolean = true,
    val loading: Boolean = true,
    val missing: Boolean = false,
    val accounts: List<ContactAccount> = listOf(ContactAccount.LOCAL),
    val saving: Boolean = false,
    val validationError: DraftError? = null,
    val saveFailed: Boolean = false,
    /** The stored photo; what the user does with it is in the draft. */
    val photoUri: String? = null,
    val photoFailed: Boolean = false,
    /** Single fields without a value that the user asked for with the "add" buttons. */
    val opened: Set<ExtraField> = emptySet()
) {
    /** Fields that are on screen: the ones with something in them and the ones the user opened. */
    fun shows(field: ExtraField): Boolean = field in opened || when (field) {
        ExtraField.NICKNAME -> draft.nickname.isNotEmpty() || original.nickname.isNotEmpty()
        ExtraField.WORK -> listOf(draft.organization, draft.jobTitle, original.organization, original.jobTitle).any { it.isNotEmpty() }
        ExtraField.EMAIL -> draft.emails.isNotEmpty()
        ExtraField.ADDRESS -> draft.addresses.isNotEmpty()
        ExtraField.WEBSITE -> draft.websites.isNotEmpty()
        ExtraField.BIRTHDAY -> draft.birthday != null
        ExtraField.DATE -> draft.dates.isNotEmpty()
        ExtraField.NOTES -> draft.notes.isNotEmpty() || original.notes.isNotEmpty()
    }
}

/** What a contact can have besides a name and a phone number. The editor shows them only when they are used. */
enum class ExtraField { EMAIL, WORK, ADDRESS, BIRTHDAY, NICKNAME, WEBSITE, DATE, NOTES }

@HiltViewModel
class ContactEditViewModel @Inject constructor(savedState: SavedStateHandle, private val contacts: ContactsManager, private val photos: ContactPhotoReader) :
    ViewModel() {
    private val lookupKey: String = savedState.get<String>(ARG_LOOKUP_KEY).orEmpty()
    private val prefilledNumber: String = savedState.get<String>(ARG_NUMBER).orEmpty()

    private val prefill = ContactPrefill.decode(savedState[ARG_PREFILL])

    private val _state = MutableStateFlow(ContactEditState(isNew = lookupKey.isEmpty()))
    val state: StateFlow<ContactEditState> = _state

    private val _saved = Channel<String>(Channel.BUFFERED)

    /** Fires once, with the lookup key, after the contact was written; the screen closes itself. */
    val saved = _saved.receiveAsFlow()

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val accounts = contacts.accounts()
        if (lookupKey.isEmpty()) {
            val given = if (prefilledNumber.isBlank()) emptyList() else listOf(LabeledValue(prefilledNumber, LabelTypes.MOBILE))
            val draft = prefill.applyTo(ContactDraft(phones = given)).ensureOnePhone()
            _state.update { it.copy(draft = draft, accounts = accounts, loading = false) }
        } else {
            val detail = contacts.getContact(lookupKey)
            val stored = detail?.toDraft()
            _state.update {
                if (detail == null || stored == null) {
                    it.copy(loading = false, missing = true)
                } else {
                    it.copy(
                        draft = prefill.applyTo(stored).ensureOnePhone(),
                        original = stored,
                        photoUri = detail.photoUri,
                        accounts = accounts,
                        loading = false,
                        isNew = false
                    )
                }
            }
        }
    }

    private fun ContactDraft.ensureOnePhone() = if (phones.isEmpty()) copy(phones = listOf(LabeledValue("", LabelTypes.MOBILE))) else this

    private fun edit(change: (ContactDraft) -> ContactDraft) = _state.update {
        it.copy(draft = change(it.draft), validationError = null, saveFailed = false, photoFailed = false)
    }

    fun setName(value: String) = edit { it.copy(name = value) }

    fun setOrganization(value: String) = edit { it.copy(organization = value) }

    fun setJobTitle(value: String) = edit { it.copy(jobTitle = value) }

    fun setNickname(value: String) = edit { it.copy(nickname = value) }

    fun removePhoto() = edit { it.copy(photo = if (_state.value.photoUri == null) PhotoEdit.Keep else PhotoEdit.Remove) }

    fun choosePhoto(uri: Uri) {
        viewModelScope.launch {
            val photo = photos.read(uri)
            if (photo == null) _state.update { it.copy(photoFailed = true) } else edit { it.copy(photo = PhotoEdit.Replace(photo)) }
        }
    }

    /** Puts [field] on screen, with a first empty value when it can have several. */
    fun open(field: ExtraField) {
        when (field) {
            ExtraField.EMAIL -> addEmail()
            ExtraField.ADDRESS -> addAddress()
            ExtraField.WEBSITE -> addWebsite()
            ExtraField.DATE -> addDate()
            else -> _state.update { it.copy(opened = it.opened + field) }
        }
    }

    fun setNotes(value: String) = edit { it.copy(notes = value) }

    fun setBirthday(value: ContactDate?) = edit { it.copy(birthday = value) }

    fun setAccount(value: ContactAccount) = edit { it.copy(account = value) }

    fun setPhone(index: Int, value: LabeledValue) = edit { it.copy(phones = it.phones.replaced(index, value)) }

    fun addPhone() = edit { it.copy(phones = it.phones + LabeledValue("", LabelTypes.MOBILE)) }

    fun removePhone(index: Int) = edit { it.copy(phones = it.phones.without(index)) }

    fun setEmail(index: Int, value: LabeledValue) = edit { it.copy(emails = it.emails.replaced(index, value)) }

    fun addEmail() = edit { it.copy(emails = it.emails + LabeledValue("", LabelTypes.EMAIL_HOME)) }

    fun removeEmail(index: Int) = edit { it.copy(emails = it.emails.without(index)) }

    fun setAddress(index: Int, value: LabeledValue) = edit { it.copy(addresses = it.addresses.replaced(index, value)) }

    fun addAddress() = edit { it.copy(addresses = it.addresses + LabeledValue("", LabelTypes.ADDRESS_HOME)) }

    fun removeAddress(index: Int) = edit { it.copy(addresses = it.addresses.without(index)) }

    fun setWebsite(index: Int, value: LabeledValue) = edit { it.copy(websites = it.websites.replaced(index, value)) }

    fun addWebsite() = edit { it.copy(websites = it.websites + LabeledValue("", LabelTypes.WEBSITE_HOMEPAGE)) }

    fun removeWebsite(index: Int) = edit { it.copy(websites = it.websites.without(index)) }

    fun setDate(index: Int, value: LabeledValue) = edit { it.copy(dates = it.dates.replaced(index, value)) }

    fun addDate() = edit { it.copy(dates = it.dates + LabeledValue("", LabelTypes.DATE_ANNIVERSARY)) }

    fun removeDate(index: Int) = edit { it.copy(dates = it.dates.without(index)) }

    private fun List<LabeledValue>.without(index: Int) = filterIndexed { i, _ -> i != index }

    private fun List<LabeledValue>.replaced(index: Int, value: LabeledValue) = mapIndexed { i, old -> if (i == index) value else old }

    fun save() {
        val current = _state.value
        if (current.saving) return
        when (val result = current.draft.validate()) {
            is DraftValidation.Invalid -> _state.update { it.copy(validationError = result.error) }
            is DraftValidation.Valid -> {
                _state.update { it.copy(saving = true, saveFailed = false) }
                viewModelScope.launch {
                    val key = if (current.isNew) {
                        contacts.createContact(result.draft)
                    } else {
                        lookupKey.takeIf { contacts.updateContact(current.original, result.draft) }
                    }
                    _state.update { it.copy(saving = false, saveFailed = key == null) }
                    if (key != null) _saved.send(key)
                }
            }
        }
    }

    companion object {
        const val ARG_LOOKUP_KEY = "lookupKey"
        const val ARG_NUMBER = "number"
        const val ARG_PREFILL = "prefill"
    }
}
