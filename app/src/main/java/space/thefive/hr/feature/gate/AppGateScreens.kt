package space.thefive.hr.feature.gate

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.thefive.hr.R
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * Full-screen blocking maintenance notice displayed instead of the app navigation graph.
 * Uses Settings V85 light-only tokens from [FiveHrTheme] and supports EN (LTR) / AR (RTL).
 */
@Composable
fun MaintenanceGateScreen(
    title: String,
    body: String,
    onRetry: () -> Unit,
    onToggleLanguage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val resolvedTitle = title.ifBlank { stringResource(R.string.gate_maintenance_default_title) }
    val resolvedBody = body.ifBlank { stringResource(R.string.gate_maintenance_default_body) }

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
        GateTopBar(onToggleLanguage = onToggleLanguage)

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = FiveHrPalette.Surface,
            shadowElevation = FiveHrTheme.elevation.Card,
            border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(spacing.Space4),
                verticalArrangement = Arrangement.spacedBy(spacing.TitleToText),
            ) {
                Text(
                    text = resolvedTitle,
                    style = textStyles.screenTitle,
                    color = FiveHrPalette.Ink,
                    modifier = Modifier.testTag("gate_maintenance_title"),
                )
                Text(
                    text = resolvedBody,
                    style = textStyles.body,
                    color = FiveHrPalette.TextQuiet,
                    modifier = Modifier.testTag("gate_maintenance_body"),
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f, fill = true))

        Button(
            onClick = onRetry,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = spacing.ButtonHeightPhone)
                .testTag("gate_retry_button"),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = FiveHrPalette.Brand,
                contentColor = FiveHrPalette.Surface,
            ),
        ) {
            Text(
                text = stringResource(R.string.gate_retry_button),
                style = textStyles.buttonLabel,
            )
        }
    }
}

/**
 * Full-screen blocking update prompt displayed when the installed integer `versionCode`
 * is below `minSupportedCode`.
 */
@Composable
fun ForceUpdateGateScreen(
    latestName: String,
    isStagingBuild: Boolean,
    onOpenUpdate: () -> Unit,
    onToggleLanguage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val bodyText = stringResource(
        if (isStagingBuild) {
            R.string.gate_force_update_body_staging
        } else {
            R.string.gate_force_update_body_prod
        },
        latestName,
    )
    val ctaText = stringResource(
        if (isStagingBuild) {
            R.string.gate_update_cta_staging
        } else {
            R.string.gate_update_cta_prod
        },
    )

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
        GateTopBar(onToggleLanguage = onToggleLanguage)

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = FiveHrPalette.Surface,
            shadowElevation = FiveHrTheme.elevation.Card,
            border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(spacing.Space4),
                verticalArrangement = Arrangement.spacedBy(spacing.TitleToText),
            ) {
                Text(
                    text = stringResource(R.string.gate_force_update_title),
                    style = textStyles.screenTitle,
                    color = FiveHrPalette.Ink,
                    modifier = Modifier.testTag("gate_force_update_title"),
                )
                Text(
                    text = bodyText,
                    style = textStyles.body,
                    color = FiveHrPalette.TextQuiet,
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f, fill = true))

        Button(
            onClick = onOpenUpdate,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = spacing.ButtonHeightPhone)
                .testTag("gate_update_button"),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = FiveHrPalette.Brand,
                contentColor = FiveHrPalette.Surface,
            ),
        ) {
            Text(
                text = ctaText,
                style = textStyles.buttonLabel,
            )
        }
    }
}

/**
 * Dismissible inline banner inviting the user to install a newer recommended build.
 */
@Composable
fun RecommendedUpdateBanner(
    latestName: String,
    isStagingBuild: Boolean,
    onOpenUpdate: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val bodyText = stringResource(
        if (isStagingBuild) {
            R.string.gate_recommended_body_staging
        } else {
            R.string.gate_recommended_body_prod
        },
        latestName,
    )
    val ctaText = stringResource(
        if (isStagingBuild) {
            R.string.gate_update_cta_staging
        } else {
            R.string.gate_update_cta_prod
        },
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("gate_recommended_banner"),
        shape = RoundedCornerShape(16.dp),
        color = FiveHrPalette.Surface,
        shadowElevation = FiveHrTheme.elevation.Card,
        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.LineStrong),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.Space4),
            verticalArrangement = Arrangement.spacedBy(spacing.Space3),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.TitleToText)) {
                Text(
                    text = stringResource(R.string.gate_recommended_title),
                    style = textStyles.itemTitle,
                    color = FiveHrPalette.Ink,
                )
                Text(
                    text = bodyText,
                    style = textStyles.small,
                    color = FiveHrPalette.TextQuiet,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.Space3),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onOpenUpdate,
                    modifier = Modifier
                        .heightIn(min = spacing.MinTouchTarget)
                        .testTag("gate_recommended_update"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FiveHrPalette.Brand,
                        contentColor = FiveHrPalette.Surface,
                    ),
                ) {
                    Text(
                        text = ctaText,
                        style = textStyles.buttonLabelDense,
                    )
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .heightIn(min = spacing.MinTouchTarget)
                        .testTag("gate_recommended_dismiss"),
                ) {
                    Text(
                        text = stringResource(R.string.gate_recommended_dismiss),
                        style = textStyles.buttonLabelDense,
                        color = FiveHrPalette.TextQuiet,
                    )
                }
            }
        }
    }
}

@Composable
private fun GateTopBar(
    onToggleLanguage: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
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
                .testTag("gate_language_toggle"),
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
}
