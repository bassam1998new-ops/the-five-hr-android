package space.thefive.hr.feature.payroll

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import space.thefive.hr.R
import space.thefive.hr.core.network.PayslipDetailResponse
import space.thefive.hr.core.network.PayslipItem
import space.thefive.hr.core.network.PayslipLineItem
import space.thefive.hr.core.network.formatMinorUnits
import space.thefive.hr.core.network.sanitizePayslipNotes
import space.thefive.hr.core.ui.RequestAccessDialog
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme
import java.util.Locale

/**
 * Slice 5A My Payslips screen: year selector chips, payslip list cards with
 * integer minor-unit net amounts, detail dialog with earnings/deductions breakdown,
 * sanitized notes (zero payment/checkout links), and short-lived signed PDF handoff.
 * Uses Settings V85 light-only tokens, EN (LTR) + AR (RTL) mirroring, and 48dp touch targets.
 */
@Composable
fun PayslipsScreen(
    state: PayslipsUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onSelectYear: (Int) -> Unit,
    onPayslipClick: (PayslipItem) -> Unit,
    onDismissDetail: () -> Unit,
    onRequestPdf: (String) -> Unit,
    onOpenPdfUrl: (String) -> Unit,
    onPdfUrlConsumed: () -> Unit,
    onOpenRequestAccessDialog: () -> Unit,
    onDismissRequestAccessDialog: () -> Unit,
    onSubmitAccessRequest: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    LaunchedEffect(state.pendingPdfUrl) {
        val url = state.pendingPdfUrl ?: return@LaunchedEffect
        onOpenPdfUrl(url)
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
                    .heightIn(min = spacing.MinTouchTarget),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(
                    onClick = onBack,
                    modifier = Modifier
                        .heightIn(min = spacing.MinTouchTarget)
                        .testTag("ps_back"),
                ) {
                    Text(
                        text = stringResource(R.string.ps_back),
                        style = textStyles.buttonLabelDense,
                        color = FiveHrPalette.Brand,
                    )
                }
                Text(
                    text = stringResource(R.string.ps_title),
                    style = textStyles.sectionTitle,
                    color = FiveHrPalette.Ink,
                    modifier = Modifier.testTag("ps_title"),
                )
                Spacer(modifier = Modifier.size(spacing.MinTouchTarget))
            }

            // Year selector chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .testTag("ps_year_row"),
                horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
            ) {
                state.availableYears.forEach { year ->
                    PayslipYearChip(
                        year = year,
                        selected = year == state.selectedYear,
                        onClick = { onSelectYear(year) },
                    )
                }
            }

            when {
                state.isLoading -> PayslipsLoadingCard()
                state.errorMessage != null -> PayslipsErrorCard(
                    message = state.errorMessage,
                    onRetry = onRetry,
                )
                state.accessDenied -> PayslipsDeniedCard(
                    onRequestAccess = onOpenRequestAccessDialog,
                )
                state.payslips.isEmpty() -> PayslipsEmptyCard(year = state.selectedYear)
                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ps_list"),
                        verticalArrangement = Arrangement.spacedBy(spacing.Space2),
                    ) {
                        state.payslips.forEach { item ->
                            PayslipRowCard(
                                item = item,
                                onClick = { onPayslipClick(item) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (state.showDetailDialog && state.selectedPayslip != null) {
        PayslipDetailDialog(
            detail = state.selectedPayslip,
            isLoading = state.isDetailLoading,
            isPdfLoading = state.isPdfLoading,
            detailError = state.detailError,
            pdfError = state.pdfError,
            isRtl = isRtl,
            onRequestPdf = { onRequestPdf(state.selectedPayslip.id) },
            onDismiss = onDismissDetail,
        )
    }

    if (state.showRequestAccessDialog) {
        RequestAccessDialog(
            sectionTitle = stringResource(R.string.ps_title),
            grantorCount = state.grantorCount,
            onDismiss = onDismissRequestAccessDialog,
            onSubmit = onSubmitAccessRequest,
            isPending = state.accessRequestPending,
            isSubmitting = state.isSubmittingAccessRequest,
        )
    }
}

@Composable
private fun PayslipYearChip(
    year: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    Box(
        modifier = Modifier
            .heightIn(min = spacing.MinTouchTarget)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) FiveHrPalette.Brand else FiveHrPalette.Surface)
            .clickable(onClick = onClick)
            .padding(horizontal = spacing.Space4, vertical = spacing.Space2)
            .testTag("ps_year_$year"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = year.toString(),
            style = textStyles.smallBold,
            color = if (selected) FiveHrPalette.Surface else FiveHrPalette.Ink,
            maxLines = 1,
        )
    }
}

@Composable
private fun PayslipRowCard(
    item: PayslipItem,
    onClick: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("ps_item_${item.id}"),
        shape = RoundedCornerShape(14.dp),
        color = FiveHrPalette.Surface,
        shadowElevation = FiveHrTheme.elevation.Card,
        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = spacing.RowMinHeight)
                .padding(horizontal = spacing.RowPaddingHorizontal, vertical = spacing.RowPaddingVertical),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.Space3),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = item.period.ifBlank { item.id },
                    style = textStyles.itemTitle.copy(textDirection = TextDirection.Ltr),
                    color = FiveHrPalette.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitleText = if (item.hasPdf) {
                    stringResource(R.string.ps_pdf_available_badge)
                } else {
                    stringResource(R.string.ps_net_label)
                }
                Text(
                    text = subtitleText,
                    style = textStyles.small,
                    color = FiveHrPalette.TextQuiet,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(spacing.Space1),
            ) {
                Text(
                    text = formatMinorUnits(item.netMinor, item.currency),
                    style = textStyles.itemTitle.copy(textDirection = TextDirection.Ltr),
                    color = FiveHrPalette.BrandInk,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.testTag("ps_net_${item.id}"),
                )
                PayslipStatusPill(status = item.status)
            }
        }
    }
}

