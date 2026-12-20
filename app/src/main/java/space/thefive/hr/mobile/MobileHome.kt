package space.thefive.hr.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrSpacing
import space.thefive.hr.ui.theme.FiveHrTheme
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Short labels for the bottom bar, so they fit a 360dp phone without clipping. */
private fun navLabel(section: HomeSection): Int = when(section) {
    HomeSection.Attendance -> R.string.nav_attendance
    HomeSection.Leave -> R.string.nav_leave
    HomeSection.Payroll -> R.string.nav_payroll
    HomeSection.Approvals -> R.string.nav_approvals
    HomeSection.Documents -> R.string.nav_documents
    HomeSection.People -> R.string.nav_people
    else -> section.label
}

/** The bar draws these instead of [navLabel]: the Arabic names for approvals, documents and
 *  people measured 66dp against a 68dp fifth of a 360dp phone and ellipsised at the first larger
 *  system text size. The section titles keep the full name. */
private fun navShortLabel(section: HomeSection): Int = when(section) {
    HomeSection.Approvals -> R.string.nav_approvals_short
    HomeSection.Documents -> R.string.nav_documents_short
    HomeSection.People -> R.string.nav_people_short
    else -> navLabel(section)
}

private fun greetingLabel(hour: Int): Int = when {
    hour < 12 -> R.string.mobile_home_morning
    hour < 17 -> R.string.mobile_home_afternoon
    else -> R.string.mobile_home_evening
}

/** The employee's Home, as the web draws it: today's attendance first, then the four numbers
 * that explain the week, then the newest few records. */
