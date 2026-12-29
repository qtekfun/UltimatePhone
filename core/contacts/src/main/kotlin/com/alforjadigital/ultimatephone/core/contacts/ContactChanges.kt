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

/**
 * A stored row of the raw contact being edited. [value] is its main column (`data1`) and [type] its `data2`. [hasMore] is
 * true when the row also holds something the editor does not show, such as the department next to the company. [jobTitle]
 * is the second value the editor shows of a company row.
 */
data class StoredRow(val id: Long, val mimeType: String, val value: String?, val type: Int = 0, val hasMore: Boolean = false, val jobTitle: String? = null)

/** One write to the data table. A null value clears that column. */
sealed interface RowChange {
    data class Insert(val row: DataRow) : RowChange

    data class Update(val rowId: Long, val values: Map<String, Any?>) : RowChange

    data class Delete(val rowId: Long) : RowChange
}

/**
 * Works out the smallest set of writes that takes a contact from the draft the editor started with to the one the user
 * saved. Only what the user changed is touched: a contact holds more than the editor shows (department, phonetic name, which
 * number is the default one) and that must survive an edit. Kept free of ContentResolver so it can be unit tested.
 */
object ContactChanges {
    fun of(original: ContactDraft, edited: ContactDraft, stored: List<StoredRow>): List<RowChange> = buildList {
        fun rows(mimeType: String) = stored.filter { it.mimeType == mimeType }
        if (differs(original.name, edited.name)) {
            text(rows(StructuredName.CONTENT_ITEM_TYPE), StructuredName.CONTENT_ITEM_TYPE, StructuredName.DISPLAY_NAME, edited.name)
        }
        values(rows(Phone.CONTENT_ITEM_TYPE), original.phones, edited.phones, T9::digitsOf) {
            DataRow(Phone.CONTENT_ITEM_TYPE, ContactDataRows.labeled(Phone.NUMBER, Phone.TYPE, Phone.LABEL, it))
        }
        values(rows(Email.CONTENT_ITEM_TYPE), original.emails, edited.emails, { it.trim().lowercase() }) {
            DataRow(Email.CONTENT_ITEM_TYPE, ContactDataRows.labeled(Email.ADDRESS, Email.TYPE, Email.LABEL, it))
        }
        values(rows(StructuredPostal.CONTENT_ITEM_TYPE), original.addresses, edited.addresses, { it.trim() }, ContactDataRows::address)
        values(rows(Website.CONTENT_ITEM_TYPE), original.websites, edited.websites, { it.trim().lowercase() }, ContactDataRows::website)
        val otherDates = rows(Event.CONTENT_ITEM_TYPE).filter { it.type != Event.TYPE_BIRTHDAY }
        values(otherDates, original.dates, edited.dates, { it.trim() }, ContactDataRows::date)
        if (differs(original.nickname, edited.nickname)) {
            text(rows(Nickname.CONTENT_ITEM_TYPE), Nickname.CONTENT_ITEM_TYPE, Nickname.NAME, edited.nickname, ContactDataRows.NICKNAME_TYPE)
        }
        work(rows(Organization.CONTENT_ITEM_TYPE), original, edited)
        if (differs(original.notes, edited.notes)) {
            text(rows(Note.CONTENT_ITEM_TYPE), Note.CONTENT_ITEM_TYPE, Note.NOTE, edited.notes)
        }
        if (original.birthday != edited.birthday) {
            val birthdays = rows(Event.CONTENT_ITEM_TYPE).filter { it.type == Event.TYPE_BIRTHDAY }
            text(birthdays, Event.CONTENT_ITEM_TYPE, Event.START_DATE, edited.birthday?.format().orEmpty(), mapOf(Event.TYPE to Event.TYPE_BIRTHDAY))
        }
        photo(rows(Photo.CONTENT_ITEM_TYPE), edited.photo)
    }

