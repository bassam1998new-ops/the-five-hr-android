package space.thefive.hr.feature.billing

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
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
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
import space.thefive.hr.core.network.BillingInvoiceItem
import space.thefive.hr.core.network.BillingOverviewResponse
import space.thefive.hr.ui.components.LocalFiveHrDirection
import space.thefive.hr.ui.components.LocalFiveHrResources
import space.thefive.hr.ui.theme.TheFiveHrTheme
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class BillingScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun renderLocalized(
        arabic: Boolean,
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

    private fun renderScreen(
        state: BillingUiState,
        arabic: Boolean = false,
        onRetry: () -> Unit = {},
        onRequestInvoicePdf: (String) -> Unit = {},
        onOpenPdfUrl: (String) -> Unit = {},
        onPdfUrlConsumed: () -> Unit = {},
    ) {
        renderLocalized(arabic = arabic) {
            BillingScreen(
                state = state,
                onBack = {},
                onRetry = onRetry,
                onRequestInvoicePdf = onRequestInvoicePdf,
                onOpenPdfUrl = onOpenPdfUrl,
                onPdfUrlConsumed = onPdfUrlConsumed,
                onOpenRequestAccessDialog = {},
                onDismissRequestAccessDialog = {},
                onSubmitAccessRequest = {},
            )
        }
    }

    private val sampleOverview = BillingOverviewResponse(
        planName = "Growth",
        planStatus = "active",
        activeSeats = 14,
        seatLimit = 25,
        dinaCreditsUsed = 320,
        dinaCreditsLimit = 1000,
        renewalDate = "2027-01-01",
        grantorCount = 1,
        invoices = listOf(
            BillingInvoiceItem(
                id = "inv-1",
                number = "INV-2026-12",
                period = "2026-12",
                amountMinor = 49900L,
                currency = "USD",
                status = "paid",
                issuedAt = "2026-12-01",
                notes = "Paid via bank. Visit https://checkout.stripe.com/pay/123 or www.example.com/pay",
                hasPdf = true,
            ),
        ),
    )

    @Test
    fun rendersViewOnlyPlanUsagePlaySafeNoteAndSanitizedInvoicesInEnglish() {
        var requestedPdfId: String? = null
        renderScreen(
            state = BillingUiState(isLoading = false, overview = sampleOverview),
            arabic = false,
            onRequestInvoicePdf = { requestedPdfId = it },
        )

        composeRule.onNodeWithTag("bil_title").assertIsDisplayed()
        composeRule.onNodeWithTag("bil_plan_name").assertIsDisplayed()
        composeRule.onNodeWithText("Growth").assertIsDisplayed()
        composeRule.onNodeWithText("14 / 25").assertIsDisplayed()
        composeRule.onNodeWithText("320 / 1000").assertIsDisplayed()

        // Calm plain-text web management note is displayed
        composeRule.onNodeWithTag("bil_play_safe_note").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Workspace owners manage plan changes and payments on the web.")
            .assertIsDisplayed()

        // Zero payment, upgrade, checkout, or subscribe buttons exist anywhere
        listOf("Upgrade", "Checkout", "Pay now", "Subscribe", "Manage billing").forEach { forbidden ->
            assertTrue(
                "Forbidden Play CTA '$forbidden' must not exist",
                composeRule.onAllNodesWithText(forbidden, substring = true, ignoreCase = true)
                    .fetchSemanticsNodes().isEmpty(),
            )
        }

        // Minor-unit formatting in tabular Latin digits + URL stripped from invoice notes
        composeRule.onNodeWithTag("bil_invoice_inv-1").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("USD 499.00").assertIsDisplayed()
        composeRule.onNodeWithText("Paid via bank. Visit or").assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText("stripe.com", substring = true, ignoreCase = true)
                .fetchSemanticsNodes().isEmpty(),
        )

        composeRule.onNodeWithTag("bil_invoice_pdf_inv-1").performScrollTo().performClick()
        assertEquals("inv-1", requestedPdfId)
    }

    @Test
    fun rendersArabicRtlPlaySafeNoteAndLatinDigits() {
        renderScreen(
            state = BillingUiState(isLoading = false, overview = sampleOverview),
            arabic = true,
        )

        composeRule.onNodeWithText("الخطة والاستخدام والفواتير").assertIsDisplayed()
        composeRule.onNodeWithText("يدير مالكو مساحة العمل تغييرات الخطة والمدفوعات عبر الموقع الإلكتروني.")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("14 / 25").assertIsDisplayed()
        composeRule.onNodeWithText("USD 499.00").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun rendersDeniedStateWithRequestAccessDialog() {
        renderScreen(
            state = BillingUiState(
                isLoading = false,
                isDenied = true,
                showRequestAccessDialog = true,
                grantorCount = 2,
            ),
            arabic = false,
        )

        composeRule.onNodeWithTag("bil_denied_card").assertIsDisplayed()
        composeRule.onNodeWithTag("request_access_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("request_access_submit").assertIsDisplayed()
    }
}
