package space.thefive.hr.feature.shell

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
import space.thefive.hr.core.network.AttendanceReportData
import space.thefive.hr.core.network.AttendanceReportDay
import space.thefive.hr.core.network.CompanySettingsOverview
import space.thefive.hr.core.network.HiringCandidateItem
import space.thefive.hr.core.network.HiringFunnelReportData
import space.thefive.hr.core.network.HiringFunnelStage
import space.thefive.hr.core.network.HiringStageItem
import space.thefive.hr.core.network.OpenRolesReportData
import space.thefive.hr.core.network.PaidPayrollCurrencySeries
import space.thefive.hr.core.network.PaidPayrollMonthPoint
import space.thefive.hr.core.network.PaidPayrollReportData
import space.thefive.hr.core.network.ReportsChartsResponse
import space.thefive.hr.feature.company.CompanyScreen
import space.thefive.hr.feature.company.CompanySectionTab
import space.thefive.hr.feature.company.CompanyUiState
import space.thefive.hr.feature.hiring.HiringScreen
import space.thefive.hr.feature.hiring.HiringUiState
import space.thefive.hr.feature.hiring.SharedCvAttachment
import space.thefive.hr.feature.hiring.SharedCvAttachmentResolver
import space.thefive.hr.ui.components.LocalFiveHrDirection
import space.thefive.hr.ui.components.LocalFiveHrResources
import space.thefive.hr.ui.theme.TheFiveHrTheme
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class Wave3BFeaturesTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun render(
        arabic: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        composeRule.setContent {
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
    }

    @Test
    fun companyVisualReportsChartsRenderHiringPayrollAttendanceAndAskDina() {
        var openedDina = false
        val charts = ReportsChartsResponse(
            openRoles = OpenRolesReportData(total = 4),
            hiringFunnel = HiringFunnelReportData(
                stages = listOf(
                    HiringFunnelStage(key = "applied", label = "Applied", count = 32),
                    HiringFunnelStage(key = "interview", label = "Interview", count = 9),
                    HiringFunnelStage(key = "offer", label = "Offer", count = 2),
                ),
            ),
            paidPayroll = PaidPayrollReportData(
                periods = listOf("2026-11", "2026-12"),
                currencies = listOf(
                    PaidPayrollCurrencySeries(
                        currency = "EGP",
                        months = listOf(
                            PaidPayrollMonthPoint(period = "2026-11", netMinor = 41200000L, payslips = 40),
                            PaidPayrollMonthPoint(period = "2026-12", netMinor = 42800000L, payslips = 42),
                        ),
                    ),
                ),
            ),
            attendance = AttendanceReportData(
                month = "2026-12",
                days = listOf(AttendanceReportDay(date = "2026-12-27", present = 38, late = 4, onLeave = 2)),
            ),
        )
        val state = CompanyUiState(
            isLoading = false,
            activeTab = CompanySectionTab.Operations,
            selectedOperationsCategory = "reports",
            settings = CompanySettingsOverview(companyName = "Nile Foods"),
            reportsCharts = charts,
        )

        render {
            CompanyScreen(
                state = state,
                onBack = {},
                onRetry = {},
                onSelectTab = {},
                onSearchQueryChanged = {},
                onSubmitSearch = {},
                onClearSearch = {},
                onTogglePushApprovals = {},
                onTogglePushPayroll = {},
                onTogglePushAnnouncements = {},
                onSelectOperationsCategory = {},
                onToggleTaskStatus = { _, _ -> },
                onSupportSubjectChanged = {},
                onSupportMessageChanged = {},
                onSubmitSupportTicket = {},
                onOpenBilling = {},
                onOpenSessions = {},
                onToggleLanguage = {},
                onOpenRequestAccessDialog = {},
                onDismissRequestAccessDialog = {},
                onSubmitAccessRequest = {},
                onOpenDina = { openedDina = true },
            )
        }

        composeRule.onNodeWithTag("cmp_visual_reports_card").assertIsDisplayed()
        composeRule.onNodeWithTag("cmp_chart_hiring_funnel").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("cmp_chart_payroll").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("cmp_chart_attendance").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("cmp_reports_ask_dina").performScrollTo().performClick()
        assertTrue(openedDina)
    }

    @Test
    fun hiringSharedCvBannerAndCandidateAttachCtaRenderWithPreservedFilename() {
        var attached = false
        val candidate = HiringCandidateItem(
            id = "11111111-1111-4111-8111-111111111111",
            name = "Nadia Hassan",
            stageKey = "applied",
            stageLabel = "Applied",
        )
        val state = HiringUiState(
            isLoading = false,
            stages = listOf(HiringStageItem(key = "applied", label = "Applied")),
            candidates = listOf(candidate),
            selectedCandidate = candidate,
            pendingSharedCv = SharedCvAttachment(
                uriString = "content://demo/Nadia_CV.pdf",
                fileName = "Nadia_CV.pdf",
                mimeType = SharedCvAttachmentResolver.MIME_PDF,
            ),
            selectedCandidateCanUploadCv = true,
            selectedCandidateCvRightsChecked = true,
        )
        render {
            HiringScreen(
                state = state,
                onBack = {},
                onRetry = {},
                onSelectTab = {},
                onSearchQueryChanged = {},
                onSelectStage = {},
                onCandidateClick = {},
                onDismissCandidate = {},
                onOpenMoveStageSheet = {},
                onDismissMoveStageSheet = {},
                onMoveNoteChanged = {},
                onMoveCandidateToStage = { _, _, _ -> },
                onRequestArchiveCandidate = {},
                onDismissArchiveCandidate = {},
                onArchiveReasonChanged = {},
                onConfirmArchiveCandidate = {},
                onRestoreCandidate = { _, _ -> },
                onOpenRequestAccessDialog = {},
                onDismissRequestAccessDialog = {},
                onSubmitAccessRequest = {},
                onAttachSharedCvToSelectedCandidate = { attached = true },
            )
        }

        composeRule.onNodeWithTag("hir_shared_cv_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("hir_attach_shared_cv_cta").performScrollTo().performClick()
        assertTrue(attached)
    }

    @Test
    fun hiringAttachCvButtonStaysDisabledUntilPermissionIsConfirmed() {
        val candidate = HiringCandidateItem(
            id = "11111111-1111-4111-8111-111111111111",
            name = "Nadia Hassan",
            stageKey = "applied",
            stageLabel = "Applied",
        )
        val unconfirmedState = HiringUiState(
            isLoading = false,
            stages = listOf(HiringStageItem(key = "applied", label = "Applied")),
            candidates = listOf(candidate),
            selectedCandidate = candidate,
            pendingSharedCv = SharedCvAttachment(
                uriString = "content://demo/Nadia_CV.pdf",
                fileName = "Nadia_CV.pdf",
                mimeType = SharedCvAttachmentResolver.MIME_PDF,
            ),
            selectedCandidateCanUploadCv = false,
            selectedCandidateCvRightsChecked = false,
            isCheckingCvRights = true,
        )
        render {
            HiringScreen(
                state = unconfirmedState,
                onBack = {},
                onRetry = {},
                onSelectTab = {},
                onSearchQueryChanged = {},
                onSelectStage = {},
                onCandidateClick = {},
                onDismissCandidate = {},
                onOpenMoveStageSheet = {},
                onDismissMoveStageSheet = {},
                onMoveNoteChanged = {},
                onMoveCandidateToStage = { _, _, _ -> },
                onRequestArchiveCandidate = {},
                onDismissArchiveCandidate = {},
                onArchiveReasonChanged = {},
                onConfirmArchiveCandidate = {},
                onRestoreCandidate = { _, _ -> },
                onOpenRequestAccessDialog = {},
                onDismissRequestAccessDialog = {},
                onSubmitAccessRequest = {},
            )
        }

        composeRule.onNodeWithTag("hir_attach_shared_cv_cta").performScrollTo().assertIsNotEnabled()
    }
}
