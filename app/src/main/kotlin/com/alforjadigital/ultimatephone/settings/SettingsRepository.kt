package com.alforjadigital.ultimatephone.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.alforjadigital.ultimatephone.core.designsystem.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** User choices that need no database. */
data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** Key of the SIM used by default; null means "ask the system". */
    val defaultSimKey: String? = null,
    /** SIM remembered per number (E.164), set when the user explicitly picks a SIM for it. */
    val simByNumber: Map<String, String> = emptyMap(),
    /** ISO region that overrides the SIM country for numbers without a country code. */
    val regionOverride: String? = null,
    /** Use the Material You colours of the wallpaper instead of the brand teal and mint. Off by default. */
    val useSystemColors: Boolean = false,
    /** Keep the screens in portrait instead of following the device rotation. Off by default. */
    val lockPortrait: Boolean = false,
    /** Answer or decline a call by dragging a slider; off, with two buttons. On by default. */
    val slideToAnswer: Boolean = true
)

interface SettingsRepository {
    val settings: StateFlow<UserSettings>

    suspend fun setThemeMode(mode: ThemeMode)

    suspend fun setDefaultSim(key: String?)

    suspend fun rememberSim(numberE164: String, simKey: String)

    suspend fun setRegionOverride(region: String?)

    suspend fun setUseSystemColors(enabled: Boolean)

    suspend fun setLockPortrait(enabled: Boolean)

    suspend fun setSlideToAnswer(enabled: Boolean)
}

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class DataStoreSettingsRepository(context: Context, scope: CoroutineScope) : SettingsRepository {
    private val store = context.applicationContext.settingsStore

    override val settings: StateFlow<UserSettings> = store.data.map { prefs ->
        UserSettings(
            themeMode = prefs[THEME]?.let { name -> ThemeMode.entries.firstOrNull { it.name == name } } ?: ThemeMode.SYSTEM,
            defaultSimKey = prefs[DEFAULT_SIM],
            simByNumber = SimMemoryCodec.decode(prefs[SIM_BY_NUMBER].orEmpty()),
            regionOverride = prefs[REGION],
            useSystemColors = prefs[SYSTEM_COLORS] ?: false,
            lockPortrait = prefs[LOCK_PORTRAIT] ?: false,
            slideToAnswer = prefs[SLIDE_TO_ANSWER] ?: true
        )
    }.stateIn(scope, SharingStarted.Eagerly, UserSettings())

    override suspend fun setThemeMode(mode: ThemeMode) {
        store.edit { it[THEME] = mode.name }
    }

    override suspend fun setDefaultSim(key: String?) {
        store.edit { if (key == null) it.remove(DEFAULT_SIM) else it[DEFAULT_SIM] = key }
    }

    override suspend fun rememberSim(numberE164: String, simKey: String) {
        store.edit { prefs ->
            val current = SimMemoryCodec.decode(prefs[SIM_BY_NUMBER].orEmpty())
            prefs[SIM_BY_NUMBER] = SimMemoryCodec.encode(current + (numberE164 to simKey))
        }
    }

    override suspend fun setRegionOverride(region: String?) {
        store.edit { if (region == null) it.remove(REGION) else it[REGION] = region.uppercase() }
    }

    override suspend fun setUseSystemColors(enabled: Boolean) {
        store.edit { it[SYSTEM_COLORS] = enabled }
    }

    override suspend fun setLockPortrait(enabled: Boolean) {
        store.edit { it[LOCK_PORTRAIT] = enabled }
    }

    override suspend fun setSlideToAnswer(enabled: Boolean) {
        store.edit { it[SLIDE_TO_ANSWER] = enabled }
    }

    private companion object {
        val THEME = stringPreferencesKey("theme_mode")
        val DEFAULT_SIM = stringPreferencesKey("default_sim")
        val SIM_BY_NUMBER = stringPreferencesKey("sim_by_number")
        val REGION = stringPreferencesKey("region_override")
        val SYSTEM_COLORS = booleanPreferencesKey("use_system_colors")
        val LOCK_PORTRAIT = booleanPreferencesKey("lock_portrait")
        val SLIDE_TO_ANSWER = booleanPreferencesKey("slide_to_answer")
    }
}
