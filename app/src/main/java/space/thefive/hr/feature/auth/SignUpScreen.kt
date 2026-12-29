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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import space.thefive.hr.R
import space.thefive.hr.ui.components.FiveGlyph
import space.thefive.hr.ui.components.FiveHrIconBackButton
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * Native Android Sign-Up screen aligned with the web app's Dina workspace creation flow
 * and approved black `#161719` brand identity: clean top bar with back & language switcher,
 * symmetrically rounded `20.dp` Cairo office card, approved black `The five` wordmark,
 * editorial `"Hi, I’m Dina."` welcome, inline `[ Your work email | Go ]` bar,
 * and smooth continuation into workspace & password details.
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
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var passwordVisible by remember { mutableStateOf(false) }
    var detailsStep by rememberSaveable {
        mutableStateOf(
            state.fullName.isNotBlank() || state.companyName.isNotBlank() || state.password.isNotBlank(),
        )
    }
    var emailStepError by rememberSaveable { mutableStateOf(false) }
    var sceneIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(7_000L)
            sceneIndex = (sceneIndex + 1) % 3
        }
    }

    val showPasswordLabel = stringResource(R.string.auth_show_password)
    val hidePasswordLabel = stringResource(R.string.auth_hide_password)

    val scenes = listOf(
        R.drawable.auth_signup_scene_1 to stringResource(R.string.auth_signup_scene_word_1),
        R.drawable.auth_signup_scene_2 to stringResource(R.string.auth_signup_scene_word_2),
        R.drawable.auth_signup_scene_3 to stringResource(R.string.auth_signup_scene_word_3),
    )

    val advanceFromEmail = {
        val trimmed = state.email.trim()
        if (trimmed.isEmpty() || !trimmed.contains("@") || !trimmed.contains(".")) {
            emailStepError = true
        } else {
            emailStepError = false
            detailsStep = true
        }
    }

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
            // 1. Clean native top navigation bar (back + language switcher, never overlapping the photo)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                FiveHrIconBackButton(
                    onClick = {
                        if (detailsStep) detailsStep = false else onBackToSignIn()
                    },
                    description = stringResource(R.string.auth_back),
                )
                WebAuthLanguageButton(onToggleLanguage = onToggleLanguage)
            }

            // 2. Symmetrically rounded native Android Cairo office scene card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(204.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF182653)),
            ) {
                Crossfade(
                    targetState = sceneIndex,
                    animationSpec = tween(durationMillis = 700),
                    label = "signup_scene",
                ) { idx ->
                    Image(
                        painter = painterResource(scenes[idx].first),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.5f to Color(0x660A123C),
                                1.0f to Color(0xCC0A123C),
                            ),
                        ),
                )

                Text(
                    text = "${stringResource(R.string.auth_signup_scene_prefix)} ${scenes[sceneIndex].second}",
                    fontSize = 21.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = if (isRtl) 0.sp else (-0.4).sp,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                )
            }

            // 3. Centered Dina Sign-Up stage
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                WebAuthWordmark(width = 108.dp, height = 28.dp, withHrSuffix = false)

                if (state.verificationSent) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sign_up_verification_card"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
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
                    Text(
                        text = stringResource(
                            if (detailsStep) R.string.auth_signup_step2_title else R.string.auth_sign_up_title,
                        ),
                        fontFamily = if (detailsStep && isRtl) FontFamily.Default else FontFamily.Serif,
                        fontSize = if (detailsStep) 26.sp else 34.sp,
                        lineHeight = if (detailsStep) 34.sp else 40.sp,
                        fontWeight = FontWeight.Normal,
                        color = WebAuthColors.Ink,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("sign_up_title"),
                    )

                    Text(
                        text = if (detailsStep) state.email.trim() else stringResource(R.string.auth_sign_up_subtitle),
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        color = WebAuthColors.Muted,
                        textAlign = TextAlign.Center,
                    )

                    if (state.errorResId != null) {
                        AuthMessageBanner(
                            text = stringResource(state.errorResId),
                            tone = AuthBannerTone.Failed,
                            assertive = true,
                            modifier = Modifier.testTag("sign_up_error"),
                        )
                    } else if (emailStepError) {
                        AuthMessageBanner(
                            text = stringResource(R.string.auth_error_invalid_email),
                            tone = AuthBannerTone.Failed,
                            assertive = true,
                            modifier = Modifier.testTag("sign_up_email_error"),
                        )
                    }

                    if (!detailsStep) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = WebAuthColors.Paper,
                            shadowElevation = 3.dp,
                            border = BorderStroke(
                                width = if (emailStepError) 1.5.dp else 1.dp,
                                color = if (emailStepError) WebAuthColors.DangerBorder else WebAuthColors.Line,
                            ),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    if (state.email.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.auth_signup_work_email_placeholder),
                                            fontSize = 15.sp,
                                            color = WebAuthColors.Subtle,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    BasicTextField(
                                        value = state.email,
                                        onValueChange = {
                                            emailStepError = false
                                            onEmailChanged(it)
                                        },
                                        enabled = !state.busy,
                                        singleLine = true,
                                        textStyle = TextStyle(
                                            fontSize = 15.sp,
                                            color = WebAuthColors.Ink,
                                            textDirection = TextDirection.Ltr,
                                        ),
                                        cursorBrush = SolidColor(WebAuthColors.Brand),
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Email,
                                            imeAction = ImeAction.Go,
                                        ),
                                        keyboardActions = KeyboardActions(onGo = { advanceFromEmail() }),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("sign_up_email"),
                                    )
                                }

                                Button(
                                    onClick = advanceFromEmail,
                                    enabled = !state.busy,
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 11.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = WebAuthColors.Brand,
                                        contentColor = Color.White,
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 44.dp)
                                        .testTag("sign_up_go_button"),
                                ) {
                                    Text(
                                        text = stringResource(R.string.auth_signup_go_cta),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            AuthLabeledTextField(
                                label = stringResource(R.string.auth_full_name_label),
                                value = state.fullName,
                                onValueChange = onFullNameChanged,
                                enabled = !state.busy,
                                leadingGlyph = "user",
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                fieldTestTag = "sign_up_full_name",
                            )

                            AuthLabeledTextField(
                                label = stringResource(R.string.auth_company_name_label),
                                value = state.companyName,
                                onValueChange = onCompanyNameChanged,
                                enabled = !state.busy,
                                leadingGlyph = "office",
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                fieldTestTag = "sign_up_company_name",
                            )

                            AuthLabeledTextField(
                                label = stringResource(R.string.auth_password_label),
                                value = state.password,
                                onValueChange = onPasswordChanged,
                                enabled = !state.busy,
                                forceLtrText = true,
                                leadingGlyph = "lock",
                                placeholder = stringResource(R.string.auth_password_placeholder),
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
                                    IconButton(
                                        onClick = { passwordVisible = !passwordVisible },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .semantics { contentDescription = toggleLabel }
                                            .testTag("sign_up_password_toggle"),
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
                                        checkedColor = WebAuthColors.Brand,
                                        uncheckedColor = WebAuthColors.Line,
                                    ),
                                    modifier = Modifier.testTag("sign_up_terms_checkbox"),
                                )
                                Text(
                                    text = stringResource(R.string.auth_sign_up_terms_label),
                                    fontSize = 13.5.sp,
                                    color = WebAuthColors.Ink,
                                    modifier = Modifier.weight(1f),
                                )
                            }

                            AuthPrimaryButton(
                                text = stringResource(R.string.auth_sign_up_cta),
                                onClick = onSubmit,
                                busy = state.busy,
                                modifier = Modifier.testTag("sign_up_submit"),
                            )

                            TextButton(
                                onClick = { detailsStep = false },
                                enabled = !state.busy,
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .heightIn(min = 44.dp)
                                    .testTag("sign_up_change_email"),
                            ) {
                                Text(
                                    text = stringResource(R.string.auth_signup_change_email),
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = WebAuthColors.Brand,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                            .heightIn(min = spacing.MinTouchTarget),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.auth_already_have_workspace),
                            fontSize = 13.5.sp,
                            color = WebAuthColors.Muted,
                        )
                        TextButton(
                            onClick = onBackToSignIn,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                            modifier = Modifier
                                .heightIn(min = spacing.MinTouchTarget)
                                .testTag("sign_up_back_to_sign_in"),
                        ) {
                            Text(
                                text = stringResource(R.string.auth_back_to_sign_in),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = WebAuthColors.Brand,
                            )
                        }
                    }
                }
            }
        }
    }
}
