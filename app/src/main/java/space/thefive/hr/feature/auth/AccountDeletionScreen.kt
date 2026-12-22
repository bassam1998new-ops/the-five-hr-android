package space.thefive.hr.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import space.thefive.hr.R
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * Account deletion screen that remains reachable on suspended workspaces.
 * Lists what is removed vs what is legally kept (payroll, payslips, attendance, leave, documents,
 * audit), displays blocked reasons (`founder`, `last_admin`, `last_member`), and requires typing
 * `DELETE` before enabling the final destructive CTA.
 */
@Composable
fun AccountDeletionScreen(
    state: AccountDeletionUiState,
    onConfirmTextChanged: (String) -> Unit,
    onConfirmDelete: () -> Unit,
    onBack: () -> Unit,
    onToggleLanguage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val deletionState = state.state
    val expectedConfirmation = deletionState?.confirmation?.ifBlank { "DELETE" } ?: "DELETE"
    val isSuspended = deletionState?.lifecycle.equals("suspended", ignoreCase = true)
    val canConfirm = deletionState?.canDelete == true &&
        state.confirmText.trim() == expectedConfirmation &&
        !state.busy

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
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.PageEdgePhone, vertical = spacing.Space4),
            verticalArrangement = Arrangement.spacedBy(spacing.CardGapPhone),
        ) {
            AuthTopBar(onToggleLanguage = onToggleLanguage)

            Column(verticalArrangement = Arrangement.spacedBy(spacing.Space2)) {
                Text(
                    text = stringResource(R.string.auth_delete_title),
                    style = textStyles.screenTitle,
                    color = FiveHrPalette.Ink,
                    modifier = Modifier.testTag("delete_account_title"),
                )
                Text(
                    text = stringResource(R.string.auth_delete_subtitle),
                    style = textStyles.body,
                    color = FiveHrPalette.TextQuiet,
                )
            }

            if (isSuspended) {
                AuthMessageBanner(
                    text = stringResource(R.string.auth_delete_suspended_notice),
                    tone = AuthBannerTone.Attention,
                    modifier = Modifier.testTag("delete_suspended_notice"),
                )
            }

            if (state.errorResId != null) {
                AuthMessageBanner(
                    text = stringResource(state.errorResId),
                    tone = AuthBannerTone.Failed,
                    assertive = true,
                    modifier = Modifier.testTag("delete_error"),
                )
            }

            if (state.loading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = spacing.Space6),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = FiveHrPalette.Brand)
                }
            } else {
                val removesItems = deletionState?.removes?.takeIf { it.isNotEmpty() }
                    ?: listOf(
                        stringResource(R.string.auth_delete_removes_fallback_1),
                        stringResource(R.string.auth_delete_removes_fallback_2),
                    )
                val keepsItems = deletionState?.keeps?.takeIf { it.isNotEmpty() }
                    ?: listOf(
                        stringResource(R.string.auth_delete_keeps_fallback_1),
                        stringResource(R.string.auth_delete_keeps_fallback_2),
                    )

                AuthCard {
                    Text(
                        text = stringResource(R.string.auth_delete_removes_heading),
                        style = textStyles.itemTitle,
                        color = FiveHrPalette.Ink,
                    )
                    removesItems.forEach { item ->
                        Text(
                            text = "• $item",
                            style = textStyles.body,
                            color = FiveHrPalette.Text,
                        )
                    }

                    HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)

                    Text(
                        text = stringResource(R.string.auth_delete_keeps_heading),
                        style = textStyles.itemTitle,
                        color = FiveHrPalette.Ink,
                    )
                    keepsItems.forEach { item ->
                        Text(
                            text = "• $item",
                            style = textStyles.body,
                            color = FiveHrPalette.Text,
                        )
                    }
                }

                val blockedReason = deletionState?.blocked
                if (deletionState != null && (!deletionState.canDelete || !blockedReason.isNullOrBlank())) {
                    val blockedResId = when (blockedReason) {
                        "founder" -> R.string.auth_delete_blocked_founder
                        "last_admin" -> R.string.auth_delete_blocked_last_admin
                        "last_member" -> R.string.auth_delete_blocked_last_member
                        else -> R.string.auth_delete_blocked_generic
                    }
                    AuthMessageBanner(
                        text = stringResource(blockedResId),
                        tone = AuthBannerTone.Attention,
                        modifier = Modifier.testTag("delete_blocked_banner"),
                    )
                } else {
                    AuthCard {
                        AuthLabeledTextField(
                            label = stringResource(R.string.auth_delete_confirm_label, expectedConfirmation),
                            value = state.confirmText,
                            onValueChange = onConfirmTextChanged,
                            enabled = !state.busy,
                            forceLtrText = true,
                            placeholder = expectedConfirmation,
                            textStyleOverride = textStyles.monoData,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            fieldTestTag = "delete_confirm_field",
                        )

                        AuthPrimaryButton(
                            text = stringResource(R.string.auth_delete_cta),
                            onClick = onConfirmDelete,
                            enabled = canConfirm,
                            busy = state.busy,
                            containerColor = FiveHrPalette.Failed,
                            contentColor = FiveHrPalette.Surface,
                            modifier = Modifier.testTag("delete_confirm_button"),
                        )
                    }
                }

                AuthSecondaryButton(
                    text = stringResource(R.string.auth_back),
                    onClick = onBack,
                    enabled = !state.busy,
                    modifier = Modifier.testTag("delete_back_button"),
                )
            }
        }
    }
}
