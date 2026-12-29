package com.alforjadigital.ultimatephone.di

import android.content.Context
import com.alforjadigital.ultimatephone.core.phonenumber.LibPhoneNormalizer
import com.alforjadigital.ultimatephone.core.phonenumber.PhoneNormalizer
import com.alforjadigital.ultimatephone.core.telecom.CallController
import com.alforjadigital.ultimatephone.core.telecom.CallPlacer
import com.alforjadigital.ultimatephone.core.telecom.EmergencyNumbers
import com.alforjadigital.ultimatephone.core.telecom.RegionProvider
import com.alforjadigital.ultimatephone.core.telecom.RoleController
import com.alforjadigital.ultimatephone.core.telecom.SecretCodes
import com.alforjadigital.ultimatephone.core.telecom.SimRegionProvider
import com.alforjadigital.ultimatephone.core.telecom.SimRepository
import com.alforjadigital.ultimatephone.core.telecom.TelecomCallPlacer
import com.alforjadigital.ultimatephone.core.telecom.TelecomCalls
import com.alforjadigital.ultimatephone.core.telecom.TelecomSimRepository
import com.alforjadigital.ultimatephone.core.telecom.TelephonyEmergencyNumbers
import com.alforjadigital.ultimatephone.core.telecom.TelephonySecretCodes
import com.alforjadigital.ultimatephone.settings.CallSimPreferences
import com.alforjadigital.ultimatephone.settings.DataStoreSettingsRepository
import com.alforjadigital.ultimatephone.settings.PreferredSimCallPlacer
import com.alforjadigital.ultimatephone.settings.SettingsCallSimPreferences
import com.alforjadigital.ultimatephone.settings.SettingsRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Scope that lives as long as the process, for work that must not die with a screen. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

/** Wires the interfaces of the core modules to their Android implementations. Feature modules add their own bindings. */
@Module
@InstallIn(SingletonComponent::class)
object CoreModule {
    @Provides
    @Singleton
    @ApplicationScope
    fun applicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides
    @Singleton
    fun phoneNormalizer(): PhoneNormalizer = LibPhoneNormalizer.shared

    @Provides
    @Singleton
    fun simRepository(@ApplicationContext context: Context): SimRepository = TelecomSimRepository(context)

    @Provides
    @Singleton
    fun emergencyNumbers(@ApplicationContext context: Context): EmergencyNumbers = TelephonyEmergencyNumbers(context)

    @Provides
    @Singleton
    fun secretCodes(@ApplicationContext context: Context): SecretCodes = TelephonySecretCodes(context)

    /** Every call the app starts goes through the SIM preferences (remembered, last used, default). */
    @Provides
    @Singleton
    fun callPlacer(
        @ApplicationContext context: Context,
        sims: SimRepository,
        settings: SettingsRepository,
        normalizer: PhoneNormalizer,
        regions: RegionProvider,
        emergency: EmergencyNumbers
    ): CallPlacer = PreferredSimCallPlacer(TelecomCallPlacer(context), sims, settings, normalizer, regions, emergency)

    @Provides
    @Singleton
    fun callController(): CallController = TelecomCalls

    @Provides
    @Singleton
    fun roleController(@ApplicationContext context: Context): RoleController = RoleController(context)

    @Provides
    @Singleton
    fun settingsRepository(@ApplicationContext context: Context, @ApplicationScope scope: CoroutineScope): SettingsRepository =
        DataStoreSettingsRepository(context, scope)

    @Provides
    @Singleton
    fun callSimPreferences(settings: SettingsRepository, normalizer: PhoneNormalizer, regions: RegionProvider): CallSimPreferences =
        SettingsCallSimPreferences(settings, normalizer, regions)

    /** The SIM's country, unless the user chose a region in Settings. */
    @Provides
    @Singleton
    fun regionProvider(@ApplicationContext context: Context, settings: SettingsRepository): RegionProvider {
        val base = SimRegionProvider(context)
        return RegionProvider { settings.settings.value.regionOverride ?: base.defaultRegion() }
    }
}
