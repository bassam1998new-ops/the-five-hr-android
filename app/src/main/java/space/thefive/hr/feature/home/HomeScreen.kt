package space.thefive.hr.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.thefive.hr.R
import space.thefive.hr.core.network.ActivityItem
import space.thefive.hr.core.network.HomeDashboardData
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * Main mobile shell Home screen following `design/screens/02-home.md`.
 * Uses Settings V85 light-only tokens, mirrors automatically in RTL, and provides a clean
 * 4-item bottom bar (Home, Attendance, Requests, More) with NO Teams Chat and NO old Workplace.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    onRetry: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSessions: () -> Unit,
    onOpenAttendance: () -> Unit,
    onOpenRequests: () -> Unit,
    onToggleLanguage: () -> Unit,
    onOpenNotifications: () -> Unit = {},
    onOpenLeave: () -> Unit = {},
    onOpenPayslips: () -> Unit = {},
    onOpenPayrollHub: () -> Unit = {},
    onOpenPeople: () -> Unit = {},
    onOpenDina: () -> Unit = {},
    onOpenHiring: () -> Unit = {},
    onOpenCompany: () -> Unit = {},
    onOpenBilling: () -> Unit = {},
    onOpenAccountDeletion: () -> Unit = {},
    onSignOut: () -> Unit = {},
    onOpenDiagnostics: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    var showMoreSheet by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .background(FiveHrPalette.Page),
        containerColor = FiveHrPalette.Page,
        bottomBar = {
            HomeBottomBar(
                onHomeClick = {},
                onAttendanceClick = onOpenAttendance,
                onRequestsClick = onOpenRequests,
                onMoreClick = { showMoreSheet = true },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.PageEdgePhone, vertical = spacing.Space4),
            verticalArrangement = Arrangement.spacedBy(spacing.CardGapPhone),
        ) {
            // Top bar: brand label + unread notifications badge
            val unreadCount = (state as? HomeUiState.Loaded)?.data?.unreadNotificationsCount ?: 0
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = spacing.MinTouchTarget),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = textStyles.sectionTitle,
                    color = FiveHrPalette.Brand,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                ) {
                    if (unreadCount > 0) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(FiveHrPalette.AttentionTint)
                                .clickable(onClick = onOpenNotifications)
                                .padding(horizontal = spacing.Space2, vertical = spacing.Space1)
                                .testTag("home_unread_badge"),
                        ) {
                            Text(
                                text = stringResource(R.string.home_unread_count, unreadCount),
                                style = textStyles.smallBold,
                                color = FiveHrPalette.AttentionInk,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    } else {
                        TextButton(
                            onClick = onOpenNotifications,
                            contentPadding = PaddingValues(horizontal = spacing.Space2, vertical = spacing.Space1),
                            modifier = Modifier
                                .heightIn(min = spacing.MinTouchTarget)
                                .testTag("home_notifications_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.notif_open_notifications),
                                style = textStyles.buttonLabelDense,
                                color = FiveHrPalette.Brand,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    TextButton(
                        onClick = onToggleLanguage,
                        contentPadding = PaddingValues(horizontal = spacing.Space2, vertical = spacing.Space1),
                        modifier = Modifier
                            .heightIn(min = spacing.MinTouchTarget)
                            .testTag("home_language_toggle"),
                    ) {
                        Text(
                            text = stringResource(R.string.shell_language_toggle),
                            style = textStyles.buttonLabelDense,
                            color = FiveHrPalette.Brand,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            when (state) {
                HomeUiState.Loading -> HomeLoadingCard()
                is HomeUiState.Empty -> HomeEmptyCard(
                    displayName = state.displayName,
                    onOpenAttendance = onOpenAttendance,
                )
                is HomeUiState.Error -> HomeErrorCard(
                    message = state.message,
                    onRetry = onRetry,
                )
                is HomeUiState.Loaded -> HomeLoadedContent(
                    data = state.data,
                    onOpenRequests = onOpenRequests,
                    onOpenAttendance = onOpenAttendance,
                )
            }
        }
    }

    if (showMoreSheet) {
        ModalBottomSheet(
            onDismissRequest = { showMoreSheet = false },
            containerColor = FiveHrPalette.Surface,
            modifier = Modifier.testTag("home_more_sheet"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = spacing.PageEdgePhone, vertical = spacing.Space2),
                verticalArrangement = Arrangement.spacedBy(spacing.Space1),
            ) {
                Text(
                    text = stringResource(R.string.home_more_title),
                    style = textStyles.sectionTitle,
                    color = FiveHrPalette.Ink,
                    modifier = Modifier.padding(bottom = spacing.Space2),
                )
                MoreSheetRow(
                    label = stringResource(R.string.home_more_profile),
                    testTag = "more_open_profile",
                    onClick = {
                        showMoreSheet = false
                        onOpenProfile()
                    },
                )
                HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                MoreSheetRow(
                    label = stringResource(R.string.home_more_sessions),
                    testTag = "more_open_sessions",
                    onClick = {
                        showMoreSheet = false
                        onOpenSessions()
                    },
                )
                HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                MoreSheetRow(
                    label = stringResource(R.string.notif_more_row),
                    testTag = "more_open_notifications",
                    onClick = {
                        showMoreSheet = false
                        onOpenNotifications()
                    },
                )
                HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                MoreSheetRow(
                    label = stringResource(R.string.lv_more_row),
                    testTag = "more_open_leave",
                    onClick = {
                        showMoreSheet = false
                        onOpenLeave()
                    },
                )
                HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                MoreSheetRow(
                    label = stringResource(R.string.ps_more_row),
                    testTag = "more_open_payslips",
                    onClick = {
                        showMoreSheet = false
                        onOpenPayslips()
                    },
                )
                HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                MoreSheetRow(
                    label = stringResource(R.string.phr_more_row),
                    testTag = "more_open_payroll_hub",
                    onClick = {
                        showMoreSheet = false
                        onOpenPayrollHub()
                    },
                )
                HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                MoreSheetRow(
                    label = stringResource(R.string.ppl_more_row),
                    testTag = "more_open_people",
                    onClick = {
                        showMoreSheet = false
                        onOpenPeople()
                    },
                )
                HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                MoreSheetRow(
                    label = stringResource(R.string.dina_more_row),
                    testTag = "more_open_dina",
                    onClick = {
                        showMoreSheet = false
                        onOpenDina()
                    },
                )
                HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                MoreSheetRow(
                    label = stringResource(R.string.hir_more_row),
                    testTag = "more_open_hiring",
                    onClick = {
                        showMoreSheet = false
                        onOpenHiring()
                    },
                )
                HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                MoreSheetRow(
                    label = stringResource(R.string.cmp_more_row),
                    testTag = "more_open_company",
                    onClick = {
                        showMoreSheet = false
                        onOpenCompany()
                    },
                )
                HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                MoreSheetRow(
                    label = stringResource(R.string.bil_more_row),
                    testTag = "more_open_billing",
                    onClick = {
                        showMoreSheet = false
                        onOpenBilling()
                    },
                )
                HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                MoreSheetRow(
                    label = stringResource(R.string.home_more_language),
                    testTag = "more_toggle_language",
                    onClick = {
                        showMoreSheet = false
                        onToggleLanguage()
                    },
                )
                if (onOpenDiagnostics != null) {
                    HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                    MoreSheetRow(
                        label = stringResource(R.string.home_more_diagnostics),
                        testTag = "more_open_diagnostics",
                        onClick = {
                            showMoreSheet = false
                            onOpenDiagnostics()
                        },
                    )
                }
                HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                MoreSheetRow(
                    label = stringResource(R.string.home_more_account_deletion),
                    testTag = "more_open_account_deletion",
                    onClick = {
                        showMoreSheet = false
                        onOpenAccountDeletion()
                    },
                )
                HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                MoreSheetRow(
                    label = stringResource(R.string.home_more_sign_out),
                    testTag = "more_sign_out",
                    textColor = FiveHrPalette.Failed,
                    onClick = {
                        showMoreSheet = false
                        onSignOut()
                    },
                )
                Spacer(modifier = Modifier.height(spacing.Space3))
            }
        }
    }
}

@Composable
private fun HomeLoadedContent(
    data: HomeDashboardData,
    onOpenRequests: () -> Unit,
    onOpenAttendance: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles

    // Greeting
    val greetingName = data.viewer?.displayName?.takeIf { it.isNotBlank() }
    Text(
        text = if (greetingName != null) {
            stringResource(R.string.home_greeting_named, greetingName)
        } else {
            stringResource(R.string.home_greeting_default)
        },
        style = textStyles.screenTitle,
        color = FiveHrPalette.Ink,
        modifier = Modifier.testTag("home_title"),
    )

    // Today's attendance card
    val today = data.todayAttendance
    HomeCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.Space1)) {
                Text(
                    text = stringResource(R.string.home_today_attendance_title),
                    style = textStyles.smallBold,
                    color = FiveHrPalette.TextQuiet,
                )
                Text(
                    text = today?.status ?: stringResource(R.string.home_not_checked_in),
                    style = textStyles.sectionTitle,
                    color = FiveHrPalette.Ink,
                    modifier = Modifier.testTag("home_today_status"),
                )
                if (!today?.checkInTime.isNullOrBlank()) {
                    Text(
                        text = stringResource(R.string.home_checked_in_at, today?.checkInTime.orEmpty()),
                        style = textStyles.small,
                        color = FiveHrPalette.TextQuiet,
                    )
                }
            }
            Button(
                onClick = onOpenAttendance,
                modifier = Modifier.heightIn(min = spacing.MinTouchTarget),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FiveHrPalette.Brand,
                    contentColor = FiveHrPalette.Surface,
                ),
            ) {
                Text(
                    text = stringResource(R.string.home_check_in_cta),
                    style = textStyles.buttonLabelDense,
                )
            }
        }
    }

    // Week summary metric strip
    val week = data.weekSummary
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(spacing.Space3),
    ) {
        HomeMetricTile(
            label = stringResource(R.string.home_week_days_label),
            value = if (week != null) "${week.daysPresent}/${week.daysExpected}" else "—",
            modifier = Modifier
                .weight(1f)
                .testTag("home_metric_week_days"),
        )
        HomeMetricTile(
            label = stringResource(R.string.home_pending_approvals_label),
            value = data.pendingApprovalsCount.toString(),
            highlighted = data.pendingApprovalsCount > 0,
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onOpenRequests)
                .testTag("home_metric_approvals"),
        )
    }

    // Recent activity list
    Text(
        text = stringResource(R.string.home_activity_heading),
        style = textStyles.sectionTitle,
        color = FiveHrPalette.Ink,
    )
    if (data.recentActivity.isEmpty()) {
        HomeCard {
            Text(
                text = stringResource(R.string.home_activity_empty),
                style = textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
        }
    } else {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = FiveHrPalette.Surface,
            shadowElevation = FiveHrTheme.elevation.Card,
            border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                data.recentActivity.forEachIndexed { index, item ->
                    if (index > 0) {
                        HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                    }
                    ActivityRow(item = item)
                }
            }
        }
    }
}

