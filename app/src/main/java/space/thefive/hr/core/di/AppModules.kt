package space.thefive.hr.core.di

import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import space.thefive.hr.BuildConfig
import space.thefive.hr.core.auth.AuthRepository
import space.thefive.hr.core.auth.AuthTokenOwner
import space.thefive.hr.core.auth.InMemoryRefreshTokenStore
import space.thefive.hr.core.auth.RefreshTokenStore
import space.thefive.hr.core.config.UpgradeRequiredSignal
import space.thefive.hr.core.network.ApiV1Client
import space.thefive.hr.core.network.DinaSseClient
import space.thefive.hr.core.network.SignedUploadClient
import space.thefive.hr.core.push.DataStoreDeviceIdStore
import space.thefive.hr.core.push.DeviceIdStore
import space.thefive.hr.core.push.PushTokenRegistrar
import space.thefive.hr.core.settings.AppLockPreferencesStore
import space.thefive.hr.core.settings.DataStoreAppLockPreferences
import space.thefive.hr.core.settings.DataStoreLocalePreferences
import space.thefive.hr.core.settings.DataStoreUpdateBannerPreferences
import space.thefive.hr.core.settings.LocalePreferencesStore
import space.thefive.hr.core.settings.UpdateBannerPreferencesStore
import space.thefive.hr.core.settings.localePreferencesDataStore
import space.thefive.hr.core.telemetry.CoreObservability
import space.thefive.hr.core.telemetry.ObservabilityTracker
import space.thefive.hr.core.ui.UndoController
import space.thefive.hr.feature.approvals.ApprovalsViewModel
import space.thefive.hr.feature.attendance.AttendanceViewModel
import space.thefive.hr.feature.attendance.CheckinLocationProvider
import space.thefive.hr.feature.attendance.FusedCheckinLocationProvider
import space.thefive.hr.feature.auth.AuthViewModel
import space.thefive.hr.feature.billing.BillingViewModel
import space.thefive.hr.feature.company.CompanyViewModel
import space.thefive.hr.feature.dina.DinaViewModel
import space.thefive.hr.feature.hiring.HiringViewModel
import space.thefive.hr.feature.home.HomeViewModel
import space.thefive.hr.feature.leave.LeaveViewModel
import space.thefive.hr.feature.notifications.NotificationsViewModel
import space.thefive.hr.feature.payroll.PayrollHubViewModel
import space.thefive.hr.feature.payroll.PayslipsViewModel
import space.thefive.hr.feature.people.PeopleDocumentsViewModel
import space.thefive.hr.feature.profile.ProfileViewModel
import space.thefive.hr.feature.security.SessionsViewModel
import space.thefive.hr.feature.shell.ShellViewModel
import kotlin.coroutines.resume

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
    single<AppLockPreferencesStore> {
        DataStoreAppLockPreferences(androidContext().localePreferencesDataStore)
    }
    single<RefreshTokenStore> {
        InMemoryRefreshTokenStore()
    }
    single {
        AuthTokenOwner(refreshStore = get())
    }
    single {
        UpgradeRequiredSignal()
    }
    single<ObservabilityTracker> {
        CoreObservability(
            context = androidContext(),
            buildEnabled = BuildConfig.FIVEHR_TELEMETRY_ENABLED,
            sentryDsn = BuildConfig.FIVEHR_SENTRY_DSN,
            postHogApiKey = BuildConfig.FIVEHR_POSTHOG_API_KEY,
            releaseName = "${BuildConfig.VERSION_NAME}+${BuildConfig.VERSION_CODE}",
            environment = if (BuildConfig.FIVEHR_STAGING_BUILD) "staging" else "production",
            proguardUuid = BuildConfig.FIVEHR_PROGUARD_UUID,
        )
    }
    single {
        val localePrefs: LocalePreferencesStore = get()
        ApiV1Client(
            baseUrl = BuildConfig.FIVEHR_API_V1_URL,
            tokenOwner = get(),
            languageProvider = { localePrefs.currentLanguageTag() },
            upgradeRequiredSignal = get(),
            observability = get(),
        )
    }
    single {
        val localePrefs: LocalePreferencesStore = get()
        DinaSseClient(
            baseUrl = BuildConfig.FIVEHR_API_V1_URL,
            tokenOwner = get(),
            apiClient = get(),
            languageProvider = { localePrefs.currentLanguageTag() },
            upgradeRequiredSignal = get(),
            observability = get(),
        )
    }
    single {
        SignedUploadClient(apiClient = get())
    }
    single<DeviceIdStore> {
        DataStoreDeviceIdStore(androidContext().localePreferencesDataStore)
    }
    single {
        PushTokenRegistrar(
            apiClient = get(),
            deviceIdStore = get(),
            localePreferences = get(),
        )
    }
    single {
        val bannerPrefs: UpdateBannerPreferencesStore = get()
        AuthRepository(
            apiClient = get(),
            tokenOwner = get(),
            pushTokenRegistrar = get(),
            fcmTokenProvider = { fetchCurrentFcmTokenBestEffort() },
            onClearUserPreferences = { bannerPrefs.clear() },
        )
    }
    single {
        UndoController()
    }
    single<CheckinLocationProvider> {
        FusedCheckinLocationProvider(androidContext())
    }
}

private suspend fun fetchCurrentFcmTokenBestEffort(): String? =
    withTimeoutOrNull(3_000L) {
        suspendCancellableCoroutine { continuation ->
            try {
                FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                    if (continuation.isActive) {
                        val token = if (task.isSuccessful) task.result else null
                        continuation.resume(token)
                    }
                }
            } catch (_: Throwable) {
                if (continuation.isActive) {
                    continuation.resume(null)
                }
            }
        }
    }

/**
 * Slice 0.5 clean shell, Slice 1 auth, and Slice 2 home/profile/security feature bindings.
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
            upgradeRequiredSignal = get(),
        )
    }
    viewModel {
        AuthViewModel(authRepository = get())
    }
    viewModel {
        HomeViewModel(apiClient = get())
    }
    viewModel {
        ProfileViewModel(
            apiClient = get(),
            localePreferences = get(),
            undoController = get(),
        )
    }
    viewModel {
        SessionsViewModel(
            apiClient = get(),
            undoController = get(),
        )
    }
    viewModel {
        NotificationsViewModel(
            apiClient = get(),
            undoController = get(),
        )
    }
    viewModel {
        AttendanceViewModel(
            apiClient = get(),
            undoController = get(),
            locationProvider = get(),
        )
    }
    viewModel {
        LeaveViewModel(
            apiClient = get(),
            undoController = get(),
            signedUploadClient = get(),
        )
    }
    viewModel {
        PayslipsViewModel(apiClient = get())
    }
    viewModel {
        PayrollHubViewModel(
            apiClient = get(),
            undoController = get(),
        )
    }
    viewModel {
        PeopleDocumentsViewModel(
            apiClient = get(),
            undoController = get(),
        )
    }
    viewModel {
        ApprovalsViewModel(
            apiClient = get(),
            undoController = get(),
        )
    }
    viewModel {
        DinaViewModel(
            apiClient = get(),
            dinaSseClient = get(),
            localePreferences = get(),
            undoController = get(),
        )
    }
    viewModel {
        HiringViewModel(
            apiClient = get(),
            undoController = get(),
            signedUploadClient = get(),
        )
    }
    viewModel {
        CompanyViewModel(
            apiClient = get(),
            undoController = get(),
        )
    }
    viewModel {
        BillingViewModel(
            apiClient = get(),
        )
    }
}
