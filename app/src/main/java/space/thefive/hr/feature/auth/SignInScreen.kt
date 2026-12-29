package space.thefive.hr.feature.auth

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import kotlinx.coroutines.delay
import space.thefive.hr.R
import space.thefive.hr.ui.components.FiveGlyph
import space.thefive.hr.ui.components.FiveHrBottomSheet
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * Native Android Sign-In screen:
 * - Single compact top bar (`The five HR` logo on the start + language pill on the end)
 * - Uncropped 16:9 Sign-In illustration blending cleanly into the white canvas
 * - Balanced form stack (`Welcome back.`, Email, Password, Remember me, Forgot password, Sign in)
 * - Clean bottom legal footer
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
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 1. Simple compact top bar: The five HR logo on the left, language button on the right
            AuthTopBar(
                onToggleLanguage = onToggleLanguage,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )

            // 2. Full uncropped 16:9 Sign-In illustration aligned to the same 20dp grid
            Image(
                painter = painterResource(R.drawable.auth_signin_hero),
                contentDescription = null,
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 2.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(16.dp)),
            )

            // 3. Clean native Sign-In form
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
            ) {
                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = stringResource(R.string.auth_sign_in_title),
                    fontSize = 25.sp,
                    lineHeight = if (isRtl) 34.sp else 30.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = if (isRtl) 0.sp else (-0.3).sp,
                    color = WebAuthColors.Ink,
                    modifier = Modifier.testTag("sign_in_title"),
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = stringResource(R.string.auth_sign_in_subtitle),
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = WebAuthColors.Muted,
                )

                Spacer(modifier = Modifier.height(14.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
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
                }

                Spacer(modifier = Modifier.height(6.dp))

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

                Spacer(modifier = Modifier.height(10.dp))

                AuthPrimaryButton(
                    text = stringResource(R.string.auth_sign_in_cta),
                    onClick = onSubmit,
                    busy = state.busy,
                    modifier = Modifier.testTag("sign_in_submit"),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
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

            // 4. Redesigned client quotes carousel positioned cleanly above the legal footer
            Spacer(modifier = Modifier.height(14.dp))
            SignInClientReviewsCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
            )

            // 5. Clean bottom-anchored legal footer
            Spacer(modifier = Modifier.weight(1f, fill = true))
            AuthLegalFooter(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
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

private data class SignInClientReview(
    val quoteResId: Int,
    val nameResId: Int,
    val markResId: Int,
)

/**
 * Compact native Android client quotes carousel aligned to the Sign-In 20dp grid,
 * using the webapp's dark teal desk backdrop, real customer quotes, and company marks.
 */
@Composable
private fun SignInClientReviewsCard(
    modifier: Modifier = Modifier,
) {
    val reviews = remember {
        listOf(
            SignInClientReview(
                quoteResId = R.string.auth_review_1_quote,
                nameResId = R.string.auth_review_1_name,
                markResId = R.drawable.auth_mark_1,
            ),
            SignInClientReview(
                quoteResId = R.string.auth_review_2_quote,
                nameResId = R.string.auth_review_2_name,
                markResId = R.drawable.auth_mark_2,
            ),
            SignInClientReview(
                quoteResId = R.string.auth_review_3_quote,
                nameResId = R.string.auth_review_3_name,
                markResId = R.drawable.auth_mark_3,
            ),
        )
    }
    var reviewIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(reviewIndex) {
        delay(5_000L)
        reviewIndex = (reviewIndex + 1) % reviews.size
    }

    val roleLabel = stringResource(R.string.auth_review_role)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF06262E))
            .clickable { reviewIndex = (reviewIndex + 1) % reviews.size }
            .testTag("sign_in_reviews_carousel"),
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
                    Brush.verticalGradient(
                        0.0f to Color(0xA6051E26),
                        1.0f to Color(0xD9051E26),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.auth_trust_label),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.2.sp,
                    color = Color.White.copy(alpha = 0.78f),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(reviews.size) { index ->
                        val active = index == reviewIndex
                        Box(
                            modifier = Modifier
                                .width(if (active) 16.dp else 6.dp)
                                .height(5.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) Color.White else Color.White.copy(alpha = 0.38f),
                                ),
                        )
                    }
                }
            }

            Crossfade(
                targetState = reviewIndex,
                animationSpec = tween(durationMillis = 550),
                label = "signin_client_review",
            ) { idx ->
                val item = reviews[idx]
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(item.quoteResId),
                        fontSize = 13.sp,
                        lineHeight = 18.5.sp,
                        color = Color.White,
                        minLines = 3,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            modifier = Modifier
                                .width(40.dp)
                                .height(26.dp),
                            shape = RoundedCornerShape(7.dp),
                            color = Color.White,
                            border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.4f)),
                        ) {
                            Image(
                                painter = painterResource(item.markResId),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = stringResource(item.nameResId),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = roleLabel,
                                fontSize = 11.5.sp,
                                color = Color.White.copy(alpha = 0.72f),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
