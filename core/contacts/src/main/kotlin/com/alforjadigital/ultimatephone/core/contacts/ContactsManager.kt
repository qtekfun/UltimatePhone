package com.alforjadigital.ultimatephone.core.contacts

import android.net.Uri
import kotlinx.coroutines.flow.Flow

/** The contacts repository plus detail, writing and account listing. Writes need WRITE_CONTACTS; failures return null/false. */
interface ContactsManager :
    ContactsRepository,
    ContactGroups,
    ContactDuplicates,
    ContactVCards {
    suspend fun getContact(lookupKey: String): ContactDetail?

    /** The lookup key of the contact that [uri] points to (a contact, lookup or raw contact address given by another app), or null. */
    suspend fun lookupKeyOf(uri: Uri): String?

    /** The lookup key of a contact with this e-mail address, or null. */
    suspend fun lookupByEmail(address: String): String?

    /** Emits the contact now and again whenever it changes; emits null when it no longer exists. */
    fun observeContact(lookupKey: String): Flow<ContactDetail?>

    /** The local "device" account first, then every account that holds contacts or has contact settings (DAVx5 and other sync accounts). */
    suspend fun accounts(): List<ContactAccount>

    /** Creates the contact described by an already validated [draft] in its account; returns its lookup key, or null on failure. */
    suspend fun createContact(draft: ContactDraft): String?

    /**
     * Writes to the contact's primary raw contact what changed from [original] (the draft the editor started with) to
     * [edited] (already validated). Everything else stored in the contact is kept; the account of the drafts is ignored.
     */
    suspend fun updateContact(original: ContactDraft, edited: ContactDraft): Boolean

    suspend fun deleteContact(lookupKey: String): Boolean

    suspend fun setStarred(lookupKey: String, starred: Boolean): Boolean
}
