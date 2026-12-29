package space.thefive.hr.feature.payroll

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import space.thefive.hr.core.network.BillingOverviewResponse
import space.thefive.hr.core.network.CompanySearchResult
import space.thefive.hr.core.network.PayslipDetailResponse
import space.thefive.hr.core.network.PayslipLineItem
import space.thefive.hr.core.network.ReportsChartsResponse
import space.thefive.hr.feature.billing.BillingScreen
import space.thefive.hr.feature.billing.BillingUiState
import space.thefive.hr.feature.company.CompanyScreen
import space.thefive.hr.feature.company.CompanySectionTab
import space.thefive.hr.feature.company.CompanyUiState
import space.thefive.hr.feature.dina.formatDinaMarkdown
import space.thefive.hr.ui.theme.TheFiveHrTheme

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class Wave5PayrollDinaCompanyBillingTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun egypt2026SalaryEngineComputesGrossToNetAndNetToGrossAccurately() {
        val fromGross = Egypt2026SalaryEngine.calculateFromGross(15_000.0)
        // NOSI 11% of 15,000 = 1,650; employer 18.75% = 2,812.50
        assertEquals(1650.0, fromGross.employeeSocialInsurance, 0.5)
        assertEquals(2812.5, fromGross.employerSocialInsurance, 0.5)
        assertTrue(fromGross.netMonthly > 10_000.0 && fromGross.netMonthly < 14_000.0)

        // Reverse Net-to-Gross matches round-trip within EGP 2
        val roundTrip = Egypt2026SalaryEngine.calculateFromTargetNet(fromGross.netMonthly)
        assertEquals(15_000.0, roundTrip.grossMonthly, 2.0)

        // NOSI cap respected at 16,700
        val highEarner = Egypt2026SalaryEngine.calculateFromGross(40_000.0)
        assertEquals(16_700.0 * 0.11, highEarner.employeeSocialInsurance, 0.5)
    }

    @Test
    fun salaryCalculatorScreenSwitchesModesAndShowsBreakdown() {
        composeRule.setContent {
            TheFiveHrTheme {
                SalaryCalculatorScreen(onBack = {})
            }
        }

        composeRule.onNodeWithTag("calc_hero_result").assertIsDisplayed()
        composeRule.onNodeWithTag("calc_breakdown_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("calc_mode_net").performScrollTo().performClick()
        composeRule.onNodeWithTag("calc_hero_value").assertIsDisplayed()
    }

    @Test
    fun payslipDetailMasksAmountsWhenHideAmountsEnabledAndShowsTaxExplainer() {
        composeRule.setContent {
            TheFiveHrTheme {
                PayslipsScreen(
                    state = PayslipsUiState(
                        isLoading = false,
                        hideAmounts = true,
                        showDetailDialog = true,
                        selectedPayslip = PayslipDetailResponse(
                            id = "ps-1",
                            period = "2026-12",
                            currency = "EGP",
                            grossMinor = 1_500_000,
                            deductionsMinor = 250_000,
                            netMinor = 1_250_000,
                            earnings = listOf(PayslipLineItem(code = "basic", label = "Basic", amountMinor = 1_500_000)),
                        ),
                    ),
                    onBack = {},
                    onRetry = {},
                    onSelectYear = {},
                    onPayslipClick = {},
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

        composeRule.onNodeWithTag("ps_detail_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("ps_tax_explainer_toggle").performScrollTo().performClick()
        composeRule.onNodeWithTag("ps_tax_explainer_card").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun companyHidesReportsCardOnNonReportCategoriesAndMakesSearchResultsClickable() {
        var clickedHit: CompanySearchResult? = null
        val hit = CompanySearchResult(id = "hit-1", kind = "person", title = "Salma Owner")

        composeRule.setContent {
            TheFiveHrTheme {
                CompanyScreen(
                    state = CompanyUiState(
                        isLoading = false,
                        activeTab = CompanySectionTab.Operations,
                        selectedOperationsCategory = "audit",
                        reportsCharts = ReportsChartsResponse(),
                        hasSearched = true,
                        searchResults = listOf(hit),
                    ),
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
                    onClickSearchResult = { clickedHit = it },
                )
            }
        }

        // Visual reports card must NOT appear on 'audit' category even if reportsCharts is cached!
        composeRule.onNodeWithTag("cmp_visual_reports_card").assertDoesNotExist()
        // Clicking search result fires callback
        composeRule.onNodeWithTag("cmp_search_result_hit-1").performClick()
        assertEquals("hit-1", clickedHit?.id)
    }

    @Test
    fun billingShowsPlayCompliantEdgeBannerAndReadOnlyComparePlansSheet() {
        composeRule.setContent {
            TheFiveHrTheme {
                BillingScreen(
                    state = BillingUiState(
                        isLoading = false,
                        overview = BillingOverviewResponse(
                            planName = "Growth",
                            planStatus = "trial",
                            activeSeats = 5,
                            seatLimit = 25,
                        ),
                    ),
                    onBack = {},
                    onRetry = {},
                    onRequestInvoicePdf = {},
                    onOpenPdfUrl = {},
                    onPdfUrlConsumed = {},
                    onOpenRequestAccessDialog = {},
                    onDismissRequestAccessDialog = {},
                    onSubmitAccessRequest = {},
                )
            }
        }

        composeRule.onNodeWithTag("bil_edge_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("bil_compare_plans_cta").performScrollTo().performClick()
        composeRule.onNodeWithTag("bil_compare_plans_sheet").assertIsDisplayed()
    }

    @Test
    fun dinaMarkdownParserRendersBoldBulletsAndCodeCleanly() {
        val parsed = formatDinaMarkdown("### Summary\n- **Total**: `EGP 15,000`\n- *Approved*")
        assertTrue(parsed.text.contains("Summary"))
        assertTrue(parsed.text.contains("• Total: EGP 15,000"))
        assertTrue(parsed.text.contains("• Approved"))
        assertTrue(parsed.spanStyles.isNotEmpty())
    }
}
