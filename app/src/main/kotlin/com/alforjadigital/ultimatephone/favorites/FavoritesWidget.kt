package com.alforjadigital.ultimatephone.favorites

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import com.alforjadigital.ultimatephone.di.ApplicationScope
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The favorite contacts on the home screen; [FavoritesPublisher] fills it. */
@AndroidEntryPoint
class FavoritesWidget : AppWidgetProvider() {
    @Inject
    lateinit var publisher: FavoritesPublisher

    @Inject
    @ApplicationScope
    lateinit var appScope: CoroutineScope

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        appScope.launch {
            try {
                publisher.refresh()
            } finally {
                pending.finish()
            }
        }
    }
}
