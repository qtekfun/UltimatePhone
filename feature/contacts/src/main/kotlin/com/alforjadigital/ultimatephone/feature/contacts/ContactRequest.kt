package com.alforjadigital.ultimatephone.feature.contacts

import com.alforjadigital.ultimatephone.core.contacts.ContactDraft
import com.alforjadigital.ultimatephone.core.contacts.LabelTypes
import com.alforjadigital.ultimatephone.core.contacts.LabeledValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** A phone, e-mail or address another app wants in a contact. [type] is null when it did not say. */
@Serializable
data class PrefillValue(val value: String, val type: Int? = null, val label: String? = null)

/** What another app wants the editor to be filled in with. The user still has to save it. */
@Serializable
data class ContactPrefill(
    val name: String = "",
    val organization: String = "",
    val notes: String = "",
    val phones: List<PrefillValue> = emptyList(),
    val emails: List<PrefillValue> = emptyList(),
    val jobTitle: String = "",
    val addresses: List<PrefillValue> = emptyList(),
    val websites: List<PrefillValue> = emptyList()
) {
    fun encode(): String = if (this == ContactPrefill()) "" else Json.encodeToString(serializer(), this)

    /** Adds this to [draft]: a filled-in field of the contact is never replaced, and what it already has is not added twice. */
    fun applyTo(draft: ContactDraft): ContactDraft = draft.copy(
        name = draft.name.ifBlank { name },
        organization = draft.organization.ifBlank { organization },
        jobTitle = draft.jobTitle.ifBlank { jobTitle },
        notes = draft.notes.ifBlank { notes },
        phones = draft.phones.plusMissing(phones, LabelTypes.MOBILE) { value -> value.filter { it.isDigit() || it == '+' } },
        emails = draft.emails.plusMissing(emails, LabelTypes.EMAIL_HOME) { it.trim().lowercase() },
        addresses = draft.addresses.plusMissing(addresses, LabelTypes.ADDRESS_HOME) { it.trim().lowercase() },
        websites = draft.websites.plusMissing(websites, LabelTypes.WEBSITE_HOMEPAGE) { it.trim().lowercase() }
    )

    private fun List<LabeledValue>.plusMissing(added: List<PrefillValue>, defaultType: Int, key: (String) -> String): List<LabeledValue> {
        val known = mapTo(HashSet()) { key(it.value) }
        return this + added.filter { it.value.isNotBlank() && known.add(key(it.value)) }.map {
            val custom = it.label?.takeIf(String::isNotBlank)
            LabeledValue(it.value, if (custom != null) LabelTypes.CUSTOM else it.type?.takeIf { type -> type != LabelTypes.CUSTOM } ?: defaultType, custom)
        }
    }

    companion object {
        /** Reads what [encode] wrote; anything else is treated as nothing to fill in. */
        fun decode(text: String?): ContactPrefill = if (text.isNullOrEmpty()) {
            ContactPrefill()
        } else {
            try {
                Json.decodeFromString(serializer(), text)
            } catch (_: SerializationException) {
                ContactPrefill()
            }
        }
    }
}

/** What an app that asks for a contact gets back. */
enum class PickKind { CONTACT, PHONE, EMAIL }

/** What another app asks the contacts app to do. */
sealed interface ContactRequest {
    /** Shows the contact at the address [uri]. */
    data class Show(val uri: String) : ContactRequest

    data class Edit(val uri: String, val prefill: ContactPrefill) : ContactRequest

    data class Create(val prefill: ContactPrefill) : ContactRequest

    /** Adds the data to a contact the user chooses, or to a new one. */
    data class AddTo(val prefill: ContactPrefill) : ContactRequest

    /** Shows the contact with this number or address, or offers to create it. Exactly one of the two is set. */
    data class ShowOrCreate(val phone: String?, val email: String?, val prefill: ContactPrefill) : ContactRequest

    data class Pick(val kind: PickKind) : ContactRequest

    /** Opens a contacts file. */
    data class Import(val uri: String) : ContactRequest
}

/** The parts of an intent that matter here, free of Android classes so the rules below can be unit tested. */
class IntentFacts(val action: String?, val type: String?, val data: String?, val extra: (String) -> Any?)

/** Turns the contact intents of Android into a [ContactRequest]; null for anything that is not one. */
object ContactRequests {
    const val SHOW_OR_CREATE = "com.android.contacts.action.SHOW_OR_CREATE_CONTACT"
    const val QUICK_CONTACT = "android.provider.action.QUICK_CONTACT"
    const val EXTRA_ROWS = "data"

