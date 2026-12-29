package space.thefive.hr.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.thefive.hr.R
import space.thefive.hr.ui.components.FiveGlyph
import space.thefive.hr.ui.components.FiveHrBottomSheet
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * Modern Sign-In screen aligned with The Five HR web app and Prototype v13 (`FiveProtoKit`).
 * Light-only Settings V85 tokens, EN (LTR) + AR (RTL), >= 48dp touch targets, `imePadding()`.
 */
@Composable
fun SignInScreen(
    state: SignInUiState,
    onEmailChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onKeepSignedInChanged: (Boolean) -> Unit,
    onSubmit: () -> Unit,
    onToggleLanguage: () -> Unit,
    onOpenForgotPassword: () -> Unit,
    onCloseForgotPassword: () -> Unit,
    onResetEmailChanged: (String) -> Unit,
    onSubmitPasswordReset: () -> Unit,
    onOpenSignUp: () -> Unit,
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
                .widthIn(max = 520.dp)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.PageEdgePhone, vertical = spacing.Space4),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            AuthTopBar(onToggleLanguage = onToggleLanguage)

            Column(
                modifier = Modifier.padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.auth_sign_in_title),
                    style = textStyles.screenTitle.copy(fontWeight = FontWeight.ExtraBold),
                    color = FiveHrPalette.Ink,
                    modifier = Modifier.testTag("sign_in_title"),
                )
                Text(
                    text = stringResource(R.string.auth_sign_in_subtitle),
                    style = textStyles.body,
                    color = FiveHrPalette.TextQuiet,
                )
            }

            if (state.errorResId != null) {
                AuthMessageBanner(
                    text = stringResource(state.errorResId),
                    tone = AuthBannerTone.Failed,
                    assertive = true,
                    modifier = Modifier.testTag("sign_in_error"),
                )
            }

            AuthCard {
                AuthLabeledTextField(
                    label = stringResource(R.string.auth_email_label),
                    value = state.email,
                    onValueChange = onEmailChanged,
                    enabled = !state.busy,
                    forceLtrText = true,
                    leadingGlyph = "mail",
                    placeholder = stringResource(R.string.auth_email_placeholder),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Next,
                    ),
                    fieldTestTag = "sign_in_email",
                )

                AuthLabeledTextField(
                    label = stringResource(R.string.auth_password_label),
                    value = state.password,
                    onValueChange = onPasswordChanged,
                    enabled = !state.busy,
                    forceLtrText = true,
                    leadingGlyph = "lock",
                    placeholder = stringResource(R.string.auth_password_placeholder),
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
                    fieldTestTag = "sign_in_password",
                    trailingIcon = {
                        val toggleLabel = if (passwordVisible) hidePasswordLabel else showPasswordLabel
                        IconButton(
                            onClick = { passwordVisible = !passwordVisible },
                            modifier = Modifier
                                .size(spacing.MinTouchTarget)
                                .semantics { contentDescription = toggleLabel }
                                .testTag("sign_in_password_toggle"),
                        ) {
                            FiveGlyph(
                                name = if (passwordVisible) "eye-off" else "eye",
                                modifier = Modifier.size(20.dp),
                                tint = FiveHrPalette.TextQuiet,
                            )
                        }
                    },
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = spacing.MinTouchTarget)
                            .clickable(enabled = !state.busy) {
                                onKeepSignedInChanged(!state.keepSignedIn)
                            }
                            .padding(end = spacing.Space1),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = state.keepSignedIn,
                            onCheckedChange = onKeepSignedInChanged,
                            enabled = !state.busy,
                            colors = CheckboxDefaults.colors(
                                checkedColor = FiveHrPalette.Brand,
                                uncheckedColor = FiveHrPalette.LineStrong,
                            ),
                        )
                        Text(
                            text = stringResource(R.string.auth_keep_signed_in),
                            style = textStyles.small,
                            color = FiveHrPalette.Text,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    TextButton(
                        onClick = onOpenForgotPassword,
                        enabled = !state.busy,
                        contentPadding = PaddingValues(horizontal = spacing.Space2, vertical = spacing.Space1),
                        modifier = Modifier
                            .heightIn(min = spacing.MinTouchTarget)
                            .testTag("sign_in_forgot_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.auth_forgot_password),
                            style = textStyles.smallBold,
                            color = FiveHrPalette.Brand,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }

                AuthPrimaryButton(
                    text = stringResource(R.string.auth_sign_in_cta),
                    onClick = onSubmit,
                    busy = state.busy,
                    modifier = Modifier.testTag("sign_in_submit"),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = spacing.MinTouchTarget),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.auth_new_here_prefix),
                    style = textStyles.small,
                    color = FiveHrPalette.TextQuiet,
                )
                TextButton(
                    onClick = onOpenSignUp,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier
                        .heightIn(min = spacing.MinTouchTarget)
                        .testTag("sign_in_open_sign_up"),
                ) {
                    Text(
                        text = stringResource(R.string.auth_create_company_account),
                        style = textStyles.smallBold,
                        color = FiveHrPalette.Brand,
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.auth_legal_footer),
                style = textStyles.small,
                color = FiveHrPalette.TextQuiet,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (state.forgotSheetOpen) {
        FiveHrBottomSheet(
            title = stringResource(R.string.auth_reset_title),
            onDismiss = onCloseForgotPassword,
            modifier = Modifier.testTag("forgot_password_sheet"),
            footer = {
                AuthPrimaryButton(
                    text = stringResource(R.string.auth_reset_cta),
                    onClick = onSubmitPasswordReset,
                    busy = state.resetBusy,
                    modifier = Modifier.testTag("reset_submit_button"),
                )
            },
        ) {
            Text(
                text = stringResource(R.string.auth_reset_subtitle),
                style = textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )

            if (state.resetErrorResId != null) {
                AuthMessageBanner(
                    text = stringResource(state.resetErrorResId),
                    tone = AuthBannerTone.Failed,
                    assertive = true,
                )
            }

            if (state.resetSent) {
                AuthMessageBanner(
                    text = stringResource(R.string.auth_reset_sent),
                    tone = AuthBannerTone.Done,
                    modifier = Modifier.testTag("reset_sent_banner"),
                )
            }

            AuthLabeledTextField(
                label = stringResource(R.string.auth_email_label),
                value = state.resetEmail,
                onValueChange = onResetEmailChanged,
                enabled = !state.resetBusy,
                forceLtrText = true,
                leadingGlyph = "mail",
                placeholder = stringResource(R.string.auth_email_placeholder),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { onSubmitPasswordReset() }),
                fieldTestTag = "reset_email_field",
            )
        }
    }
}
