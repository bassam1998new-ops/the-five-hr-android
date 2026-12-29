package space.thefive.hr.feature.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import space.thefive.hr.R
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * 6-digit MFA challenge screen keeping digits in Latin `0-9` (`tnum, lnum`).
 */
@Composable
fun MfaChallengeScreen(
    state: MfaChallengeUiState,
    onCodeChanged: (String) -> Unit,
    onVerify: () -> Unit,
    onSignOut: () -> Unit,
    onToggleLanguage: () -> Unit,
    onSelectFactor: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles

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
                    text = stringResource(R.string.auth_mfa_title),
                    style = textStyles.screenTitle,
                    color = FiveHrPalette.Ink,
                    modifier = Modifier.testTag("mfa_title"),
                )
                Text(
                    text = stringResource(R.string.auth_mfa_subtitle),
                    style = textStyles.body,
                    color = FiveHrPalette.TextQuiet,
                )
            }

            if (state.errorResId != null) {
                AuthMessageBanner(
                    text = stringResource(state.errorResId),
                    tone = AuthBannerTone.Failed,
                    assertive = true,
                    modifier = Modifier.testTag("mfa_error"),
                )
            }

            AuthCard {
                if (state.factors.size > 1) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mfa_factor_picker"),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.v13_mfa_factor_heading),
                            style = textStyles.smallBold,
                            color = FiveHrPalette.Ink,
                        )
                        state.factors.forEach { factor ->
                            val selected = factor.id == state.selectedFactorId
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 46.dp)
                                    .clickable(enabled = !state.busy, role = Role.RadioButton) {
                                        onSelectFactor(factor.id)
                                    }
                                    .testTag("mfa_factor_${factor.id}"),
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) FiveHrPalette.ProtoBrandTint else FiveHrPalette.Page,
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) FiveHrPalette.Brand else FiveHrPalette.Line,
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = factor.friendlyName?.takeIf { it.isNotBlank() } ?: factor.factorType.uppercase(),
                                        style = textStyles.itemTitle,
                                        color = if (selected) FiveHrPalette.Brand else FiveHrPalette.Ink,
                                    )
                                }
                            }
                        }
                    }
                }

                AuthLabeledTextField(
                    label = stringResource(R.string.auth_mfa_code_label),
                    value = state.code,
                    onValueChange = onCodeChanged,
                    enabled = !state.busy,
                    forceLtrText = true,
                    placeholder = "000000",
                    textStyleOverride = textStyles.monoData,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { onVerify() }),
                    fieldTestTag = "mfa_code_field",
                )

                AuthPrimaryButton(
                    text = stringResource(R.string.auth_mfa_verify_cta),
                    onClick = onVerify,
                    enabled = state.code.length == 6,
                    busy = state.busy,
                    modifier = Modifier.testTag("mfa_verify_button"),
                )

                AuthSecondaryButton(
                    text = stringResource(R.string.auth_sign_out),
                    onClick = onSignOut,
                    enabled = !state.busy,
                    modifier = Modifier.testTag("mfa_sign_out_button"),
                )
            }
        }
    }
}
