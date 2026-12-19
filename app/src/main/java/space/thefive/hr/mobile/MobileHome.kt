package space.thefive.hr.mobile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/** No preview data is mixed into the connected session. The me endpoint
 * has no metric, activity or approval records; keep those explicitly unavailable. */
@Composable
internal fun MobileHome(verified: VerifiedHome, arabic: Boolean, onLanguage: () -> Unit,
    onRefresh: () -> Unit, onAccountSettings: () -> Unit, onLeave: () -> Unit, onApprovals: () -> Unit, onPeople: () -> Unit, onDocuments: () -> Unit, onProfile: () -> Unit, onAttendance: () -> Unit, onPayroll: () -> Unit,
    onNotifications: () -> Unit, unread: Int, onDina: () -> Unit) {
    val toast = remember { SnackbarHostState() }
    val connected = verified.sections.filter { verified.homeAllowed &&
        (it == HomeSection.Attendance || it == HomeSection.Documents || it == HomeSection.People ||
            it == HomeSection.Leave || it == HomeSection.Approvals || it == HomeSection.Payroll) }
    val destinations = listOf(NavDestination("home", stringResource(R.string.preview_home), "home")) +
        connected.map { NavDestination(it.key, stringResource(it.label), it.glyph) } +
        NavDestination("account", stringResource(R.string.foundation_account_settings), "more")
    FiveHrScreenScaffold(
        topBar = { FiveHrTopBar(verified.company) {
            FiveHrIconButton("bell",
                stringResource(R.string.mobile_notifications_title) + if(unread > 0) " (" + unread + ")" else "",
                onNotifications)
            TextButton(onClick = onLanguage, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (arabic) "EN" else stringResource(R.string.review_arabic))
            }
        } },
        bottomBar = { FiveHrBottomBar(destinations, "home") { id ->
            when(id) {
                HomeSection.Attendance.key -> if(HomeSection.Attendance in connected) onAttendance()
                HomeSection.Payroll.key -> if(HomeSection.Payroll in connected) onPayroll()
                HomeSection.Documents.key -> if(HomeSection.Documents in connected) onDocuments()
                HomeSection.People.key -> if(HomeSection.People in connected) onPeople()
                HomeSection.Leave.key -> if(HomeSection.Leave in connected) onLeave()
                HomeSection.Approvals.key -> if(HomeSection.Approvals in connected) onApprovals()
                "account" -> onAccountSettings()
            }
        } }, toastHostState = toast,
    ) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.review_greeting), style = FiveHrTheme.textStyles.screenTitle)
            FiveCard {
                Text(verified.email, style = FiveHrTheme.textStyles.itemTitle)
                Text(verified.company)
                Text(stringResource(R.string.profile_role) + ": " + stringResource(verified.roleLabel))
                Text(stringResource(R.string.mobile_verified))
            }
            if (verified.profileAllowed) {
                FiveHrGroupedList {
                    FiveHrGroupRow(stringResource(R.string.mobile_profile_title), onClick = onProfile,
                        start = { FiveGlyph("people") })
                }
            }
            if (verified.homeAllowed) {
                FiveCard {
                    Text(stringResource(R.string.preview_home), style = FiveHrTheme.textStyles.sectionTitle)
                    Text(stringResource(R.string.mobile_metrics_pending), style = FiveHrTheme.textStyles.small)
                }
                if (verified.sections.isNotEmpty()) {
                    FiveHrGroupedList(stringResource(R.string.mobile_sections)) {
                        verified.sections.forEach { section ->
                            val action = when(section) {
                                HomeSection.Attendance -> onAttendance
                                HomeSection.Payroll -> onPayroll
                                HomeSection.Documents -> onDocuments
                                HomeSection.People -> onPeople
                                HomeSection.Leave -> onLeave
                                HomeSection.Approvals -> onApprovals
                                HomeSection.Dina -> onDina
                                else -> null
                            }
                            val description = when(section) {
                                HomeSection.Attendance -> R.string.mobile_attendance_read_only
                                HomeSection.Payroll -> R.string.mobile_payroll_mine
                                HomeSection.Documents -> R.string.mobile_documents_read_only
                                HomeSection.People -> R.string.mobile_people_read_only
                                HomeSection.Leave -> R.string.mobile_leave_read_only
                                HomeSection.Approvals -> R.string.mobile_approvals_read_only
                                HomeSection.Dina -> R.string.mobile_dina_section
                                else -> R.string.mobile_later_slice
                            }
                            FiveHrGroupRow(stringResource(section.label),
                                stringResource(description),
                                onClick = action,
                                start = { FiveGlyph(section.glyph) })
                        }
                    }
                } else {
                    FiveCard { Text(stringResource(R.string.mobile_no_sections)) }
                }
            } else {
                FiveHrStatePanel(StatePanelState.NoAccess, stringResource(R.string.mobile_home_denied))
            }
            FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), onRefresh, tinted = true)
        }
    }
}
