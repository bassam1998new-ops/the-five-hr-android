package space.thefive.hr.feature.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.thefive.hr.R
import space.thefive.hr.ui.components.FiveGlyph
import space.thefive.hr.ui.components.FiveHrBottomSheet
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * Native Android Sign-In screen using The Five HR's approved brand identity:
 * calm `#FFFFFF` canvas, approved black `#161719` `The five HR` wordmark & compact `five` badge,
 * balanced above-the-fold native form (zero cropped web banners or marketing carousels),
 * and clean bottom legal footer.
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
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var passwordVisible by remember { mutableStateOf(false) }

    val showPasswordLabel = stringResource(R.string.auth_show_password)
    val hidePasswordLabel = stringResource(R.string.auth_hide_password)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(WebAuthColors.Paper)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 460.dp)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 1. Clean native top bar: approved compact `five` badge + language pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    modifier = Modifier.size(40.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = WebAuthColors.WarmSurface,
                    border = BorderStroke(1.dp, WebAuthColors.Line),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_launcher_mark),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                WebAuthLanguageButton(onToggleLanguage = onToggleLanguage)
            }

            // 2. Clean native brand & welcome header (zero cropped web images)
            Spacer(modifier = Modifier.height(24.dp))
            WebAuthWordmark(
                width = 168.dp,
                height = 34.dp,
                withHrSuffix = true,
            )
            Spacer(modifier = Modifier.height(24.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.auth_sign_in_title),
                    fontSize = 30.sp,
                    lineHeight = if (isRtl) 40.sp else 36.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = if (isRtl) 0.sp else (-0.4).sp,
                    color = WebAuthColors.Ink,
                    modifier = Modifier.testTag("sign_in_title"),
                )
                Text(
                    text = stringResource(R.string.auth_sign_in_subtitle),
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    color = WebAuthColors.Muted,
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // 3. Clean native form stack
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (state.errorResId != null) {
                    AuthMessageBanner(
                        text = stringResource(state.errorResId),
                        tone = AuthBannerTone.Failed,
                        assertive = true,
                        modifier = Modifier.testTag("sign_in_error"),
                    )
                }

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
                                .size(48.dp)
                                .semantics { contentDescription = toggleLabel }
                                .testTag("sign_in_password_toggle"),
                        ) {
                            FiveGlyph(
                                name = if (passwordVisible) "eye-off" else "eye",
                                modifier = Modifier.size(19.dp),
                                tint = WebAuthColors.IconTint,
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
                            .padding(end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = state.keepSignedIn,
                            onCheckedChange = onKeepSignedInChanged,
                            enabled = !state.busy,
                            colors = CheckboxDefaults.colors(
                                checkedColor = WebAuthColors.Brand,
                                uncheckedColor = WebAuthColors.Line,
                            ),
                        )
                        Text(
                            text = stringResource(R.string.auth_keep_signed_in),
                            fontSize = 14.sp,
                            color = WebAuthColors.Ink,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    TextButton(
                        onClick = onOpenForgotPassword,
                        enabled = !state.busy,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                        modifier = Modifier
                            .heightIn(min = spacing.MinTouchTarget)
                            .testTag("sign_in_forgot_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.auth_forgot_password),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = WebAuthColors.Brand,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                AuthPrimaryButton(
                    text = stringResource(R.string.auth_sign_in_cta),
                    onClick = onSubmit,
                    busy = state.busy,
                    modifier = Modifier.testTag("sign_in_submit"),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .heightIn(min = spacing.MinTouchTarget),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.auth_new_here_prefix),
                        fontSize = 14.sp,
                        color = WebAuthColors.Muted,
                    )
                    TextButton(
                        onClick = onOpenSignUp,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                        modifier = Modifier
                            .heightIn(min = spacing.MinTouchTarget)
                            .testTag("sign_in_open_sign_up"),
                    ) {
                        Text(
                            text = stringResource(R.string.auth_create_company_account),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = WebAuthColors.Brand,
                        )
                    }
                }
            }

            // 4. Calm bottom-anchored legal footer
            Spacer(modifier = Modifier.weight(1f, fill = true))
            Spacer(modifier = Modifier.height(24.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.auth_legal_terms),
                    fontSize = 13.sp,
                    color = WebAuthColors.Muted,
                )
                Text(
                    text = stringResource(R.string.auth_legal_privacy),
                    fontSize = 13.sp,
                    color = WebAuthColors.Muted,
                )
                Text(
                    text = stringResource(R.string.auth_legal_support),
                    fontSize = 13.sp,
                    color = WebAuthColors.Muted,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.auth_legal_footer),
                fontSize = 12.sp,
                color = WebAuthColors.Subtle,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 20.dp),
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
                color = WebAuthColors.Muted,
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
