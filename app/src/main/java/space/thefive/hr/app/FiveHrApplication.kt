package space.thefive.hr.app

import android.app.Application
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.dsl.module
import space.thefive.hr.core.auth.KeystoreRefreshStore
import space.thefive.hr.core.auth.RefreshTokenStore
import space.thefive.hr.core.di.coreModule
import space.thefive.hr.core.di.shellModule
import space.thefive.hr.core.telemetry.ObservabilityTracker

/**
 * Application entry point that initializes Koin DI with the sole Keystore-backed
 * refresh token store and core observability.
 */
class FiveHrApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (GlobalContext.getOrNull() == null) {
            val platformAuthModule = module {
                single<RefreshTokenStore> {
                    KeystoreRefreshStore(androidContext())
                }
            }
            startKoin {
                androidContext(this@FiveHrApplication)
                modules(coreModule, platformAuthModule, shellModule)
            }
        }
        GlobalContext.getOrNull()?.get<ObservabilityTracker>()
    }
}
