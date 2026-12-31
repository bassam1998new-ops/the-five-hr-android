package space.thefive.hr.feature.billing

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import space.thefive.hr.ui.components.FiveHrBottomSheet
import space.thefive.hr.ui.components.FiveProtoButtonVariant
import space.thefive.hr.ui.components.FiveProtoPillButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.thefive.hr.R
import space.thefive.hr.core.network.BillingInvoiceItem
import space.thefive.hr.core.network.BillingOverviewResponse
import space.thefive.hr.core.network.formatMinorUnits
import space.thefive.hr.core.network.isPlaySafeInvoicePdfUrl
import space.thefive.hr.core.network.sanitizeBillingCopy
import space.thefive.hr.core.ui.RequestAccessDialog
import space.thefive.hr.ui.components.FiveHrSkeleton
import space.thefive.hr.ui.components.FiveHrIconBackButton
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme
import java.util.Locale

/**
 * Slice 10 Google Play-compliant view-only Billing screen (`ANDROID-PLAY-001`):
 * displays current plan, status, active seats, Dina monthly credits, renewal date,
 * a calm non-clickable plain-text web-management note, and invoice history with
 * minor-unit integer amounts and Play-safe invoice PDF viewing.
 *
 * Strictly zero upgrade, checkout, or payment buttons or clickable payment URLs.
 */
@Composable
fun BillingScreen(
    state: BillingUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onRequestInvoicePdf: (String) -> Unit,
    onOpenPdfUrl: (String) -> Unit,
    onPdfUrlConsumed: () -> Unit,
    onOpenRequestAccessDialog: () -> Unit,
    onDismissRequestAccessDialog: () -> Unit,
    onSubmitAccessRequest: (String) -> Unit,
    onOpenPdfBytes: (String, ByteArray) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles

    LaunchedEffect(state.pendingPdfUrl, state.pendingPdfDocument) {
        val doc = state.pendingPdfDocument
        if (doc != null) {
            onOpenPdfBytes(doc.fileName, doc.bytes)
            onPdfUrlConsumed()
            return@LaunchedEffect
        }
        val url = state.pendingPdfUrl ?: return@LaunchedEffect
        if (isPlaySafeInvoicePdfUrl(url)) {
            onOpenPdfUrl(url)
        }
        onPdfUrlConsumed()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(FiveHrPalette.Page)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.PageEdgePhone, vertical = spacing.Space4),
            verticalArrangement = Arrangement.spacedBy(spacing.CardGapPhone),
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = spacing.MinTouchTarget)
                    .padding(end = spacing.Space2),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.Space1),
            ) {
                FiveHrIconBackButton(
                    onClick = onBack,
                    description = stringResource(R.string.bil_back),
                    modifier = Modifier.testTag("bil_back"),
                )
                Text(
                    text = stringResource(R.string.bil_title),
                    style = textStyles.sectionTitle.copy(fontSize = 20.sp, lineHeight = 26.sp),
                    color = FiveHrPalette.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bil_title"),
                )
            }

            if (!state.errorMessage.isNullOrBlank() &&
                !state.isLoading &&
                !state.isDenied &&
                state.overview != null
            ) {
                BillingInlineErrorBanner(
                    message = resolveBillingErrorText(state.errorMessage),
                )
            }

            when {
                state.isLoading -> BillingLoadingCard()
                state.isDenied -> BillingDeniedCard(onRequestAccess = onOpenRequestAccessDialog)
                state.errorMessage != null && state.overview == null -> BillingErrorCard(
                    message = resolveBillingErrorText(state.errorMessage),
                    onRetry = onRetry,
                )
                state.overview != null -> BillingOverviewContent(
                    overview = state.overview,
                    loadingPdfInvoiceId = state.loadingPdfInvoiceId,
                    onRequestInvoicePdf = onRequestInvoicePdf,
                )
            }

            Spacer(modifier = Modifier.height(spacing.Space4))
        }
    }

    if (state.showRequestAccessDialog) {
        RequestAccessDialog(
            sectionTitle = stringResource(R.string.bil_title),
            grantorCount = state.grantorCount,
            onDismiss = onDismissRequestAccessDialog,
            onSubmit = onSubmitAccessRequest,
            isPending = state.accessRequestPending,
            isSubmitting = state.isSubmittingAccessRequest,
        )
    }
}