    /** Company and job title share a row: only the one that changed is written, and the row goes when nothing is left in it. */
    private fun MutableList<RowChange>.work(rows: List<StoredRow>, original: ContactDraft, edited: ContactDraft) {
        val changed = buildMap<String, String?> {
            if (differs(original.organization, edited.organization)) put(Organization.COMPANY, edited.organization.ifBlank { null })
            if (differs(original.jobTitle, edited.jobTitle)) put(Organization.TITLE, edited.jobTitle.ifBlank { null })
        }
        if (changed.isEmpty()) return
        val row = rows.firstOrNull { !it.value.isNullOrBlank() || !it.jobTitle.isNullOrBlank() } ?: rows.firstOrNull()
        val empty = edited.organization.isBlank() && edited.jobTitle.isBlank()
        when {
            row == null -> changed.mapNotNull { (column, value) -> value?.let { column to it } }.toMap()
                .takeIf { it.isNotEmpty() }?.let { add(RowChange.Insert(DataRow(Organization.CONTENT_ITEM_TYPE, it))) }
            empty && !row.hasMore -> add(RowChange.Delete(row.id))
            else -> add(RowChange.Update(row.id, changed))
        }
    }

    private fun MutableList<RowChange>.photo(rows: List<StoredRow>, edit: PhotoEdit) {
        when (edit) {
            PhotoEdit.Keep -> Unit
            PhotoEdit.Remove -> rows.forEach { add(RowChange.Delete(it.id)) }
            is PhotoEdit.Replace -> {
                val new = ContactDataRows.photo(edit.photo)
                val row = rows.firstOrNull()
                add(if (row == null) RowChange.Insert(new) else RowChange.Update(row.id, new.values))
            }
        }
    }

    private fun differs(before: String, after: String) = before.trim() != after.trim()

    /** A field with one value: changes the row the editor showed, which is the first one that is not blank. */
    private fun MutableList<RowChange>.text(rows: List<StoredRow>, mimeType: String, column: String, value: String, fixed: Map<String, Any> = emptyMap()) {
        val row = rows.firstOrNull { !it.value.isNullOrBlank() } ?: rows.firstOrNull()
        when {
            value.isBlank() && row == null -> Unit
            value.isBlank() && row != null -> add(if (row.hasMore) RowChange.Update(row.id, mapOf(column to null)) else RowChange.Delete(row.id))
            row == null -> add(RowChange.Insert(DataRow(mimeType, fixed + (column to value))))
            else -> add(RowChange.Update(row.id, mapOf(column to value)))
        }
    }

    /**
     * A field with several values. The same number stored twice is shown once, so removing it removes its hidden copies too:
     * [key] says when two values are the same one.
     */
    private fun MutableList<RowChange>.values(
        rows: List<StoredRow>,
        before: List<LabeledValue>,
        after: List<LabeledValue>,
        key: (String) -> String,
        toRow: (LabeledValue) -> DataRow
    ) {
        val stored = rows.associateBy { it.id }
        val old = before.filter { it.rowId != null }.associateBy { it.rowId }
        after.forEach { item ->
            val was = old[item.rowId]
            when {
                item.rowId == null || item.rowId !in stored -> add(RowChange.Insert(toRow(item)))
                was != item -> add(RowChange.Update(item.rowId, withoutStaleLabel(toRow(item).values)))
            }
        }
        val kept = after.mapNotNull { it.rowId }.toSet()
        val shown = old.keys
        val goneRows = shown.filterNotNull().filter { it !in kept && it in stored }
        val goneKeys = before.map { key(it.value) }.toSet() - after.map { key(it.value) }.toSet()
        val copies = rows.filter { it.id !in shown && !it.value.isNullOrBlank() && key(it.value) in goneKeys }.map { it.id }
        (goneRows + copies).forEach { add(RowChange.Delete(it)) }
    }

    /** `data3` is the custom label of both phones and e-mails; it has to go when the type is no longer a custom one. */
    private fun withoutStaleLabel(values: Map<String, Any>): Map<String, Any?> = if (Phone.LABEL in values) values else values + (Phone.LABEL to null)
}
