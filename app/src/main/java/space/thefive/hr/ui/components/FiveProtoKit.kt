package space.thefive.hr.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * Shared Prototype v13 UI Kit (`kit.css` + `pages.css` + `parts.js`).
 *
 * All new and refactored feature screens should assemble UI from these primitives
 * (plus `FiveHrBottomSheet`, `FiveHrSegmentedControl`, `FiveHrBlueRingEmptyState`,
 * and `FiveHrDinaMark`) instead of raw Material 3 `OutlinedTextField` / `AlertDialog` widgets.
 */

enum class FiveProtoButtonVariant {
    PrimaryBlack,
    BrandBlue,
    MutedGrey,
    Danger,
}

/** Prototype `.btn` full-pill button (`k`, `b`, `gy`, `dg`) with tactile `fivePressScale`. */
@Composable
fun FiveProtoPillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: FiveProtoButtonVariant = FiveProtoButtonVariant.PrimaryBlack,
    enabled: Boolean = true,
    leadingGlyph: String? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val (container, content) = when (variant) {
        FiveProtoButtonVariant.PrimaryBlack -> FiveHrPalette.ProtoBlack to FiveHrPalette.Surface
        FiveProtoButtonVariant.BrandBlue -> FiveHrPalette.Brand to FiveHrPalette.Surface
        FiveProtoButtonVariant.MutedGrey -> FiveHrPalette.ProtoMutedSurface to FiveHrPalette.Ink
        FiveProtoButtonVariant.Danger -> FiveHrPalette.Failed to FiveHrPalette.Surface
    }
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(24.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = FiveHrPalette.ProtoMutedSurface,
            disabledContentColor = FiveHrPalette.OffText,
        ),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
        modifier = modifier
            .heightIn(min = FiveHrTheme.spacing.MinTouchTarget)
            .fivePressScale(interactionSource),
    ) {
        if (!leadingGlyph.isNullOrBlank()) {
            FiveGlyph(
                name = leadingGlyph,
                modifier = Modifier
                    .padding(end = 8.dp)
                    .size(18.dp),
                tint = if (enabled) content else FiveHrPalette.OffText,
            )
        }
        Text(
            text = label,
            style = FiveHrTheme.textStyles.buttonLabelDense,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Prototype borderless grouped white card (`g(...)` in `parts.js`). */
@Composable
fun FiveProtoGroupedCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = FiveHrPalette.Surface,
        shadowElevation = FiveHrTheme.elevation.Card,
        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

/** Prototype grouped list row (`li(...)` in `parts.js`) with `>= 56.dp` height & hairline divider option. */
@Composable
fun FiveProtoListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    showDivider: Boolean = false,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val clickableMod = if (onClick != null) {
        Modifier
            .fivePressScale(interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
    } else {
        Modifier
    }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = FiveHrTheme.spacing.RowMinHeight)
                .then(clickableMod)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (leading != null) {
                leading()
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = FiveHrTheme.textStyles.itemTitle,
                    color = FiveHrPalette.Ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = FiveHrTheme.textStyles.small,
                        color = FiveHrPalette.TextQuiet,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (trailing != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    content = trailing,
                )
            }
        }
        if (showDivider) {
            HorizontalDivider(
                color = FiveHrPalette.LineRow,
                thickness = 1.dp,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }
}

/** Prototype soft muted input field (`.fld` / `.bx` in `kit.css`) with automatic LTR on phone/email/numeric inputs. */
@Composable
fun FiveProtoField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String = "",
    errorText: String? = null,
    helperText: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Default,
    onImeAction: (() -> Unit)? = null,
    singleLine: Boolean = true,
    enabled: Boolean = true,
    inputTestTag: String? = null,
) {
    val forceLtr = keyboardType == KeyboardType.Phone ||
        keyboardType == KeyboardType.Email ||
        keyboardType == KeyboardType.Number ||
        keyboardType == KeyboardType.Decimal ||
        keyboardType == KeyboardType.Uri
    val textStyle = FiveHrTheme.textStyles.body.copy(
        color = if (enabled) FiveHrPalette.Ink else FiveHrPalette.OffText,
        textDirection = if (forceLtr) TextDirection.Ltr else TextDirection.Unspecified,
    )
    val borderColor = if (!errorText.isNullOrBlank()) FiveHrPalette.Failed else FiveHrPalette.Line

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                style = FiveHrTheme.textStyles.smallBold,
                color = FiveHrPalette.Ink,
            )
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = FiveHrTheme.spacing.FieldHeight),
            shape = RoundedCornerShape(14.dp),
            color = FiveHrPalette.ProtoMutedSurface,
            border = BorderStroke(1.dp, borderColor),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    Text(
                        text = placeholder,
                        style = FiveHrTheme.textStyles.body,
                        color = FiveHrPalette.TextQuiet,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    enabled = enabled,
                    singleLine = singleLine,
                    textStyle = textStyle,
                    cursorBrush = SolidColor(FiveHrPalette.Brand),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = keyboardType,
                        imeAction = imeAction,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { onImeAction?.invoke() },
                        onSearch = { onImeAction?.invoke() },
                        onSend = { onImeAction?.invoke() },
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (inputTestTag != null) Modifier.testTag(inputTestTag) else Modifier),
                )
            }
        }
        if (!errorText.isNullOrBlank()) {
            Text(
                text = errorText,
                style = FiveHrTheme.textStyles.smallBold,
                color = FiveHrPalette.Failed,
            )
        } else if (!helperText.isNullOrBlank()) {
            Text(
                text = helperText,
                style = FiveHrTheme.textStyles.small,
                color = FiveHrPalette.TextQuiet,
            )
        }
    }
}

/** Prototype soft pill search bar (`psr` / `.srch` in `people.js` & `kit.css`). */
@Composable
fun FiveProtoSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    clearDescription: String,
    modifier: Modifier = Modifier,
    onSubmit: (() -> Unit)? = null,
    inputTestTag: String? = null,
    clearTestTag: String? = null,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = FiveHrTheme.spacing.MinTouchTarget),
        shape = RoundedCornerShape(999.dp),
        color = FiveHrPalette.ProtoMutedSurface,
        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = if (query.isNotEmpty()) 4.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FiveGlyph(
                name = "search",
                modifier = Modifier.size(18.dp),
                tint = FiveHrPalette.TextQuiet,
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = FiveHrTheme.textStyles.body,
                        color = FiveHrPalette.TextQuiet,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = FiveHrTheme.textStyles.body.copy(color = FiveHrPalette.Ink),
                    cursorBrush = SolidColor(FiveHrPalette.Brand),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmit?.invoke() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (inputTestTag != null) Modifier.testTag(inputTestTag) else Modifier),
                )
            }
            if (query.isNotEmpty()) {
                FiveHrIconButton(
                    glyph = "close",
                    description = clearDescription,
                    onClick = { onQueryChange("") },
                    enabled = true,
                    modifier = if (clearTestTag != null) Modifier.testTag(clearTestTag) else Modifier,
                )
            }
        }
    }
}

/** Prototype dark-blue `#0011A8` hero surface (`heroB` / `pyh` in `look.js`). */
@Composable
fun FiveProtoHeroCard(
    modifier: Modifier = Modifier,
    containerColor: Color = FiveHrPalette.Brand,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = containerColor,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(FiveHrTheme.spacing.CardPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}
