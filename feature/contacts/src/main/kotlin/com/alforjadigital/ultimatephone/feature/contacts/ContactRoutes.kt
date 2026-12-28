package com.alforjadigital.ultimatephone.feature.contacts

import android.net.Uri

/** Route of the contacts graph. */
const val CONTACTS_ROUTE = "contacts"

/** Contact screens. Arguments are URL-encoded by the helpers below. */
const val CONTACT_DETAIL_ROUTE = "contacts/detail/{lookupKey}"
const val CONTACT_EDIT_ROUTE = "contacts/edit?lookupKey={lookupKey}&number={number}&prefill={prefill}"

fun contactDetailRoute(lookupKey: String): String = "contacts/detail/${Uri.encode(lookupKey)}"

/** Edit [lookupKey], or create a new contact when it is null, optionally with [number] or [prefill] already filled in. */
fun contactEditRoute(lookupKey: String? = null, number: String? = null, prefill: ContactPrefill = ContactPrefill()): String =
    "contacts/edit?lookupKey=${Uri.encode(lookupKey.orEmpty())}&number=${Uri.encode(number.orEmpty())}" +
        "&prefill=${Uri.encode(prefill.encode())}"
