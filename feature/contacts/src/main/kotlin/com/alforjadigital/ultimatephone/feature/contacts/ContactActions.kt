package com.alforjadigital.ultimatephone.feature.contacts

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alforjadigital.ultimatephone.core.contacts.ContactDetail
import com.alforjadigital.ultimatephone.core.designsystem.Spacing

private class ContactAction(val label: Int, val icon: ImageVector, val main: Boolean = false, val onClick: () -> Unit)

/** What can be done with the contact, in a row of large buttons: only the ones it has data for. Each uses the first value. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ContactActions(contact: ContactDetail, onCall: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val phone = contact.phones.firstOrNull()?.value?.value
    val email = contact.emails.firstOrNull()?.value?.value
    val address = contact.addresses.firstOrNull()?.value?.value
    val actions = listOfNotNull(
        phone?.let { ContactAction(R.string.contact_action_call, Icons.Filled.Call, main = true) { onCall(it) } },
        phone?.let { ContactAction(R.string.contact_action_message, Icons.AutoMirrored.Filled.Message) { sendMessage(context, it) } },
        email?.let { ContactAction(R.string.contact_action_email, Icons.Filled.Email) { sendEmail(context, it) } },
        address?.let { ContactAction(R.string.contact_action_map, Icons.Filled.Place) { showOnMap(context, it) } }
    )
    if (actions.isEmpty()) return
    // With large text four labels do not fit side by side: two and two.
    val perRow = if (LocalDensity.current.fontScale >= WRAP_FONT_SCALE) 2 else actions.size
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        maxItemsInEachRow = perRow,
        horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
        verticalArrangement = Arrangement.spacedBy(Spacing.Small)
    ) {
        actions.forEach { action ->
            Button(
                onClick = action.onClick,
                shapes = ButtonDefaults.shapes(shape = MaterialTheme.shapes.large, pressedShape = MaterialTheme.shapes.small),
                colors = if (action.main) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
                contentPadding = PaddingValues(horizontal = Spacing.XSmall, vertical = Spacing.Small),
                modifier = Modifier.weight(1f).heightIn(min = ActionHeight)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.XSmall)) {
                    Icon(action.icon, contentDescription = null)
                    Text(
                        stringResource(action.label),
                        style = MaterialTheme.typography.labelLarge,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private val ActionHeight = 72.dp
private const val WRAP_FONT_SCALE = 1.3f

private fun open(context: Context, intent: Intent, failed: Int) {
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, failed, Toast.LENGTH_SHORT).show()
    }
}

internal fun sendEmail(context: Context, address: String) =
    open(context, Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", address, null)), R.string.contact_action_failed)

internal fun sendMessage(context: Context, number: String) =
    open(context, Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)), R.string.contact_action_failed)

internal fun showOnMap(context: Context, address: String) =
    open(context, Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(address))), R.string.contact_action_failed)

/** Opens a web address as people write it, with or without "https://"; nothing else than the web is ever opened from it. */
internal fun openWebsite(context: Context, address: String) =
    open(context, Intent(Intent.ACTION_VIEW, Uri.parse(webAddress(address))), R.string.contact_action_failed)

internal fun webAddress(typed: String): String {
    val text = typed.trim()
    return if (text.startsWith("http://", ignoreCase = true) || text.startsWith("https://", ignoreCase = true)) text else "https://$text"
}

/** Shares the contact as a vCard straight from the contacts provider, so every field and the photo go along. */
internal fun share(context: Context, lookupKey: String) {
    val vcard = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_VCARD_URI, Uri.encode(lookupKey))
    val send = Intent(Intent.ACTION_SEND).apply {
        type = ContactsContract.Contacts.CONTENT_VCARD_TYPE
        putExtra(Intent.EXTRA_STREAM, vcard)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    open(context, Intent.createChooser(send, null), R.string.contact_share_failed)
}
