package space.thefive.hr.foundation

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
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
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import java.util.Locale
import space.thefive.hr.ui.entry.EntryHome
import space.thefive.hr.mobile.MobileEntry
import space.thefive.hr.ui.components.LocalFiveHrResources
import space.thefive.hr.ui.components.LocalFiveHrDirection
import space.thefive.hr.ui.theme.TheFiveHrTheme
import space.thefive.hr.ui.theme.FiveHrFontFamilies

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT))
        setContent { FoundationScreen() }
    }
}

private val brandFonts=FiveHrFontFamilies(
    display=FontFamily(Font(R.font.poppins_400,FontWeight.Normal),Font(R.font.poppins_600,FontWeight.SemiBold),
        Font(R.font.poppins_700,FontWeight.Bold),Font(R.font.poppins_800,FontWeight.ExtraBold)),
    ui=FontFamily(Font(R.font.mulish_400,FontWeight.Normal),Font(R.font.mulish_600,FontWeight.SemiBold),
        Font(R.font.mulish_700,FontWeight.Bold),Font(R.font.mulish_800,FontWeight.ExtraBold)),
    arabic=FontFamily(Font(R.font.cairo_400,FontWeight.Normal),Font(R.font.cairo_600,FontWeight.SemiBold),
        Font(R.font.cairo_700,FontWeight.Bold),Font(R.font.cairo_800,FontWeight.ExtraBold)),
    mono=FontFamily(Font(R.font.spline_sans_mono_400,FontWeight.Normal),Font(R.font.spline_sans_mono_600,FontWeight.SemiBold),
        Font(R.font.spline_sans_mono_700,FontWeight.Bold))
)

@Composable
internal fun FoundationScreen() {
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
        TheFiveHrTheme(fonts=brandFonts,isRtlOverride=arabic) {
            Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background) {
                if (BuildConfig.DEBUG && BuildConfig.LOCAL_PREVIEW) EntryHome(arabic){arabic=!arabic}
                else MobileEntry(arabic){arabic=!arabic}
            }
        }
    }
}
