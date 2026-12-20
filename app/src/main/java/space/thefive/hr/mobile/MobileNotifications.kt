package space.thefive.hr.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/** The caller's own inbox: All and Unread, mark one read by opening it, and mark
 * all read. A row's link opens the screen it points at only when this build has it. */
@Composable
internal fun MobileNotifications(session: MobileSession, workplace: String, userId: String,
    onBack: () -> Unit, onOpenSection: (HomeSection) -> Unit, onSessionRejected: () -> Unit,
    onOpenRequests: (RequestsRoute) -> Unit = {}) {
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }
    val now = remember { Instant.now() }
    var attempt by remember(workplace, userId) { mutableIntStateOf(0) }
    var tab by remember(workplace, userId) { mutableIntStateOf(0) }
    var list by remember(workplace, userId, attempt, tab) { mutableStateOf<NotificationList?>(null) }
    var loading by remember(workplace, userId, attempt, tab) { mutableStateOf(true) }
    var error by remember(workplace, userId, attempt, tab) { mutableIntStateOf(0) }
    var marking by remember(workplace, userId) { mutableStateOf(false) }
    var opened by remember(workplace, userId) { mutableStateOf<NotificationRow?>(null) }

    LaunchedEffect(workplace, userId, attempt, tab) {
        loading = true
        error = 0
        try {
            val response = session.notifications(if(tab == 1) "unread" else "all")
            when(response.status) {
                200 -> list = NotificationList.parse(response.body, workplace)
                401 -> onSessionRejected()
                403 -> error = R.string.mobile_access_denied
                429 -> error = R.string.mobile_rate_limited
                else -> error = R.string.mobile_notifications_failed
            }
        } catch(e: CancellationException) { throw e }
        catch(_: Exception) { error = R.string.mobile_notifications_failed }
        finally { loading = false }
    }

    fun markAll() {
        if(marking) return
        marking = true
        scope.launch {
            try {
                val response = session.markAllNotificationsRead()
                when(response.status) {
                    200 -> attempt++
                    401 -> onSessionRejected()
                    429 -> error = R.string.mobile_rate_limited
                    else -> error = R.string.mobile_notifications_save_failed
                }
            } catch(e: CancellationException) { throw e }
            catch(_: Exception) { error = R.string.mobile_notifications_save_failed }
            finally { marking = false }
        }
    }

    fun open(row: NotificationRow) {
        opened = row
        if(row.read) return
        scope.launch {
            try {
                val response = session.markNotificationRead(row.id)
                when(response.status) {
                    200 -> attempt++
                    401 -> onSessionRejected()
                    // A failed mark leaves the row unread; the list still shows it.
                }
            } catch(e: CancellationException) { throw e }
            catch(_: Exception) { }
        }
    }

    val toast = remember { SnackbarHostState() }
    BackHandler { onBack() }
    FiveHrScreenScaffold(
        topBar = { FiveHrTopBar(stringResource(R.string.mobile_notifications_title), onBack = onBack) {
            FiveHrTopBarAction(stringResource(R.string.mobile_notifications_mark_all), { markAll() },
                enabled = (list?.unread ?: 0) > 0 && !marking)
        } },
        bottomBar = {},
        toastHostState = toast,
    ) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val unread = list?.unread ?: 0
            FiveHrTabs(listOf(
                stringResource(R.string.mobile_notifications_all),
                stringResource(R.string.mobile_notifications_unread) + if(unread > 0) " (" + unread + ")" else "",
            ), tab) { tab = it }
            when {
                loading -> FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_notifications_loading))
                error != 0 -> FiveHrStatePanel(StatePanelState.Error, stringResource(error))
                else -> {
                    val current = list
                    if(current == null || current.rows.isEmpty()) {
                        FiveHrStatePanel(StatePanelState.Zero, stringResource(R.string.mobile_notifications_empty))
                    } else {
                        val today = LocalDate.now(zone)
                        val groups = listOf(
                            stringResource(R.string.mobile_notifications_today) to current.rows.filter {
                                notificationIsToday(it.createdAt, today, zone) },
                            stringResource(R.string.mobile_notifications_earlier) to current.rows.filter {
                                !notificationIsToday(it.createdAt, today, zone) },
                        )
                        groups.forEach { (title, rows) ->
                            if(rows.isNotEmpty()) {
                                FiveHrGroupedList(title) {
                                    rows.forEach { row ->
                                        FiveHrGroupRow(row.title, row.body, onClick = { open(row) },
                                            start = { FiveGlyph("bell") },
                                            end = { if(!row.read) FiveHrUnreadDot(stringResource(R.string.mobile_notifications_unread)) },
                                            metadata = notificationAge(row.createdAt, now, zone))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    opened?.let { row ->
        FiveHrBottomSheet(row.title, onDismiss = { opened = null }) {
            Text(row.title, style = FiveHrTheme.textStyles.itemTitle)
            row.body?.let { Text(it) }
            Text(notificationAge(row.createdAt, now, zone), style = FiveHrTheme.textStyles.small)
            val request = requestsRouteFor(row.link)
            if (request != null) {
                FiveSecondaryButton(stringResource(R.string.mobile_notifications_open), onClick = {
                    opened = null
                    onOpenRequests(request)
                })
            } else notificationTarget(row.link)?.let { section ->
                FiveSecondaryButton(stringResource(R.string.mobile_notifications_open), onClick = {
                    opened = null
                    onOpenSection(section)
                })
            }
        }
    }
}
