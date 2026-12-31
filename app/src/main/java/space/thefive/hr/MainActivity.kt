package space.thefive.hr

import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import org.koin.core.context.GlobalContext
import space.thefive.hr.app.AppNavHost
import space.thefive.hr.app.NavRoute
import space.thefive.hr.core.config.AppGateDecision
import space.thefive.hr.core.telemetry.ObservabilityTracker
import space.thefive.hr.core.ui.UndoController
import space.thefive.hr.core.updates.PlayInAppUpdateCoordinator
import space.thefive.hr.feature.auth.AuthViewModel
import space.thefive.hr.feature.hiring.SharedCvAttachment
import space.thefive.hr.feature.hiring.SharedCvAttachmentResolver
import space.thefive.hr.feature.shell.ShellViewModel
import space.thefive.hr.ui.components.LocalFiveHrDirection
import space.thefive.hr.ui.components.LocalFiveHrResources
import space.thefive.hr.ui.theme.TheFiveHrTheme
import java.util.Locale

class MainActivity : ComponentActivity() {
    /** Where a tapped notification or verified App Link asked to land, until consumed. */
    private var pushArea by mutableStateOf<String?>(null)
    private var pushId by mutableStateOf<String?>(null)
    private var pushType by mutableStateOf<String?>(null)
    private var deepLinkUri by mutableStateOf<String?>(null)
    private var sharedCvAttachment by mutableStateOf<SharedCvAttachment?>(null)

    private lateinit var updateCoordinator: PlayInAppUpdateCoordinator

    private fun captureLaunchIntent(targetIntent: Intent?) {
        if (targetIntent?.action == Intent.ACTION_SEND) {
            // Preserve the actual shared PDF/DOCX URI for canonical candidate CV attachment (`#2902`)
            val extracted = SharedCvAttachmentResolver.extractFromIntent(this, targetIntent)
            sharedCvAttachment = extracted
            pushArea = "hiring"
            pushId = null
            pushType = null
            deepLinkUri = null
            return
        }
        pushArea = targetIntent?.getStringExtra(EXTRA_PUSH_AREA)
        pushId = targetIntent?.getStringExtra(EXTRA_PUSH_ID)
        pushType = targetIntent?.getStringExtra(EXTRA_PUSH_TYPE)
        deepLinkUri = if (targetIntent?.action == Intent.ACTION_VIEW) {
            targetIntent.dataString
        } else {
            null
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureLaunchIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Ensure CoreObservability is initialized before any UI or network work starts.
        runCatching { GlobalContext.getOrNull()?.get<ObservabilityTracker>() }
        updateCoordinator = PlayInAppUpdateCoordinator(this)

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
        captureLaunchIntent(intent)
        setContent {
            FoundationScreen(
                pushArea = pushArea,
                pushId = pushId,
                pushType = pushType,
                onPushConsumed = {
                    pushArea = null
                    pushId = null
                    pushType = null
                },
                deepLinkUri = deepLinkUri,
                onDeepLinkConsumed = { deepLinkUri = null },
                sharedCvAttachment = sharedCvAttachment,
                onSharedCvConsumed = { sharedCvAttachment = null },
                onReadSharedCvBytes = { uriString ->
                    SharedCvAttachmentResolver.readBoundedBytes(this@MainActivity, uriString)
                },
                onLaunchAppUpdate = { decision, isStagingBuild ->
                    updateCoordinator.launchUpdate(
                        decision = decision,
                        isStagingBuild = isStagingBuild,
                    )
                },
            )
        }
    }

    companion object {
        const val EXTRA_PUSH_AREA = "area"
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
    deepLinkUri: String? = null,
    onDeepLinkConsumed: () -> Unit = {},
    sharedCvAttachment: SharedCvAttachment? = null,
    onSharedCvConsumed: () -> Unit = {},
    onReadSharedCvBytes: suspend (String) -> Result<ByteArray> = {
        Result.failure(IllegalStateException("Shared file reader unavailable"))
    },
    onLaunchAppUpdate: ((AppGateDecision, Boolean) -> Unit)? = null,
) {
    val context = LocalContext.current
    val config = LocalConfiguration.current

    val shellViewModel: ShellViewModel = koinViewModel()
    val authViewModel: AuthViewModel = koinViewModel()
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
    val activityResultRegistryOwner = LocalActivityResultRegistryOwner.current
    val onBackPressedDispatcherOwner = LocalOnBackPressedDispatcherOwner.current
    val localizedProviders = buildList {
        add(LocalContext provides localized)
        add(LocalConfiguration provides localized.resources.configuration)
        add(LocalFiveHrResources provides localized.resources)
        add(LocalFiveHrDirection provides if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr)
        add(LocalLayoutDirection provides if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr)
        if (activityResultRegistryOwner != null) {
            add(LocalActivityResultRegistryOwner provides activityResultRegistryOwner)
        }
        if (onBackPressedDispatcherOwner != null) {
            add(LocalOnBackPressedDispatcherOwner provides onBackPressedDispatcherOwner)
        }
    }
    CompositionLocalProvider(*localizedProviders.toTypedArray()) {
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
                    deepLinkUri = deepLinkUri,
                    onDeepLinkConsumed = onDeepLinkConsumed,
                    sharedCvAttachment = sharedCvAttachment,
                    onSharedCvConsumed = onSharedCvConsumed,
                    onReadSharedCvBytes = onReadSharedCvBytes,
                    initialRoute = NavRoute.Launch,
                    onOpenUpdateUrl = { url ->
                        if (url.startsWith("https://")) {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                        }
                    },
                    onLaunchAppUpdate = if (onLaunchAppUpdate != null) {
                        { decision -> onLaunchAppUpdate(decision, shellState.isStagingBuild) }
                    } else {
                        null
                    },
                    onOpenPdfUrl = { url ->
                        if (url.startsWith("https://", ignoreCase = true)) {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                        }
                    },
                    onOpenPdfBytes = { fileName, bytes ->
                        runCatching {
                            val dir = File(context.cacheDir, "payslips").apply { mkdirs() }
                            val safeName = fileName
                                .replace(Regex("""[^a-zA-Z0-9._-]"""), "-")
                                .ifBlank { "document.pdf" }
                            val outFile = File(dir, safeName).apply { writeBytes(bytes) }
                            val uri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.payslips",
                                outFile,
                            )
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(uri, "application/pdf")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(intent)
                        }
                    },
                    onDismissUpdate = shellViewModel::dismissRecommendedUpdate,
                    authViewModel = authViewModel,
                    undoController = undoController,
                )
            }
        }
    }
}
