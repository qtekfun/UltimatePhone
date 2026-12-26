package com.qtekfun.ultimatephone.core.contacts

import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName

/** One row of the ContactsContract data table, as column name to value. */
data class DataRow(val mimeType: String, val values: Map<String, Any>)

/** Turns a validated draft into the data rows that describe it; kept free of ContentResolver so it can be unit tested. */
object ContactDataRows {
    fun of(draft: ContactDraft): List<DataRow> = buildList {
        if (draft.name.isNotBlank()) add(DataRow(StructuredName.CONTENT_ITEM_TYPE, mapOf(StructuredName.DISPLAY_NAME to draft.name)))
        draft.phones.forEach { add(DataRow(Phone.CONTENT_ITEM_TYPE, labeled(Phone.NUMBER, Phone.TYPE, Phone.LABEL, it))) }
        draft.emails.forEach { add(DataRow(Email.CONTENT_ITEM_TYPE, labeled(Email.ADDRESS, Email.TYPE, Email.LABEL, it))) }
        if (draft.organization.isNotBlank()) add(DataRow(Organization.CONTENT_ITEM_TYPE, mapOf(Organization.COMPANY to draft.organization)))
        if (draft.notes.isNotBlank()) add(DataRow(Note.CONTENT_ITEM_TYPE, mapOf(Note.NOTE to draft.notes)))
        draft.birthday?.let {
            add(DataRow(Event.CONTENT_ITEM_TYPE, mapOf(Event.START_DATE to it.format(), Event.TYPE to Event.TYPE_BIRTHDAY)))
        }
    }

    internal fun labeled(valueColumn: String, typeColumn: String, labelColumn: String, item: LabeledValue): Map<String, Any> = buildMap {
        put(valueColumn, item.value)
        put(typeColumn, item.type)
        if (item.type == LabelTypes.CUSTOM && item.customLabel != null) put(labelColumn, item.customLabel)
    }
}