    private const val VIEW = "android.intent.action.VIEW"
    private const val EDIT = "android.intent.action.EDIT"
    private const val INSERT = "android.intent.action.INSERT"
    private const val INSERT_OR_EDIT = "android.intent.action.INSERT_OR_EDIT"
    private const val PICK = "android.intent.action.PICK"
    private const val GET_CONTENT = "android.intent.action.GET_CONTENT"
    private const val CONTACTS_PREFIX = "content://com.android.contacts/"
    private val VCARD_TYPES = setOf("text/x-vcard", "text/vcard", "text/directory")
    private const val PHONE_ITEM = "vnd.android.cursor.item/phone_v2"
    private const val EMAIL_ITEM = "vnd.android.cursor.item/email_v2"
    private const val ADDRESS_ITEM = "vnd.android.cursor.item/postal-address_v2"
    private const val WEBSITE_ITEM = "vnd.android.cursor.item/website"

    fun of(facts: IntentFacts): ContactRequest? = when (facts.action) {
        VIEW, QUICK_CONTACT -> when {
            facts.type?.lowercase() in VCARD_TYPES -> facts.data?.takeIf { it.startsWith("content://") }?.let { ContactRequest.Import(it) }
            else -> contactAddress(facts)?.let { ContactRequest.Show(it) }
        }
        EDIT -> contactAddress(facts)?.let { ContactRequest.Edit(it, prefill(facts)) }
        INSERT -> ContactRequest.Create(prefill(facts))
        INSERT_OR_EDIT -> ContactRequest.AddTo(prefill(facts))
        SHOW_OR_CREATE -> showOrCreate(facts)
        PICK, GET_CONTENT -> ContactRequest.Pick(
            when (facts.type?.substringAfter('/')) {
                "phone_v2", "phone" -> PickKind.PHONE
                "email_v2", "email" -> PickKind.EMAIL
                else -> PickKind.CONTACT
            }
        )
        else -> null
    }

    private fun contactAddress(facts: IntentFacts): String? = facts.data?.takeIf { it.startsWith(CONTACTS_PREFIX) }

    private fun showOrCreate(facts: IntentFacts): ContactRequest? {
        val scheme = facts.data?.substringBefore(':', "")
        val value = facts.data?.substringAfter(':', "")?.substringBefore('?')?.let { decodePercent(it) }?.takeIf { it.isNotBlank() } ?: return null
        val base = prefill(facts)
        return when (scheme) {
            "tel" -> ContactRequest.ShowOrCreate(value, null, base.copy(phones = listOf(PrefillValue(value)) + base.phones))
            "mailto" -> ContactRequest.ShowOrCreate(null, value, base.copy(emails = listOf(PrefillValue(value)) + base.emails))
            else -> null
        }
    }

    /** `java.net.URLDecoder` would turn the "+" of an international number into a space. */
    private fun decodePercent(text: String): String = try {
        java.net.URLDecoder.decode(text.replace("+", "%2B"), "UTF-8")
    } catch (_: IllegalArgumentException) {
        text
    }

    /** The extras of `ContactsContract.Intents.Insert`, plus the phones, e-mails and names of its list of data rows. */
    private fun prefill(facts: IntentFacts): ContactPrefill {
        fun text(key: String) = (facts.extra(key) as? CharSequence)?.toString()?.trim().orEmpty()

        fun value(key: String, typeKey: String): PrefillValue? = text(key).takeIf { it.isNotEmpty() }?.let {
            // The type is either one of the platform's numbers or a label of the app's own.
            when (val type = facts.extra(typeKey)) {
                is Int -> PrefillValue(it, type)
                is CharSequence -> PrefillValue(it, label = type.toString())
                else -> PrefillValue(it)
            }
        }
        val rows = (facts.extra(EXTRA_ROWS) as? List<*>).orEmpty().filterIsInstance<Map<*, *>>()

        fun rowValues(mimeType: String) = rows.filter { it["mimetype"] == mimeType }.mapNotNull { row ->
            val value = row["data1"]?.toString()?.trim().orEmpty()
            if (value.isEmpty()) null else PrefillValue(value, row["data2"]?.toString()?.toIntOrNull(), row["data3"]?.toString())
        }
        return ContactPrefill(
            name = text("name"),
            organization = text("company"),
            notes = text("notes"),
            phones = listOfNotNull(
                value("phone", "phone_type"),
                value("secondary_phone", "secondary_phone_type"),
                value("tertiary_phone", "tertiary_phone_type")
            ) + rowValues(PHONE_ITEM),
            emails = listOfNotNull(
                value("email", "email_type"),
                value("secondary_email", "secondary_email_type"),
                value("tertiary_email", "tertiary_email_type")
            ) + rowValues(EMAIL_ITEM),
            jobTitle = text("job_title"),
            addresses = listOfNotNull(value("postal", "postal_type")) + rowValues(ADDRESS_ITEM),
            websites = rowValues(WEBSITE_ITEM)
        )
    }
}