@Composable
private fun ActivityRow(item: ActivityItem) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = spacing.RowMinHeight)
            .padding(horizontal = spacing.RowPaddingHorizontal, vertical = spacing.RowPaddingVertical),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.Space3),
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(
                    when (item.status?.lowercase()) {
                        "done", "approved", "present" -> FiveHrPalette.Done
                        "pending", "attention" -> FiveHrPalette.Attention
                        "failed", "rejected" -> FiveHrPalette.Failed
                        else -> FiveHrPalette.Brand
                    },
                ),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = textStyles.itemTitle,
                color = FiveHrPalette.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!item.subtitle.isNullOrBlank()) {
                Text(
                    text = item.subtitle,
                    style = textStyles.small,
                    color = FiveHrPalette.TextQuiet,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!item.timestamp.isNullOrBlank()) {
            Text(
                text = item.timestamp,
                style = textStyles.small,
                color = FiveHrPalette.TextQuiet,
            )
        }
    }
}

@Composable
private fun HomeMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (highlighted) FiveHrPalette.AttentionTint else FiveHrPalette.Surface,
        shadowElevation = FiveHrTheme.elevation.Card,
        border = BorderStroke(
            FiveHrTheme.elevation.Hairline,
            if (highlighted) FiveHrPalette.Attention else FiveHrPalette.Line,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.Space4),
            verticalArrangement = Arrangement.spacedBy(spacing.Space1),
        ) {
            Text(
                text = value,
                style = textStyles.screenTitle,
                color = if (highlighted) FiveHrPalette.AttentionInk else FiveHrPalette.Ink,
            )
            Text(
                text = label,
                style = textStyles.small,
                color = if (highlighted) FiveHrPalette.AttentionInk else FiveHrPalette.TextQuiet,
            )
        }
    }
}

