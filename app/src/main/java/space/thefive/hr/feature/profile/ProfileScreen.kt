package space.thefive.hr.feature.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.thefive.hr.R
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * Profile read/edit screen following `design/screens/11-my-profile-edit.md`.
 * Light-only Settings V85 tokens, EN LTR + AR RTL, instant language swap, safe avatar upload hook.
 */
@Composable
fun ProfileScreen(
    state: ProfileUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPhoneChanged: (String) -> Unit,
    onEmergencyNameChanged: (String) -> Unit,
    onEmergencyPhoneChanged: (String) -> Unit,
    onSave: () -> Unit,
    onToggleLanguage: () -> Unit,
    onAvatarUploadClicked: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(FiveHrPalette.Page)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.PageEdgePhone, vertical = spacing.Space4),
            verticalArrangement = Arrangement.spacedBy(spacing.CardGapPhone),
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = spacing.MinTouchTarget),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(
                    onClick = onBack,
                    modifier = Modifier.heightIn(min = spacing.MinTouchTarget),
                ) {
                    Text(
                        text = stringResource(R.string.auth_back),
                        style = textStyles.buttonLabelDense,
                        color = FiveHrPalette.Brand,
                    )
                }
                Text(
                    text = stringResource(R.string.s2_profile_title),
                    style = textStyles.sectionTitle,
                    color = FiveHrPalette.Ink,
                    modifier = Modifier.testTag("profile_title"),
                )
                TextButton(
                    onClick = onToggleLanguage,
                    modifier = Modifier
                        .heightIn(min = spacing.MinTouchTarget)
                        .testTag("profile_language_toggle"),
                ) {
                    Text(
                        text = if (state.isArabic) "EN" else "AR",
                        style = textStyles.buttonLabelDense,
                        color = FiveHrPalette.Brand,
                    )
                }
            }

            if (state.isLoading) {
                ProfileSurfaceCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = spacing.Space4)
                            .testTag("profile_loading"),
                        horizontalArrangement = Arrangement.spacedBy(spacing.Space3, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = FiveHrPalette.Brand,
                        )
                        Text(
                            text = stringResource(R.string.home_loading),
                            style = textStyles.body,
                            color = FiveHrPalette.TextQuiet,
                        )
                    }
                }
                return@Column
            }

            if (state.errorMessage != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(FiveHrPalette.FailedTint)
                        .padding(spacing.Space3)
                        .testTag("profile_error"),
                ) {
                    Text(
                        text = state.errorMessage,
                        style = textStyles.smallBold,
                        color = FiveHrPalette.Failed,
                    )
                }
            }

            val profile = state.profile
            if (profile == null) {
                ProfileSurfaceCard {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.Space3)) {
                        Text(
                            text = stringResource(R.string.home_error_title),
                            style = textStyles.sectionTitle,
                            color = FiveHrPalette.Ink,
                        )
                        Button(
                            onClick = onRetry,
                            modifier = Modifier.heightIn(min = spacing.MinTouchTarget),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FiveHrPalette.Brand,
                                contentColor = FiveHrPalette.Surface,
                            ),
                        ) {
                            Text(
                                text = stringResource(R.string.gate_retry_button),
                                style = textStyles.buttonLabelDense,
                            )
                        }
                    }
                }
                return@Column
            }

            // Identity card with avatar upload hook
            ProfileSurfaceCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.Space4),
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(FiveHrPalette.BrandTint),
                        contentAlignment = Alignment.Center,
                    ) {
                        val initials = profile.displayName
                            .split(" ")
                            .filter { it.isNotBlank() }
                            .take(2)
                            .joinToString("") { it.first().uppercase() }
                            .ifBlank { "?" }
                        Text(
                            text = initials,
                            style = textStyles.sectionTitle,
                            color = FiveHrPalette.Brand,
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(spacing.Space1),
                    ) {
                        Text(
                            text = profile.displayName.ifBlank { profile.email },
                            style = textStyles.sectionTitle,
                            color = FiveHrPalette.Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("profile_name"),
                        )
                        val roleSubtitle = listOfNotNull(profile.jobTitle, profile.department)
                            .filter { it.isNotBlank() }
                            .joinToString(" · ")
                            .ifBlank { profile.role }
                        if (roleSubtitle.isNotBlank()) {
                            Text(
                                text = roleSubtitle,
                                style = textStyles.small,
                                color = FiveHrPalette.TextQuiet,
                            )
                        }
                        OutlinedButton(
                            onClick = onAvatarUploadClicked,
                            modifier = Modifier
                                .heightIn(min = spacing.MinTouchTarget)
                                .testTag("profile_avatar_button"),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, FiveHrPalette.LineStrong),
                        ) {
                            Text(
                                text = stringResource(R.string.profile_change_photo),
                                style = textStyles.smallBold,
                                color = FiveHrPalette.Brand,
                            )
                        }
                    }
                }
                if (state.avatarUploadHintVisible) {
                    Text(
                        text = stringResource(R.string.profile_avatar_upload_hint),
                        style = textStyles.small,
                        color = FiveHrPalette.TextQuiet,
                        modifier = Modifier.padding(top = spacing.Space2),
                    )
                }
            }

            // Read-only company-managed fields
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = FiveHrPalette.Surface,
                shadowElevation = FiveHrTheme.elevation.Card,
                border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    ReadOnlyProfileRow(
                        label = stringResource(R.string.auth_email_label),
                        value = profile.email,
                    )
                    HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                    ReadOnlyProfileRow(
                        label = stringResource(R.string.profile_role_label),
                        value = profile.role.ifBlank { "—" },
                    )
                    HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                    ReadOnlyProfileRow(
                        label = stringResource(R.string.profile_department_label),
                        value = profile.department?.ifBlank { "—" } ?: "—",
                    )
                }
            }

            // Editable personal details
            ProfileSurfaceCard {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.Space3)) {
                    Text(
                        text = stringResource(R.string.profile_editable_heading),
                        style = textStyles.sectionTitle,
                        color = FiveHrPalette.Ink,
                    )
                    ProfileTextField(
                        label = stringResource(R.string.profile_phone_label),
                        value = state.phoneInput,
                        onValueChange = onPhoneChanged,
                        keyboardType = KeyboardType.Phone,
                        testTag = "profile_phone_input",
                    )
                    ProfileTextField(
                        label = stringResource(R.string.profile_emergency_name_label),
                        value = state.emergencyNameInput,
                        onValueChange = onEmergencyNameChanged,
                        keyboardType = KeyboardType.Text,
                        testTag = "profile_emergency_name_input",
                    )
                    ProfileTextField(
                        label = stringResource(R.string.profile_emergency_phone_label),
                        value = state.emergencyPhoneInput,
                        onValueChange = onEmergencyPhoneChanged,
                        keyboardType = KeyboardType.Phone,
                        testTag = "profile_emergency_phone_input",
                    )
                }
            }

            // Save button
            Button(
                onClick = onSave,
                enabled = !state.isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = spacing.ButtonHeightPhone)
                    .testTag("profile_save_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FiveHrPalette.Brand,
                    contentColor = FiveHrPalette.Surface,
                ),
            ) {
                Text(
                    text = if (state.isSaving) {
                        stringResource(R.string.home_loading)
                    } else {
                        stringResource(R.string.profile_save_cta)
                    },
                    style = textStyles.buttonLabel,
                )
            }
        }
    }
}

