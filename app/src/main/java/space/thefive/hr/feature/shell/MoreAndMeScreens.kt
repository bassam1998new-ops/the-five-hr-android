package space.thefive.hr.feature.shell

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.thefive.hr.R
import space.thefive.hr.ui.components.FiveGlyph
import space.thefive.hr.ui.components.FiveHrTopBar
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme

/** Prototype v13 6 avatar badge swatch colours (`profile.js` `photo`). */
val PrototypeAvatarSwatches: List<Color> = listOf(
    Color(0xFF0011A8), // Brand royal blue
    Color(0xFF0F766E), // Deep teal
    Color(0xFF6D28D9), // Editorial violet
    Color(0xFFC2410C), // Warm terracotta
    Color(0xFF1D4ED8), // Cobalt blue
    Color(0xFF161719), // Carbon ink
)

internal data class HubGridTile(
    val label: String,
    val glyph: String,
    val bgColor: Color,
    val iconColor: Color,
    val testTag: String,
    val onClick: () -> Unit,
)

/**
 * Prototype v13 role-filtered `More` hub (`more.js`) and Employee/Manager `Me` hub (`me.js`).
 * - Strictly filters tiles by [role] so Employees never see admin/HR/Finance routes.
 * - Includes coloured 2-column tile grid, Company banner, What is new changelog,
 *   bottom Search capsule, and Sign-out confirmation dialog.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreHubScreen(
    role: FiveHrRole,
    viewerName: String,
    companyName: String,
    isLockEnabled: Boolean,
    autoLockMinutes: Int,
    avatarColorIndex: Int = 0,
    onOpenProfileHub: () -> Unit,
    onOpenProfileDetails: () -> Unit,
    onOpenSessions: () -> Unit,
    onOpenPinSecurity: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenAttendance: () -> Unit,
    onOpenLeave: () -> Unit,
    onOpenPayslips: () -> Unit,
    onOpenPayrollHub: () -> Unit,
    onOpenSalaryCalculator: (() -> Unit)? = null,
    onOpenPeople: () -> Unit,
    onOpenDocuments: () -> Unit,
    onOpenApprovals: () -> Unit,
    onOpenDina: () -> Unit,
    onOpenHiring: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenCompany: () -> Unit,
    onOpenBilling: () -> Unit,
    onOpenAccountDeletion: () -> Unit,
    onOpenGlobalSearch: () -> Unit,
    onToggleLanguage: () -> Unit,
    onSignOut: () -> Unit,
    onOpenDiagnostics: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    var showWhatsNew by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }

    val isEmployeeOrManager = role == FiveHrRole.EMPLOYEE || role == FiveHrRole.MANAGER
    val isAdminOrHr = role == FiveHrRole.OWNER || role == FiveHrRole.HR
    val canSeeHiring = isAdminOrHr || role == FiveHrRole.RECRUITER
    val canSeePayrollHub = isAdminOrHr || role == FiveHrRole.FINANCE
    val canSeePeople = isAdminOrHr || role == FiveHrRole.FINANCE || role == FiveHrRole.MANAGER
    val canSeeApprovals = role != FiveHrRole.EMPLOYEE
    val canSeeCompany = isAdminOrHr || role == FiveHrRole.FINANCE
    val canSeeBilling = role == FiveHrRole.OWNER || role == FiveHrRole.FINANCE

    val tiles = buildList {
        if (isEmployeeOrManager) {
            add(
                HubGridTile(
                    label = stringResource(R.string.v13_me_attendance),
                    glyph = "clock",
                    bgColor = Color(0xFFEAF0FF),
                    iconColor = FiveHrPalette.Brand,
                    testTag = "more_open_attendance",
                    onClick = onOpenAttendance,
                ),
            )
            add(
                HubGridTile(
                    label = stringResource(R.string.lv_more_row),
                    glyph = "palmtree",
                    bgColor = Color(0xFFE6F6EE),
                    iconColor = Color(0xFF0E7C52),
                    testTag = "more_open_leave",
                    onClick = onOpenLeave,
                ),
            )
            add(
                HubGridTile(
                    label = stringResource(R.string.v13_me_payslips),
                    glyph = "payroll",
                    bgColor = Color(0xFFFEF4E2),
                    iconColor = Color(0xFFB45309),
                    testTag = "more_open_payslips",
                    onClick = onOpenPayslips,
                ),
            )
            add(
                HubGridTile(
                    label = stringResource(R.string.v13_me_documents),
                    glyph = "document",
                    bgColor = Color(0xFFF3EEFF),
                    iconColor = Color(0xFF6D28D9),
                    testTag = "more_open_documents",
                    onClick = onOpenDocuments,
                ),
            )
            add(
                HubGridTile(
                    label = stringResource(R.string.dina_more_row),
                    glyph = "bell_ring",
                    bgColor = Color(0xFFE8EDFF),
                    iconColor = FiveHrPalette.Brand,
                    testTag = "more_open_dina",
                    onClick = onOpenDina,
                ),
            )
            add(
                HubGridTile(
                    label = stringResource(R.string.notif_more_row),
                    glyph = "bell",
                    bgColor = Color(0xFFFDECEF),
                    iconColor = Color(0xFFBE123C),
                    testTag = "more_open_notifications",
                    onClick = onOpenNotifications,
                ),
            )
            if (canSeeApprovals) {
                add(
                    HubGridTile(
                        label = stringResource(R.string.v13_os_shortcut_approvals_short),
                        glyph = "check",
                        bgColor = Color(0xFFE7F5FF),
                        iconColor = Color(0xFF0369A1),
                        testTag = "more_open_approvals",
                        onClick = onOpenApprovals,
                    ),
                )
            }
            if (canSeePeople) {
                add(
                    HubGridTile(
                        label = stringResource(R.string.v13_tab_team),
                        glyph = "people",
                        bgColor = Color(0xFFECFDF5),
                        iconColor = Color(0xFF047857),
                        testTag = "more_open_people",
                        onClick = onOpenPeople,
                    ),
                )
            }
        } else {
            add(
                HubGridTile(
                    label = stringResource(R.string.home_tab_attendance),
                    glyph = "clock",
                    bgColor = Color(0xFFEAF0FF),
                    iconColor = FiveHrPalette.Brand,
                    testTag = "more_open_attendance",
                    onClick = onOpenAttendance,
                ),
            )
            add(
                HubGridTile(
                    label = stringResource(R.string.lv_more_row),
                    glyph = "palmtree",
                    bgColor = Color(0xFFE6F6EE),
                    iconColor = Color(0xFF0E7C52),
                    testTag = "more_open_leave",
                    onClick = onOpenLeave,
                ),
            )
            if (canSeeApprovals) {
                add(
                    HubGridTile(
                        label = stringResource(R.string.v13_os_shortcut_approvals_short),
                        glyph = "check",
                        bgColor = Color(0xFFFEF4E2),
                        iconColor = Color(0xFFB45309),
                        testTag = "more_open_approvals",
                        onClick = onOpenApprovals,
                    ),
                )
            }
            add(
                HubGridTile(
                    label = stringResource(R.string.dina_more_row),
                    glyph = "bell_ring",
                    bgColor = Color(0xFFEDE9FE),
                    iconColor = Color(0xFF5B21B6),
                    testTag = "more_open_dina",
                    onClick = onOpenDina,
                ),
            )
            if (canSeePeople) {
                add(
                    HubGridTile(
                        label = stringResource(R.string.ppl_more_row),
                        glyph = "people",
                        bgColor = Color(0xFFE0F2FE),
                        iconColor = Color(0xFF0369A1),
                        testTag = "more_open_people",
                        onClick = onOpenPeople,
                    ),
                )
            }
            if (canSeeHiring) {
                add(
                    HubGridTile(
                        label = stringResource(R.string.hir_more_row),
                        glyph = "briefcase",
                        bgColor = Color(0xFFF3E8FF),
                        iconColor = Color(0xFF7E22CE),
                        testTag = "more_open_hiring",
                        onClick = onOpenHiring,
                    ),
                )
            }
            if (canSeePayrollHub) {
                add(
                    HubGridTile(
                        label = stringResource(R.string.phr_more_row),
                        glyph = "payroll",
                        bgColor = Color(0xFFECFDF5),
                        iconColor = Color(0xFF047857),
                        testTag = "more_open_payroll_hub",
                        onClick = onOpenPayrollHub,
                    ),
                )
            }
            if (onOpenSalaryCalculator != null && (canSeePayrollHub || canSeeHiring)) {
                add(
                    HubGridTile(
                        label = stringResource(R.string.v13_calc_title),
                        glyph = "chart",
                        bgColor = Color(0xFFE0F2FE),
                        iconColor = Color(0xFF0369A1),
                        testTag = "more_open_salary_calc",
                        onClick = onOpenSalaryCalculator,
                    ),
                )
            }
            add(
                HubGridTile(
                    label = stringResource(R.string.ps_more_row),
                    glyph = "document",
                    bgColor = Color(0xFFFFF7ED),
                    iconColor = Color(0xFFC2410C),
                    testTag = "more_open_payslips",
                    onClick = onOpenPayslips,
                ),
            )
            if (canSeeCompany) {
                add(
                    HubGridTile(
                        label = stringResource(R.string.v13_more_reports),
                        glyph = "chart",
                        bgColor = Color(0xFFEFF6FF),
                        iconColor = Color(0xFF1D4ED8),
                        testTag = "more_open_reports",
                        onClick = onOpenReports,
                    ),
                )
                add(
                    HubGridTile(
                        label = stringResource(R.string.cmp_more_row),
                        glyph = "settings",
                        bgColor = Color(0xFFF1F5F9),
                        iconColor = Color(0xFF334155),
                        testTag = "more_open_company",
                        onClick = onOpenCompany,
                    ),
                )
            }
            if (canSeeBilling) {
                add(
                    HubGridTile(
                        label = stringResource(R.string.bil_more_row),
                        glyph = "payroll",
                        bgColor = Color(0xFFFDF2F8),
                        iconColor = Color(0xFFBE185D),
                        testTag = "more_open_billing",
                        onClick = onOpenBilling,
                    ),
                )
            }
            add(
                HubGridTile(
                    label = stringResource(R.string.notif_more_row),
                    glyph = "bell",
                    bgColor = Color(0xFFFDECEF),
                    iconColor = Color(0xFFBE123C),
                    testTag = "more_open_notifications",
                    onClick = onOpenNotifications,
                ),
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(FiveHrPalette.Page)
            .statusBarsPadding()
            .padding(contentPadding)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = spacing.PageEdgePhone, vertical = spacing.Space3)
            .testTag("home_more_sheet"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header row: title + What is new pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(if (isEmployeeOrManager) R.string.v13_me_title else R.string.home_more_title),
                style = textStyles.screenTitle,
                color = FiveHrPalette.Ink,
            )
            Surface(
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(role = Role.Button) { showWhatsNew = true }
                    .testTag("more_whats_new_button"),
                shape = RoundedCornerShape(999.dp),
                color = FiveHrPalette.Surface,
                border = BorderStroke(1.dp, FiveHrPalette.Line),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FiveGlyph("bell_ring", Modifier.size(15.dp), FiveHrPalette.Brand)
                    Text(
                        text = stringResource(R.string.v13_more_whats_new),
                        style = textStyles.smallBold,
                        color = FiveHrPalette.Ink,
                    )
                }
            }
        }

        // Top hero card: Company settings card for HR/Owner/Finance, or Profile card for Employee/Manager
        val swatch = PrototypeAvatarSwatches[avatarColorIndex.coerceIn(0, PrototypeAvatarSwatches.lastIndex)]
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) {
                    if (isEmployeeOrManager) onOpenProfileHub() else onOpenCompany()
                }
                .testTag(if (isEmployeeOrManager) "me_profile_card" else "more_company_banner"),
            shape = RoundedCornerShape(20.dp),
            color = FiveHrPalette.Surface,
            border = BorderStroke(1.dp, FiveHrPalette.Line),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(swatch),
                    contentAlignment = Alignment.Center,
                ) {
                    val initials = (if (isEmployeeOrManager) viewerName else companyName)
                        .trim()
                        .split(" ")
                        .filter { it.isNotBlank() }
                        .take(2)
                        .joinToString("") { it.take(1).uppercase() }
                        .ifEmpty { "F" }
                    Text(
                        text = initials,
                        style = textStyles.itemTitle,
                        color = Color.White,
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (isEmployeeOrManager) {
                            viewerName.ifBlank { stringResource(R.string.home_more_profile) }
                        } else {
                            companyName.ifBlank { stringResource(R.string.app_name) }
                        },
                        style = textStyles.itemTitle,
                        color = FiveHrPalette.Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(
                            if (isEmployeeOrManager) R.string.v13_profile_my_details else R.string.v13_more_company_settings,
                        ),
                        style = textStyles.small,
                        color = FiveHrPalette.TextQuiet,
                    )
                }
                FiveGlyph("chevron", Modifier.size(18.dp), FiveHrPalette.TextQuiet)
            }
        }

        // 2-column role-filtered coloured tile grid
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            tiles.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    pair.forEach { tile ->
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .heightIn(min = 84.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable(role = Role.Button, onClick = tile.onClick)
                                .testTag(tile.testTag),
                            shape = RoundedCornerShape(18.dp),
                            color = tile.bgColor,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                FiveGlyph(tile.glyph, Modifier.size(22.dp), tile.iconColor)
                                Text(
                                    text = tile.label,
                                    style = textStyles.itemTitle,
                                    color = FiveHrPalette.Ink,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        // Account & Security rows
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = FiveHrPalette.Surface,
            border = BorderStroke(1.dp, FiveHrPalette.Line),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HubListRow(
                    label = stringResource(R.string.home_more_profile),
                    glyph = "user",
                    testTag = "more_open_profile",
                    onClick = onOpenProfileDetails,
                )
                HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                HubListRow(
                    label = stringResource(R.string.v13_security_title),
                    trailingText = if (isLockEnabled) {
                        val suffix = when (autoLockMinutes) {
                            1 -> stringResource(R.string.v13_security_timeout_1m)
                            5 -> stringResource(R.string.v13_security_timeout_5m)
                            else -> stringResource(R.string.v13_security_timeout_immediate)
                        }
                        "${stringResource(R.string.v13_security_pin_on)} · $suffix"
                    } else {
                        stringResource(R.string.v13_security_pin_off)
                    },
                    glyph = "lock",
                    testTag = "more_open_security",
                    onClick = onOpenPinSecurity,
                )
                HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                HubListRow(
                    label = stringResource(R.string.home_more_sessions),
                    glyph = "lock",
                    testTag = "more_open_sessions",
                    onClick = onOpenSessions,
                )
                HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                HubListRow(
                    label = stringResource(R.string.home_more_language),
                    trailingText = stringResource(R.string.shell_language_toggle),
                    glyph = "network",
                    testTag = "more_toggle_language",
                    onClick = onToggleLanguage,
                )
                if (onOpenDiagnostics != null) {
                    HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                    HubListRow(
                        label = stringResource(R.string.home_more_diagnostics),
                        glyph = "alert",
                        testTag = "more_open_diagnostics",
                        onClick = onOpenDiagnostics,
                    )
                }
                HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                HubListRow(
                    label = stringResource(R.string.home_more_account_deletion),
                    glyph = "alert",
                    isDestructive = true,
                    testTag = "more_open_account_deletion",
                    onClick = onOpenAccountDeletion,
                )
                HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                HubListRow(
                    label = stringResource(R.string.home_more_sign_out),
                    glyph = "arrow_right",
                    isDestructive = true,
                    testTag = "more_sign_out",
                    onClick = { showSignOutConfirm = true },
                )
            }
        }

        // Bottom Search capsule (`more.js` SCAP)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .clip(RoundedCornerShape(999.dp))
                .clickable(role = Role.Button, onClick = onOpenGlobalSearch)
                .testTag("more_search_capsule"),
            shape = RoundedCornerShape(999.dp),
            color = FiveHrPalette.Surface,
            border = BorderStroke(1.dp, FiveHrPalette.LineStrong),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FiveGlyph("search", Modifier.size(18.dp), FiveHrPalette.TextQuiet)
                Text(
                    text = stringResource(R.string.v13_more_search_hint),
                    style = textStyles.body,
                    color = FiveHrPalette.TextQuiet,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }

    if (showWhatsNew) {
        ModalBottomSheet(
            onDismissRequest = { showWhatsNew = false },
            containerColor = FiveHrPalette.Surface,
            modifier = Modifier.testTag("whats_new_sheet"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.v13_whats_new_title),
                    style = textStyles.screenTitle,
                    color = FiveHrPalette.Ink,
                )
                WhatsNewCard(
                    title = stringResource(R.string.v13_whats_new_1_title),
                    body = stringResource(R.string.v13_whats_new_1_body),
                    glyph = "payroll",
                    tint = FiveHrPalette.Brand,
                )
                WhatsNewCard(
                    title = stringResource(R.string.v13_whats_new_2_title),
                    body = stringResource(R.string.v13_whats_new_2_body),
                    glyph = "bell_ring",
                    tint = Color(0xFF6D28D9),
                )
                WhatsNewCard(
                    title = stringResource(R.string.v13_whats_new_3_title),
                    body = stringResource(R.string.v13_whats_new_3_body),
                    glyph = "clock",
                    tint = Color(0xFF0E7C52),
                )
            }
        }
    }

    if (showSignOutConfirm) {
        SignOutConfirmDialog(
            onDismiss = { showSignOutConfirm = false },
            onConfirm = {
                showSignOutConfirm = false
                onSignOut()
            },
        )
    }
}

/**
 * Prototype v13 Profile Hub (`profile.js` `myself`), opened from the top-bar avatar.
 * Provides avatar badge colour selector, `My details` link, `My space` switcher card,
 * 4 live status tiles (Alerts, App lock, Signed in, Language), `I can open` summary,
 * and confirmed Sign out.
 */
