package space.thefive.hr.feature.payroll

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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import space.thefive.hr.core.network.PayslipDetailResponse
import space.thefive.hr.core.network.PayslipItem
import space.thefive.hr.core.network.PayslipLineItem
import space.thefive.hr.ui.components.LocalFiveHrDirection
import space.thefive.hr.ui.components.LocalFiveHrResources
import space.thefive.hr.ui.theme.TheFiveHrTheme
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class PayslipsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleItem() = PayslipItem(
        id = "ps-1",
        period = "2026-11",
        currency = "SAR",
        grossMinor = 1500000L,
        deductionsMinor = 250050L,
        netMinor = 1249950L,
        status = "paid",
        paidAt = "2026-11-28",
        hasPdf = true,
        notes = "Annual bonus https://checkout.example.test/blocked",
    )

    private fun sampleDetail() = PayslipDetailResponse(
        id = "ps-1",
        period = "2026-11",
        currency = "SAR",
        grossMinor = 1500000L,
        deductionsMinor = 250050L,
        netMinor = 1249950L,
        status = "paid",
        paidAt = "2026-11-28",
        hasPdf = true,
        notes = "Annual bonus https://checkout.example.test/blocked",
        earnings = listOf(
            PayslipLineItem(
                code = "basic",
                label = "Basic Salary",
                labelAr = "الراتب الأساسي",
                kind = "earning",
                amountMinor = 1500000L,
            ),
        ),
        deductions = listOf(
            PayslipLineItem(
                code = "gosi",
                label = "Social Insurance",
                labelAr = "التأمينات الاجتماعية",
                kind = "deduction",
                amountMinor = 250050L,
            ),
        ),
    )

    @Test
    fun rendersEnglishListAndTriggersItemClickAndYearSelection() {
        var clickedItemId: String? = null
        var selectedYear: Int? = null
        val state = PayslipsUiState(
            isLoading = false,
            selectedYear = 2026,
            availableYears = listOf(2026, 2025),
            payslips = listOf(sampleItem()),
        )

        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    PayslipsScreen(
                        state = state,
                        onBack = {},
                        onRetry = {},
                        onSelectYear = { selectedYear = it },
                        onPayslipClick = { clickedItemId = it.id },
                        onDismissDetail = {},
                        onRequestPdf = {},
                        onOpenPdfUrl = {},
                        onPdfUrlConsumed = {},
                        onOpenRequestAccessDialog = {},
                        onDismissRequestAccessDialog = {},
                        onSubmitAccessRequest = {},
                    )
                }
            }
        }

        composeRule.onNodeWithTag("ps_title").assertIsDisplayed()
        composeRule.onNodeWithTag("ps_list").assertIsDisplayed()
        composeRule.onNodeWithTag("ps_net_ps-1", useUnmergedTree = true).assertIsDisplayed()

        composeRule.onNodeWithTag("ps_year_2025").performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        assertEquals(2025, selectedYear)

        composeRule.onNodeWithTag("ps_item_ps-1").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        assertEquals("ps-1", clickedItemId)
    }

    @Test
    fun rendersArabicRtlDetailDialogWithBreakdownAndPdfAction() {
        var pdfRequested = false
        val state = PayslipsUiState(
            isLoading = false,
            selectedYear = 2026,
            availableYears = listOf(2026, 2025),
            payslips = listOf(sampleItem()),
            selectedPayslip = sampleDetail(),
            showDetailDialog = true,
        )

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
                        PayslipsScreen(
                            state = state,
                            onBack = {},
                            onRetry = {},
                            onSelectYear = {},
                            onPayslipClick = {},
                            onDismissDetail = {},
                            onRequestPdf = { pdfRequested = true },
                            onOpenPdfUrl = {},
                            onPdfUrlConsumed = {},
                            onOpenRequestAccessDialog = {},
                            onDismissRequestAccessDialog = {},
                            onSubmitAccessRequest = {},
                        )
                    }
                }
            }
        }

        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("ps_detail_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("ps_earnings_section").assertIsDisplayed()
        composeRule.onNodeWithTag("ps_deductions_section").assertIsDisplayed()
        composeRule.onNodeWithTag("ps_view_pdf_cta").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        assertTrue(pdfRequested)
    }
}
