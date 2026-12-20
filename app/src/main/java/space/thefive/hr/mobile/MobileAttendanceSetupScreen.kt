package space.thefive.hr.mobile

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * What a place is made of, on the phone: the places the company checks in at, the checkpoints inside
 * each one, whether the spot is photographed enough to trust, the printed code on the wall, the
 * shifts people work, and the company's working days.
 *
 * Reading only. Setting a place up, moving a pin, photographing a spot and editing the week are the
 * web's setup screens: a phone is the wrong place to place a pin on a map, and the screen says so
 * rather than pretending the buttons are missing by mistake.
 */
@Composable
internal fun MobileAttendanceSetupScreen(api: AttendanceApi, workplace: String, onBack: () -> Unit,
    onSessionRejected: () -> Unit) {
    var tab by remember(workplace) { mutableIntStateOf(0) }
    var setup by remember(workplace) { mutableStateOf<AttendanceSetup?>(null) }
    var shifts by remember(workplace) { mutableStateOf<AttendanceShifts?>(null) }
    var workingDays by remember(workplace) { mutableStateOf<AttendanceWorkingDays?>(null) }
    var openPlace by remember(workplace) { mutableStateOf<AttendancePlace?>(null) }
    var attempt by remember(workplace) { mutableIntStateOf(0) }
    var loading by remember(workplace) { mutableStateOf(true) }
    var error by remember(workplace) { mutableIntStateOf(0) }
    val scroll = rememberScrollState()
    val context = LocalContext.current

    LaunchedEffect(workplace, tab, attempt) {
        loading = true
        error = 0
        try {
            val response = when (tab) {
                1 -> api.shifts()
                2 -> api.workingDays()
                else -> api.setup()
            }
            when (response.status) {
                200 -> when (tab) {
                    1 -> shifts = AttendanceShifts.parse(response.body, workplace)
                    2 -> workingDays = AttendanceWorkingDays.parse(response.body, workplace)
                    else -> setup = AttendanceSetup.parse(response.body, workplace)
                }
                401 -> onSessionRejected()
                403 -> error = R.string.mobile_access_denied
                429 -> error = R.string.mobile_rate_limited
                else -> error = R.string.mobile_unavailable
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = R.string.mobile_unavailable
        } finally {
            loading = false
        }
    }

    BackHandler { onBack() }
    FiveHrScreenScaffold(topBar = {
        FiveHrTopBar(stringResource(R.string.att2_setup_title), onBack)
    }, bottomBar = {}, toastHostState = remember { SnackbarHostState() }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            FiveHrSegmentedControl(listOf(stringResource(R.string.att2_setup_places),
                stringResource(R.string.att2_setup_shifts), stringResource(R.string.att2_setup_days)),
                tab, { tab = it })
            if (loading) {
                FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
            } else if (error != 0) {
                FiveHrStatePanel(
                    if (error == R.string.mobile_access_denied) StatePanelState.NoAccess else StatePanelState.Error,
                    stringResource(error),
                    onRetry = if (error == R.string.mobile_access_denied) null else {{ attempt++ }})
            } else when (tab) {
                1 -> {
                    val rows = shifts?.shifts ?: emptyList()
                    if (rows.isEmpty()) FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.att2_setup_no_shifts))
                    else FiveHrGroupedList(stringResource(R.string.att2_setup_shifts)) {
                        rows.forEach { shift ->
                            FiveHrGroupRow(shift.name, shift.start + " \u2013 " + shift.end,
                                metadata = shift.days.map { weekdayLabel(it) }.joinToString(", ") + "  ·  " +
                                    stringResource(R.string.att2_setup_shift_assigned, shift.assigned.toString()),
                                modifier = Modifier.testTag("att2-shift-" + shift.id))
                        }
                    }
                }
                2 -> {
                    val current = workingDays
                    if (current == null) FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.mobile_unavailable))
                    else {
                        FiveHrGroupedList(stringResource(R.string.att2_setup_week)) {
                            attendanceWeekdays.sortedBy { weekdayOrder(it) }.forEach { day ->
                                FiveHrGroupRow(weekdayLabel(day), null,
                                    end = {
                                        FiveHrStatusDot(
                                            stringResource(if (current.week[day] == true) R.string.att2_setup_working
                                            else R.string.att2_setup_off),
                                            if (current.week[day] == true) FiveHrTheme.colors.done
                                            else FiveHrTheme.colors.textQuiet)
                                    })
                            }
                        }
                        if (current.exceptions.isEmpty()) {
                            FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.att2_setup_no_exceptions))
                        } else {
                            FiveHrGroupedList(stringResource(R.string.att2_setup_exceptions)) {
                                current.exceptions.forEach { exception ->
                                    FiveHrGroupRow(dayHeading(exception.date),
                                        exception.note,
                                        end = {
                                            FiveHrStatusDot(
                                                stringResource(if (exception.working) R.string.att2_setup_working
                                                else R.string.att2_setup_off),
                                                if (exception.working) FiveHrTheme.colors.done
                                                else FiveHrTheme.colors.textQuiet)
                                        })
                                }
                            }
                        }
                    }
                }
                else -> {
                    val rows = setup?.places ?: emptyList()
                    if (rows.isEmpty()) FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.att2_setup_no_places))
                    else FiveHrGroupedList(stringResource(R.string.att2_setup_places)) {
                        rows.forEach { place ->
                            FiveHrGroupRow(place.name,
                                stringResource(R.string.att2_setup_checkpoint_count, place.checkpoints.size.toString()),
                                onClick = { openPlace = place },
                                end = {
                                    FiveHrStatusDot(
                                        stringResource(if (place.active) R.string.att2_setup_place_on
                                        else R.string.att2_setup_place_off),
                                        if (place.active) FiveHrTheme.colors.done else FiveHrTheme.colors.textQuiet)
                                },
                                modifier = Modifier.testTag("att2-place-" + place.id))
                        }
                    }
                }
            }
            FiveHrMessage(stringResource(R.string.att2_setup_edit_web))
            FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ })
        }
    }

    openPlace?.let { place ->
        FiveHrBottomSheet(place.name, { openPlace = null }) {
            if (place.checkpoints.isEmpty()) {
                Text(stringResource(R.string.att2_setup_no_checkpoints), style = FiveHrTheme.textStyles.small,
                    color = FiveHrTheme.colors.textQuiet)
            } else {
                Text(stringResource(R.string.att2_setup_checkpoints), style = FiveHrTheme.textStyles.smallBold)
                place.checkpoints.forEach { point ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(point.name, style = FiveHrTheme.textStyles.itemTitle)
                            Text(stringResource(R.string.att2_setup_radius, point.radiusM.toString()),
                                style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                        }
                        FiveHrIconButton("chevron", stringResource(R.string.att2_setup_open_map)) {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(point.mapUri)))
                            }
                        }
                    }
                }
            }
            Text(stringResource(R.string.att2_setup_spot), style = FiveHrTheme.textStyles.smallBold)
            Text(stringResource(if (place.spotReady) R.string.att2_setup_spot_ready else R.string.att2_setup_spot_missing,
                place.spotPhotos.toString()), style = FiveHrTheme.textStyles.small)
            Text(stringResource(R.string.att2_setup_printed), style = FiveHrTheme.textStyles.smallBold)
            Text(if (place.printedActive && place.printedCode != null)
                stringResource(R.string.att2_setup_printed_on, place.printedCode)
            else stringResource(R.string.att2_setup_printed_off), style = FiveHrTheme.textStyles.small)
            FiveSecondaryButton(stringResource(R.string.att_cancel), { openPlace = null },
                modifier = Modifier.fillMaxWidth())
        }
    }
}

private fun weekdayOrder(day: String): Int = listOf("sat", "sun", "mon", "tue", "wed", "thu", "fri").indexOf(day)

@Composable
private fun weekdayLabel(day: String): String = stringResource(when (day) {
    "sun" -> R.string.att2_week_sun
    "mon" -> R.string.att2_week_mon
    "tue" -> R.string.att2_week_tue
    "wed" -> R.string.att2_week_wed
    "thu" -> R.string.att2_week_thu
    "fri" -> R.string.att2_week_fri
    else -> R.string.att2_week_sat
})