@Composable
fun ProfileHubScreen(
    viewerName: String,
    viewerRoleLabel: String,
    role: FiveHrRole,
    activeSpace: FiveAppProduct,
    canSwitchSpace: Boolean,
    isLockEnabled: Boolean,
    autoLockMinutes: Int,
    avatarColorIndex: Int,
    onSelectAvatarColor: (Int) -> Unit,
    onOpenMyDetails: () -> Unit,
    onSwitchSpace: (FiveAppProduct) -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenPinSecurity: () -> Unit,
    onOpenSessions: () -> Unit,
    onToggleLanguage: () -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    var showSignOutConfirm by remember { mutableStateOf(false) }

    val swatch = PrototypeAvatarSwatches[avatarColorIndex.coerceIn(0, PrototypeAvatarSwatches.lastIndex)]
    val initials = viewerName.trim()
        .split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.take(1).uppercase() }
        .ifEmpty { "HR" }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(FiveHrPalette.Page)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = spacing.PageEdgePhone, vertical = spacing.Space3)
            .testTag("profile_hub_screen"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        FiveHrTopBar(
            title = stringResource(R.string.v13_profile_hub_title),
            onBack = onBack,
        )

        // Hero card with avatar colour swatches + My details CTA
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = FiveHrPalette.Surface,
            border = BorderStroke(1.dp, FiveHrPalette.Line),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(swatch),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = initials,
                            style = textStyles.sectionTitle,
                            color = Color.White,
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = viewerName.ifBlank { stringResource(R.string.home_more_profile) },
                            style = textStyles.sectionTitle,
                            color = FiveHrPalette.Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (viewerRoleLabel.isNotBlank()) {
                            Text(
                                text = viewerRoleLabel,
                                style = textStyles.small,
                                color = FiveHrPalette.TextQuiet,
                                maxLines = 1,
                            )
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(role = Role.Button, onClick = onOpenMyDetails)
                            .testTag("profile_hub_my_details"),
                        shape = RoundedCornerShape(999.dp),
                        color = FiveHrPalette.ProtoBrandTint,
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.v13_profile_my_details),
                                style = textStyles.smallBold,
                                color = FiveHrPalette.Brand,
                            )
                        }
                    }
                }

                // 6-colour avatar swatch selector (`profile.js` photo)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.v13_profile_avatar_color_title),
                        style = textStyles.small,
                        color = FiveHrPalette.TextQuiet,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrototypeAvatarSwatches.forEachIndexed { idx, color ->
                            val selected = idx == avatarColorIndex
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .then(
                                        if (selected) {
                                            Modifier.border(2.5.dp, FiveHrPalette.Ink, CircleShape)
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .clickable(role = Role.RadioButton) { onSelectAvatarColor(idx) }
                                    .testTag("profile_swatch_$idx"),
                            )
                        }
                    }
                }
            }
        }

        // Embedded My space / HR switcher shortcut for multi-space roles
        if (canSwitchSpace) {
            val target = if (activeSpace == FiveAppProduct.MY_SPACE) FiveAppProduct.HR else FiveAppProduct.MY_SPACE
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(role = Role.Button) { onSwitchSpace(target) }
                    .testTag("profile_hub_switch_space"),
                shape = RoundedCornerShape(18.dp),
                color = if (target == FiveAppProduct.MY_SPACE) FiveHrPalette.SwitchMySpaceBg else FiveHrPalette.Brand,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val fg = if (target == FiveAppProduct.MY_SPACE) FiveHrPalette.ProtoBlack else Color.White
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.v13_space_brand_prefix),
                            style = textStyles.small,
                            color = fg.copy(alpha = 0.78f),
                        )
                        Text(
                            text = stringResource(target.labelRes),
                            style = textStyles.sectionTitle,
                            color = fg,
                        )
                    }
                    FiveGlyph("arrow_right", Modifier.size(20.dp), fg)
                }
            }
        }

        // 4 live status tiles (2x2)
        val lockSubtitle = if (isLockEnabled) {
            when (autoLockMinutes) {
                1 -> "${stringResource(R.string.v13_security_pin_on)} · ${stringResource(R.string.v13_security_timeout_1m)}"
                5 -> "${stringResource(R.string.v13_security_pin_on)} · ${stringResource(R.string.v13_security_timeout_5m)}"
                else -> "${stringResource(R.string.v13_security_pin_on)} · ${stringResource(R.string.v13_security_timeout_immediate)}"
            }
        } else {
            stringResource(R.string.v13_security_pin_off)
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ProfileStatusTile(
                    title = stringResource(R.string.v13_profile_tile_alerts),
                    subtitle = stringResource(R.string.notif_more_row),
                    glyph = "bell",
                    testTag = "profile_hub_alerts",
                    onClick = onOpenNotifications,
                    modifier = Modifier.weight(1f),
                )
                ProfileStatusTile(
                    title = stringResource(R.string.v13_profile_tile_lock),
                    subtitle = lockSubtitle,
                    glyph = "lock",
                    testTag = "profile_hub_lock",
                    onClick = onOpenPinSecurity,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ProfileStatusTile(
                    title = stringResource(R.string.v13_profile_tile_devices),
                    subtitle = stringResource(R.string.v13_security_devices_row),
                    glyph = "lock",
                    testTag = "profile_hub_devices",
                    onClick = onOpenSessions,
                    modifier = Modifier.weight(1f),
                )
                ProfileStatusTile(
                    title = stringResource(R.string.v13_profile_tile_language),
                    subtitle = stringResource(R.string.shell_language_toggle),
                    glyph = "network",
                    testTag = "profile_hub_language",
                    onClick = onToggleLanguage,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // "I can open" role permissions summary (`profile.js`)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = FiveHrPalette.Surface,
            border = BorderStroke(1.dp, FiveHrPalette.Line),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.v13_profile_can_open),
                    style = textStyles.itemTitle,
                    color = FiveHrPalette.Ink,
                )
                val accessLabels = buildList {
                    add(stringResource(R.string.home_tab_attendance))
                    add(stringResource(R.string.lv_more_row))
                    add(stringResource(R.string.ps_more_row))
                    if (role == FiveHrRole.OWNER || role == FiveHrRole.HR || role == FiveHrRole.FINANCE || role == FiveHrRole.MANAGER) {
                        add(stringResource(R.string.v13_tab_people))
                    }
                    if (role == FiveHrRole.OWNER || role == FiveHrRole.HR || role == FiveHrRole.RECRUITER) {
                        add(stringResource(R.string.v13_tab_hiring))
                    }
                    if (role == FiveHrRole.OWNER || role == FiveHrRole.HR || role == FiveHrRole.FINANCE) {
                        add(stringResource(R.string.v13_tab_payroll))
                    }
                    if (role == FiveHrRole.OWNER) {
                        add(stringResource(R.string.bil_more_row))
                    }
                }
                accessLabels.chunked(3).forEach { rowItems ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowItems.forEach { label ->
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = FiveHrPalette.ProtoBrandTint,
                            ) {
                                Text(
                                    text = label,
                                    style = textStyles.smallBold,
                                    color = FiveHrPalette.Brand,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Confirmed Sign Out
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable(role = Role.Button) { showSignOutConfirm = true }
                .testTag("profile_hub_sign_out"),
            shape = RoundedCornerShape(16.dp),
            color = FiveHrPalette.FailedTint,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = stringResource(R.string.home_more_sign_out),
                    style = textStyles.buttonLabelDense,
                    color = FiveHrPalette.DangerInk,
                )
            }
        }
    }

    if (showSignOutConfirm) {
        SignOutConfirmDialog(
            onDismiss = { showSignOutConfirm = false },
            onConfirm = {
                showSignOutConfirm = false
                onSignOut()
            },
        )
    }
}

