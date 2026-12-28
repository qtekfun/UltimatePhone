package com.alforjadigital.ultimatephone.contacts

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** The second icon on the home screen, the one that opens the contacts. The system remembers whether it is shown. */
class ContactsIcon @Inject constructor(@ApplicationContext private val context: Context) {
    private val component = ComponentName(context, "com.alforjadigital.ultimatephone.contacts.ContactsLauncher")

    fun isShown(): Boolean = context.packageManager.getComponentEnabledSetting(component) != PackageManager.COMPONENT_ENABLED_STATE_DISABLED

    fun setShown(shown: Boolean) = context.packageManager.setComponentEnabledSetting(
        component,
        if (shown) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
        PackageManager.DONT_KILL_APP
    )
}