@Composable
private fun PayslipStatusPill(status: String) {
    val normalized = status.trim().lowercase(Locale.US)
    val (bg, fg, labelRes) = when (normalized) {
        "paid" -> Triple(FiveHrPalette.DoneTint, FiveHrPalette.OkInk, R.string.ps_status_paid)
        "approved" -> Triple(FiveHrPalette.BrandTint, FiveHrPalette.BrandInk, R.string.ps_status_approved)
        else -> Triple(FiveHrPalette.OffFill, FiveHrPalette.OffText, R.string.ps_status_draft)
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = FiveHrTheme.spacing.Space2, vertical = 2.dp),
    ) {
        Text(
            text = stringResource(labelRes),
            style = FiveHrTheme.textStyles.smallBold,
            color = fg,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun PayslipDetailDialog(
    detail: PayslipDetailResponse,
    isLoading: Boolean,
    isPdfLoading: Boolean,
    detailError: String?,
    pdfError: String?,
    isRtl: Boolean,
    onRequestPdf: () -> Unit,
    onDismiss: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val cleanNotes = sanitizePayslipNotes(detail.notes)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FiveHrPalette.Surface,
        modifier = Modifier.testTag("ps_detail_dialog"),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.ps_detail_title, detail.period.ifBlank { detail.id }),
                    style = textStyles.sectionTitle,
                    color = FiveHrPalette.Ink,
                )
                PayslipStatusPill(status = detail.status)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(spacing.Space3),
            ) {
                if (!detail.paidAt.isNullOrBlank()) {
                    Text(
                        text = stringResource(R.string.ps_paid_on, detail.paidAt),
                        style = textStyles.small,
                        color = FiveHrPalette.TextQuiet,
                    )
                }

                // Summary totals
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = FiveHrPalette.Page,
                    border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(spacing.Space3),
                        verticalArrangement = Arrangement.spacedBy(spacing.Space2),
                    ) {
                        MoneySummaryRow(
                            label = stringResource(R.string.ps_gross_label),
                            value = formatMinorUnits(detail.grossMinor, detail.currency),
                            isEmphasized = false,
                        )
                        MoneySummaryRow(
                            label = stringResource(R.string.ps_deductions_label),
                            value = formatMinorUnits(-detail.deductionsMinor, detail.currency),
                            isEmphasized = false,
                        )
                        HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                        MoneySummaryRow(
                            label = stringResource(R.string.ps_net_label),
                            value = formatMinorUnits(detail.netMinor, detail.currency),
                            isEmphasized = true,
                        )
                    }
                }

                if (isLoading) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = spacing.Space2),
                        horizontalArrangement = Arrangement.spacedBy(spacing.Space2, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = FiveHrPalette.Brand,
                        )
                        Text(
                            text = stringResource(R.string.ps_detail_loading),
                            style = textStyles.small,
                            color = FiveHrPalette.TextQuiet,
                        )
                    }
                }

                if (!detailError.isNullOrBlank()) {
                    Text(
                        text = detailError,
                        style = textStyles.small,
                        color = FiveHrPalette.Failed,
                        modifier = Modifier.testTag("ps_detail_error"),
                    )
                }

                if (detail.earnings.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ps_earnings_section"),
                        verticalArrangement = Arrangement.spacedBy(spacing.Space1),
                    ) {
                        Text(
                            text = stringResource(R.string.ps_earnings_heading),
                            style = textStyles.smallBold,
                            color = FiveHrPalette.Ink,
                        )
                        detail.earnings.forEach { line ->
                            PayslipBreakdownRow(
                                line = line,
                                currency = detail.currency,
                                isRtl = isRtl,
                                isDeduction = false,
                            )
                        }
                    }
                }

                if (detail.deductions.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ps_deductions_section"),
                        verticalArrangement = Arrangement.spacedBy(spacing.Space1),
                    ) {
                        Text(
                            text = stringResource(R.string.ps_deductions_heading),
                            style = textStyles.smallBold,
                            color = FiveHrPalette.Ink,
                        )
                        detail.deductions.forEach { line ->
                            PayslipBreakdownRow(
                                line = line,
                                currency = detail.currency,
                                isRtl = isRtl,
                                isDeduction = true,
                            )
                        }
                    }
                }

                if (cleanNotes != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ps_notes_section"),
                        verticalArrangement = Arrangement.spacedBy(spacing.Space1),
                    ) {
                        Text(
                            text = stringResource(R.string.ps_notes_heading),
                            style = textStyles.smallBold,
                            color = FiveHrPalette.Ink,
                        )
                        Text(
                            text = cleanNotes,
                            style = textStyles.small,
                            color = FiveHrPalette.TextQuiet,
                        )
                    }
                }

                if (!pdfError.isNullOrBlank()) {
                    val pdfErrorText = when (pdfError) {
                        PayslipsUiState.PDF_NOT_AVAILABLE -> stringResource(R.string.ps_pdf_unavailable)
                        PayslipsUiState.PDF_INVALID_URL -> stringResource(R.string.ps_pdf_error_generic)
                        else -> pdfError
                    }
                    Text(
                        text = pdfErrorText,
                        style = textStyles.small,
                        color = FiveHrPalette.Failed,
                        modifier = Modifier.testTag("ps_pdf_error"),
                    )
                }

                if (detail.hasPdf) {
                    Button(
                        onClick = onRequestPdf,
                        enabled = !isPdfLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = spacing.MinTouchTarget)
                            .testTag("ps_view_pdf_cta"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FiveHrPalette.Brand,
                            contentColor = FiveHrPalette.Surface,
                        ),
                    ) {
                        Text(
                            text = if (isPdfLoading) {
                                stringResource(R.string.ps_pdf_loading)
                            } else {
                                stringResource(R.string.ps_view_pdf_cta)
                            },
                            style = textStyles.buttonLabelDense,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = spacing.MinTouchTarget)
                    .testTag("ps_detail_close"),
            ) {
                Text(
                    text = stringResource(R.string.ps_close),
                    style = textStyles.buttonLabelDense,
                    color = FiveHrPalette.Brand,
                )
            }
        },
    )
}

