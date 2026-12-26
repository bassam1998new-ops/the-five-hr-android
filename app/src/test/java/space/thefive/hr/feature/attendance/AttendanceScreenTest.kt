package space.thefive.hr.feature.attendance

import android.content.res.Configuration
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import space.thefive.hr.core.network.AttendanceDayItem
import space.thefive.hr.core.network.AttendanceSummary
import space.thefive.hr.core.network.CreateCheckinAttemptResponse
import space.thefive.hr.ui.components.LocalFiveHrDirection
import space.thefive.hr.ui.components.LocalFiveHrResources
import space.thefive.hr.ui.theme.TheFiveHrTheme
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class AttendanceScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleState(
        showCorrectionDialog: Boolean = false,
        showLocationRationale: Boolean = false,
        locationError: LocationErrorKind? = null,
        activeQrScanner: Boolean = false,
        activeAttempt: CreateCheckinAttemptResponse? = null,
        activeFaceLiveness: Boolean = false,
        livenessErrorMessage: String? = null,
    ) = AttendanceUiState(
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
        showLocationRationale = showLocationRationale,
        locationError = locationError,
        activeQrScanner = activeQrScanner,
        activeAttempt = activeAttempt,
        activeFaceLiveness = activeFaceLiveness,
        livenessErrorMessage = livenessErrorMessage,
    )

    @Composable
    private fun LocalizedTestWrapper(arabic: Boolean, content: @Composable () -> Unit) {
        if (!arabic) {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    content()
                }
            }
        } else {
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
                        content()
                    }
                }
            }
        }
    }

    @Test
    fun rendersEnglishAttendanceCheckinCtaAndOpensCorrectionDialog() {
        var checkinClicked = false
        var correctionOpened = false

        composeRule.setContent {
            LocalizedTestWrapper(arabic = false) {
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
            LocalizedTestWrapper(arabic = true) {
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

        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("att_correction_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("att_correction_submit").assertIsDisplayed()
    }

    @Test
    fun rendersLocationRationaleDialogInEnglishAndArabicRtl() {
        var launchedEn = false
        composeRule.setContent {
            LocalizedTestWrapper(arabic = false) {
                AttendanceScreen(
                    state = sampleState(showLocationRationale = true),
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
                    onLaunchLocationPermission = { launchedEn = true },
                )
            }
        }

        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("att_location_rationale_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("att_location_rationale_confirm").performClick()
        assertTrue(launchedEn)
    }

    @Test
    fun rendersLocationRationaleDialogInArabicRtl() {
        var dismissedAr = false
        composeRule.setContent {
            LocalizedTestWrapper(arabic = true) {
                AttendanceScreen(
                    state = sampleState(showLocationRationale = true),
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
                    onDismissLocationRationale = { dismissedAr = true },
                )
            }
        }

        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("att_location_rationale_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("att_location_rationale_dismiss").performClick()
        assertTrue(dismissedAr)
    }

    @Test
    fun rendersCoarseOnlyGpsRecoveryWithActionsInArabicRtl() {
        var retriedGps = false
        var scannedQr = false
        var openedSettings = false

        composeRule.setContent {
            LocalizedTestWrapper(arabic = true) {
                AttendanceScreen(
                    state = sampleState(locationError = LocationErrorKind.CoarseOnly),
                    onBack = {},
                    onRetry = {},
                    onStartCheckin = { retriedGps = true },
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
                    onRequestQrScan = { scannedQr = true },
                    onOpenAppSettings = { openedSettings = true },
                )
            }
        }

        composeRule.onNodeWithTag("att_gps_recovery_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("att_gps_recovery_reason").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("att_gps_retry_cta").performScrollTo().performClick()
        composeRule.onNodeWithTag("att_gps_scan_qr_cta").performScrollTo().performClick()
        composeRule.onNodeWithTag("att_open_settings_cta").performScrollTo().performClick()

        assertTrue(retriedGps)
        assertTrue(scannedQr)
        assertTrue(openedSettings)
    }

    @Test
    fun rendersWhiteQrScannerOverlayAndHandlesCancelAndScan() {
        var scannedToken = ""
        var cancelled = false

        composeRule.setContent {
            LocalizedTestWrapper(arabic = false) {
                AttendanceScreen(
                    state = sampleState(activeQrScanner = true),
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
                    onQrCodeScanned = { scannedToken = it },
                    onCancelQrScanner = { cancelled = true },
                    qrScannerContent = { onCode, onCancel ->
                        Column {
                            Text("Mock QR Scanner")
                            Button(
                                onClick = { onCode("qr-office-99") },
                                modifier = Modifier.testTag("mock_qr_emit"),
                            ) {
                                Text("Scan")
                            }
                            Button(
                                onClick = onCancel,
                                modifier = Modifier.testTag("att_qr_cancel"),
                            ) {
                                Text("Cancel")
                            }
                        }
                    },
                )
            }
        }

        composeRule.onNodeWithTag("att_qr_scanner_overlay").assertIsDisplayed()
        composeRule.onNodeWithTag("mock_qr_emit").performClick()
        assertEquals("qr-office-99", scannedToken)
        composeRule.onNodeWithTag("att_qr_cancel").performClick()
        assertTrue(cancelled)
    }

    @Test
    fun rendersWhiteFaceLivenessOverlayAndLivenessErrorRetryInArabicRtl() {
        var retriedLiveness = false
        var completedLiveness = false

        val attempt = CreateCheckinAttemptResponse(
            attemptId = "att-live-1",
            requiresLiveness = true,
            livenessRegion = "eu-west-1",
        )
        val uiState = androidx.compose.runtime.mutableStateOf(
            sampleState(
                activeAttempt = attempt,
                activeFaceLiveness = false,
                livenessErrorMessage = AttendanceUiState.ERROR_LIVENESS_FAILED,
            ),
        )

        composeRule.setContent {
            LocalizedTestWrapper(arabic = true) {
                AttendanceScreen(
                    state = uiState.value,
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
                    onOpenFaceLiveness = {
                        retriedLiveness = true
                        uiState.value = uiState.value.copy(
                            activeFaceLiveness = true,
                            livenessErrorMessage = null,
                        )
                    },
                    onFaceLivenessCompleted = { completedLiveness = true },
                    faceLivenessContent = { _, onComplete, _, _ ->
                        Button(
                            onClick = onComplete,
                            modifier = Modifier.testTag("mock_liveness_complete"),
                        ) {
                            Text("Complete")
                        }
                    },
                )
            }
        }

        composeRule.onNodeWithTag("att_liveness_panel").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("att_liveness_error").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("لم يكتمل التحقق من الوجه. يرجى المحاولة مرة أخرى أو الإلغاء.")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("att_commit_checkin_cta").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        assertTrue(retriedLiveness)

        composeRule.onNodeWithTag("att_face_liveness_overlay").assertIsDisplayed()
        composeRule.onNodeWithTag("mock_liveness_complete").performClick()
        assertTrue(completedLiveness)
    }
}
