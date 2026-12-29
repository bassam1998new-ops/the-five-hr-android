package space.thefive.hr.feature.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.thefive.hr.R
import space.thefive.hr.ui.components.FiveGlyph
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.components.fivePressScale
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme

/** Approved brand palette for native Android auth screens. */
internal object WebAuthColors {
    val Paper = Color(0xFFFFFFFF)
    val WarmSurface = Color(0xFFF8F7F4)
    val FieldBg = Color(0xFFF7F8FB)
    val Ink = Color(0xFF161719)
    val Muted = Color(0xFF5B6480)
    val Subtle = Color(0xFF7B849B)
    val Line = Color(0xFFDDE2EE)
    val LangBorder = Color(0xFFE2E6F0)
    val IconTint = Color(0xFF5B6480)
    val Brand = Color(0xFF0011A8)
    val DangerBorder = Color(0xFFAA312C)
    val CtaText = Color(0xFFFFFFFF)
}

internal enum class AuthBannerTone {
    Failed,
    Attention,
    Info,
    Done,
}

/** Approved black `#161719` master wordmark (`The five` or `The five HR`). */
@Composable
internal fun WebAuthWordmark(
    width: Dp = 156.dp,
    height: Dp = 32.dp,
    withHrSuffix: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Image(
        painter = painterResource(
            if (withHrSuffix) R.drawable.auth_wordmark_hr else R.drawable.auth_wordmark,
        ),
        contentDescription = stringResource(R.string.app_name),
        contentScale = ContentScale.Fit,
        modifier = modifier
            .width(width)
            .height(height)
            .testTag("auth_wordmark"),
    )
}

/** Clean native pill language toggle (`48.dp` accessible tap target). */
@Composable
internal fun WebAuthLanguageButton(
    onToggleLanguage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onToggleLanguage,
            )
            .testTag("auth_language_toggle"),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .heightIn(min = 36.dp)
                .fivePressScale(interactionSource),
            shape = RoundedCornerShape(999.dp),
            color = WebAuthColors.Paper,
            border = BorderStroke(1.dp, WebAuthColors.LangBorder),
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.shell_language_toggle),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = WebAuthColors.Ink,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Unified compact top bar: `The five HR` logo on the start + language pill on the end. */
@Composable
internal fun AuthTopBar(
    onToggleLanguage: () -> Unit,
    modifier: Modifier = Modifier,
    leadingAction: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (leadingAction != null) {
                leadingAction()
            }
            WebAuthWordmark(width = 132.dp, height = 26.dp, withHrSuffix = true)
        }
        WebAuthLanguageButton(onToggleLanguage = onToggleLanguage)
    }
}

/** Shared clickable legal links (Terms, Privacy, Support) and copyright footer for Sign-In and Sign-Up. */
@Composable
internal fun AuthLegalFooter(
    modifier: Modifier = Modifier,
) {
    val uriHandler = LocalUriHandler.current
    val openExternal: (String) -> Unit = { url ->
        runCatching { uriHandler.openUri(url) }
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.auth_legal_terms),
                fontSize = 12.5.sp,
                color = WebAuthColors.Muted,
                modifier = Modifier
                    .clickable(role = Role.Button) { openExternal("https://thefive.space/terms") }
                    .padding(horizontal = 6.dp, vertical = 6.dp)
                    .testTag("auth_legal_terms"),
            )
            Text(
                text = "·",
                fontSize = 12.5.sp,
                color = WebAuthColors.Subtle,
            )
            Text(
                text = stringResource(R.string.auth_legal_privacy),
                fontSize = 12.5.sp,
                color = WebAuthColors.Muted,
                modifier = Modifier
                    .clickable(role = Role.Button) { openExternal("https://thefive.space/privacy") }
                    .padding(horizontal = 6.dp, vertical = 6.dp)
                    .testTag("auth_legal_privacy"),
            )
            Text(
                text = "·",
                fontSize = 12.5.sp,
                color = WebAuthColors.Subtle,
            )
            Text(
                text = stringResource(R.string.auth_legal_support),
                fontSize = 12.5.sp,
                color = WebAuthColors.Muted,
                modifier = Modifier
                    .clickable(role = Role.Button) { openExternal("mailto:hello@thefive.space") }
                    .padding(horizontal = 6.dp, vertical = 6.dp)
                    .testTag("auth_legal_support"),
            )
        }
        Text(
            text = stringResource(R.string.auth_legal_footer),
            fontSize = 12.sp,
            color = WebAuthColors.Subtle,
            style = TextStyle(textDirection = TextDirection.Ltr),
        )
    }
}

@Composable
internal fun AuthCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = WebAuthColors.Paper,
        border = BorderStroke(1.dp, WebAuthColors.Line),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            content()
        }
    }
}