@Composable
private fun MoneySummaryRow(
    label: String,
    value: String,
    isEmphasized: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = if (isEmphasized) FiveHrTheme.textStyles.smallBold else FiveHrTheme.textStyles.small,
            color = if (isEmphasized) FiveHrPalette.Ink else FiveHrPalette.TextQuiet,
        )
        Text(
            text = value,
            style = if (isEmphasized) FiveHrTheme.textStyles.itemTitle else FiveHrTheme.textStyles.smallBold,
            color = if (isEmphasized) FiveHrPalette.BrandInk else FiveHrPalette.Ink,
        )
    }
}

@Composable
private fun PayslipBreakdownRow(
    line: PayslipLineItem,
    currency: String,
    isRtl: Boolean,
    isDeduction: Boolean,
) {
    val label = if (isRtl && !line.labelAr.isNullOrBlank()) {
        line.labelAr
    } else {
        line.label.ifBlank { line.code }
    }
    val signedMinor = if (isDeduction && line.amountMinor > 0L) -line.amountMinor else line.amountMinor
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = FiveHrTheme.textStyles.small,
            color = FiveHrPalette.TextQuiet,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.size(FiveHrTheme.spacing.Space2))
        Text(
            text = formatMinorUnits(signedMinor, currency),
            style = FiveHrTheme.textStyles.smallBold,
            color = if (isDeduction) FiveHrPalette.Failed else FiveHrPalette.Ink,
            maxLines = 1,
        )
    }
}

