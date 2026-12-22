package space.thefive.hr.feature.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.thefive.hr.R
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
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
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = spacing.MinTouchTarget),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(R.string.app_name),
            style = textStyles.itemTitle,
            color = FiveHrPalette.Brand,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        OutlinedButton(
            onClick = onToggleLanguage,
            modifier = Modifier
                .heightIn(min = spacing.MinTouchTarget)
                .testTag("auth_language_toggle"),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, FiveHrPalette.LineStrong),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = FiveHrPalette.Surface,
                contentColor = FiveHrPalette.Ink,
            ),
        ) {
            Text(
                text = stringResource(R.string.shell_language_toggle),
                style = textStyles.buttonLabelDense,
            )
        }
    }
}

@Composable
internal fun AuthCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = FiveHrPalette.Surface,
        shadowElevation = FiveHrTheme.elevation.Card,
        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.CardPadding),
            verticalArrangement = Arrangement.spacedBy(spacing.Space4),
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
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
    ) {
        Text(
            text = text,
            style = textStyles.smallBold,
            color = ink,
            modifier = Modifier.padding(horizontal = spacing.Space3, vertical = spacing.Space3),
        )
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
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    trailingIcon: @Composable (() -> Unit)? = null,
    textStyleOverride: TextStyle? = null,
    fieldTestTag: String = "",
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val baseStyle = textStyleOverride ?: textStyles.body
    val resolvedStyle = if (forceLtrText) {
        baseStyle.copy(textDirection = TextDirection.Ltr)
    } else {
        baseStyle
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.Space1),
    ) {
        Text(
            text = label,
            style = textStyles.smallBold,
            color = FiveHrPalette.Ink,
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = spacing.FieldHeight)
                .then(if (fieldTestTag.isNotEmpty()) Modifier.testTag(fieldTestTag) else Modifier),
            enabled = enabled,
            singleLine = singleLine,
            isError = isError,
            textStyle = resolvedStyle,
            placeholder = placeholder?.let {
                {
                    Text(
                        text = it,
                        style = resolvedStyle,
                        color = FiveHrPalette.TextQuiet,
                    )
                }
            },
            trailingIcon = trailingIcon,
            visualTransformation = visualTransformation,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = FiveHrPalette.Surface,
                unfocusedContainerColor = FiveHrPalette.Surface,
                disabledContainerColor = FiveHrPalette.OffFill,
                focusedBorderColor = FiveHrPalette.Brand,
                unfocusedBorderColor = FiveHrPalette.LineStrong,
                errorBorderColor = FiveHrPalette.Failed,
                focusedTextColor = FiveHrPalette.Ink,
                unfocusedTextColor = FiveHrPalette.Ink,
                disabledTextColor = FiveHrPalette.OffText,
            ),
        )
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
    Button(
        onClick = onClick,
        enabled = enabled && !busy,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = spacing.ButtonHeightPhone),
        shape = RoundedCornerShape(12.dp),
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
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = spacing.ButtonHeightForm)
            .background(Color.Transparent),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, FiveHrPalette.LineStrong),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = FiveHrPalette.Surface,
            contentColor = FiveHrPalette.Ink,
        ),
    ) {
        Text(
            text = text,
            style = textStyles.buttonLabel,
        )
    }
}