@Composable
internal fun MobileHome(verified: VerifiedHome, session: MobileSession, arabic: Boolean, onLanguage: () -> Unit,
    onRefresh: () -> Unit, onAccountSettings: () -> Unit, onLeave: () -> Unit, onApprovals: () -> Unit,
    onPeople: () -> Unit, onDocuments: () -> Unit, onProfile: () -> Unit, onAttendance: () -> Unit,
    onPayroll: () -> Unit, onNotifications: () -> Unit, unread: Int, onDina: () -> Unit,
    onSessionRejected: () -> Unit, onCheckin: (PunchKind) -> Unit, onTeams: () -> Unit,
    onOffice: () -> Unit = {}, onHiring: () -> Unit = {}, onPayrollHr: () -> Unit = {},
    onRequests: () -> Unit = {}, onAdmin: () -> Unit = {}) {
    val toast = remember { SnackbarHostState() }
    val connected = verified.sections.filter {
        verified.homeAllowed &&
            (it == HomeSection.Attendance || it == HomeSection.Documents || it == HomeSection.People ||
                it == HomeSection.Leave || it == HomeSection.Approvals || it == HomeSection.Payroll)
    }
    // Five items at most, so every label fits on a narrow phone. The rest of the
    // permitted sections stay reachable from the list below.
    val inBar = listOf(HomeSection.Attendance, HomeSection.Leave, HomeSection.Payroll,
        HomeSection.Approvals, HomeSection.Documents, HomeSection.People)
        .filter { it in connected }.take(3)
    val destinations = listOf(NavDestination("home", stringResource(R.string.nav_home), "home")) +
        inBar.map { NavDestination(it.key, stringResource(navLabel(it)), it.glyph,
            stringResource(navShortLabel(it))) } +
        NavDestination("account", stringResource(R.string.nav_account), "more")

    var data by remember(verified.workplace) { mutableStateOf<MobileHomeData?>(null) }
    var attempt by remember(verified.workplace) { mutableIntStateOf(0) }
    var loading by remember(verified.workplace) { mutableStateOf(true) }
    var failed by remember(verified.workplace) { mutableStateOf(false) }
    // The greeting uses the person's own first name, as the web does. `/me` carries only an email,
    // so the name is read from the profile once and the greeting stays plain when it is not there.
    var firstName by remember(verified.workplace) { mutableStateOf<String?>(null) }
    LaunchedEffect(verified.workplace, attempt) {
        loading = true
        failed = false
        try {
            val response = session.home()
            when (response.status) {
                200 -> {
                    data = MobileHomeData.parse(response.body, verified.workplace)
                    if (firstName == null && verified.profileAllowed) {
                        firstName = runCatching {
                            MobileProfileItem.parse(session.profile().body, verified.workplace).name
                                .trim().substringBefore(' ').take(40).ifBlank { null }
                        }.getOrNull()
                    }
                }
                401 -> onSessionRejected()
                else -> failed = true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        } finally {
            loading = false
        }
    }

    FiveHrScreenScaffold(
        topBar = {
            FiveHrTopBar(verified.company) {
                FiveHrIconButton("bell",
                    stringResource(R.string.mobile_notifications_title) + if (unread > 0) " (" + unread + ")" else "",
                    onNotifications)
                TextButton(onClick = onLanguage, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(if (arabic) "EN" else stringResource(R.string.review_arabic))
                }
            }
        },
        bottomBar = {
            FiveHrBottomBar(destinations, "home") { id ->
                when (id) {
                    HomeSection.Attendance.key -> if (HomeSection.Attendance in connected) onAttendance()
                    HomeSection.Payroll.key -> if (HomeSection.Payroll in connected) onPayroll()
                    HomeSection.Documents.key -> if (HomeSection.Documents in connected) onDocuments()
                    HomeSection.People.key -> if (HomeSection.People in connected) onPeople()
                    HomeSection.Leave.key -> if (HomeSection.Leave in connected) onLeave()
                    HomeSection.Approvals.key -> if (HomeSection.Approvals in connected) onApprovals()
                    "account" -> onAccountSettings()
                }
            }
        },
        toastHostState = toast,
    ) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(firstName?.let { stringResource(greetingLabel(LocalTime.now().hour)) + ", " + it }
                ?: stringResource(greetingLabel(LocalTime.now().hour)),
                style = FiveHrTheme.textStyles.sectionTitle)
            Text(LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM", fiveHrDateLocale())),
                style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)

            if (!verified.homeAllowed) {
                FiveHrStatePanel(StatePanelState.NoAccess, stringResource(R.string.mobile_home_denied))
            } else if (loading && data == null) {
                FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
            } else if (failed && data == null) {
                FiveHrStatePanel(StatePanelState.Error, stringResource(R.string.mobile_unavailable),
                    onRetry = { attempt++ })
            } else {
                data?.let { home ->
                    TodayCard(home.today, onCheckin)
                    StatTiles(home, onLeave, onPayroll, onDocuments)
                    RecentCard(home, onNotifications)
                }
            }

            if (verified.sections.isNotEmpty()) {
                FiveHrGroupedList(stringResource(R.string.mobile_sections)) {
                    verified.sections.forEach { section ->
                        val action = when (section) {
                            HomeSection.Attendance -> onAttendance
                            HomeSection.Payroll -> onPayroll
                            HomeSection.Documents -> onDocuments
                            HomeSection.People -> onPeople
                            HomeSection.Leave -> onLeave
                            HomeSection.Approvals -> onApprovals
                            HomeSection.Dina -> onDina
                            HomeSection.Teams -> onTeams
                            HomeSection.Settings -> onAccountSettings
                            else -> null
                        }
                        val description = when (section) {
                            HomeSection.Attendance -> R.string.mobile_attendance_read_only
                            HomeSection.Payroll -> R.string.mobile_payroll_mine
                            HomeSection.Documents -> R.string.mobile_documents_read_only
                            HomeSection.People -> R.string.mobile_people_read_only
                            HomeSection.Leave -> R.string.mobile_leave_read_only
                            HomeSection.Approvals -> R.string.mobile_approvals_read_only
                            HomeSection.Dina -> R.string.mobile_dina_section
                            HomeSection.Teams -> R.string.mobile_teams_section
                            HomeSection.Settings -> R.string.mobile_settings_section
                            else -> R.string.mobile_later_slice
                        }
                        FiveHrGroupRow(stringResource(section.label), stringResource(description),
                            onClick = action, start = { FiveGlyph(section.glyph) })
                    }
                }
            }
            // Requests: leave, attendance and payroll asks in one queue, the way the web's
            // requests page gathers them. The row appears when any of the three can be opened.
            if (connected.any { it == HomeSection.Leave || it == HomeSection.Attendance ||
                    it == HomeSection.Payroll }) {
                FiveHrGroupRow(stringResource(R.string.mobile_requests_row),
                    stringResource(R.string.mobile_requests_row_section), onClick = onRequests,
                    start = { FiveGlyph("check") })
            }
            // The office is one shared space every employee walks into, so it sits here rather than
            // in the grant list; its own door decides who may enter and says why when it refuses.
            FiveHrGroupRow(stringResource(R.string.mobile_workplace_title),
                stringResource(R.string.mobile_workplace_section), onClick = onOffice,
                start = { FiveGlyph("office") })
            // Hiring is the recruiter's and the owner's board; an employee never sees the row.
            if (verified.role in setOf("owner", "admin", "hr")) {
                FiveHrGroupRow(stringResource(R.string.mobile_hiring_title),
                    stringResource(R.string.mobile_hiring_section), onClick = onHiring,
                    start = { FiveGlyph("people") })
            }
            if (verified.role in setOf("owner", "admin", "hr", "accountant", "finance")) {
                FiveHrGroupRow(stringResource(R.string.mobile_payroll_hr_title),
                    stringResource(R.string.mobile_payroll_hr_section), onClick = onPayrollHr,
                    start = { FiveGlyph("payroll") })
            }
            // The company's own pages: settings, billing, reports, audit, imports. The hub used to
            // be reachable only from Billing, so an owner never found it. Gated on the settings
            // capability the session carries, never on a role name: a grant can exist without the
            // name, and a name does not prove the grant.
            if (HomeSection.Settings in verified.sections) {
                FiveHrGroupRow(stringResource(R.string.mobile_admin_row),
                    stringResource(R.string.mobile_admin_row_section), onClick = onAdmin,
                    start = { FiveGlyph("settings") })
            }
            if (verified.profileAllowed) {
                FiveSecondaryButton(stringResource(R.string.mobile_profile_title), onProfile, tinted = true)
            }
            FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), onRefresh, tinted = true)
        }
    }
}