@Composable
private fun PayslipsLoadingCard() {
    PayslipsCard(modifier = Modifier.testTag("ps_loading")) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = FiveHrTheme.spacing.Space4),
            horizontalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space3, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = FiveHrPalette.Brand,
            )
            Text(
                text = stringResource(R.string.ps_loading),
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
        }
    }
}

@Composable
private fun PayslipsErrorCard(
    message: String,
    onRetry: () -> Unit,
) {
    PayslipsCard(modifier = Modifier.testTag("ps_error")) {
        Column(verticalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space3)) {
            Text(
                text = stringResource(R.string.ps_error_title),
                style = FiveHrTheme.textStyles.sectionTitle,
                color = FiveHrPalette.Failed,
            )
            Text(
                text = message.ifBlank { stringResource(R.string.auth_error_generic) },
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
            Button(
                onClick = onRetry,
                modifier = Modifier
                    .heightIn(min = FiveHrTheme.spacing.MinTouchTarget)
                    .testTag("ps_retry_button"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FiveHrPalette.Brand,
                    contentColor = FiveHrPalette.Surface,
                ),
            ) {
                Text(
                    text = stringResource(R.string.ps_retry),
                    style = FiveHrTheme.textStyles.buttonLabelDense,
                )
            }
        }
    }
}

@Composable
private fun PayslipsDeniedCard(
    onRequestAccess: () -> Unit,
) {
    PayslipsCard(modifier = Modifier.testTag("ps_denied_card")) {
        Column(verticalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space3)) {
            Text(
                text = stringResource(R.string.ps_denied_title),
                style = FiveHrTheme.textStyles.sectionTitle,
                color = FiveHrPalette.Ink,
            )
            Text(
                text = stringResource(R.string.ps_denied_body),
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
            Button(
                onClick = onRequestAccess,
                modifier = Modifier
                    .heightIn(min = FiveHrTheme.spacing.MinTouchTarget)
                    .testTag("ps_request_access_cta"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FiveHrPalette.Brand,
                    contentColor = FiveHrPalette.Surface,
                ),
            ) {
                Text(
                    text = stringResource(R.string.ps_request_access_cta),
                    style = FiveHrTheme.textStyles.buttonLabelDense,
                )
            }
        }
    }
}

@Composable
private fun PayslipsEmptyCard(year: Int) {
    PayslipsCard(modifier = Modifier.testTag("ps_empty")) {
        Column(verticalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space1)) {
            Text(
                text = stringResource(R.string.ps_empty_title),
                style = FiveHrTheme.textStyles.sectionTitle,
                color = FiveHrPalette.Ink,
            )
            Text(
                text = stringResource(R.string.ps_empty_body, year),
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
        }
    }
}

@Composable
private fun PayslipsCard(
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
