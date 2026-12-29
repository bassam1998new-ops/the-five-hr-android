package space.thefive.hr.feature.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.thefive.hr.R
import space.thefive.hr.ui.components.FiveGlyph
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.components.fivePressScale
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme

internal enum class AuthBannerTone {
    Failed,
    Attention,
    Info,
    Done,
}

@Composable
internal fun AuthTopBar(
    onToggleLanguage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val langInteraction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = spacing.MinTouchTarget),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(FiveHrPalette.Brand),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "5",
                    color = FiveHrPalette.Surface,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
            Text(
                text = stringResource(R.string.app_name),
                style = textStyles.itemTitle.copy(fontWeight = FontWeight.ExtraBold),
                color = FiveHrPalette.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Surface(
            modifier = Modifier
                .heightIn(min = spacing.MinTouchTarget)
                .clip(RoundedCornerShape(999.dp))
                .fivePressScale(langInteraction)
                .clickable(
                    interactionSource = langInteraction,
                    indication = null,
                    role = Role.Button,
                    onClick = onToggleLanguage,
                )
                .testTag("auth_language_toggle"),
            shape = RoundedCornerShape(999.dp),
            color = FiveHrPalette.Surface,
            border = BorderStroke(1.dp, FiveHrPalette.Line),
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.shell_language_toggle),
                    style = textStyles.smallBold,
                    color = FiveHrPalette.Ink,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun AuthCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = FiveHrPalette.Surface,
        shadowElevation = FiveHrTheme.elevation.Card,
        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 24.dp),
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
            FiveHrPalette.Failed.copy(alpha = 0.25f),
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
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = spacing.Space3, vertical = spacing.Space3),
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
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    var focused by remember { mutableStateOf(false) }

    val baseStyle = textStyleOverride ?: textStyles.body
    val resolvedStyle = baseStyle.copy(
        color = if (enabled) FiveHrPalette.Ink else FiveHrPalette.OffText,
        textDirection = if (forceLtrText) TextDirection.Ltr else TextDirection.Unspecified,
    )
    val borderColor = when {
        isError -> FiveHrPalette.Failed
        focused -> FiveHrPalette.Brand
        else -> FiveHrPalette.Line
    }
    val borderWidth = if (focused || isError) 1.5.dp else 1.dp

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = label,
            style = textStyles.smallBold,
            color = FiveHrPalette.Ink,
        )
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp),
            shape = RoundedCornerShape(14.dp),
            color = if (enabled) FiveHrPalette.ProtoMutedSurface else FiveHrPalette.OffFill,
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
                        tint = if (focused) FiveHrPalette.Brand else FiveHrPalette.TextQuiet,
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty() && !placeholder.isNullOrEmpty()) {
                        Text(
                            text = placeholder,
                            style = resolvedStyle.copy(color = FiveHrPalette.TextQuiet),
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
                        cursorBrush = SolidColor(FiveHrPalette.Brand),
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
                color = if (isError) FiveHrPalette.Failed else FiveHrPalette.TextQuiet,
            )
        }
    }
}

@Composable
internal fun AuthPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
    containerColor: Color = FiveHrPalette.Brand,
    contentColor: Color = FiveHrPalette.Surface,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val interactionSource = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled && !busy,
        interactionSource = interactionSource,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = spacing.ButtonHeightPhone)
            .fivePressScale(interactionSource),
        shape = RoundedCornerShape(24.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = FiveHrPalette.OffFill,
            disabledContentColor = FiveHrPalette.OffText,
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
                style = textStyles.buttonLabel,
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
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val interactionSource = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = spacing.ButtonHeightForm)
            .fivePressScale(interactionSource),
        shape = RoundedCornerShape(24.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = FiveHrPalette.ProtoMutedSurface,
            contentColor = FiveHrPalette.Ink,
            disabledContainerColor = FiveHrPalette.OffFill,
            disabledContentColor = FiveHrPalette.OffText,
        ),
    ) {
        Text(
            text = text,
            style = textStyles.buttonLabel,
        )
    }
}