@Composable
private fun HomeLoadingCard() {
    HomeCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = FiveHrTheme.spacing.Space4)
                .testTag("home_loading"),
            horizontalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space3, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = FiveHrPalette.Brand,
            )
            Text(
                text = stringResource(R.string.home_loading),
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
        }
    }
}

@Composable
private fun HomeEmptyCard(
    displayName: String?,
    onOpenAttendance: () -> Unit,
) {
    Text(
        text = if (!displayName.isNullOrBlank()) {
            stringResource(R.string.home_greeting_named, displayName)
        } else {
            stringResource(R.string.home_greeting_default)
        },
        style = FiveHrTheme.textStyles.screenTitle,
        color = FiveHrPalette.Ink,
        modifier = Modifier.testTag("home_title"),
    )
    HomeCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home_empty"),
            verticalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space3),
        ) {
            Text(
                text = stringResource(R.string.home_empty_title),
                style = FiveHrTheme.textStyles.sectionTitle,
                color = FiveHrPalette.Ink,
            )
            Text(
                text = stringResource(R.string.home_empty_body),
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
            Button(
                onClick = onOpenAttendance,
                modifier = Modifier.heightIn(min = FiveHrTheme.spacing.MinTouchTarget),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FiveHrPalette.Brand,
                    contentColor = FiveHrPalette.Surface,
                ),
            ) {
                Text(
                    text = stringResource(R.string.home_check_in_cta),
                    style = FiveHrTheme.textStyles.buttonLabelDense,
                )
            }
        }
    }
}

