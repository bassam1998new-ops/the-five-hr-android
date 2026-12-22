package space.thefive.hr.feature.shell

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.thefive.hr.R
import space.thefive.hr.core.config.AppGateDecision
import space.thefive.hr.feature.gate.RecommendedUpdateBanner
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * Stateless Compose landing screen for Slice 0.5.
 * Uses Settings V85 light-only tokens from [FiveHrTheme] and supports EN (LTR) / AR (RTL).
 */
@Composable
fun ShellScreen(
    state: ShellUiState,
    onToggleLanguage: () -> Unit,
    onRetryStatus: () -> Unit,
    onOpenLegacy: () -> Unit,
    onOpenHome: () -> Unit = {},
    onOpenSignIn: () -> Unit = {},
    onOpenAccountDeletion: () -> Unit = {},
    onOpenUpdateUrl: (String) -> Unit = {},
    onDismissUpdate: (Int) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(FiveHrPalette.Page)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = spacing.PageEdgePhone, vertical = spacing.Space4),
        verticalArrangement = Arrangement.spacedBy(spacing.CardGapPhone),
    ) {
        // Top bar: brand label + language toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = spacing.MinTouchTarget),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.shell_eyebrow),
                style = textStyles.tableHeader,
                color = FiveHrPalette.Brand,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(
                onClick = onToggleLanguage,
                modifier = Modifier
                    .heightIn(min = spacing.MinTouchTarget)
                    .testTag("shell_language_toggle"),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, FiveHrPalette.LineStrong),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = FiveHrPalette.Surface,
                    contentColor = FiveHrPalette.Ink,
                ),
            ) {
                Text(
                    text = stringResource(R.string.shell_language_toggle),
                    style = textStyles.buttonLabelDense,
                )
            }
        }

        // Welcome hero section
        Column(verticalArrangement = Arrangement.spacedBy(spacing.TitleToText)) {
            Text(
                text = stringResource(R.string.shell_title),
                style = textStyles.screenTitle,
                color = FiveHrPalette.Ink,
                modifier = Modifier.testTag("shell_title"),
            )
            Text(
                text = stringResource(R.string.shell_subtitle),
                style = textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
        }

        val recommended = state.gateDecision as? AppGateDecision.RecommendedUpdate
        if (recommended != null) {
            RecommendedUpdateBanner(
                latestName = recommended.latestName,
                isStagingBuild = recommended.isStagingBuild,
                onOpenUpdate = { onOpenUpdateUrl(recommended.updateUrl) },
                onDismiss = { onDismissUpdate(recommended.latestCode) },
            )
        }

        // Environment & API v1 status card (Level 1 surface with 1dp hairline)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = FiveHrPalette.Surface,
            shadowElevation = FiveHrTheme.elevation.Card,
            border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                ShellInfoRow(
                    label = stringResource(R.string.shell_environment_label),
                    value = stringResource(
                        if (state.isStagingBuild) R.string.shell_env_staging else R.string.shell_env_production,
                    ),
                    isMono = false,
                )
                HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                ShellInfoRow(
                    label = stringResource(R.string.shell_api_label),
                    value = state.apiV1Url,
                    isMono = true,
                )
                HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                ShellStatusRow(
                    status = state.apiStatus,
                    onRetry = onRetryStatus,
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f, fill = true))

        // Slice 2 main mobile shell entry
        OutlinedButton(
            onClick = onOpenHome,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = spacing.ButtonHeightForm)
                .testTag("shell_open_home"),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, FiveHrPalette.Brand),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = FiveHrPalette.BrandTint,
                contentColor = FiveHrPalette.Brand,
            ),
        ) {
            Text(
                text = stringResource(R.string.shell_open_home),
                style = textStyles.buttonLabel,
            )
        }

        // Auth entry actions (Slice 1)
        OutlinedButton(
            onClick = onOpenSignIn,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = spacing.ButtonHeightForm)
                .testTag("shell_open_sign_in"),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, FiveHrPalette.LineStrong),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = FiveHrPalette.Surface,
                contentColor = FiveHrPalette.Ink,
            ),
        ) {
            Text(
                text = stringResource(R.string.shell_open_sign_in),
                style = textStyles.buttonLabel,
            )
        }

        TextButton(
            onClick = onOpenAccountDeletion,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = spacing.MinTouchTarget)
                .testTag("shell_open_account_deletion"),
        ) {
            Text(
                text = stringResource(R.string.shell_open_account_deletion),
                style = textStyles.buttonLabelDense,
                color = FiveHrPalette.Failed,
            )
        }

        // Primary CTA: bridge to existing legacy workspace
        Button(
            onClick = onOpenLegacy,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = spacing.ButtonHeightPhone)
                .testTag("shell_open_legacy"),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = FiveHrPalette.Brand,
                contentColor = FiveHrPalette.Surface,
            ),
        ) {
            Text(
                text = stringResource(R.string.shell_open_legacy),
                style = textStyles.buttonLabel,
            )
        }
    }
}

@Composable
private fun ShellInfoRow(
    label: String,
    value: String,
    isMono: Boolean,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = spacing.RowMinHeight)
            .padding(horizontal = spacing.RowPaddingHorizontal, vertical = spacing.RowPaddingVertical),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = label,
            style = textStyles.small,
            color = FiveHrPalette.TextQuiet,
        )
        Text(
            text = value,
            style = if (isMono) textStyles.monoSmall else textStyles.itemTitle,
            color = FiveHrPalette.Ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ShellStatusRow(
    status: ShellApiStatus,
    onRetry: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles

    val (dotColor, statusText) = when (status) {
        is ShellApiStatus.Checking -> FiveHrPalette.Attention to stringResource(R.string.shell_status_checking)
        is ShellApiStatus.Live -> FiveHrPalette.Done to stringResource(R.string.shell_status_live)
        is ShellApiStatus.Offline -> FiveHrPalette.TextQuiet to stringResource(R.string.shell_status_offline)
        is ShellApiStatus.Refused -> FiveHrPalette.Failed to stringResource(
            R.string.shell_status_refused,
            status.code,
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = spacing.RowMinHeight)
            .padding(horizontal = spacing.RowPaddingHorizontal, vertical = spacing.RowPaddingVertical),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.Space3),
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.shell_status_label),
                style = textStyles.small,
                color = FiveHrPalette.TextQuiet,
            )
            Text(
                text = statusText,
                style = textStyles.smallBold,
                color = FiveHrPalette.Ink,
                modifier = Modifier.testTag("shell_api_status"),
            )
        }
        TextButton(
            onClick = onRetry,
            modifier = Modifier.heightIn(min = spacing.MinTouchTarget),
        ) {
            Text(
                text = stringResource(R.string.shell_retry_status),
                style = textStyles.buttonLabelDense,
                color = FiveHrPalette.Brand,
            )
        }
    }
}