@Composable
private fun ProfileStatusTile(
    title: String,
    subtitle: String,
    glyph: String,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val textStyles = FiveHrTheme.textStyles
    Surface(
        modifier = modifier
            .heightIn(min = 84.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(18.dp),
        color = FiveHrPalette.Surface,
        border = BorderStroke(1.dp, FiveHrPalette.Line),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FiveGlyph(glyph, Modifier.size(20.dp), FiveHrPalette.Brand)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = textStyles.itemTitle,
                    color = FiveHrPalette.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = textStyles.small,
                    color = FiveHrPalette.TextQuiet,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun HubListRow(
    label: String,
    glyph: String,
    testTag: String,
    onClick: () -> Unit,
    trailingText: String? = null,
    isDestructive: Boolean = false,
) {
    val textStyles = FiveHrTheme.textStyles
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f),
        ) {
            FiveGlyph(
                name = glyph,
                modifier = Modifier.size(19.dp),
                tint = if (isDestructive) FiveHrPalette.Failed else FiveHrPalette.TextQuiet,
            )
            Text(
                text = label,
                style = textStyles.itemTitle,
                color = if (isDestructive) FiveHrPalette.Failed else FiveHrPalette.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!trailingText.isNullOrBlank()) {
            Text(
                text = trailingText,
                style = textStyles.small,
                color = FiveHrPalette.TextQuiet,
                maxLines = 1,
                modifier = Modifier.padding(end = 6.dp),
            )
        }
        FiveGlyph("chevron", Modifier.size(16.dp), FiveHrPalette.TextQuiet)
    }
}

@Composable
private fun WhatsNewCard(
    title: String,
    body: String,
    glyph: String,
    tint: Color,
) {
    val textStyles = FiveHrTheme.textStyles
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = FiveHrPalette.Page,
        border = BorderStroke(1.dp, FiveHrPalette.Line),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                FiveGlyph(glyph, Modifier.size(18.dp), tint)
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.weight(1f)) {
                Text(text = title, style = textStyles.itemTitle, color = FiveHrPalette.Ink)
                Text(text = body, style = textStyles.small, color = FiveHrPalette.TextQuiet)
            }
        }
    }
}

@Composable
private fun SignOutConfirmDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.v13_sign_out_confirm_title),
                style = FiveHrTheme.textStyles.sectionTitle,
                color = FiveHrPalette.Ink,
            )
        },
        text = {
            Text(
                text = stringResource(R.string.v13_sign_out_confirm_body),
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.testTag("sign_out_confirm_button"),
            ) {
                Text(
                    text = stringResource(R.string.v13_sign_out_confirm_cta),
                    fontWeight = FontWeight.SemiBold,
                    color = FiveHrPalette.Failed,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.v13_cancel),
                    color = FiveHrPalette.TextQuiet,
                )
            }
        },
        containerColor = FiveHrPalette.Surface,
    )
}