@Composable
internal fun AuthMessageBanner(
    text: String,
    tone: AuthBannerTone,
    modifier: Modifier = Modifier,
    assertive: Boolean = false,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val (bg, border, ink) = when (tone) {
        AuthBannerTone.Failed -> Triple(
            FiveHrPalette.FailedTint,
            WebAuthColors.DangerBorder.copy(alpha = 0.25f),
            FiveHrPalette.DangerInk,
        )
        AuthBannerTone.Attention -> Triple(
            FiveHrPalette.AttentionTint,
            FiveHrPalette.Attention.copy(alpha = 0.35f),
            FiveHrPalette.AttentionInk,
        )
        AuthBannerTone.Info -> Triple(
            FiveHrPalette.InfoTint,
            FiveHrPalette.Info.copy(alpha = 0.25f),
            FiveHrPalette.InfoInk,
        )
        AuthBannerTone.Done -> Triple(
            FiveHrPalette.DoneTint,
            FiveHrPalette.Done.copy(alpha = 0.25f),
            FiveHrPalette.OkInk,
        )
    }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (assertive) {
                    Modifier.semantics { liveRegion = LiveRegionMode.Assertive }
                } else {
                    Modifier
                },
            ),
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = spacing.Space3, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FiveGlyph(
                name = if (tone == AuthBannerTone.Done) "check" else "alert",
                modifier = Modifier.size(18.dp),
                tint = ink,
            )
            Text(
                text = text,
                style = textStyles.smallBold,
                color = ink,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Clean native Android auth text field (`12.dp` radius, `52.dp` height, soft fill, crisp focus border). */
@Composable
internal fun AuthLabeledTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    forceLtrText: Boolean = false,
    placeholder: String? = null,
    supportingText: String? = null,
    isError: Boolean = false,
    leadingGlyph: String? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    trailingIcon: @Composable (() -> Unit)? = null,
    textStyleOverride: TextStyle? = null,
    fieldTestTag: String = "",
) {
    val textStyles = FiveHrTheme.textStyles
    var focused by remember { mutableStateOf(false) }

    val baseStyle = textStyleOverride ?: textStyles.body.copy(fontSize = 15.sp, lineHeight = 20.sp)
    val resolvedStyle = baseStyle.copy(
        color = if (enabled) WebAuthColors.Ink else FiveHrPalette.OffText,
        textDirection = if (forceLtrText) TextDirection.Ltr else TextDirection.Unspecified,
    )
    val borderColor = when {
        isError -> WebAuthColors.DangerBorder
        focused -> WebAuthColors.Brand
        else -> WebAuthColors.Line
    }
    val borderWidth = if (focused || isError) 1.5.dp else 1.dp

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            text = label,
            fontSize = 13.5.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = WebAuthColors.Ink,
        )
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            shape = RoundedCornerShape(12.dp),
            color = when {
                !enabled -> FiveHrPalette.OffFill
                focused -> WebAuthColors.Paper
                else -> WebAuthColors.FieldBg
            },
            border = BorderStroke(borderWidth, borderColor),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = 14.dp,
                        end = if (trailingIcon != null) 4.dp else 14.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (!leadingGlyph.isNullOrBlank()) {
                    FiveGlyph(
                        name = leadingGlyph,
                        modifier = Modifier.size(18.dp),
                        tint = if (focused) WebAuthColors.Brand else WebAuthColors.IconTint,
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty() && !placeholder.isNullOrEmpty()) {
                        Text(
                            text = placeholder,
                            style = resolvedStyle.copy(color = WebAuthColors.Subtle),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        enabled = enabled,
                        singleLine = singleLine,
                        textStyle = resolvedStyle,
                        cursorBrush = SolidColor(WebAuthColors.Brand),
                        visualTransformation = visualTransformation,
                        keyboardOptions = keyboardOptions,
                        keyboardActions = keyboardActions,
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { focused = it.isFocused }
                            .then(if (fieldTestTag.isNotEmpty()) Modifier.testTag(fieldTestTag) else Modifier),
                    )
                }
                if (trailingIcon != null) {
                    trailingIcon()
                }
            }
        }
        if (!supportingText.isNullOrBlank()) {
            Text(
                text = supportingText,
                style = textStyles.small,
                color = if (isError) WebAuthColors.DangerBorder else WebAuthColors.Muted,
            )
        }
    }
}

/** Primary native Android auth CTA (`52.dp` height, `14.dp` radius, `#0011A8` fill). */
@Composable
internal fun AuthPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
    containerColor: Color = WebAuthColors.Brand,
    contentColor: Color = WebAuthColors.CtaText,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled && !busy,
        interactionSource = interactionSource,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .fivePressScale(interactionSource),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = containerColor.copy(alpha = 0.65f),
            disabledContentColor = contentColor,
        ),
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = contentColor,
                )
            }
            Text(
                text = text,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.alpha(if (busy) 0f else 1f),
            )
        }
    }
}

@Composable
internal fun AuthSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .fivePressScale(interactionSource),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, WebAuthColors.Line),
        colors = ButtonDefaults.buttonColors(
            containerColor = WebAuthColors.Paper,
            contentColor = WebAuthColors.Ink,
            disabledContainerColor = FiveHrPalette.OffFill,
            disabledContentColor = FiveHrPalette.OffText,
        ),
    ) {
        Text(
            text = text,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}
