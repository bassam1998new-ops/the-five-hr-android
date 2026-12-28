package space.thefive.hr.feature.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.thefive.hr.R
import space.thefive.hr.ui.components.FiveGlyph
import space.thefive.hr.ui.components.FiveHrIconBackButton
import space.thefive.hr.ui.components.FiveTextRules
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * Profile & My Details screen following Prototype v8/v13 (`profile.js` / `#2895`).
 * Blue company ID card header, quick security tiles (Signed in + App lock), full self-editable
 * personal fields (`PATCH /v1/profile`), read-only HR work record, and "Ask HR to change"
 * (`POST /v1/requests/details`).
 */
@OptIn(ExperimentalMaterial3Api::class)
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
    onPreferredNameChanged: (String) -> Unit = {},
    onHomeAddressChanged: (String) -> Unit = {},
    onEmergencyRelationshipChanged: (String) -> Unit = {},
    onOpenSessions: (() -> Unit)? = null,
    isAppLockEnabled: Boolean = false,
    onOpenAppLockSetup: (() -> Unit)? = null,
    onDisableAppLock: (() -> Unit)? = null,
    onSubmitDetailsRequest: ((field: String, value: String, reason: String?) -> Unit)? = null,
    onCancelDetailsRequest: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    var showAskHrSheet by remember { mutableStateOf(false) }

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
                FiveHrIconBackButton(
                    onClick = onBack,
                    description = stringResource(R.string.auth_back),
                )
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

            // Blue Company ID header card (prototype `mydet` / `idc`)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_id_card"),
                shape = RoundedCornerShape(24.dp),
                color = FiveHrPalette.Brand,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(spacing.CardPadding),
                    verticalArrangement = Arrangement.spacedBy(spacing.Space3),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = textStyles.smallBold,
                            color = FiveHrPalette.Surface.copy(alpha = 0.85f),
                        )
                        if (!profile.employeeCode.isNullOrBlank()) {
                            Text(
                                text = profile.employeeCode,
                                style = textStyles.monoSmall,
                                color = FiveHrPalette.Surface.copy(alpha = 0.85f),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.Space4),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(FiveHrPalette.Surface.copy(alpha = 0.2f)),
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
                                color = FiveHrPalette.Surface,
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(spacing.Space1),
                        ) {
                            Text(
                                text = profile.displayName.ifBlank { profile.email },
                                style = textStyles.sectionTitle,
                                color = FiveHrPalette.Surface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("profile_name"),
                            )
                            val roleSubtitle = FiveTextRules.formatJobAndTeam(profile.jobTitle, profile.department)
                                .ifBlank { profile.role }
                            if (roleSubtitle.isNotBlank()) {
                                Text(
                                    text = roleSubtitle,
                                    style = textStyles.small,
                                    color = FiveHrPalette.Surface.copy(alpha = 0.85f),
                                )
                            }
                            OutlinedButton(
                                onClick = onAvatarUploadClicked,
                                modifier = Modifier
                                    .heightIn(min = spacing.MinTouchTarget)
                                    .testTag("profile_avatar_button"),
                                shape = RoundedCornerShape(20.dp),
                                border = BorderStroke(1.dp, FiveHrPalette.Surface.copy(alpha = 0.45f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = FiveHrPalette.Surface,
                                ),
                            ) {
                                Text(
                                    text = stringResource(R.string.profile_change_photo),
                                    style = textStyles.smallBold,
                                    color = FiveHrPalette.Surface,
                                )
                            }
                        }
                    }
                    if (state.avatarUploadHintVisible) {
                        Text(
                            text = stringResource(R.string.profile_avatar_upload_hint),
                            style = textStyles.small,
                            color = FiveHrPalette.Surface.copy(alpha = 0.85f),
                        )
                    }
                }
            }

            // Quick Security & Device tiles (`Signed in` + `App lock`)
            if (onOpenSessions != null || onOpenAppLockSetup != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.Space3),
                ) {
                    if (onOpenSessions != null) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(onClick = onOpenSessions)
                                .testTag("profile_devices_tile"),
                            shape = RoundedCornerShape(16.dp),
                            color = FiveHrPalette.Surface,
                            border = BorderStroke(1.dp, FiveHrPalette.Line),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                FiveGlyph("office", Modifier.size(20.dp), FiveHrPalette.Brand)
                                Text(
                                    text = stringResource(R.string.v13_profile_devices_tile),
                                    style = textStyles.smallBold,
                                    color = FiveHrPalette.Ink,
                                )
                            }
                        }
                    }
                    if (onOpenAppLockSetup != null) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    if (isAppLockEnabled && onDisableAppLock != null) {
                                        onDisableAppLock()
                                    } else {
                                        onOpenAppLockSetup()
                                    }
                                }
                                .testTag("profile_lock_tile"),
                            shape = RoundedCornerShape(16.dp),
                            color = FiveHrPalette.Surface,
                            border = BorderStroke(1.dp, FiveHrPalette.Line),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                FiveGlyph("lock", Modifier.size(20.dp), FiveHrPalette.Brand)
                                Text(
                                    text = stringResource(R.string.v13_lock_tile_title),
                                    style = textStyles.smallBold,
                                    color = FiveHrPalette.Ink,
                                )
                                Text(
                                    text = stringResource(
                                        if (isAppLockEnabled) R.string.v13_lock_tile_on else R.string.v13_lock_tile_off,
                                    ),
                                    style = textStyles.small,
                                    color = if (isAppLockEnabled) FiveHrPalette.Done else FiveHrPalette.TextQuiet,
                                )
                            }
                        }
                    }
                }
            }

            // Editable personal details (`PATCH /v1/profile`)
            ProfileSurfaceCard {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.Space3)) {
                    Text(
                        text = stringResource(R.string.profile_editable_heading),
                        style = textStyles.sectionTitle,
                        color = FiveHrPalette.Ink,
                    )
                    ProfileTextField(
                        label = stringResource(R.string.v13_profile_preferred_name),
                        value = state.preferredNameInput,
                        onValueChange = onPreferredNameChanged,
                        keyboardType = KeyboardType.Text,
                        testTag = "profile_preferred_name_input",
                    )
                    ProfileTextField(
                        label = stringResource(R.string.profile_phone_label),
                        value = state.phoneInput,
                        onValueChange = onPhoneChanged,
                        keyboardType = KeyboardType.Phone,
                        testTag = "profile_phone_input",
                    )
                    ProfileTextField(
                        label = stringResource(R.string.v13_profile_home_address),
                        value = state.homeAddressInput,
                        onValueChange = onHomeAddressChanged,
                        keyboardType = KeyboardType.Text,
                        testTag = "profile_address_input",
                    )
                    ProfileTextField(
                        label = stringResource(R.string.profile_emergency_name_label),
                        value = state.emergencyNameInput,
                        onValueChange = onEmergencyNameChanged,
                        keyboardType = KeyboardType.Text,
                        testTag = "profile_emergency_name_input",
                    )
                    ProfileTextField(
                        label = stringResource(R.string.v13_profile_emergency_rel),
                        value = state.emergencyRelationshipInput,
                        onValueChange = onEmergencyRelationshipChanged,
                        keyboardType = KeyboardType.Text,
                        testTag = "profile_emergency_rel_input",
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
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FiveHrPalette.ProtoBlack,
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

            // Read-only HR-managed work details + "Ask HR to change" (`POST /v1/requests/details`)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.v13_profile_my_work),
                    style = textStyles.sectionTitle,
                    color = FiveHrPalette.Ink,
                )
                Text(
                    text = stringResource(R.string.v13_profile_hr_changes),
                    style = textStyles.small,
                    color = FiveHrPalette.TextQuiet,
                )
            }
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
                    if (!profile.managerName.isNullOrBlank()) {
                        HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                        ReadOnlyProfileRow(
                            label = stringResource(R.string.v13_profile_manager),
                            value = profile.managerName,
                        )
                    }
                    if (!profile.startDate.isNullOrBlank()) {
                        HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                        ReadOnlyProfileRow(
                            label = stringResource(R.string.v13_profile_start_date),
                            value = profile.startDate,
                        )
                    }
                    if (!profile.maskedAccount.isNullOrBlank()) {
                        HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                        ReadOnlyProfileRow(
                            label = stringResource(R.string.v13_profile_bank_account),
                            value = listOfNotNull(profile.paymentMethod, profile.maskedAccount)
                                .joinToString(" · "),
                        )
                    }
                }
            }

            if (onSubmitDetailsRequest != null) {
                OutlinedButton(
                    onClick = { showAskHrSheet = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = spacing.ButtonHeightForm)
                        .testTag("profile_ask_hr_button"),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, FiveHrPalette.LineStrong),
                ) {
                    Text(
                        text = stringResource(R.string.v13_profile_ask_hr_cta),
                        style = textStyles.buttonLabelDense,
                        color = FiveHrPalette.Ink,
                    )
                }
            }

            if (state.detailsRequests.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.v13_profile_requests_heading),
                    style = textStyles.sectionTitle,
                    color = FiveHrPalette.Ink,
                )
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_details_requests_list"),
                    shape = RoundedCornerShape(16.dp),
                    color = FiveHrPalette.Surface,
                    border = BorderStroke(1.dp, FiveHrPalette.Line),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        state.detailsRequests.forEachIndexed { index, req ->
                            if (index > 0) {
                                HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = req.field.replace('_', ' ').replaceFirstChar { it.uppercase() },
                                        style = textStyles.itemTitle,
                                        color = FiveHrPalette.Ink,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = "${req.value} · ${req.status}",
                                        style = textStyles.small,
                                        color = FiveHrPalette.TextQuiet,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (req.canCancel && onCancelDetailsRequest != null) {
                                    TextButton(onClick = { onCancelDetailsRequest(req.id) }) {
                                        Text(
                                            text = stringResource(R.string.ppl_cancel),
                                            style = textStyles.smallBold,
                                            color = FiveHrPalette.Failed,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAskHrSheet && onSubmitDetailsRequest != null) {
        AskHrDetailsChangeSheet(
            isSubmitting = state.isSubmittingDetailsRequest,
            onDismiss = { showAskHrSheet = false },
            onSubmit = { field, value, reason ->
                onSubmitDetailsRequest(field, value, reason)
                showAskHrSheet = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AskHrDetailsChangeSheet(
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (field: String, value: String, reason: String?) -> Unit,
) {
    val fields = listOf(
        "job_title" to stringResource(R.string.v13_profile_field_job_title),
        "legal_name" to stringResource(R.string.v13_profile_field_legal_name),
        "national_id" to stringResource(R.string.v13_profile_field_national_id),
        "bank_account" to stringResource(R.string.v13_profile_field_bank_account),
        "other" to stringResource(R.string.v13_profile_field_other),
    )
    var selectedField by remember { mutableStateOf("job_title") }
    var newValue by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = FiveHrPalette.Surface,
        modifier = Modifier.testTag("profile_ask_hr_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.v13_profile_ask_hr_title),
                style = FiveHrTheme.textStyles.sectionTitle,
                color = FiveHrPalette.Ink,
            )
            Text(
                text = stringResource(R.string.v13_profile_ask_hr_field),
                style = FiveHrTheme.textStyles.smallBold,
                color = FiveHrPalette.TextQuiet,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                fields.forEach { (key, label) ->
                    val on = selectedField == key
                    Surface(
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { selectedField = key }
                            .testTag("ask_hr_field_$key"),
                        shape = RoundedCornerShape(20.dp),
                        color = if (on) FiveHrPalette.Brand else FiveHrPalette.ProtoMutedSurface,
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                style = FiveHrTheme.textStyles.smallBold,
                                color = if (on) FiveHrPalette.Surface else FiveHrPalette.Ink,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            ProfileTextField(
                label = stringResource(R.string.v13_profile_ask_hr_new_value),
                value = newValue,
                onValueChange = { newValue = it },
                keyboardType = KeyboardType.Text,
                testTag = "ask_hr_new_value",
            )
            ProfileTextField(
                label = stringResource(R.string.v13_profile_ask_hr_reason),
                value = reason,
                onValueChange = { reason = it },
                keyboardType = KeyboardType.Text,
                testTag = "ask_hr_reason",
            )
            Button(
                onClick = { onSubmit(selectedField, newValue, reason.ifBlank { null }) },
                enabled = !isSubmitting && newValue.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = FiveHrTheme.spacing.ButtonHeightForm)
                    .testTag("ask_hr_submit"),
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FiveHrPalette.ProtoBlack,
                    contentColor = FiveHrPalette.Surface,
                ),
            ) {
                Text(
                    text = stringResource(R.string.v13_profile_ask_hr_send),
                    style = FiveHrTheme.textStyles.buttonLabelDense,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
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
        textStyle = if (keyboardType == KeyboardType.Phone) {
            FiveHrTheme.textStyles.body.copy(textDirection = TextDirection.Ltr)
        } else {
            FiveHrTheme.textStyles.body
        },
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
