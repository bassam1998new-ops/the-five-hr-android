package space.thefive.hr

import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import space.thefive.hr.app.AppNavHost
import space.thefive.hr.app.LegacyBridge
import space.thefive.hr.core.ui.UndoController
import space.thefive.hr.feature.attendance.AttendanceViewModel
import space.thefive.hr.feature.auth.AuthViewModel
import space.thefive.hr.feature.home.HomeViewModel
import space.thefive.hr.feature.leave.LeaveViewModel
import space.thefive.hr.feature.notifications.NotificationsViewModel
import space.thefive.hr.feature.payroll.PayslipsViewModel
import space.thefive.hr.feature.people.PeopleDocumentsViewModel
import space.thefive.hr.feature.profile.ProfileViewModel
import space.thefive.hr.feature.security.SessionsViewModel
import space.thefive.hr.feature.shell.ShellViewModel
import space.thefive.hr.telemetry.Telemetry
import space.thefive.hr.ui.components.LocalFiveHrDirection
import space.thefive.hr.ui.components.LocalFiveHrResources
import space.thefive.hr.ui.entry.EntryHome
import space.thefive.hr.ui.theme.TheFiveHrTheme
import java.util.Locale

class MainActivity : ComponentActivity() {
    /** Where a tapped notification asked to land, until the app has acted on it. */
    private var pushArea by mutableStateOf<String?>(null)
    private var pushId by mutableStateOf<String?>(null)
    private var pushType by mutableStateOf<String?>(null)

    private fun capturePushExtras(targetIntent: Intent?) {
        pushArea = targetIntent?.getStringExtra(LegacyBridge.EXTRA_PUSH_AREA)
        pushId = targetIntent?.getStringExtra(EXTRA_PUSH_ID)
        pushType = targetIntent?.getStringExtra(EXTRA_PUSH_TYPE)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        capturePushExtras(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // First-party error reporting starts before the first screen, so a crash during
        // start-up is recorded too. It never changes what this activity draws.
        Telemetry.install(applicationContext)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
        )
        capturePushExtras(intent)
        setContent {
            FoundationScreen(
                pushArea = pushArea,
                pushId = pushId,
                pushType = pushType,
            ) {
                pushArea = null
                pushId = null
                pushType = null
            }
        }
    }

    companion object {
        const val EXTRA_PUSH_ID = "id"
        const val EXTRA_PUSH_TYPE = "type"
    }
}

@Composable
internal fun FoundationScreen(
    pushArea: String? = null,
    pushId: String? = null,
    pushType: String? = null,
    onPushConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val config = LocalConfiguration.current

    if (BuildConfig.DEBUG && BuildConfig.LOCAL_PREVIEW) {
        var arabic by rememberSaveable { mutableStateOf(config.locales[0].language == "ar") }
        val localized = remember(context, config, arabic) {
            val locale = Locale.forLanguageTag(if (arabic) "ar" else "en")
            context.createConfigurationContext(
                Configuration(config).apply {
                    setLocale(locale)
                    setLayoutDirection(locale)
                },
            )
        }
        CompositionLocalProvider(
            LocalContext provides localized,
            LocalConfiguration provides localized.resources.configuration,
            LocalFiveHrResources provides localized.resources,
            LocalFiveHrDirection provides if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr,
            LocalLayoutDirection provides if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr,
        ) {
            TheFiveHrTheme(isRtlOverride = arabic) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    EntryHome(arabic) { arabic = !arabic }
                }
            }
        }
        return
    }

    val shellViewModel: ShellViewModel = koinViewModel()
    val authViewModel: AuthViewModel = koinViewModel()
    val homeViewModel: HomeViewModel = koinViewModel()
    val profileViewModel: ProfileViewModel = koinViewModel()
    val sessionsViewModel: SessionsViewModel = koinViewModel()
    val notificationsViewModel: NotificationsViewModel = koinViewModel()
    val attendanceViewModel: AttendanceViewModel = koinViewModel()
    val leaveViewModel: LeaveViewModel = koinViewModel()
    val payslipsViewModel: PayslipsViewModel = koinViewModel()
    val peopleDocumentsViewModel: PeopleDocumentsViewModel = koinViewModel()
    val undoController: UndoController = koinInject()
    val shellState by shellViewModel.uiState.collectAsStateWithLifecycle()
    val arabic = shellState.isArabic
    val localized = remember(context, config, arabic) {
        val locale = Locale.forLanguageTag(if (arabic) "ar" else "en")
        context.createConfigurationContext(
            Configuration(config).apply {
                setLocale(locale)
                setLayoutDirection(locale)
            },
        )
    }
    CompositionLocalProvider(
        LocalContext provides localized,
        LocalConfiguration provides localized.resources.configuration,
        LocalFiveHrResources provides localized.resources,
        LocalFiveHrDirection provides if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr,
        LocalLayoutDirection provides if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr,
    ) {
        TheFiveHrTheme(isRtlOverride = arabic) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                AppNavHost(
                    shellState = shellState,
                    onToggleLanguage = shellViewModel::toggleLanguage,
                    onRetryStatus = shellViewModel::checkApiStatus,
                    pushArea = pushArea,
                    pushId = pushId,
                    pushType = pushType,
                    onPushConsumed = onPushConsumed,
                    onOpenUpdateUrl = { url ->
                        if (url.startsWith("https://")) {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                        }
                    },
                    onOpenPdfUrl = { url ->
                        if (url.startsWith("https://", ignoreCase = true)) {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                        }
                    },
                    onDismissUpdate = shellViewModel::dismissRecommendedUpdate,
                    authViewModel = authViewModel,
                    homeViewModel = homeViewModel,
                    profileViewModel = profileViewModel,
                    sessionsViewModel = sessionsViewModel,
                    notificationsViewModel = notificationsViewModel,
                    attendanceViewModel = attendanceViewModel,
                    leaveViewModel = leaveViewModel,
                    payslipsViewModel = payslipsViewModel,
                    peopleDocumentsViewModel = peopleDocumentsViewModel,
                    undoController = undoController,
                )
            }
        }
    }
}
