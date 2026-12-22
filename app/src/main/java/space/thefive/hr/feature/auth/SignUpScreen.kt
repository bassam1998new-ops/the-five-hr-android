package space.thefive.hr.feature.auth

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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import space.thefive.hr.R
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * Frozen entry Sign-Up screen for creating a new company account.
 * Light-only Settings V85 tokens, EN (LTR) + AR (RTL), explicit Terms checkbox.
 */
@Composable
fun SignUpScreen(
    state: SignUpUiState,
    onFullNameChanged: (String) -> Unit,
    onCompanyNameChanged: (String) -> Unit,
    onEmailChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onTermsAcceptedChanged: (Boolean) -> Unit,
    onSubmit: () -> Unit,
    onBackToSignIn: () -> Unit,
    onToggleLanguage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    var passwordVisible by remember { mutableStateOf(false) }

    val showPasswordLabel = stringResource(R.string.auth_show_password)
    val hidePasswordLabel = stringResource(R.string.auth_hide_password)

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
                    text = stringResource(R.string.auth_sign_up_title),
                    style = textStyles.screenTitle,
                    color = FiveHrPalette.Ink,
                    modifier = Modifier.testTag("sign_up_title"),
                )
                Text(
                    text = stringResource(R.string.auth_sign_up_subtitle),
                    style = textStyles.body,
                    color = FiveHrPalette.TextQuiet,
                )
            }

            if (state.verificationSent) {
                AuthCard(modifier = Modifier.testTag("sign_up_verification_card")) {
                    AuthMessageBanner(
                        text = stringResource(R.string.auth_sign_up_verification_sent, state.email),
                        tone = AuthBannerTone.Done,
                    )
                    AuthPrimaryButton(
                        text = stringResource(R.string.auth_back_to_sign_in),
                        onClick = onBackToSignIn,
                        modifier = Modifier.testTag("sign_up_done_back"),
                    )
                }
            } else {
                if (state.errorResId != null) {
                    AuthMessageBanner(
                        text = stringResource(state.errorResId),
                        tone = AuthBannerTone.Failed,
                        assertive = true,
                        modifier = Modifier.testTag("sign_up_error"),
                    )
                }

                AuthCard {
                    AuthLabeledTextField(
                        label = stringResource(R.string.auth_full_name_label),
                        value = state.fullName,
                        onValueChange = onFullNameChanged,
                        enabled = !state.busy,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        fieldTestTag = "sign_up_full_name",
                    )

                    AuthLabeledTextField(
                        label = stringResource(R.string.auth_company_name_label),
                        value = state.companyName,
                        onValueChange = onCompanyNameChanged,
                        enabled = !state.busy,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        fieldTestTag = "sign_up_company_name",
                    )

                    AuthLabeledTextField(
                        label = stringResource(R.string.auth_email_label),
                        value = state.email,
                        onValueChange = onEmailChanged,
                        enabled = !state.busy,
                        forceLtrText = true,
                        placeholder = stringResource(R.string.auth_email_placeholder),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next,
                        ),
                        fieldTestTag = "sign_up_email",
                    )

                    AuthLabeledTextField(
                        label = stringResource(R.string.auth_password_label),
                        value = state.password,
                        onValueChange = onPasswordChanged,
                        enabled = !state.busy,
                        forceLtrText = true,
                        supportingText = stringResource(R.string.auth_password_hint),
                        visualTransformation = if (passwordVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { onSubmit() }),
                        fieldTestTag = "sign_up_password",
                        trailingIcon = {
                            val toggleLabel = if (passwordVisible) hidePasswordLabel else showPasswordLabel
                            TextButton(
                                onClick = { passwordVisible = !passwordVisible },
                                modifier = Modifier
                                    .heightIn(min = spacing.MinTouchTarget)
                                    .semantics { contentDescription = toggleLabel }
                                    .testTag("sign_up_password_toggle"),
                            ) {
                                Text(
                                    text = stringResource(
                                        if (passwordVisible) R.string.auth_hide_short else R.string.auth_show_short,
                                    ),
                                    style = textStyles.buttonLabelDense,
                                    color = FiveHrPalette.Brand,
                                )
                            }
                        },
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = spacing.MinTouchTarget)
                            .clickable(enabled = !state.busy) {
                                onTermsAcceptedChanged(!state.termsAccepted)
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = state.termsAccepted,
                            onCheckedChange = onTermsAcceptedChanged,
                            enabled = !state.busy,
                            colors = CheckboxDefaults.colors(
                                checkedColor = FiveHrPalette.Brand,
                                uncheckedColor = FiveHrPalette.LineStrong,
                            ),
                            modifier = Modifier.testTag("sign_up_terms_checkbox"),
                        )
                        Text(
                            text = stringResource(R.string.auth_sign_up_terms_label),
                            style = textStyles.small,
                            color = FiveHrPalette.Text,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    AuthPrimaryButton(
                        text = stringResource(R.string.auth_sign_up_cta),
                        onClick = onSubmit,
                        busy = state.busy,
                        modifier = Modifier.testTag("sign_up_submit"),
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = spacing.MinTouchTarget),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onBackToSignIn,
                        modifier = Modifier
                            .heightIn(min = spacing.MinTouchTarget)
                            .testTag("sign_up_back_to_sign_in"),
                    ) {
                        Text(
                            text = stringResource(R.string.auth_back_to_sign_in),
                            style = textStyles.buttonLabelDense,
                            color = FiveHrPalette.Brand,
                        )
                    }
                }
            }
        }
    }
}
