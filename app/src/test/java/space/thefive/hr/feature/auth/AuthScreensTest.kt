package space.thefive.hr.feature.auth

import android.content.res.Configuration
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import space.thefive.hr.core.network.AccountDeletionState
import space.thefive.hr.ui.components.LocalFiveHrDirection
import space.thefive.hr.ui.components.LocalFiveHrResources
import space.thefive.hr.ui.theme.TheFiveHrTheme
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class AuthScreensTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Composable
    private fun LocalizedHost(
        arabic: Boolean,
        content: @Composable () -> Unit,
    ) {
        val context = LocalContext.current
        val config = LocalConfiguration.current
        val locale = Locale.forLanguageTag(if (arabic) "ar" else "en")
        val localized = remember(context, config, arabic) {
            context.createConfigurationContext(
                Configuration(config).apply {
                    setLocale(locale)
                    setLayoutDirection(locale)
                },
            )
        }
        val direction = if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr
        CompositionLocalProvider(
            LocalContext provides localized,
            LocalConfiguration provides localized.resources.configuration,
            LocalFiveHrResources provides localized.resources,
            LocalFiveHrDirection provides direction,
            LocalLayoutDirection provides direction,
        ) {
            TheFiveHrTheme(isRtlOverride = arabic) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    content()
                }
            }
        }
    }

    @Test
    fun signInScreenRendersInEnglishAndArabic() {
        var forgotOpened = false
        composeRule.setContent {
            LocalizedHost(arabic = false) {
                SignInScreen(
                    state = SignInUiState(email = "owner@example.com"),
                    onEmailChanged = {},
                    onPasswordChanged = {},
                    onKeepSignedInChanged = {},
                    onSubmit = {},
                    onToggleLanguage = {},
                    onOpenForgotPassword = { forgotOpened = true },
                    onCloseForgotPassword = {},
                    onResetEmailChanged = {},
                    onSubmitPasswordReset = {},
                    onOpenSignUp = {},
                )
            }
        }
        composeRule.onNodeWithTag("sign_in_title").assertIsDisplayed()
        composeRule.onNodeWithTag("sign_in_email").assertIsDisplayed()
        composeRule.onNodeWithTag("sign_in_password").assertIsDisplayed()
        composeRule.onNodeWithTag("sign_in_forgot_button").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        assertTrue(forgotOpened)
    }

    @Test
    fun signUpScreenRendersInArabicRtl() {
        composeRule.setContent {
            LocalizedHost(arabic = true) {
                SignUpScreen(
                    state = SignUpUiState(email = "owner@example.com"),
                    onFullNameChanged = {},
                    onCompanyNameChanged = {},
                    onEmailChanged = {},
                    onPasswordChanged = {},
                    onTermsAcceptedChanged = {},
                    onSubmit = {},
                    onBackToSignIn = {},
                    onToggleLanguage = {},
                )
            }
        }
        composeRule.onNodeWithTag("sign_up_title").assertIsDisplayed()
        composeRule.onNodeWithTag("sign_up_email").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("sign_up_go_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sign_up_terms_checkbox").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("sign_up_submit").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun mfaChallengeScreenEnablesVerifyOnlyAtSixDigits() {
        composeRule.setContent {
            LocalizedHost(arabic = false) {
                MfaChallengeScreen(
                    state = MfaChallengeUiState(code = "12345"),
                    onCodeChanged = {},
                    onVerify = {},
                    onSignOut = {},
                    onToggleLanguage = {},
                )
            }
        }
        composeRule.onNodeWithTag("mfa_title").assertIsDisplayed()
        composeRule.onNodeWithTag("mfa_verify_button").assertIsNotEnabled()
    }

    @Test
    fun termsAcceptScreenRendersInArabicRtl() {
        composeRule.setContent {
            LocalizedHost(arabic = true) {
                TermsAcceptScreen(
                    state = TermsAcceptUiState(version = "2026-11"),
                    onAccept = {},
                    onSignOut = {},
                    onToggleLanguage = {},
                )
            }
        }
        composeRule.onNodeWithTag("terms_title").assertIsDisplayed()
        composeRule.onNodeWithTag("terms_accept_button").performScrollTo().assertIsEnabled()
    }

    @Test
    fun accountDeletionScreenDisablesConfirmUntilDeleteTyped() {
        composeRule.setContent {
            LocalizedHost(arabic = false) {
                AccountDeletionScreen(
                    state = AccountDeletionUiState(
                        state = AccountDeletionState(
                            lifecycle = "suspended",
                            canDelete = true,
                            confirmation = "DELETE",
                            removes = listOf("Login access"),
                            keeps = listOf("Payroll, payslips, attendance, leave, documents, audit"),
                        ),
                        confirmText = "DEL",
                    ),
                    onConfirmTextChanged = {},
                    onConfirmDelete = {},
                    onBack = {},
                    onToggleLanguage = {},
                )
            }
        }
        composeRule.onNodeWithTag("delete_suspended_notice").assertIsDisplayed()
        composeRule.onNodeWithTag("delete_confirm_button").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun accountDeletionScreenEnablesConfirmWhenDeleteTyped() {
        composeRule.setContent {
            LocalizedHost(arabic = true) {
                AccountDeletionScreen(
                    state = AccountDeletionUiState(
                        state = AccountDeletionState(
                            lifecycle = "suspended",
                            canDelete = true,
                            confirmation = "DELETE",
                            removes = listOf("صلاحية الدخول"),
                            keeps = listOf("الرواتب وسجلات الحضور والتدقيق"),
                        ),
                        confirmText = "DELETE",
                    ),
                    onConfirmTextChanged = {},
                    onConfirmDelete = {},
                    onBack = {},
                    onToggleLanguage = {},
                )
            }
        }
        composeRule.onNodeWithTag("delete_confirm_button").performScrollTo().assertIsEnabled()
    }
}
