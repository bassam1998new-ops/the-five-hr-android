package space.thefive.hr.core.di

import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import space.thefive.hr.BuildConfig
import space.thefive.hr.core.auth.AuthRepository
import space.thefive.hr.core.auth.AuthTokenOwner
import space.thefive.hr.core.auth.InMemoryRefreshTokenStore
import space.thefive.hr.core.auth.RefreshTokenStore
import space.thefive.hr.core.network.ApiV1Client
import space.thefive.hr.core.settings.DataStoreLocalePreferences
import space.thefive.hr.core.settings.DataStoreUpdateBannerPreferences
import space.thefive.hr.core.settings.LocalePreferencesStore
import space.thefive.hr.core.settings.UpdateBannerPreferencesStore
import space.thefive.hr.core.settings.localePreferencesDataStore
import space.thefive.hr.feature.auth.AuthViewModel
import space.thefive.hr.feature.shell.ShellViewModel

/**
 * Core infrastructure bindings shared across features.
 * Zero direct imports from the deprecated `mobile/` package.
 */
val coreModule = module {
    single<LocalePreferencesStore> {
        DataStoreLocalePreferences(androidContext().localePreferencesDataStore)
    }
    single<UpdateBannerPreferencesStore> {
        DataStoreUpdateBannerPreferences(androidContext().localePreferencesDataStore)
    }
    single<RefreshTokenStore> {
        InMemoryRefreshTokenStore()
    }
    single {
        AuthTokenOwner(refreshStore = get())
    }
    single {
        val localePrefs: LocalePreferencesStore = get()
        ApiV1Client(
            baseUrl = BuildConfig.FIVEHR_API_V1_URL,
            tokenOwner = get(),
            languageProvider = { localePrefs.currentLanguageTag() },
        )
    }
    single {
        AuthRepository(
            apiClient = get(),
            tokenOwner = get(),
        )
    }
}

/**
 * Slice 0.5 clean shell and Slice 1 auth feature bindings.
 */
val shellModule = module {
    viewModel {
        ShellViewModel(
            localePreferences = get(),
            apiClient = get(),
            isStagingBuild = BuildConfig.FIVEHR_STAGING_BUILD,
            apiV1Url = BuildConfig.FIVEHR_API_V1_URL,
            updateBannerPreferences = get(),
            currentVersionCode = BuildConfig.VERSION_CODE,
        )
    }
    viewModel {
        AuthViewModel(authRepository = get())
    }
}
