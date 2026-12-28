package com.alforjadigital.ultimatephone.contacts

import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alforjadigital.ultimatephone.MainActivity
import com.alforjadigital.ultimatephone.core.designsystem.UltimatePhoneTheme
import com.alforjadigital.ultimatephone.feature.contacts.ContactRequestHost
import com.alforjadigital.ultimatephone.feature.contacts.ContactRequests
import com.alforjadigital.ultimatephone.feature.contacts.ContactsHost
import com.alforjadigital.ultimatephone.feature.contacts.IntentFacts
import com.alforjadigital.ultimatephone.orientationFor
import com.alforjadigital.ultimatephone.settings.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** What both contact activities share: the user's theme and orientation, and the way to the keypad. */
abstract class ContactsBaseActivity : ComponentActivity() {
    @Inject
    lateinit var settings: SettingsRepository

    protected fun show(content: @Composable () -> Unit) {
        enableEdgeToEdge()
        setContent {
            val prefs by settings.settings.collectAsStateWithLifecycle()
            LaunchedEffect(prefs.lockPortrait) { requestedOrientation = orientationFor(prefs.lockPortrait) }
            UltimatePhoneTheme(mode = prefs.themeMode, useSystemColors = prefs.useSystemColors) {
                Surface(color = MaterialTheme.colorScheme.surface) { Box(Modifier.fillMaxSize().imePadding()) { content() } }
            }
        }
    }

    protected fun openKeypad(number: String) {
        startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)).setClass(this, MainActivity::class.java))
    }
}

/** The contacts app: what its own icon opens, in its own window. */
@AndroidEntryPoint
class ContactsActivity : ContactsBaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        show { ContactsHost(onDial = ::openKeypad) }
    }
}

/**
 * Does what other apps ask of the phone's contacts: show, create, edit or choose one, or open a contacts file. It runs in
 * the window of the app that asked, and nothing is written until the user saves it.
 */
@AndroidEntryPoint
class ContactRequestActivity : ContactsBaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        val request = ContactRequests.of(factsOf(intent))
        if (request == null) {
            finish()
            return
        }
        show { ContactRequestHost(request, onDial = ::openKeypad, onFinish = ::finishWith) }
    }

    /** The caller may not have the contacts permission: it is allowed to read the one contact the user gave it. */
    private fun finishWith(uri: Uri?) {
        if (uri != null) setResult(RESULT_OK, Intent().setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        finish()
    }

    private fun factsOf(intent: Intent) = IntentFacts(
        action = intent.action,
        // Many apps only give the address; its type then comes from the app that owns it, as when the system matched the intent.
        type = intent.resolveType(this),
        data = intent.dataString,
        extra = { key -> extra(intent, key) }
    )

    /** Extras come from other apps: one that cannot be read counts as missing. */
    @Suppress("DEPRECATION", "TooGenericExceptionCaught")
    private fun extra(intent: Intent, key: String): Any? = try {
        if (key == ContactRequests.EXTRA_ROWS) {
            IntentCompat.getParcelableArrayListExtra(intent, key, ContentValues::class.java)?.map { row -> row.keySet().associateWith { row.get(it) } }
        } else {
            intent.extras?.get(key)
        }
    } catch (e: RuntimeException) {
        Log.w(TAG, "extra not readable: ${e.javaClass.simpleName}")
        null
    }

    private companion object {
        const val TAG = "ContactRequest"
    }
}
