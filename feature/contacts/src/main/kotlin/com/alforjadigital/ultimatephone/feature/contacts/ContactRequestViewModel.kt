package com.alforjadigital.ultimatephone.feature.contacts

import android.content.ContentUris
import android.net.Uri
import android.provider.ContactsContract
import androidx.lifecycle.ViewModel
import com.alforjadigital.ultimatephone.core.contacts.ContactsManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/** One number or address of the chosen contact, with the [uri] the asking app gets for it. */
data class PickOption(val value: String, val label: String, val uri: Uri)

/** Finds the contacts that requests of other apps are about. */
@HiltViewModel
class ContactRequestViewModel @Inject constructor(private val contacts: ContactsManager) : ViewModel() {
    /** Lookup key of the contact at [uri], or null when it does not exist. */
    suspend fun keyOf(uri: String): String? = contacts.lookupKeyOf(Uri.parse(uri))

    suspend fun find(request: ContactRequest.ShowOrCreate): String? = when {
        request.phone != null -> contacts.lookupByNumber(request.phone)?.lookupKey
        request.email != null -> contacts.lookupByEmail(request.email)
        else -> null
    }

    /** The address of the contact [lookupKey] that is handed to the app that asked for it. */
    suspend fun contactUri(lookupKey: String): Uri? = contacts.getContact(lookupKey)?.let { ContactsContract.Contacts.getLookupUri(it.contactId, it.lookupKey) }

    /** The numbers or addresses of the contact; empty when it has none. */
    suspend fun options(lookupKey: String, kind: PickKind): List<PickOption> {
        val contact = contacts.getContact(lookupKey) ?: return emptyList()
        val stored = if (kind == PickKind.EMAIL) contact.emails else contact.phones
        return stored.mapNotNull { item ->
            item.value.rowId?.let { PickOption(item.value.value, item.typeLabel, ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, it)) }
        }
    }
}
