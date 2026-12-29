package com.alforjadigital.ultimatephone.core.contacts

import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Nickname
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.Photo
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.CommonDataKinds.Website

/** One row of the ContactsContract data table, as column name to value. */
data class DataRow(val mimeType: String, val values: Map<String, Any>)

/** Turns a validated draft into the data rows that describe it; kept free of ContentResolver so it can be unit tested. */
object ContactDataRows {
    fun of(draft: ContactDraft): List<DataRow> = buildList {
        if (draft.name.isNotBlank()) add(DataRow(StructuredName.CONTENT_ITEM_TYPE, mapOf(StructuredName.DISPLAY_NAME to draft.name)))
        draft.phones.forEach { add(DataRow(Phone.CONTENT_ITEM_TYPE, labeled(Phone.NUMBER, Phone.TYPE, Phone.LABEL, it))) }
        draft.emails.forEach { add(DataRow(Email.CONTENT_ITEM_TYPE, labeled(Email.ADDRESS, Email.TYPE, Email.LABEL, it))) }
        draft.addresses.forEach { add(address(it)) }
        draft.websites.forEach { add(website(it)) }
        draft.dates.forEach { add(date(it)) }
        if (draft.nickname.isNotBlank()) add(DataRow(Nickname.CONTENT_ITEM_TYPE, NICKNAME_TYPE + (Nickname.NAME to draft.nickname)))
        val work = buildMap {
            if (draft.organization.isNotBlank()) put(Organization.COMPANY, draft.organization)
            if (draft.jobTitle.isNotBlank()) put(Organization.TITLE, draft.jobTitle)
        }
        if (work.isNotEmpty()) add(DataRow(Organization.CONTENT_ITEM_TYPE, work))
        if (draft.notes.isNotBlank()) add(DataRow(Note.CONTENT_ITEM_TYPE, mapOf(Note.NOTE to draft.notes)))
        draft.birthday?.let {
            add(DataRow(Event.CONTENT_ITEM_TYPE, mapOf(Event.START_DATE to it.format(), Event.TYPE to Event.TYPE_BIRTHDAY)))
        }
        (draft.photo as? PhotoEdit.Replace)?.let { add(photo(it.photo)) }
    }

    internal val NICKNAME_TYPE: Map<String, Any> = mapOf(Nickname.TYPE to Nickname.TYPE_DEFAULT)

    internal fun address(item: LabeledValue) =
        DataRow(StructuredPostal.CONTENT_ITEM_TYPE, labeled(StructuredPostal.FORMATTED_ADDRESS, StructuredPostal.TYPE, StructuredPostal.LABEL, item))

    internal fun website(item: LabeledValue) = DataRow(Website.CONTENT_ITEM_TYPE, labeled(Website.URL, Website.TYPE, Website.LABEL, item))

    internal fun date(item: LabeledValue) = DataRow(Event.CONTENT_ITEM_TYPE, labeled(Event.START_DATE, Event.TYPE, Event.LABEL, item))

    /** The photo as the contact's chosen one, also when another account it is merged with has a photo of its own. */
    internal fun photo(photo: VCardPhoto) = DataRow(Photo.CONTENT_ITEM_TYPE, mapOf(Photo.PHOTO to photo.bytes, Photo.IS_SUPER_PRIMARY to 1))

    internal fun labeled(valueColumn: String, typeColumn: String, labelColumn: String, item: LabeledValue): Map<String, Any> = buildMap {
        put(valueColumn, item.value)
        put(typeColumn, item.type)
        if (item.type == LabelTypes.CUSTOM && item.customLabel != null) put(labelColumn, item.customLabel)
    }
}
