package space.thefive.hr.feature.attendance

import android.content.res.Configuration
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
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
import space.thefive.hr.core.network.AttendanceDayItem
import space.thefive.hr.core.network.AttendanceSummary
import space.thefive.hr.ui.components.LocalFiveHrDirection
import space.thefive.hr.ui.components.LocalFiveHrResources
import space.thefive.hr.ui.theme.TheFiveHrTheme
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class AttendanceScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleState(showCorrectionDialog: Boolean = false) = AttendanceUiState(
        isLoading = false,
        month = "2026-12",
        summary = AttendanceSummary(
            presentDays = 10,
            lateDays = 1,
            absentDays = 0,
            leaveDays = 1,
            totalMinutes = 4800,
        ),
        days = listOf(
            AttendanceDayItem(
                date = "2026-12-22",
                status = "present",
                checkInTime = "09:04",
                checkOutTime = "17:30",
                workedMinutes = 506,
                correctionPending = true,
            ),
        ),
        showCorrectionDialog = showCorrectionDialog,
    )

    @Test
    fun rendersEnglishAttendanceCheckinCtaAndOpensCorrectionDialog() {
        var checkinClicked = false
        var correctionOpened = false

        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AttendanceScreen(
                        state = sampleState(),
                        onBack = {},
                        onRetry = {},
                        onStartCheckin = { checkinClicked = true },
                        onCommitCheckin = {},
                        onRefuseBiometricConsent = {},
                        onCancelAttempt = {},
                        onDayClick = {},
                        onDismissDayDetail = {},
                        onOpenCorrectionDialog = { correctionOpened = true },
                        onDismissCorrectionDialog = {},
                        onCorrectionDateChanged = {},
                        onCorrectionTypeChanged = {},
                        onCorrectionTimeChanged = {},
                        onCorrectionReasonChanged = {},
                        onSubmitCorrection = {},
                    )
                }
            }
        }

        composeRule.onNodeWithTag("att_title").assertIsDisplayed()
        composeRule.onNodeWithTag("att_summary_strip").assertIsDisplayed()
        composeRule.onNodeWithTag("att_day_2026-12-22").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("att_correction_pending_2026-12-22", useUnmergedTree = true).performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("att_checkin_cta").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        assertTrue(checkinClicked)

        composeRule.onNodeWithTag("att_open_correction_button").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        assertTrue(correctionOpened)
    }

    @Test
    fun rendersArabicRtlAttendanceAndCorrectionDialog() {
        composeRule.setContent {
            val context = LocalContext.current
            val config = LocalConfiguration.current
            val localized = remember(context, config) {
                val locale = Locale.forLanguageTag("ar")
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
                LocalFiveHrDirection provides LayoutDirection.Rtl,
                LocalLayoutDirection provides LayoutDirection.Rtl,
            ) {
                TheFiveHrTheme(isRtlOverride = true) {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        AttendanceScreen(
                            state = sampleState(showCorrectionDialog = true),
                            onBack = {},
                            onRetry = {},
                            onStartCheckin = {},
                            onCommitCheckin = {},
                            onRefuseBiometricConsent = {},
                            onCancelAttempt = {},
                            onDayClick = {},
                            onDismissDayDetail = {},
                            onOpenCorrectionDialog = {},
                            onDismissCorrectionDialog = {},
                            onCorrectionDateChanged = {},
                            onCorrectionTypeChanged = {},
                            onCorrectionTimeChanged = {},
                            onCorrectionReasonChanged = {},
                            onSubmitCorrection = {},
                        )
                    }
                }
            }
        }

        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("att_correction_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("att_correction_submit").assertIsDisplayed()
    }
}