@Composable
private fun BillingOverviewContent(
    overview: BillingOverviewResponse,
    loadingPdfInvoiceId: String?,
    onRequestInvoicePdf: (String) -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    var showComparePlans by remember { mutableStateOf(false) }

    // Play-compliant read-only status banners (`trial`, `grace`/`past_due`, `read_only`, seat full)
    val normPlanStatus = overview.planStatus.trim().lowercase(Locale.US)
    val seatLimit = overview.seatLimit ?: 0
    val edgeBannerRes: Int? = when {
        normPlanStatus == "trial" || normPlanStatus == "trialing" -> R.string.v13_bil_edge_trial
        normPlanStatus == "grace" || normPlanStatus == "past_due" -> R.string.v13_bil_edge_grace
        normPlanStatus == "cancelled" || normPlanStatus == "canceled" -> R.string.v13_bil_edge_cancelled
        normPlanStatus == "read_only" || normPlanStatus == "readonly" || normPlanStatus == "suspended" || normPlanStatus == "ended" ->
            R.string.v13_bil_edge_readonly
        seatLimit > 0 && overview.activeSeats >= seatLimit -> R.string.v13_bil_edge_seat_full
        else -> null
    }
    if (edgeBannerRes != null) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("bil_edge_banner"),
            shape = RoundedCornerShape(14.dp),
            color = FiveHrPalette.AttentionTint,
            border = BorderStroke(1.dp, FiveHrPalette.AttentionInk.copy(alpha = 0.25f)),
        ) {
            Text(
                text = stringResource(edgeBannerRes),
                style = textStyles.smallBold,
                color = FiveHrPalette.AttentionInk,
                modifier = Modifier.padding(12.dp),
            )
        }
    }

    // Plan summary card
    BillingCard(modifier = Modifier.testTag("bil_plan_card")) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.Space2),
        ) {
            Text(
                text = stringResource(R.string.bil_plan_heading),
                style = textStyles.smallBold,
                color = FiveHrPalette.TextQuiet,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = overview.planName.ifBlank { "—" },
                    style = textStyles.screenTitle,
                    color = FiveHrPalette.Ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bil_plan_name"),
                )
                PlanStatusPill(status = overview.planStatus)
            }
            val renewal = overview.renewalDate?.trim()?.takeIf { it.isNotEmpty() }
            if (renewal != null) {
                Text(
                    text = stringResource(R.string.bil_plan_renewal, renewal),
                    style = textStyles.small.copy(
                        textDirection = TextDirection.Ltr,
                        fontFeatureSettings = "tnum, lnum",
                    ),
                    color = FiveHrPalette.TextQuiet,
                    modifier = Modifier.testTag("bil_plan_renewal"),
                )
            }
            OutlinedButton(
                onClick = { showComparePlans = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bil_compare_plans_cta"),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.v13_bil_compare_plans_cta),
                    style = textStyles.smallBold,
                    color = FiveHrPalette.Brand,
                )
            }
        }
    }

    if (showComparePlans) {
        FiveHrBottomSheet(
            title = stringResource(R.string.v13_bil_compare_plans_title),
            onDismiss = { showComparePlans = false },
            modifier = Modifier.testTag("bil_compare_plans_sheet"),
            footer = {
                FiveProtoPillButton(
                    label = stringResource(R.string.ppl_close),
                    onClick = { showComparePlans = false },
                    variant = FiveProtoButtonVariant.MutedGrey,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.v13_bil_compare_plans_note),
                    style = textStyles.small,
                    color = FiveHrPalette.TextQuiet,
                )
                listOf(
                    R.string.v13_bil_tier_starter_name to R.string.v13_bil_tier_starter_desc,
                    R.string.v13_bil_tier_growth_name to R.string.v13_bil_tier_growth_desc,
                    R.string.v13_bil_tier_scale_name to R.string.v13_bil_tier_scale_desc,
                ).forEach { (tierRes, summaryRes) ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = FiveHrPalette.ProtoMutedSurface,
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(text = stringResource(tierRes), style = textStyles.itemTitle, color = FiveHrPalette.Ink)
                            Text(text = stringResource(summaryRes), style = textStyles.small, color = FiveHrPalette.TextQuiet)
                        }
                    }
                }
            }
        }
    }

    // Usage meters card (seats + Dina credits in Latin digits)
    BillingCard(modifier = Modifier.testTag("bil_usage_card")) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.Space3),
        ) {
            Text(
                text = stringResource(R.string.bil_usage_heading),
                style = textStyles.sectionTitle,
                color = FiveHrPalette.Ink,
            )
            UsageMeterRow(
                label = stringResource(R.string.bil_usage_seats_label),
                used = overview.activeSeats,
                limit = overview.seatLimit,
                valueTag = "bil_seats_value",
            )
            HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
            UsageMeterRow(
                label = stringResource(R.string.bil_usage_dina_label),
                used = overview.dinaCreditsUsed,
                limit = overview.dinaCreditsLimit,
                valueTag = "bil_dina_value",
            )
        }
    }

    // Calm plain-text note (non-clickable, zero URLs, zero payment CTAs)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bil_play_safe_note_card"),
        shape = RoundedCornerShape(14.dp),
        color = FiveHrPalette.BrandTint,
        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
    ) {
        Text(
            text = stringResource(R.string.bil_play_safe_note),
            style = textStyles.small,
            color = FiveHrPalette.BrandInk,
            modifier = Modifier
                .padding(spacing.CardPadding)
                .testTag("bil_play_safe_note"),
        )
    }

    // Invoice history
    Text(
        text = stringResource(R.string.bil_invoices_heading),
        style = textStyles.sectionTitle,
        color = FiveHrPalette.Ink,
    )

    if (overview.invoices.isEmpty()) {
        BillingCard(modifier = Modifier.testTag("bil_invoices_empty")) {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.Space2)) {
                Text(
                    text = stringResource(R.string.bil_invoices_empty_title),
                    style = textStyles.itemTitle,
                    color = FiveHrPalette.Ink,
                )
                Text(
                    text = stringResource(R.string.bil_invoices_empty_body),
                    style = textStyles.body,
                    color = FiveHrPalette.TextQuiet,
                )
            }
        }
    } else {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("bil_invoices_list"),
            shape = RoundedCornerShape(16.dp),
            color = FiveHrPalette.Surface,
            shadowElevation = FiveHrTheme.elevation.Card,
            border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                overview.invoices.forEachIndexed { index, invoice ->
                    if (index > 0) {
                        HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                    }
                    InvoiceRow(
                        invoice = invoice,
                        isPdfLoading = loadingPdfInvoiceId == invoice.id,
                        anyPdfLoading = loadingPdfInvoiceId != null,
                        onRequestPdf = { onRequestInvoicePdf(invoice.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun UsageMeterRow(
    label: String,
    used: Int,
    limit: Int?,
    valueTag: String,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val usedText = formatLatinInt(used)
    val ratioText = if (limit != null && limit > 0) {
        stringResource(R.string.bil_usage_ratio, usedText, formatLatinInt(limit))
    } else {
        usedText
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.Space1),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = textStyles.itemTitle,
                color = FiveHrPalette.Ink,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = ratioText,
                style = textStyles.itemTitle.copy(
                    textDirection = TextDirection.Ltr,
                    fontFeatureSettings = "tnum, lnum",
                ),
                color = FiveHrPalette.Ink,
                modifier = Modifier.testTag(valueTag),
            )
        }
        if (limit != null && limit > 0) {
            val fraction = (used.toFloat() / limit.toFloat()).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = if (used >= limit) FiveHrPalette.Attention else FiveHrPalette.Brand,
                trackColor = FiveHrPalette.OffFill,
            )
        }
    }
}

@Composable
private fun InvoiceRow(
    invoice: BillingInvoiceItem,
    isPdfLoading: Boolean,
    anyPdfLoading: Boolean,
    onRequestPdf: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val cleanNotes = sanitizeBillingCopy(invoice.notes)
    val formattedAmount = formatMinorUnits(invoice.amountMinor, invoice.currency)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = spacing.RowMinHeight)
            .padding(horizontal = spacing.RowPaddingHorizontal, vertical = spacing.RowPaddingVertical)
            .testTag("bil_invoice_${invoice.id}"),
        verticalArrangement = Arrangement.spacedBy(spacing.Space2),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = invoice.number.ifBlank { invoice.id },
                    style = textStyles.itemTitle.copy(
                        textDirection = TextDirection.Ltr,
                        fontFeatureSettings = "tnum, lnum",
                    ),
                    color = FiveHrPalette.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (invoice.period.isNotBlank()) {
                    Text(
                        text = invoice.period,
                        style = textStyles.small.copy(
                            textDirection = TextDirection.Ltr,
                            fontFeatureSettings = "tnum, lnum",
                        ),
                        color = FiveHrPalette.TextQuiet,
                    )
                }
            }
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(spacing.Space1),
            ) {
                Text(
                    text = formattedAmount,
                    style = textStyles.itemTitle.copy(
                        textDirection = TextDirection.Ltr,
                        fontFeatureSettings = "tnum, lnum",
                    ),
                    color = FiveHrPalette.Ink,
                    modifier = Modifier.testTag("bil_invoice_amount_${invoice.id}"),
                )
                InvoiceStatusPill(status = invoice.status)
            }
        }

        if (invoice.issuedAt.isNotBlank()) {
            Text(
                text = stringResource(R.string.bil_invoice_issued, invoice.issuedAt),
                style = textStyles.small.copy(
                    textDirection = TextDirection.Ltr,
                    fontFeatureSettings = "tnum, lnum",
                ),
                color = FiveHrPalette.TextQuiet,
            )
        }

        if (cleanNotes != null) {
            Text(
                text = cleanNotes,
                style = textStyles.small,
                color = FiveHrPalette.TextQuiet,
                modifier = Modifier.testTag("bil_invoice_notes_${invoice.id}"),
            )
        }

        if (invoice.hasPdf) {
            OutlinedButton(
                onClick = onRequestPdf,
                enabled = !anyPdfLoading,
                modifier = Modifier
                    .heightIn(min = spacing.MinTouchTarget)
                    .testTag("bil_invoice_pdf_${invoice.id}"),
                shape = RoundedCornerShape(10.dp),
            ) {
                if (isPdfLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = FiveHrPalette.Brand,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.bil_invoice_view_pdf),
                        style = textStyles.buttonLabelDense,
                        color = FiveHrPalette.Brand,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlanStatusPill(status: String) {
    val (label, bg, fg) = when (status.trim().lowercase(Locale.US)) {
        "active" -> Triple(stringResource(R.string.bil_status_active), FiveHrPalette.BrandTint, FiveHrPalette.BrandInk)
        "trialing", "trial" -> Triple(stringResource(R.string.bil_status_trialing), FiveHrPalette.BrandTint, FiveHrPalette.BrandInk)
        "past_due" -> Triple(stringResource(R.string.bil_status_past_due), FiveHrPalette.AttentionTint, FiveHrPalette.AttentionInk)
        "cancelled", "canceled" -> Triple(stringResource(R.string.bil_status_cancelled), FiveHrPalette.OffFill, FiveHrPalette.OffText)
        "suspended" -> Triple(stringResource(R.string.bil_status_suspended), FiveHrPalette.FailedTint, FiveHrPalette.Failed)
        else -> Triple(status.ifBlank { "—" }, FiveHrPalette.OffFill, FiveHrPalette.OffText)
    }
    BillingStatusPill(label = label, bg = bg, fg = fg, modifier = Modifier.testTag("bil_plan_status"))
}

@Composable
private fun InvoiceStatusPill(status: String) {
    val (label, bg, fg) = when (status.trim().lowercase(Locale.US)) {
        "paid" -> Triple(stringResource(R.string.bil_invoice_status_paid), FiveHrPalette.BrandTint, FiveHrPalette.BrandInk)
        "open" -> Triple(stringResource(R.string.bil_invoice_status_open), FiveHrPalette.AttentionTint, FiveHrPalette.AttentionInk)
        "pending" -> Triple(stringResource(R.string.bil_invoice_status_pending), FiveHrPalette.AttentionTint, FiveHrPalette.AttentionInk)
        "void" -> Triple(stringResource(R.string.bil_invoice_status_void), FiveHrPalette.OffFill, FiveHrPalette.OffText)
        else -> Triple(status.ifBlank { "—" }, FiveHrPalette.OffFill, FiveHrPalette.OffText)
    }
    BillingStatusPill(label = label, bg = bg, fg = fg)
}

@Composable
private fun BillingStatusPill(
    label: String,
    bg: Color,
    fg: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = FiveHrTheme.spacing.Space2, vertical = 4.dp),
    ) {
        Text(
            text = label,
            style = FiveHrTheme.textStyles.smallBold,
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
private fun BillingInlineErrorBanner(message: String) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite }
            .testTag("bil_inline_error"),
        shape = RoundedCornerShape(12.dp),
        color = FiveHrPalette.FailedTint,
        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Failed),
    ) {
        Text(
            text = message,
            style = FiveHrTheme.textStyles.smallBold,
            color = FiveHrPalette.Failed,
            modifier = Modifier.padding(FiveHrTheme.spacing.Space3),
        )
    }
}