@Composable
private fun ReadOnlyProfileRow(
    label: String,
    value: String,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = spacing.RowMinHeight)
            .padding(horizontal = spacing.RowPaddingHorizontal, vertical = spacing.RowPaddingVertical),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = label,
            style = textStyles.small,
            color = FiveHrPalette.TextQuiet,
        )
        Text(
            text = value,
            style = textStyles.itemTitle,
            color = FiveHrPalette.Ink,
        )
        Text(
            text = stringResource(R.string.profile_managed_by_hr),
            style = textStyles.small,
            color = FiveHrPalette.OffText,
        )
    }
}

@Composable
private fun ProfileTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    keyboardType: KeyboardType,
    testTag: String,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = {
            Text(
                text = label,
                style = FiveHrTheme.textStyles.small,
            )
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        shape = RoundedCornerShape(10.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = FiveHrPalette.Brand,
            unfocusedBorderColor = FiveHrPalette.LineStrong,
            focusedContainerColor = FiveHrPalette.Surface,
            unfocusedContainerColor = FiveHrPalette.Surface,
        ),
    )
}

@Composable
private fun ProfileSurfaceCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = FiveHrPalette.Surface,
        shadowElevation = FiveHrTheme.elevation.Card,
        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
    ) {
        Column(modifier = Modifier.padding(FiveHrTheme.spacing.CardPadding)) {
            content()
        }
    }
}
