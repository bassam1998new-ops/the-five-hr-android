package space.thefive.hr

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import java.util.Locale
import space.thefive.hr.ui.entry.EntryHome
import space.thefive.hr.mobile.MobileEntry
import space.thefive.hr.mobile.MobilePush
import space.thefive.hr.telemetry.Telemetry
import space.thefive.hr.ui.components.LocalFiveHrResources
import space.thefive.hr.ui.components.LocalFiveHrDirection
import space.thefive.hr.ui.theme.TheFiveHrTheme

class MainActivity : ComponentActivity() {
    /** Where a tapped notification asked to land, until the app has acted on it. */
    private var pushArea by mutableStateOf<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pushArea = intent.getStringExtra(MobilePush.EXTRA_AREA)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // First-party error reporting starts before the first screen, so a crash during
        // start-up is recorded too. It never changes what this activity draws.
        Telemetry.install(applicationContext)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT))
        pushArea = intent?.getStringExtra(MobilePush.EXTRA_AREA)
        setContent {
            // The activity owns the one result registry every screen's launcher binds to.
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides this@MainActivity) {
                FoundationScreen(pushArea) { pushArea = null }
            }
        }
    }
}

@Composable
internal fun FoundationScreen(pushArea: String? = null, onPushConsumed: () -> Unit = {}) {
    val context=LocalContext.current
    val config=LocalConfiguration.current
    var arabic by rememberSaveable { mutableStateOf(config.locales[0].language=="ar") }
    val localized=remember(context,config,arabic){
        val locale=Locale.forLanguageTag(if(arabic)"ar" else "en")
        context.createConfigurationContext(Configuration(config).apply {setLocale(locale);setLayoutDirection(locale)})
    }
    CompositionLocalProvider(LocalContext provides localized,
        LocalConfiguration provides localized.resources.configuration,
        LocalFiveHrResources provides localized.resources,
        LocalFiveHrDirection provides if(arabic)LayoutDirection.Rtl else LayoutDirection.Ltr,
        LocalLayoutDirection provides if(arabic)LayoutDirection.Rtl else LayoutDirection.Ltr) {
        TheFiveHrTheme(isRtlOverride=arabic) {
            Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background) {
                if (BuildConfig.DEBUG && BuildConfig.LOCAL_PREVIEW) EntryHome(arabic){arabic=!arabic}
                else MobileEntry(arabic,{arabic=!arabic},initialArea=pushArea,onAreaConsumed=onPushConsumed)
            }
        }
    }
}
