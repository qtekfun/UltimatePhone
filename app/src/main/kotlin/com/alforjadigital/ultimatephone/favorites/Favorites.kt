package com.alforjadigital.ultimatephone.favorites

import com.alforjadigital.ultimatephone.core.contacts.ContactSummary
import com.alforjadigital.ultimatephone.core.contacts.ContactsManager
import javax.inject.Inject
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList

/** A favorite contact with the number to call. */
data class Favorite(val lookupKey: String, val name: String, val number: String, val photoThumbUri: String?)

/** The favorite contacts that can be called, for the home screen. */
class Favorites @Inject constructor(private val contacts: ContactsManager) {
    suspend fun load(): List<Favorite> = of(contacts.observeContacts().first())

    suspend fun of(all: List<ContactSummary>): List<Favorite> = callable(all.filter { it.starred }) { key ->
        contacts.getContact(key)?.phones?.firstOrNull()?.value?.value
    }
}

/** The first [max] of [starred] that have a number. The rest are not looked up: each look-up is a query. */
internal suspend fun callable(starred: List<ContactSummary>, max: Int = MAX_FAVORITES, numberOf: suspend (String) -> String?): List<Favorite> =
    starred.asFlow().mapNotNull { contact ->
        numberOf(contact.lookupKey)?.takeIf { it.isNotBlank() }?.let { number ->
            Favorite(contact.lookupKey, contact.displayName.ifBlank { number }, number, contact.photoThumbUri)
        }
    }.take(max).toList()

/** More do not fit on a home screen, and their pictures travel to the launcher in one message. */
internal const val MAX_FAVORITES = 16

/** What the round picture of someone without a photo shows. */
internal fun initialOf(name: String): String = name.trim().firstOrNull { it.isLetter() }?.uppercase() ?: "#"