@Composable
private fun TodayCard(today: HomeToday?, onCheckin: (PunchKind) -> Unit) {
    val status = when (today?.status) {
        "checked_in" -> stringResource(R.string.mobile_home_checked_in_at, today.checkedInAt ?: "")
        "checked_out" -> stringResource(R.string.mobile_home_checked_out_at, today.checkedOutAt ?: "")
        "pending" -> stringResource(R.string.mobile_home_checkin_pending)
        else -> stringResource(R.string.mobile_home_not_checked_in)
    }
    val next = when (today?.status) {
        "not_started", null -> PunchKind.In
        "checked_in" -> PunchKind.Out
        else -> null
    }
    FiveCard {
        Text(stringResource(R.string.mobile_home_today), style = FiveHrTheme.textStyles.smallBold,
            color = FiveHrTheme.colors.textQuiet)
        Text(status, style = FiveHrTheme.textStyles.itemTitle.copy(fontWeight = FontWeight.SemiBold))
        if (next != null) {
            FivePrimaryButton(
                stringResource(if (next == PunchKind.In) R.string.mobile_attendance_check_in else R.string.mobile_attendance_check_out),
                { onCheckin(next) })
            Text(stringResource(R.string.mobile_home_checkin_helper), style = FiveHrTheme.textStyles.small,
                color = FiveHrTheme.colors.textQuiet, modifier = Modifier.fillMaxWidth())
        } else {
            Text(stringResource(R.string.mobile_attendance_done_today), style = FiveHrTheme.textStyles.small,
                color = FiveHrTheme.colors.textQuiet)
        }
    }
}

/** The four numbers the web's Home shows, in its two-column grid. */
private data class StatTileData(val label: String, val value: String, val sub: String, val action: () -> Unit)

