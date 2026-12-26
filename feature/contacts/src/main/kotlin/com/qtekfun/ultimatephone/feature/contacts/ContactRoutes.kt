package com.qtekfun.ultimatephone.feature.contacts

import android.net.Uri

/** Route of the contacts graph. */
const val CONTACTS_ROUTE = "contacts"

/** Contact screens. Arguments are URL-encoded by the helpers below. */
const val CONTACT_DETAIL_ROUTE = "contacts/detail/{lookupKey}"
const val CONTACT_EDIT_ROUTE = "contacts/edit?lookupKey={lookupKey}&number={number}"

fun contactDetailRoute(lookupKey: String): String = "contacts/detail/${Uri.encode(lookupKey)}"

/** Edit [lookupKey], or create a new contact (optionally with [number] already filled in) when it is null. */
fun contactEditRoute(lookupKey: String? = null, number: String? = null): String =
    "contacts/edit?lookupKey=${Uri.encode(lookupKey.orEmpty())}&number=${Uri.encode(number.orEmpty())}"
