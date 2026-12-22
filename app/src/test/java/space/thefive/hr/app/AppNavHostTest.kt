package space.thefive.hr.app

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import space.thefive.hr.core.config.AppGateDecision
import space.thefive.hr.feature.shell.ShellApiStatus
import space.thefive.hr.feature.shell.ShellUiState
import space.thefive.hr.ui.components.LocalFiveHrDirection
import space.thefive.hr.ui.components.LocalFiveHrResources
import space.thefive.hr.ui.theme.TheFiveHrTheme
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class AppNavHostTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun rendersShellInEnglishAndArabicAndNavigatesToLegacy() {
        composeRule.setContent {
            val context = LocalContext.current
            val config = LocalConfiguration.current
            var state by remember {
                mutableStateOf(
                    ShellUiState(
                        isArabic = false,
                        isStagingBuild = true,
                        apiV1Url = "https://api.staging.thefive.space",
                        apiStatus = ShellApiStatus.Offline("preview", "req-test"),
                    ),
                )
            }
            val locale = Locale.forLanguageTag(if (state.isArabic) "ar" else "en")
            val localized = remember(context, config, state.isArabic) {
                context.createConfigurationContext(
                    Configuration(config).apply {
                        setLocale(locale)
                        setLayoutDirection(locale)
                    },
                )
            }
            val direction = if (state.isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
            CompositionLocalProvider(
                LocalContext provides localized,
                LocalConfiguration provides localized.resources.configuration,
                LocalFiveHrResources provides localized.resources,
                LocalFiveHrDirection provides direction,
                LocalLayoutDirection provides direction,
            ) {
                TheFiveHrTheme(isRtlOverride = state.isArabic) {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        AppNavHost(
                            shellState = state,
                            onToggleLanguage = { state = state.copy(isArabic = !state.isArabic) },
                            onRetryStatus = {},
                            legacyContent = { arabic, _, section, _ ->
                                Box(modifier = Modifier.fillMaxSize()) {
                                    Text(
                                        text = "legacy:$arabic:${section ?: "root"}",
                                        modifier = Modifier.testTag("legacy_stub"),
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }

        // Starts on ShellHome in English (LTR)
        composeRule.onNodeWithTag("shell_title").assertIsDisplayed()
        composeRule.onNodeWithTag("shell_language_toggle").performClick()

        // Switches to Arabic (RTL) while staying on ShellHome
        composeRule.onNodeWithTag("shell_title").assertIsDisplayed()

        // Navigates to Legacy route
        composeRule.onNodeWithTag("shell_open_legacy").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("legacy_stub").assertIsDisplayed()
    }

    @Test
    fun pushAreaRoutesDirectlyIntoLegacySection() {
        var observedSection: String? = "unset"
        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavHost(
                        shellState = ShellUiState(
                            isArabic = false,
                            isStagingBuild = true,
                            apiV1Url = "https://api.staging.thefive.space",
                            apiStatus = ShellApiStatus.Live("req-live"),
                        ),
                        onToggleLanguage = {},
                        onRetryStatus = {},
                        pushArea = "approvals",
                        legacyContent = { _, _, section, _ ->
                            observedSection = section
                            Box(modifier = Modifier.fillMaxSize()) {
                                Text(
                                    text = "legacy:${section ?: "root"}",
                                    modifier = Modifier.testTag("legacy_push_stub"),
                                )
                            }
                        },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("legacy_push_stub").assertIsDisplayed()
        assertEquals("approvals", observedSection)
    }

    @Test
    fun maintenanceGateBlocksShellAndLegacyEvenWithPushArea() {
        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavHost(
                        shellState = ShellUiState(
                            isArabic = false,
                            isStagingBuild = true,
                            apiV1Url = "https://api.staging.thefive.space",
                            apiStatus = ShellApiStatus.Live("req-live"),
                            gateDecision = AppGateDecision.Maintenance(
                                title = "System maintenance",
                                body = "Please retry shortly.",
                            ),
                        ),
                        onToggleLanguage = {},
                        onRetryStatus = {},
                        pushArea = "approvals",
                        legacyContent = { _, _, _, _ ->
                            Box(modifier = Modifier.fillMaxSize()) {
                                Text(
                                    text = "legacy",
                                    modifier = Modifier.testTag("legacy_blocked_stub"),
                                )
                            }
                        },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("gate_maintenance_title").assertIsDisplayed()
        composeRule.onNodeWithTag("shell_title").assertDoesNotExist()
        composeRule.onNodeWithTag("legacy_blocked_stub").assertDoesNotExist()
    }

    @Test
    fun forceUpdateGateBlocksShellAndLegacy() {
        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavHost(
                        shellState = ShellUiState(
                            isArabic = false,
                            isStagingBuild = true,
                            apiV1Url = "https://api.staging.thefive.space",
                            apiStatus = ShellApiStatus.Live("req-live"),
                            gateDecision = AppGateDecision.ForceUpdate(
                                latestName = "2.0.0",
                                updateUrl = "https://staging.example.com/latest.apk",
                                isStagingBuild = true,
                            ),
                        ),
                        onToggleLanguage = {},
                        onRetryStatus = {},
                        legacyContent = { _, _, _, _ ->
                            Box(modifier = Modifier.fillMaxSize()) {
                                Text(
                                    text = "legacy",
                                    modifier = Modifier.testTag("legacy_blocked_stub"),
                                )
                            }
                        },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("gate_force_update_title").assertIsDisplayed()
        composeRule.onNodeWithTag("shell_title").assertDoesNotExist()
        composeRule.onNodeWithTag("legacy_blocked_stub").assertDoesNotExist()
    }

    @Test
    fun recommendedUpdateBannerRendersOnShellHomeAndCanDismiss() {
        var dismissedCode: Int? = null
        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavHost(
                        shellState = ShellUiState(
                            isArabic = false,
                            isStagingBuild = false,
                            apiV1Url = "https://api.thefive.space",
                            apiStatus = ShellApiStatus.Live("req-live"),
                            gateDecision = AppGateDecision.RecommendedUpdate(
                                latestCode = 42,
                                latestName = "1.4.2",
                                updateUrl = "https://play.google.com/store/apps/details?id=space.thefive.hr",
                                isStagingBuild = false,
                            ),
                        ),
                        onToggleLanguage = {},
                        onRetryStatus = {},
                        onDismissUpdate = { dismissedCode = it },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("shell_title").assertIsDisplayed()
        composeRule.onNodeWithTag("gate_recommended_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("gate_recommended_dismiss").performScrollTo().performClick()
        assertEquals(42, dismissedCode)
    }
}
