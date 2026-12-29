package space.thefive.hr.feature.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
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
 * Sign-In screen matching the web app (`app/(auth)/login/page.tsx` + `components/auth/auth-shell.tsx`
 * + `components/auth/auth.module.css` frozen mobile entry layout):
 * centered `The five` wordmark + floating language switch, cropped hero illustration banner,
 * borderless `#FFFFFF` form with `8.dp` `#D8DDEB` inputs & `#0011A8` CTA, legal row,
 * and dark desk reviews & customer marks section below.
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
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 1 & 2. Centered approved black `The five` wordmark + cropped hero banner + floating language switch
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(WebAuthColors.Paper),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp, bottom = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        WebAuthWordmark(width = 121.dp)
                    }

                    // Cropped mobile hero illustration banner (physical LTR positioning so copy never overlaps art)
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(104.dp)
                                .background(WebAuthColors.Paper),
                        ) {
                            val bannerWidth = maxWidth
                            Image(
                                painter = painterResource(R.drawable.auth_signin_hero),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                alignment = BiasAlignment(0f, -0.36f),
                                modifier = Modifier.fillMaxSize(),
                            )
                            CompositionLocalProvider(
                                LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .offset(x = bannerWidth * 0.46f)
                                        .width(bannerWidth * 0.51f)
                                        .padding(horizontal = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.auth_hero_title),
                                        fontSize = 18.sp,
                                        lineHeight = if (isRtl) 22.sp else 20.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = WebAuthColors.HeroTitle,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = stringResource(R.string.auth_hero_body),
                                        fontSize = 12.sp,
                                        lineHeight = 15.5.sp,
                                        color = WebAuthColors.HeroText,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                WebAuthLanguageButton(
                    onToggleLanguage = onToggleLanguage,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 4.dp, end = 10.dp),
                )
            }

            // 3. Main borderless `#FFFFFF` Sign-In panel (matches `.entryAuthMain` + `.entryPanel`)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .padding(start = 24.dp, end = 24.dp, top = 26.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(15.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.auth_sign_in_title),
                        fontSize = 32.sp,
                        lineHeight = if (isRtl) 44.sp else 40.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = if (isRtl) 0.sp else (-0.5).sp,
                        color = WebAuthColors.Ink,
                        modifier = Modifier.testTag("sign_in_title"),
                    )
                    Text(
                        text = stringResource(R.string.auth_sign_in_subtitle),
                        fontSize = 16.sp,
                        lineHeight = 23.sp,
                        color = WebAuthColors.Muted,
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
                                .size(44.dp)
                                .semantics { contentDescription = toggleLabel }
                                .testTag("sign_in_password_toggle"),
                        ) {
                            FiveGlyph(
                                name = if (passwordVisible) "eye-off" else "eye",
                                modifier = Modifier.size(18.dp),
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
                            fontWeight = FontWeight.Medium,
                            color = WebAuthColors.Brand,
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

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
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

                // 4. Legal links row (`Terms · Privacy · Support`)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.auth_legal_terms),
                        fontSize = 14.sp,
                        color = WebAuthColors.Muted,
                    )
                    Text(
                        text = stringResource(R.string.auth_legal_privacy),
                        fontSize = 14.sp,
                        color = WebAuthColors.Muted,
                    )
                    Text(
                        text = stringResource(R.string.auth_legal_support),
                        fontSize = 14.sp,
                        color = WebAuthColors.Muted,
                    )
                }
            }

            // 5. Dark desk Reviews & Trust section (exact web app `.entryReviews`)
            SignInReviewsSection()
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

@Composable
private fun SignInReviewsSection() {
    val roleLabel = stringResource(R.string.auth_review_role)
    val reviews = listOf(
        Triple(
            stringResource(R.string.auth_review_1_quote),
            stringResource(R.string.auth_review_1_name),
            roleLabel,
        ),
        Triple(
            stringResource(R.string.auth_review_2_quote),
            stringResource(R.string.auth_review_2_name),
            roleLabel,
        ),
        Triple(
            stringResource(R.string.auth_review_3_quote),
            stringResource(R.string.auth_review_3_name),
            roleLabel,
        ),
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(WebAuthColors.ReviewsBg),
    ) {
        Image(
            painter = painterResource(R.drawable.auth_reviews_bg),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to Color(0x99070D29),
                        1.0f to Color(0x44070D29),
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 34.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                reviews.forEach { (quote, name, role) ->
                    Surface(
                        modifier = Modifier
                            .width(250.dp)
                            .heightIn(min = 212.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0x8A0B0813),
                        border = BorderStroke(1.dp, Color(0x22FFFFFF)),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = quote,
                                fontSize = 13.5.sp,
                                lineHeight = 20.sp,
                                color = Color(0xDEFFFFFF),
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = name,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xE6FFFFFF),
                                )
                                Text(
                                    text = role,
                                    fontSize = 12.sp,
                                    color = Color(0x80FFFFFF),
                                )
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HorizontalDivider(
                        modifier = Modifier.weight(1f),
                        color = Color(0x38FFFFFF),
                    )
                    Text(
                        text = stringResource(R.string.auth_trust_label),
                        fontSize = 13.5.sp,
                        color = Color(0xEBFFFFFF),
                        maxLines = 1,
                    )
                    HorizontalDivider(
                        modifier = Modifier.weight(1f),
                        color = Color(0x38FFFFFF),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf(
                        R.drawable.auth_mark_1 to stringResource(R.string.auth_review_1_name),
                        R.drawable.auth_mark_2 to stringResource(R.string.auth_review_2_name),
                        R.drawable.auth_mark_3 to stringResource(R.string.auth_review_3_name),
                    ).forEach { (resId, label) ->
                        Image(
                            painter = painterResource(resId),
                            contentDescription = label,
                            contentScale = ContentScale.Fit,
                            colorFilter = ColorFilter.tint(Color.White),
                            modifier = Modifier
                                .width(84.dp)
                                .height(28.dp),
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.auth_legal_footer),
                    fontSize = 13.5.sp,
                    color = Color(0xB3FFFFFF),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