@Composable
private fun BillingLoadingCard() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bil_loading"),
        verticalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space3),
    ) {
        Text(
            text = stringResource(R.string.bil_loading),
            style = FiveHrTheme.textStyles.small,
            color = FiveHrPalette.TextQuiet,
        )
        FiveHrSkeleton()
    }
}

@Composable
private fun BillingErrorCard(
    message: String,
    onRetry: () -> Unit,
) {
    BillingCard(modifier = Modifier.testTag("bil_error")) {
        Column(verticalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space3)) {
            Text(
                text = stringResource(R.string.bil_error_title),
                style = FiveHrTheme.textStyles.sectionTitle,
                color = FiveHrPalette.Failed,
            )
            Text(
                text = message.ifBlank { stringResource(R.string.bil_error_generic) },
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
            Button(
                onClick = onRetry,
                modifier = Modifier
                    .heightIn(min = FiveHrTheme.spacing.MinTouchTarget)
                    .testTag("bil_retry_button"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FiveHrPalette.Brand,
                    contentColor = FiveHrPalette.Surface,
                ),
            ) {
                Text(
                    text = stringResource(R.string.bil_retry),
                    style = FiveHrTheme.textStyles.buttonLabelDense,
                )
            }
        }
    }
}

@Composable
private fun BillingDeniedCard(onRequestAccess: () -> Unit) {
    BillingCard(modifier = Modifier.testTag("bil_denied_card")) {
        Column(verticalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space3)) {
            Text(
                text = stringResource(R.string.bil_denied_title),
                style = FiveHrTheme.textStyles.sectionTitle,
                color = FiveHrPalette.Ink,
            )
            Text(
                text = stringResource(R.string.bil_denied_body),
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
            Button(
                onClick = onRequestAccess,
                modifier = Modifier
                    .heightIn(min = FiveHrTheme.spacing.MinTouchTarget)
                    .testTag("bil_request_access_cta"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FiveHrPalette.Brand,
                    contentColor = FiveHrPalette.Surface,
                ),
            ) {
                Text(
                    text = stringResource(R.string.bil_request_access_cta),
                    style = FiveHrTheme.textStyles.buttonLabelDense,
                )
            }
        }
    }
}

@Composable
private fun BillingCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = FiveHrPalette.Surface,
        shadowElevation = FiveHrTheme.elevation.Card,
        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
    ) {
        Box(modifier = Modifier.padding(FiveHrTheme.spacing.CardPadding)) {
            content()
        }
    }
}

private fun formatLatinInt(value: Int): String = String.format(Locale.US, "%d", value)

@Composable
private fun resolveBillingErrorText(markerOrMessage: String): String = when (markerOrMessage) {
    BillingUiState.ERROR_NETWORK -> stringResource(R.string.bil_error_network)
    BillingUiState.ERROR_GENERIC -> stringResource(R.string.bil_error_generic)
    BillingUiState.ERROR_UNSAFE_PDF_URL -> stringResource(R.string.bil_error_unsafe_pdf)
    BillingUiState.ERROR_PDF_UNAVAILABLE -> stringResource(R.string.bil_error_pdf_unavailable)
    else -> markerOrMessage
}
