package com.alforjadigital.ultimatephone.favorites

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import com.alforjadigital.ultimatephone.MainActivity
import com.alforjadigital.ultimatephone.R
import com.alforjadigital.ultimatephone.core.contacts.ContactsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Puts the favorite contacts on the home screen: in the widget, and the first ones in the menu of the phone's icon. Both
 * open the keypad with the number written, so a stray touch does not call anybody and the SIM can be chosen.
 */
@Singleton
class FavoritesPublisher @Inject constructor(
    @ApplicationContext private val context: Context,
    private val contacts: ContactsRepository,
    private val favorites: Favorites,
    private val pictures: FavoritePictures
) {
    /** Follows the contacts while the process lives. Before the contacts permission is given there is nothing to follow. */
    suspend fun follow() {
        contacts.observeContacts().map { all -> all.filter { it.starred } }.distinctUntilChanged().collect { publish(favorites.of(it)) }
    }

    /** Reads the contacts again, for when the system asks the widget to update. */
    suspend fun refresh() = publish(favorites.load())

    private fun publish(all: List<Favorite>) {
        val withPictures = all.map { it to pictures.of(it) }
        val widgets = AppWidgetManager.getInstance(context)
        val ids = widgets.getAppWidgetIds(ComponentName(context, FavoritesWidget::class.java))
        if (ids.isNotEmpty()) {
            val items = RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(false).setViewTypeCount(1)
            withPictures.forEachIndexed { index, (favorite, picture) ->
                val item = RemoteViews(context.packageName, R.layout.widget_favorite)
                item.setTextViewText(R.id.widget_favorite_name, favorite.name)
                item.setImageViewBitmap(R.id.widget_favorite_photo, picture)
                item.setOnClickFillInIntent(R.id.widget_favorite, Intent().setData(tel(favorite)))
                items.addItem(index.toLong(), item)
            }
            val views = RemoteViews(context.packageName, R.layout.widget_favorites)
            views.setRemoteAdapter(R.id.widget_favorites, items.build())
            views.setViewVisibility(R.id.widget_empty, if (all.isEmpty()) View.VISIBLE else View.GONE)
            views.setPendingIntentTemplate(R.id.widget_favorites, keypad())
            widgets.updateAppWidget(ids, views)
        }
        publishShortcuts(withPictures.take(MAX_SHORTCUTS).map { (favorite, picture) -> shortcut(favorite, Icon.createWithBitmap(picture)) })
    }

    /** The number is filled in by the item touched, which needs a mutable intent; it can only open the keypad of this app. */
    private fun keypad(): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(Intent.ACTION_DIAL).setClass(context, MainActivity::class.java),
        PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun shortcut(favorite: Favorite, icon: Icon): ShortcutInfo = ShortcutInfo.Builder(context, "favorite:" + favorite.lookupKey)
        .setActivity(ComponentName(context, MainActivity::class.java))
        .setShortLabel(favorite.name)
        .setIcon(icon)
        .setIntent(Intent(Intent.ACTION_DIAL, tel(favorite)).setClass(context, MainActivity::class.java))
        .build()

    private fun publishShortcuts(shortcuts: List<ShortcutInfo>) {
        try {
            // False when the system limits an app in the background; the next change or start tries again.
            context.getSystemService(ShortcutManager::class.java)?.setDynamicShortcuts(shortcuts)
        } catch (e: IllegalStateException) {
            // The phone has not been unlocked since it started.
            Log.w(TAG, "shortcuts not published: ${e.javaClass.simpleName}")
        }
    }

    private fun tel(favorite: Favorite): Uri = Uri.fromParts("tel", favorite.number, null)

    private companion object {
        const val TAG = "Favorites"

        /** Launchers show four, and one is "New contact". */
        const val MAX_SHORTCUTS = 3
    }
}