@Composable
private fun HomeErrorCard(
    message: String,
    onRetry: () -> Unit,
) {
    HomeCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home_error"),
            verticalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space3),
        ) {
            Text(
                text = stringResource(R.string.home_error_title),
                style = FiveHrTheme.textStyles.sectionTitle,
                color = FiveHrPalette.Failed,
            )
            Text(
                text = message.ifBlank { stringResource(R.string.auth_error_generic) },
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
            Button(
                onClick = onRetry,
                modifier = Modifier
                    .heightIn(min = FiveHrTheme.spacing.MinTouchTarget)
                    .testTag("home_retry_button"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FiveHrPalette.Brand,
                    contentColor = FiveHrPalette.Surface,
                ),
            ) {
                Text(
                    text = stringResource(R.string.gate_retry_button),
                    style = FiveHrTheme.textStyles.buttonLabelDense,
                )
            }
        }
    }
}

@Composable
private fun HomeCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = FiveHrPalette.Surface,
        shadowElevation = FiveHrTheme.elevation.Card,
        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
    ) {
        Box(modifier = Modifier.padding(FiveHrTheme.spacing.CardPadding)) {
            content()
        }
    }
}

@Composable
private fun HomeBottomBar(
    onHomeClick: () -> Unit,
    onAttendanceClick: () -> Unit,
    onRequestsClick: () -> Unit,
    onMoreClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_bottom_bar"),
        color = FiveHrPalette.Surface,
        shadowElevation = FiveHrTheme.elevation.Card,
        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .heightIn(min = FiveHrTheme.spacing.BottomNavHeight)
                .padding(horizontal = FiveHrTheme.spacing.Space2),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BottomBarTab(
                label = stringResource(R.string.home_tab_home),
                selected = true,
                testTag = "tab_home",
                onClick = onHomeClick,
                modifier = Modifier.weight(1f),
            )
            BottomBarTab(
                label = stringResource(R.string.home_tab_attendance),
                selected = false,
                testTag = "tab_attendance",
                onClick = onAttendanceClick,
                modifier = Modifier.weight(1f),
            )
            BottomBarTab(
                label = stringResource(R.string.home_tab_requests),
                selected = false,
                testTag = "tab_requests",
                onClick = onRequestsClick,
                modifier = Modifier.weight(1f),
            )
            BottomBarTab(
                label = stringResource(R.string.home_tab_more),
                selected = false,
                testTag = "tab_more",
                onClick = onMoreClick,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun BottomBarTab(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .heightIn(min = FiveHrTheme.spacing.MinTouchTarget)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) FiveHrPalette.BrandTint else FiveHrPalette.Surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = FiveHrTheme.spacing.Space2)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = FiveHrTheme.textStyles.smallBold.copy(
                fontSize = 11.sp,
                lineHeight = 15.sp,
            ),
            color = if (selected) FiveHrPalette.Brand else FiveHrPalette.TextQuiet,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MoreSheetRow(
    label: String,
    testTag: String,
    textColor: androidx.compose.ui.graphics.Color = FiveHrPalette.Ink,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = FiveHrTheme.spacing.RowMinHeight)
            .clickable(onClick = onClick)
            .padding(horizontal = FiveHrTheme.spacing.Space2, vertical = FiveHrTheme.spacing.Space3)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = FiveHrTheme.textStyles.itemTitle,
            color = textColor,
        )
    }
}
