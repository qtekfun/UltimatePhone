package com.alforjadigital.ultimatephone.core.contacts

import android.content.Context
import android.provider.SimPhonebookContract.ElementaryFiles
import android.provider.SimPhonebookContract.SimRecords
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The contacts kept on the SIM cards, which hold a short name and one number each. They are only read, never changed. */
class SimContacts(context: Context, ioDispatcher: CoroutineDispatcher = Dispatchers.IO) {
    private val access = ProviderAccess(context, ioDispatcher)

    /** Those of every SIM in the phone; null when no SIM can be read. */
    suspend fun read(): VCardParseResult? = withContext(access.ioDispatcher) {
        if (!access.canRead()) return@withContext null
        val sims = access.query(ElementaryFiles.CONTENT_URI, arrayOf(ElementaryFiles.SUBSCRIPTION_ID, ElementaryFiles.EF_TYPE), null, null, null) { c ->
            buildList { while (c.moveToNext()) if (c.getInt(1) == ElementaryFiles.EF_ADN) add(c.getInt(0)) }
        }.orEmpty()
        val books = sims.mapNotNull { sim ->
            access.query(SimRecords.getContentUri(sim, ElementaryFiles.EF_ADN), arrayOf(SimRecords.NAME, SimRecords.PHONE_NUMBER), null, null, null) { c ->
                buildList<SimEntry> { while (c.moveToNext()) add(SimEntry(c.getString(0).orEmpty(), c.getString(1).orEmpty())) }
            }
        }
        if (books.isEmpty()) null else simCards(books.flatten())
    }
}

internal data class SimEntry(val name: String, val number: String)

/**
 * SIM entries as contacts. A SIM keeps one number per entry, so a person with two numbers is there twice: entries of the
 * same name become one contact, and the same entry on two SIMs counts once. Empty places of the SIM are left out.
 */
internal fun simCards(entries: List<SimEntry>): VCardParseResult {
    val used = entries.map { SimEntry(it.name.trim(), it.number.trim()) }.filter { it.name.isNotEmpty() || it.number.isNotEmpty() }
    val usable = used.filter { it.number.isNotEmpty() }
    // Without a name nothing says that two numbers are of the same person.
    val people = usable.groupBy { entry -> entry.name.lowercase().ifEmpty { entry.number } }.values
    val cards = people.map { same ->
        VCardContact(
            name = VCardName(formatted = same.first().name),
            phones = same.map { it.number }.distinct().map { LabeledValue(it, LabelTypes.MOBILE) }
        )
    }
    return VCardParseResult(cards, skipped = used.size - usable.size)
}