@Composable
private fun StatTiles(home: MobileHomeData, onLeave: () -> Unit, onPayroll: () -> Unit, onDocuments: () -> Unit) {
    val tiles = mutableListOf<StatTileData>()
    home.leaveBalance?.let { balance ->
        tiles += StatTileData(stringResource(R.string.mobile_home_leave_balance),
            fiveHrQuantityString(R.plurals.mobile_home_days, balance.remaining, balance.remaining),
            stringResource(R.string.mobile_home_of_allowance, balance.allowance, balance.name),
            onLeave)
    }
    home.latestPayslip?.let { payslip ->
        tiles += StatTileData(stringResource(R.string.mobile_home_latest_payslip),
            monthLabel(payslip.period),
            payslip.paidAt?.let { stringResource(R.string.mobile_home_paid_on, shortDate(it)) }
                ?: stringResource(R.string.mobile_home_none_yet),
            onPayroll)
    }
    home.documents?.let { documents ->
        tiles += StatTileData(stringResource(R.string.mobile_home_documents), documents.count.toString(),
            if (documents.expiring > 0) stringResource(R.string.mobile_home_expiring_soon, documents.expiring)
            else stringResource(R.string.mobile_home_all_valid),
            onDocuments)
    }
    home.pendingRequests?.let { pending ->
        tiles += StatTileData(stringResource(R.string.mobile_home_requests), pending.toString(),
            if (pending > 0) stringResource(R.string.mobile_home_pending)
            else stringResource(R.string.mobile_home_nothing_pending),
            onLeave)
    }
    if (tiles.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        tiles.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { tile ->
                    StatTile(tile.label, tile.value, tile.sub, tile.action, Modifier.weight(1f))
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, sub: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.clip(FiveHrTheme.shapes.card).background(FiveHrTheme.colors.surface)
        .clickable(role = Role.Button, onClick = onClick).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = FiveHrTheme.textStyles.smallBold, color = FiveHrTheme.colors.textQuiet,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, style = FiveHrTheme.textStyles.sectionTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(sub, style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun RecentCard(home: MobileHomeData, onNotifications: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.mobile_home_recent), Modifier.weight(1f),
                style = FiveHrTheme.textStyles.itemTitle.copy(fontWeight = FontWeight.SemiBold))
            TextButton(onClick = onNotifications) { Text(stringResource(R.string.mobile_home_see_all)) }
        }
        if (home.recent.isEmpty()) {
            FiveCard { Text(stringResource(R.string.mobile_home_nothing_recent), style = FiveHrTheme.textStyles.small,
                color = FiveHrTheme.colors.textQuiet) }
        } else {
            Column(Modifier.fillMaxWidth().clip(FiveHrTheme.shapes.card)
                .background(FiveHrTheme.colors.surface).padding(horizontal = 16.dp)) {
                home.recent.forEachIndexed { index, row ->
                    if (index > 0) HorizontalDivider(color = FiveHrTheme.colors.lineRow)
                    Column(Modifier.fillMaxWidth().heightIn(min = FiveHrSpacing.RowMinHeight)
                        .clickable(role = Role.Button, onClick = onNotifications).padding(vertical = 10.dp)) {
                        Text(row.title, style = FiveHrTheme.textStyles.itemTitle.copy(fontWeight = FontWeight.SemiBold))
                        row.body?.let {
                            Text(it, style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

/** "2026-11" reads as "November" on the tile, the same word the web shows. */
@Composable
internal fun monthLabel(period: String): String = runCatching {
    java.time.YearMonth.parse(period).month.getDisplayName(java.time.format.TextStyle.FULL, fiveHrDateLocale())
}.getOrDefault(period)

/** "2026-11-30" reads as "30 Nov". */
@Composable
internal fun shortDate(value: String): String = runCatching {
    LocalDate.parse(value).format(DateTimeFormatter.ofPattern("d MMM", fiveHrDateLocale()))
}.getOrDefault(value)
