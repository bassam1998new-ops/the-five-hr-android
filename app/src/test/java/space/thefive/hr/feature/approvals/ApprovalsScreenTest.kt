package space.thefive.hr.feature.approvals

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
import space.thefive.hr.core.network.ApprovalQueueItem
import space.thefive.hr.ui.components.LocalFiveHrDirection
import space.thefive.hr.ui.components.LocalFiveHrResources
import space.thefive.hr.ui.theme.TheFiveHrTheme
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class ApprovalsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleItem(
        id: String = "ap-1",
        kind: String = "leave",
        isStale: Boolean = false,
        requiresManualCheck: Boolean = false,
    ) = ApprovalQueueItem(
        id = id,
        kind = kind,
        status = "pending",
        bucket = "needs_you",
        title = if (kind == "dina") "Update shift start" else "Annual leave request",
        detail = "Requested for next week",
        reason = "Family travel",
        requesterName = if (kind == "dina") "Dina" else "Sara Ali",
        number = "REQ-104",
        raisedAt = "2 h ago",
        isStale = isStale,
        beforeSummary = if (kind == "dina") "09:00 AM" else null,
        afterSummary = if (kind == "dina") "10:00 AM" else null,
        requiresManualCheck = requiresManualCheck,
        canDecide = true,
    )

    @Test
    fun rendersBucketTabsCategoryChipsPartialBannerAndHandlesSelection() {
        var selectedBucket: ApprovalsBucket? = null
        var selectedKind: ApprovalsKindFilter? = null
        var clickedItemId: String? = null
        val state = ApprovalsUiState(
            isLoading = false,
            pendingCount = 3,
            notices = listOf("Attendance source delayed"),
            items = listOf(sampleItem(id = "ap-1", kind = "leave")),
        )

        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ApprovalsScreen(
                        state = state,
                        onBack = {},
                        onRetry = {},
                        onSelectBucket = { selectedBucket = it },
                        onSelectKind = { selectedKind = it },
                        onItemClick = { clickedItemId = it.id },
                        onDismissDetail = {},
                        onDecisionNoteChanged = {},
                        onSubmitDecision = {},
                        onMarkReceiptChecked = {},
                        onOpenRequestAccessDialog = {},
                        onDismissRequestAccessDialog = {},
                        onSubmitAccessRequest = {},
                    )
                }
            }
        }

        composeRule.onNodeWithTag("appr_title").assertIsDisplayed()
        composeRule.onNodeWithTag("appr_pending_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("appr_partial_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("appr_bucket_switcher").assertIsDisplayed()
        composeRule.onNodeWithTag("appr_kind_filters").assertIsDisplayed()
        composeRule.onNodeWithTag("appr_item_ap-1").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("appr_bucket_waiting").performClick()
        assertEquals(ApprovalsBucket.Waiting, selectedBucket)

        composeRule.onNodeWithTag("appr_kind_dina").performScrollTo().performClick()
        assertEquals(ApprovalsKindFilter.Dina, selectedKind)

        composeRule.onNodeWithTag("appr_item_ap-1").performScrollTo().performClick()
        assertEquals("ap-1", clickedItemId)
    }

    @Test
    fun rendersCalmZeroStateWhenFilteredQueueIsEmpty() {
        val state = ApprovalsUiState(
            isLoading = false,
            items = emptyList(),
        )

        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ApprovalsScreen(
                        state = state,
                        onBack = {},
                        onRetry = {},
                        onSelectBucket = {},
                        onSelectKind = {},
                        onItemClick = {},
                        onDismissDetail = {},
                        onDecisionNoteChanged = {},
                        onSubmitDecision = {},
                        onMarkReceiptChecked = {},
                        onOpenRequestAccessDialog = {},
                        onDismissRequestAccessDialog = {},
                        onSubmitAccessRequest = {},
                    )
                }
            }
        }

        composeRule.onNodeWithTag("appr_zero_state").assertIsDisplayed()
    }

    @Test
    fun staleDinaProposalRendersWarningAndHidesConfirmAndDecline() {
        val staleDina = sampleItem(id = "dn-stale", kind = "dina", isStale = true)
        val state = ApprovalsUiState(
            isLoading = false,
            items = listOf(staleDina),
            selectedDetail = staleDina,
        )

        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ApprovalsScreen(
                        state = state,
                        onBack = {},
                        onRetry = {},
                        onSelectBucket = {},
                        onSelectKind = {},
                        onItemClick = {},
                        onDismissDetail = {},
                        onDecisionNoteChanged = {},
                        onSubmitDecision = {},
                        onMarkReceiptChecked = {},
                        onOpenRequestAccessDialog = {},
                        onDismissRequestAccessDialog = {},
                        onSubmitAccessRequest = {},
                    )
                }
            }
        }

        composeRule.onNodeWithTag("appr_detail_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("appr_detail_diff").assertIsDisplayed()
        composeRule.onNodeWithTag("appr_detail_stale_warning").assertIsDisplayed()
        composeRule.onNodeWithTag("appr_confirm_cta").assertDoesNotExist()
        composeRule.onNodeWithTag("appr_decline_cta").assertDoesNotExist()
        composeRule.onNodeWithTag("appr_manual_check_cta").assertDoesNotExist()
    }

    @Test
    fun rendersArabicRtlActionableDinaSheetAndTriggersConfirm() {
        var submittedDecision: String? = null
        val liveDina = sampleItem(id = "dn-live", kind = "dina", isStale = false)
        val state = ApprovalsUiState(
            isLoading = false,
            items = listOf(liveDina),
            selectedDetail = liveDina,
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
                        ApprovalsScreen(
                            state = state,
                            onBack = {},
                            onRetry = {},
                            onSelectBucket = {},
                            onSelectKind = {},
                            onItemClick = {},
                            onDismissDetail = {},
                            onDecisionNoteChanged = {},
                            onSubmitDecision = { submittedDecision = it },
                            onMarkReceiptChecked = {},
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
        composeRule.onNodeWithTag("appr_title").assertIsDisplayed()
        composeRule.onNodeWithTag("appr_detail_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("appr_detail_diff").assertIsDisplayed()
        composeRule.onNodeWithTag("appr_decision_note").assertIsDisplayed()
        composeRule.onNodeWithTag("appr_decline_cta").assertIsDisplayed()
        composeRule.onNodeWithTag("appr_confirm_cta").assertIsDisplayed().performClick()
        assertEquals("confirmed", submittedDecision)
    }

    @Test
    fun rendersManualCheckSheetAndRequestAccessDialog() {
        var manualCheckTriggered = false
        val manualItem = sampleItem(id = "rc-1", kind = "payroll", requiresManualCheck = true)
        val state = ApprovalsUiState(
            isLoading = false,
            isDenied = true,
            showRequestAccessDialog = true,
            grantorCount = 2,
            selectedDetail = manualItem,
        )

        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ApprovalsScreen(
                        state = state,
                        onBack = {},
                        onRetry = {},
                        onSelectBucket = {},
                        onSelectKind = {},
                        onItemClick = {},
                        onDismissDetail = {},
                        onDecisionNoteChanged = {},
                        onSubmitDecision = {},
                        onMarkReceiptChecked = { manualCheckTriggered = true },
                        onOpenRequestAccessDialog = {},
                        onDismissRequestAccessDialog = {},
                        onSubmitAccessRequest = {},
                    )
                }
            }
        }

        composeRule.onNodeWithTag("appr_denied_card").assertIsDisplayed()
        composeRule.onNodeWithTag("request_access_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("appr_manual_check_cta").assertIsDisplayed().performClick()
        assertTrue(manualCheckTriggered)
    }

    @Test
    fun unvalidatedDetailHidesDecisionButtonsAndShowsRetryCta() {
        var retried = false
        val unvalidatedItem = sampleItem(id = "dn-unval", kind = "dina", isStale = false)
        val state = ApprovalsUiState(
            isLoading = false,
            selectedDetail = unvalidatedItem,
            isDetailLoading = false,
            isDetailValidated = false,
        )

        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ApprovalsScreen(
                        state = state,
                        onBack = {},
                        onRetry = {},
                        onSelectBucket = {},
                        onSelectKind = {},
                        onItemClick = { retried = true },
                        onDismissDetail = {},
                        onDecisionNoteChanged = {},
                        onSubmitDecision = {},
                        onMarkReceiptChecked = {},
                        onOpenRequestAccessDialog = {},
                        onDismissRequestAccessDialog = {},
                        onSubmitAccessRequest = {},
                    )
                }
            }
        }

        composeRule.onNodeWithTag("appr_detail_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("appr_detail_unvalidated").assertIsDisplayed()
        composeRule.onNodeWithTag("appr_confirm_cta").assertDoesNotExist()
        composeRule.onNodeWithTag("appr_decline_cta").assertDoesNotExist()
        composeRule.onNodeWithTag("appr_retry_detail_cta").assertIsDisplayed().performClick()
        assertTrue(retried)
    }
}
