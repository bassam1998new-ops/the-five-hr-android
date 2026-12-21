package space.thefive.hr.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.error
import space.thefive.hr.R
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import space.thefive.hr.ui.theme.FiveHrElevation
import space.thefive.hr.ui.theme.FiveHrSpacing
import space.thefive.hr.ui.theme.FiveHrTheme

enum class ButtonFeedbackStatus { Idle, Busy, Done, Failed }

@Composable
fun FivePrimaryButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, disabledReason: String? = null,
    status: ButtonFeedbackStatus = ButtonFeedbackStatus.Idle) {
    FiveHrButton(label, onClick, modifier, enabled, disabledReason, status)
}

@Composable
fun FiveSecondaryButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, disabledReason: String? = null,
    status: ButtonFeedbackStatus = ButtonFeedbackStatus.Idle, tinted: Boolean = false) {
    FiveHrButton(label, onClick, modifier, enabled, disabledReason, status, secondary = true, tinted = tinted)
}

@Composable
fun FiveHrButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, disabledReason: String? = null,
    status: ButtonFeedbackStatus = ButtonFeedbackStatus.Idle, secondary: Boolean = false, tinted: Boolean = false) {
    // A disabled button with no reason is a UI state, not a programming error: it draws without
    // the line underneath. Throwing here crashed the screen the moment a write set its pending
    // state, because the reason was only supplied for the "not allowed" case.
    val colors = FiveHrTheme.colors
    val motion = FiveHrTheme.motion
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) motion.buttonPressScale else 1f,
        tween(motion.quickMs), label = "press")
    val shake = remember { Animatable(0f) }
    LaunchedEffect(status, motion.isReducedMotion) {
        if (status == ButtonFeedbackStatus.Failed && !motion.isReducedMotion) {
            shake.animateTo(0f, keyframes {
                durationMillis = motion.buttonShakeMs
                0f at 0; -6f at 60; 6f at 120; -4f at 180; 4f at 240; 0f at 360
            })
        }
    }
    val busy = status == ButtonFeedbackStatus.Busy
    val feedback = when(status) {
        ButtonFeedbackStatus.Idle -> null
        ButtonFeedbackStatus.Busy -> fiveHrStringResource(R.string.foundation_button_busy)
        ButtonFeedbackStatus.Done -> fiveHrStringResource(R.string.foundation_button_done)
        ButtonFeedbackStatus.Failed -> fiveHrStringResource(R.string.foundation_button_failed)
    }
    val secondaryFill = if (tinted) colors.brandTint else colors.surface
    Column(modifier, verticalArrangement = Arrangement.spacedBy(FiveHrSpacing.Space1)) {
        Button(onClick = onClick, enabled = enabled && !busy, interactionSource = interaction,
            modifier = Modifier.fillMaxWidth().heightIn(min = FiveHrSpacing.ButtonHeightPhone)
                .graphicsLayer { scaleX = scale; scaleY = scale; translationX = shake.value.dp.toPx() }
                .semantics { if (feedback != null) stateDescription = feedback },
            shape = FiveHrTheme.shapes.control,
            border = if (secondary && !tinted) BorderStroke(1.dp, colors.lineStrong) else null,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (status == ButtonFeedbackStatus.Failed) colors.failed else if (secondary) secondaryFill else colors.brand,
                contentColor = if (secondary && status != ButtonFeedbackStatus.Failed) colors.brand else colors.surface,
                disabledContainerColor = if (busy && enabled) (if (secondary) secondaryFill else colors.brand) else colors.disabledFill,
                disabledContentColor = if (busy && enabled) (if (secondary) colors.brand else colors.surface) else colors.disabledText),
            contentPadding = PaddingValues(horizontal = FiveHrSpacing.ButtonPaddingHorizontal, vertical = 12.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Row(Modifier.alpha(if (busy) 0f else 1f), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (status == ButtonFeedbackStatus.Done) FiveGlyph("check", tint = LocalContentColor.current)
                    Text(label, style = FiveHrTheme.textStyles.buttonLabel)
                }
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp,
                    color = LocalContentColor.current)
            }
        }
        if (!enabled && disabledReason != null) Text(disabledReason, style = FiveHrTheme.textStyles.small,
            color = colors.disabledText)
    }
}

@Composable
fun FiveCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val colors = FiveHrTheme.colors
    val shape = FiveHrTheme.shapes.card
    Card(modifier = modifier.fillMaxWidth().shadow(FiveHrElevation.Card, shape,
        ambientColor = colors.shadowBase.copy(alpha = FiveHrElevation.CardShadowAlpha),
        spotColor = colors.shadowBase.copy(alpha = FiveHrElevation.CardShadowAlpha)),
        shape = shape, colors = CardDefaults.cardColors(containerColor = colors.surface),
        border = BorderStroke(1.dp, colors.line),
        elevation = CardDefaults.cardElevation(defaultElevation = FiveHrElevation.Flat)) {
        Column(Modifier.padding(FiveHrSpacing.CardPadding),
            verticalArrangement = Arrangement.spacedBy(FiveHrSpacing.Space3), content = content)
    }
}

@Composable
fun FiveField(label: String, value: String, onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier, hint: String? = null, error: String? = null,
    enabled: Boolean = true, keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingContent: (@Composable () -> Unit)? = null,
    placeholder: String? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    fieldHeight: androidx.compose.ui.unit.Dp = FiveHrSpacing.FieldHeight,
    textDirection: androidx.compose.ui.text.style.TextDirection = androidx.compose.ui.text.style.TextDirection.Unspecified) {
    val c = FiveHrTheme.colors
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = FiveHrTheme.textStyles.smallBold, color = c.text)
        OutlinedTextField(value = value, onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth().heightIn(min = fieldHeight)
                .semantics { contentDescription = label; if (error != null) error(error) },
            enabled = enabled, isError = error != null, singleLine = true,
            shape = FiveHrTheme.shapes.control, textStyle = FiveHrTheme.textStyles.body.copy(textDirection = textDirection),
            keyboardOptions = keyboardOptions, visualTransformation = visualTransformation,
            trailingIcon = trailingContent,
            leadingIcon = leadingContent,
            placeholder = placeholder?.let { { Text(it, style = FiveHrTheme.textStyles.body, color = c.textQuiet) } },
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = c.surface, unfocusedContainerColor = c.surface,
                errorContainerColor = c.surface, disabledContainerColor = c.disabledFill,
                unfocusedBorderColor = c.lineStrong, focusedBorderColor = c.brand,
                errorBorderColor = c.failed, disabledBorderColor = c.lineStrong))
        if (error != null) Row(horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            FiveGlyph("alert", Modifier.size(16.dp), c.failed)
            Text(error, style = FiveHrTheme.textStyles.small, color = c.failed)
        } else if (hint != null) Text(hint, style = FiveHrTheme.textStyles.small, color = c.textQuiet)
    }
}
