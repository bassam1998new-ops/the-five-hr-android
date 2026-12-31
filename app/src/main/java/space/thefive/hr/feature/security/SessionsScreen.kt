package space.thefive.hr.feature.security

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import space.thefive.hr.R
import space.thefive.hr.core.network.SessionEntry
import space.thefive.hr.ui.components.FiveHrIconBackButton
import space.thefive.hr.ui.components.FiveTextRules
import space.thefive.hr.ui.components.fiveHrLatinDigits
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * Active sessions & device security screen following `design/screens/08-settings.md`.
 * Highlights the current device (revoke disabled/badged) and allows revoking other devices
 * or signing out all other devices with confirmation.
 */
@Composable
fun SessionsScreen(
    state: SessionsUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onRevokeSession: (String) -> Unit,
    onRequestSignOutAll: () -> Unit,
    onDismissSignOutAll: () -> Unit,
    onConfirmSignOutAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl
    val hasOtherSessions = state.sessions.any { !it.current }
    var pendingRevokeSession by remember { mutableStateOf<SessionEntry?>(null) }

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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = spacing.MinTouchTarget),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                FiveHrIconBackButton(
                    onClick = onBack,
                    description = stringResource(R.string.auth_back),
                )
                Text(
                    text = stringResource(R.string.sessions_title),
                    style = textStyles.sectionTitle,
                    color = FiveHrPalette.Ink,
                    modifier = Modifier.testTag("sessions_title"),
                )
                Box(modifier = Modifier.size(48.dp))
            }

            Text(
                text = stringResource(R.string.sessions_subtitle),
                style = textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )

            if (state.errorMessage != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(FiveHrPalette.FailedTint)
                        .padding(spacing.Space3)
                        .testTag("sessions_error"),
                ) {
                    Text(
                        text = state.errorMessage,
                        style = textStyles.smallBold,
                        color = FiveHrPalette.Failed,
                    )
                }
            }

            when {
                state.isLoading -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = FiveHrPalette.Surface,
                        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(spacing.CardPadding),
                            horizontalArrangement = Arrangement.spacedBy(spacing.Space3, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = FiveHrPalette.Brand,
                            )
                            Text(
                                text = stringResource(R.string.home_loading),
                                style = textStyles.body,
                                color = FiveHrPalette.TextQuiet,
                            )
                        }
                    }
                }
                state.sessions.isEmpty() -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = FiveHrPalette.Surface,
                        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
                    ) {
                        Column(
                            modifier = Modifier.padding(spacing.CardPadding),
                            verticalArrangement = Arrangement.spacedBy(spacing.Space3),
                        ) {
                            Text(
                                text = stringResource(R.string.sessions_empty),
                                style = textStyles.body,
                                color = FiveHrPalette.TextQuiet,
                            )
                            TextButton(
                                onClick = onRetry,
                                modifier = Modifier.heightIn(min = spacing.MinTouchTarget),
                            ) {
                                Text(
                                    text = stringResource(R.string.gate_retry_button),
                                    style = textStyles.buttonLabelDense,
                                    color = FiveHrPalette.Brand,
                                )
                            }
                        }
                    }
                }
                else -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = FiveHrPalette.Surface,
                        shadowElevation = FiveHrTheme.elevation.Card,
                        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            state.sessions.forEachIndexed { index, session ->
                                if (index > 0) {
                                    HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                                }
                                SessionRow(
                                    session = session,
                                    isArabic = isArabic,
                                    isBusy = state.isBusy,
                                    onRevoke = { pendingRevokeSession = session },
                                )
                            }
                        }
                    }
                }
            }

            if (hasOtherSessions) {
                OutlinedButton(
                    onClick = onRequestSignOutAll,
                    enabled = !state.isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = spacing.ButtonHeightPhone)
                        .testTag("sessions_sign_out_all"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, FiveHrPalette.Failed),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = FiveHrPalette.Surface,
                        contentColor = FiveHrPalette.Failed,
                    ),
                ) {
                    Text(
                        text = stringResource(R.string.sessions_sign_out_all_cta),
                        style = textStyles.buttonLabel,
                    )
                }
            }
        }
    }

    val targetSession = pendingRevokeSession
    if (targetSession != null) {
        AlertDialog(
            onDismissRequest = { pendingRevokeSession = null },
            containerColor = FiveHrPalette.Surface,
            title = {
                Text(
                    text = stringResource(R.string.sessions_revoke_confirm_title),
                    style = textStyles.sectionTitle,
                    color = FiveHrPalette.Ink,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.sessions_revoke_confirm_body),
                    style = textStyles.body,
                    color = FiveHrPalette.TextQuiet,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingRevokeSession = null
                        onRevokeSession(targetSession.id)
                    },
                    modifier = Modifier
                        .heightIn(min = spacing.MinTouchTarget)
                        .testTag("sessions_confirm_revoke_single"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FiveHrPalette.Failed,
                        contentColor = FiveHrPalette.Surface,
                    ),
                ) {
                    Text(
                        text = stringResource(R.string.sessions_revoke_cta),
                        style = textStyles.buttonLabelDense,
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingRevokeSession = null },
                    modifier = Modifier.heightIn(min = spacing.MinTouchTarget),
                ) {
                    Text(
                        text = stringResource(R.string.request_access_close),
                        style = textStyles.buttonLabelDense,
                        color = FiveHrPalette.TextQuiet,
                    )
                }
            },
        )
    }

    if (state.showSignOutAllConfirm) {
        AlertDialog(
            onDismissRequest = onDismissSignOutAll,
            containerColor = FiveHrPalette.Surface,
            title = {
                Text(
                    text = stringResource(R.string.sessions_confirm_title),
                    style = textStyles.sectionTitle,
                    color = FiveHrPalette.Ink,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.sessions_confirm_body),
                    style = textStyles.body,
                    color = FiveHrPalette.TextQuiet,
                )
            },
            confirmButton = {
                Button(
                    onClick = onConfirmSignOutAll,
                    modifier = Modifier
                        .heightIn(min = spacing.MinTouchTarget)
                        .testTag("sessions_confirm_sign_out_all"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FiveHrPalette.Failed,
                        contentColor = FiveHrPalette.Surface,
                    ),
                ) {
                    Text(
                        text = stringResource(R.string.sessions_sign_out_all_cta),
                        style = textStyles.buttonLabelDense,
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissSignOutAll,
                    modifier = Modifier.heightIn(min = spacing.MinTouchTarget),
                ) {
                    Text(
                        text = stringResource(R.string.request_access_close),
                        style = textStyles.buttonLabelDense,
                        color = FiveHrPalette.TextQuiet,
                    )
                }
            },
        )
    }
}

