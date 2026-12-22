package space.thefive.hr.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import space.thefive.hr.R
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * Shared modal dialog for denied sections.
 * Displays the real grantor count, optional reason input, and pending state badge.
 * When [grantorCount] is 0 or negative, the Send button is hidden and unavailable copy is shown.
 */
@Composable
fun RequestAccessDialog(
    sectionTitle: String,
    grantorCount: Int,
    onDismiss: () -> Unit,
    onSubmit: (reason: String) -> Unit,
    isPending: Boolean = false,
    isSubmitting: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    var reason by remember { mutableStateOf("") }
    val canSubmit = grantorCount > 0 && !isPending && !isSubmitting

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .testTag("request_access_dialog"),
            shape = RoundedCornerShape(16.dp),
            color = FiveHrPalette.Surface,
            shadowElevation = FiveHrTheme.elevation.Floating,
            border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(spacing.CardPadding),
                verticalArrangement = Arrangement.spacedBy(spacing.Space3),
            ) {
                Text(
                    text = stringResource(R.string.request_access_title),
                    style = textStyles.sectionTitle,
                    color = FiveHrPalette.Ink,
                )
                Text(
                    text = stringResource(R.string.request_access_section_body, sectionTitle),
                    style = textStyles.body,
                    color = FiveHrPalette.TextQuiet,
                )

                when {
                    isPending -> {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(FiveHrPalette.AttentionTint)
                                .padding(horizontal = spacing.Space3, vertical = spacing.Space2)
                                .testTag("request_access_pending"),
                        ) {
                            Text(
                                text = stringResource(R.string.request_access_pending_badge),
                                style = textStyles.smallBold,
                                color = FiveHrPalette.AttentionInk,
                            )
                        }
                    }
                    grantorCount <= 0 -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(FiveHrPalette.OffFill)
                                .padding(spacing.Space3)
                                .testTag("request_access_unavailable"),
                        ) {
                            Text(
                                text = stringResource(R.string.request_access_no_grantors),
                                style = textStyles.small,
                                color = FiveHrPalette.OffText,
                            )
                        }
                    }
                    else -> {
                        Text(
                            text = stringResource(R.string.request_access_grantor_count, grantorCount),
                            style = textStyles.smallBold,
                            color = FiveHrPalette.BrandInk,
                        )
                        OutlinedTextField(
                            value = reason,
                            onValueChange = { reason = it },
                            label = {
                                Text(
                                    text = stringResource(R.string.request_access_reason_label),
                                    style = textStyles.small,
                                )
                            },
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.request_access_reason_placeholder),
                                    style = textStyles.body,
                                    color = FiveHrPalette.TextQuiet,
                                )
                            },
                            singleLine = false,
                            maxLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("request_access_reason"),
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = FiveHrPalette.Brand,
                                unfocusedBorderColor = FiveHrPalette.LineStrong,
                                focusedContainerColor = FiveHrPalette.Surface,
                                unfocusedContainerColor = FiveHrPalette.Surface,
                            ),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.ButtonGapInline, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = spacing.MinTouchTarget),
                    ) {
                        Text(
                            text = stringResource(R.string.request_access_close),
                            style = textStyles.buttonLabelDense,
                            color = FiveHrPalette.TextQuiet,
                        )
                    }
                    if (canSubmit) {
                        Button(
                            onClick = { onSubmit(reason.trim()) },
                            modifier = Modifier
                                .heightIn(min = spacing.MinTouchTarget)
                                .testTag("request_access_submit"),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FiveHrPalette.Brand,
                                contentColor = FiveHrPalette.Surface,
                            ),
                        ) {
                            Text(
                                text = stringResource(R.string.request_access_send),
                                style = textStyles.buttonLabelDense,
                            )
                        }
                    }
                }
            }
        }
    }
}
