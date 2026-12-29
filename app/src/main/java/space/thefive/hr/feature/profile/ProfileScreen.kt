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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.thefive.hr.R
import space.thefive.hr.core.network.OwnCheckinRecordData
import space.thefive.hr.ui.components.FiveGlyph
import space.thefive.hr.ui.components.FiveHrBottomSheet
import space.thefive.hr.ui.components.FiveHrIconBackButton
import space.thefive.hr.ui.components.FiveProtoButtonVariant
import space.thefive.hr.ui.components.FiveProtoField
import space.thefive.hr.ui.components.FiveProtoGroupedCard
import space.thefive.hr.ui.components.FiveProtoHeroCard
import space.thefive.hr.ui.components.FiveProtoListRow
import space.thefive.hr.ui.components.FiveProtoPillButton
import space.thefive.hr.ui.components.FiveTextRules
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * Profile & My Details screen built 100% on `FiveProtoKit` (`profile.js` / `#2895`):
 * - `FiveProtoHeroCard` blue Company ID card (no fake/unsupported photo upload button)
 * - Security & Privacy tiles (`Signed in`, `App lock`, and deployed `GET /v1/profile/checkin-record`)
 * - Soft muted `FiveProtoField` personal details form (`PATCH /v1/profile` strict 3-branch union)
 * - `FiveProtoGroupedCard` + `FiveProtoListRow` read-only HR work record
 * - `FiveHrBottomSheet` for `Ask HR to change` (`POST /v1/requests/details`) and Check-in record viewer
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
    onPreferredNameChanged: (String) -> Unit = {},
    onHomeAddressChanged: (String) -> Unit = {},
    onEmergencyRelationshipChanged: (String) -> Unit = {},
    onOpenSessions: (() -> Unit)? = null,
    isAppLockEnabled: Boolean = false,
    onOpenAppLockSetup: (() -> Unit)? = null,
    onDisableAppLock: (() -> Unit)? = null,
    onSubmitDetailsRequest: ((field: String, value: String, reason: String?) -> Unit)? = null,
    onCancelDetailsRequest: ((String) -> Unit)? = null,
    onOpenCheckinRecord: (() -> Unit)? = null,
    onDismissCheckinRecord: (() -> Unit)? = null,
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
                FiveProtoGroupedCard {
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
                        .clip(RoundedCornerShape(14.dp))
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
                FiveProtoGroupedCard {
                    Column(
                        modifier = Modifier.padding(spacing.CardPadding),
                        verticalArrangement = Arrangement.spacedBy(spacing.Space3),
                    ) {
                        Text(
                            text = stringResource(R.string.home_error_title),
                            style = textStyles.sectionTitle,
                            color = FiveHrPalette.Ink,
                        )
                        FiveProtoPillButton(
                            label = stringResource(R.string.gate_retry_button),
                            onClick = onRetry,
                            variant = FiveProtoButtonVariant.BrandBlue,
                        )
                    }
                }
                return@Column
            }

            // Blue Company ID header card (`FiveProtoHeroCard` — canonical deployed fields only)
            FiveProtoHeroCard(
                modifier = Modifier.testTag("profile_id_card"),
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
                            .size(64.dp)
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
                        verticalArrangement = Arrangement.spacedBy(4.dp),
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
                                .clip(RoundedCornerShape(18.dp))
                                .clickable(onClick = onOpenSessions)
                                .testTag("profile_devices_tile"),
                            shape = RoundedCornerShape(18.dp),
                            color = FiveHrPalette.Surface,
                            border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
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
                                .clip(RoundedCornerShape(18.dp))
                                .clickable {
                                    if (isAppLockEnabled && onDisableAppLock != null) {
                                        onDisableAppLock()
                                    } else {
                                        onOpenAppLockSetup()
                                    }
                                }
                                .testTag("profile_lock_tile"),
                            shape = RoundedCornerShape(18.dp),
                            color = FiveHrPalette.Surface,
                            border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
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

            // Deployed `GET /v1/profile/checkin-record` viewer row
            if (onOpenCheckinRecord != null) {
                FiveProtoGroupedCard {
                    FiveProtoListRow(
                        title = stringResource(R.string.v13_profile_checkin_record_title),
                        subtitle = stringResource(R.string.v13_profile_checkin_record_sub),
                        onClick = onOpenCheckinRecord,
                        leading = {
                            FiveGlyph("clock", Modifier.size(20.dp), FiveHrPalette.Brand)
                        },
                        trailing = {
                            FiveGlyph("chevron", Modifier.size(18.dp), FiveHrPalette.TextQuiet)
                        },
                        modifier = Modifier.testTag("profile_checkin_record_button"),
                    )
                }
            }

            // Editable personal details (`PATCH /v1/profile` strict 3-branch union)
            FiveProtoGroupedCard {
                Column(
                    modifier = Modifier.padding(spacing.CardPadding),
                    verticalArrangement = Arrangement.spacedBy(spacing.Space3),
                ) {
                    Text(
                        text = stringResource(R.string.profile_editable_heading),
                        style = textStyles.sectionTitle,
                        color = FiveHrPalette.Ink,
                    )
                    FiveProtoField(
                        label = stringResource(R.string.v13_profile_preferred_name),
                        value = state.preferredNameInput,
                        onValueChange = onPreferredNameChanged,
                        keyboardType = KeyboardType.Text,
                        inputTestTag = "profile_preferred_name_input",
                    )
                    FiveProtoField(
                        label = stringResource(R.string.profile_phone_label),
                        value = state.phoneInput,
                        onValueChange = onPhoneChanged,
                        keyboardType = KeyboardType.Phone,
                        inputTestTag = "profile_phone_input",
                    )
                    FiveProtoField(
                        label = stringResource(R.string.v13_profile_home_address),
                        value = state.homeAddressInput,
                        onValueChange = onHomeAddressChanged,
                        keyboardType = KeyboardType.Text,
                        inputTestTag = "profile_address_input",
                    )
                    FiveProtoField(
                        label = stringResource(R.string.profile_emergency_name_label),
                        value = state.emergencyNameInput,
                        onValueChange = onEmergencyNameChanged,
                        keyboardType = KeyboardType.Text,
                        inputTestTag = "profile_emergency_name_input",
                    )
                    FiveProtoField(
                        label = stringResource(R.string.v13_profile_emergency_rel),
                        value = state.emergencyRelationshipInput,
                        onValueChange = onEmergencyRelationshipChanged,
                        keyboardType = KeyboardType.Text,
                        inputTestTag = "profile_emergency_rel_input",
                    )
                    FiveProtoField(
                        label = stringResource(R.string.profile_emergency_phone_label),
                        value = state.emergencyPhoneInput,
                        onValueChange = onEmergencyPhoneChanged,
                        keyboardType = KeyboardType.Phone,
                        inputTestTag = "profile_emergency_phone_input",
                    )
                }
            }

            // Primary Save button (`FiveProtoPillButton`)
            FiveProtoPillButton(
                label = if (state.isSaving) {
                    stringResource(R.string.home_loading)
                } else {
                    stringResource(R.string.profile_save_cta)
                },
                onClick = onSave,
                enabled = !state.isSaving,
                variant = FiveProtoButtonVariant.PrimaryBlack,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_save_button"),
            )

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
            val workRows = buildList {
                add(stringResource(R.string.auth_email_label) to profile.email)
                add(stringResource(R.string.profile_role_label) to profile.role.ifBlank { "—" })
                add(stringResource(R.string.profile_department_label) to (profile.department?.ifBlank { "—" } ?: "—"))
                if (!profile.managerName.isNullOrBlank()) {
                    add(stringResource(R.string.v13_profile_manager) to profile.managerName)
                }
                if (!profile.startDate.isNullOrBlank()) {
                    add(stringResource(R.string.v13_profile_start_date) to profile.startDate)
                }
                if (!profile.maskedAccount.isNullOrBlank()) {
                    add(
                        stringResource(R.string.v13_profile_bank_account) to
                            listOfNotNull(profile.paymentMethod, profile.maskedAccount).joinToString(" · "),
                    )
                }
            }
            FiveProtoGroupedCard {
                workRows.forEachIndexed { idx, (label, value) ->
                    FiveProtoListRow(
                        title = value,
                        subtitle = label,
                        showDivider = idx < workRows.lastIndex,
                    )
                }
            }

            if (onSubmitDetailsRequest != null) {
                FiveProtoPillButton(
                    label = stringResource(R.string.v13_profile_ask_hr_cta),
                    onClick = { showAskHrSheet = true },
                    variant = FiveProtoButtonVariant.MutedGrey,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_ask_hr_button"),
                )
            }

            if (state.detailsRequests.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.v13_profile_requests_heading),
                    style = textStyles.sectionTitle,
                    color = FiveHrPalette.Ink,
                )
                FiveProtoGroupedCard(
                    modifier = Modifier.testTag("profile_details_requests_list"),
                ) {
                    state.detailsRequests.forEachIndexed { index, req ->
                        FiveProtoListRow(
                            title = req.field.replace('_', ' ').replaceFirstChar { it.uppercase() },
                            subtitle = "${req.value} · ${req.status}",
                            showDivider = index < state.detailsRequests.lastIndex,
                            trailing = if (req.canCancel && onCancelDetailsRequest != null) {
                                {
                                    TextButton(onClick = { onCancelDetailsRequest(req.id) }) {
                                        Text(
                                            text = stringResource(R.string.ppl_cancel),
                                            style = textStyles.smallBold,
                                            color = FiveHrPalette.Failed,
                                        )
                                    }
                                }
                            } else {
                                null
                            },
                        )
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

    if (state.showCheckinRecordSheet && onDismissCheckinRecord != null) {
        OwnCheckinRecordSheet(
            isLoading = state.isLoadingCheckinRecord,
            record = state.checkinRecord,
            errorMessage = state.checkinRecordError,
            onDismiss = onDismissCheckinRecord,
        )
    }
}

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

    FiveHrBottomSheet(
        title = stringResource(R.string.v13_profile_ask_hr_title),
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("profile_ask_hr_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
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
            FiveProtoField(
                label = stringResource(R.string.v13_profile_ask_hr_new_value),
                value = newValue,
                onValueChange = { newValue = it },
                keyboardType = KeyboardType.Text,
                inputTestTag = "ask_hr_new_value",
            )
            FiveProtoField(
                label = stringResource(R.string.v13_profile_ask_hr_reason),
                value = reason,
                onValueChange = { reason = it },
                keyboardType = KeyboardType.Text,
                inputTestTag = "ask_hr_reason",
            )
            FiveProtoPillButton(
                label = stringResource(R.string.v13_profile_ask_hr_send),
                onClick = { onSubmit(selectedField, newValue, reason.ifBlank { null }) },
                enabled = !isSubmitting && newValue.isNotBlank(),
                variant = FiveProtoButtonVariant.PrimaryBlack,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ask_hr_submit"),
            )
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun OwnCheckinRecordSheet(
    isLoading: Boolean,
    record: OwnCheckinRecordData?,
    errorMessage: String?,
    onDismiss: () -> Unit,
) {
    FiveHrBottomSheet(
        title = stringResource(R.string.v13_profile_checkin_record_title),
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("profile_checkin_record_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when {
                isLoading -> Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = FiveHrPalette.Brand)
                    Text(
                        text = stringResource(R.string.home_loading),
                        style = FiveHrTheme.textStyles.body,
                        color = FiveHrPalette.TextQuiet,
                    )
                }
                !errorMessage.isNullOrBlank() -> Text(
                    text = errorMessage,
                    style = FiveHrTheme.textStyles.smallBold,
                    color = FiveHrPalette.Failed,
                )
                record == null || (record.attempts.isEmpty() && record.consents.isEmpty()) -> Text(
                    text = stringResource(R.string.v13_profile_checkin_record_empty),
                    style = FiveHrTheme.textStyles.body,
                    color = FiveHrPalette.TextQuiet,
                )
                else -> {
                    if (record.truncated) {
                        Text(
                            text = stringResource(R.string.v13_profile_checkin_truncated),
                            style = FiveHrTheme.textStyles.small,
                            color = FiveHrPalette.TextQuiet,
                        )
                    }
                    if (record.attempts.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.v13_profile_checkin_attempts_heading, record.attempts.size),
                            style = FiveHrTheme.textStyles.smallBold,
                            color = FiveHrPalette.Ink,
                        )
                        FiveProtoGroupedCard {
                            record.attempts.take(25).forEachIndexed { idx, attempt ->
                                FiveProtoListRow(
                                    title = "${attempt.localDate} · ${attempt.kind.replace('_', ' ')}",
                                    subtitle = listOfNotNull(attempt.status, attempt.reason).joinToString(" · "),
                                    showDivider = idx < minOf(record.attempts.size, 25) - 1,
                                )
                            }
                        }
                    }
                    if (record.consents.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.v13_profile_checkin_consents_heading, record.consents.size),
                            style = FiveHrTheme.textStyles.smallBold,
                            color = FiveHrPalette.Ink,
                        )
                        FiveProtoGroupedCard {
                            record.consents.take(20).forEachIndexed { idx, consent ->
                                FiveProtoListRow(
                                    title = "v${consent.noticeVersion} (${consent.localeShown})",
                                    subtitle = consent.withdrawnAt?.let { "Withdrawn · $it" } ?: consent.createdAt,
                                    showDivider = idx < minOf(record.consents.size, 20) - 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