@Composable
private fun SessionRow(
    session: SessionEntry,
    isArabic: Boolean,
    isBusy: Boolean,
    onRevoke: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val friendlyDevice = FiveTextRules.formatFriendlyUserAgent(session.userAgent, isArabic = isArabic)
        .ifBlank { stringResource(R.string.sessions_unknown_device) }
    val friendlyWhen = FiveTextRules.formatShortWhen(
        raw = session.updatedAt ?: session.createdAt,
        isArabic = isArabic,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = spacing.RowMinHeight)
            .padding(horizontal = spacing.RowPaddingHorizontal, vertical = spacing.Space3)
            .testTag("session_row_${session.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.Space3),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(spacing.Space1),
        ) {
            Text(
                text = friendlyDevice,
                style = textStyles.itemTitle,
                color = FiveHrPalette.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(
                session.ip?.takeIf { it.isNotBlank() },
                friendlyWhen.takeIf { it.isNotBlank() }?.let { fiveHrLatinDigits(it) },
            ).joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = textStyles.small,
                    color = FiveHrPalette.TextQuiet,
                )
            }
        }

        if (session.current) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(FiveHrPalette.DoneTint)
                    .padding(horizontal = spacing.Space2, vertical = spacing.Space1)
                    .testTag("session_current_badge_${session.id}"),
            ) {
                Text(
                    text = stringResource(R.string.sessions_current_badge),
                    style = textStyles.smallBold,
                    color = FiveHrPalette.OkInk,
                )
            }
        } else {
            TextButton(
                onClick = onRevoke,
                enabled = !isBusy,
                modifier = Modifier
                    .heightIn(min = spacing.MinTouchTarget)
                    .testTag("session_revoke_${session.id}"),
            ) {
                Text(
                    text = stringResource(R.string.sessions_revoke_cta),
                    style = textStyles.buttonLabelDense,
                    color = FiveHrPalette.Failed,
                )
            }
        }
    }
}
