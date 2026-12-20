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
import kotlinx.coroutines.launch
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * Check-in setup on the phone, with the writing the web does: a place added and renamed, a
 * checkpoint pin dragged on a pad and given a radius, the spot photographed from the phone's own
 * camera, the printed code turned on and handed to the printer, the working week changed, a day
 * excepted, and a shift given to people.
 */
@Composable
internal fun MobileAttendanceSetupScreen(api: AttendanceApi, workplace: String, onBack: () -> Unit,
    onSessionRejected: () -> Unit) {
    var tab by remember(workplace) { mutableIntStateOf(0) }
    var setup by remember(workplace) { mutableStateOf<AttendanceSetup?>(null) }
    var shifts by remember(workplace) { mutableStateOf<AttendanceShifts?>(null) }
    var workingDays by remember(workplace) { mutableStateOf<AttendanceWorkingDays?>(null) }
    var attempt by remember(workplace) { mutableIntStateOf(0) }
    var loading by remember(workplace) { mutableStateOf(true) }
    var error by remember(workplace) { mutableIntStateOf(0) }
    var placeSheet by remember(workplace) { mutableStateOf<AttendancePlace?>(null) }
    var renamePlace by remember(workplace) { mutableStateOf<AttendancePlace?>(null) }
    var newPlace by remember(workplace) { mutableStateOf(false) }
    var pinEditor by remember(workplace) { mutableStateOf<Pair<AttendancePlace, AttendanceCheckpoint?>?>(null) }
    var spotFor by remember(workplace) { mutableStateOf<AttendancePlace?>(null) }
    var qrFor by remember(workplace) { mutableStateOf<AttendancePlace?>(null) }
    var assignFor by remember(workplace) { mutableStateOf<AttendanceShift?>(null) }
    var exceptionForm by remember(workplace) { mutableStateOf(false) }
    var weekDraft by remember(workplace) { mutableStateOf<Map<String, String>?>(null) }
    var weekPickerDay by remember(workplace) { mutableStateOf<String?>(null) }
    var closingPlace by remember(workplace) { mutableStateOf<AttendancePlace?>(null) }
    val scroll = rememberScrollState()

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
                        .also { weekDraft = it.week }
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
                    if (rows.isEmpty()) {
                        FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.att2_setup_no_shifts))
                    } else FiveHrGroupedList(stringResource(R.string.att2_setup_shifts)) {
                        rows.forEach { shift ->
                            FiveHrGroupRow(shift.name, shift.start + " \u2013 " + shift.end,
                                onClick = { assignFor = shift },
                                metadata = shift.days.map { weekdayLabel(it) }.joinToString(", ") + "  ·  " +
                                    stringResource(R.string.att2_setup_shift_assigned, shift.assigned.toString()),
                                modifier = Modifier.testTag("att2-shift-" + shift.id))
                        }
                    }
                }
                2 -> {
                    val current = workingDays
                    val draft = weekDraft
                    if (current == null || draft == null) {
                        FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.mobile_unavailable))
                    } else {
                        FiveHrGroupedList(stringResource(R.string.att2_setup_week)) {
                            attendanceWeekdays.sortedBy { weekdayOrder(it) }.forEach { day ->
                                FiveHrGroupRow(weekdayLabel(day),
                                    subtitle = stringResource(weekStateLabel(draft[day] ?: "inherits")),
                                    onClick = { weekPickerDay = day },
                                    modifier = Modifier.testTag("att2-week-" + day))
                            }
                        }
                        WeekSaveButton(api = api, workplace = workplace, draft = draft, saved = current.week,
                            onSaved = { saved -> workingDays = current.copy(week = saved); weekDraft = saved },
                            onSessionRejected = onSessionRejected)
                        // The web stores no list of exception days; what it shows is the next seven
                        // dates with their own state and counts, so that is what this screen shows.
                        if (current.preview.isEmpty()) {
                            FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.att2_setup_no_preview))
                        } else {
                            FiveHrGroupedList(stringResource(R.string.att2_preview_title)) {
                                current.preview.forEach { day ->
                                    FiveHrGroupRow(dayHeading(day.date),
                                        subtitle = stringResource(previewStateLabel(day.state)),
                                        metadata = previewCounts(day))
                                }
                            }
                        }
                    }
                }
                else -> {
                    val rows = setup?.places ?: emptyList()
                    if (rows.isEmpty()) {
                        FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.att2_setup_no_places))
                    } else FiveHrGroupedList(stringResource(R.string.att2_setup_places)) {
                        rows.forEach { place ->
                            FiveHrGroupRow(place.name,
                                stringResource(R.string.att2_setup_checkpoint_count, place.checkpoints.size.toString()),
                                onClick = { placeSheet = place },
                                end = {
                                    FiveHrStatusDot(
                                        stringResource(if (place.active) R.string.att2_setup_place_on
                                        else R.string.att2_setup_place_off),
                                        if (place.active) FiveHrTheme.colors.done else FiveHrTheme.colors.textQuiet)
                                },
                                modifier = Modifier.testTag("att2-place-" + place.id))
                        }
                    }
                    FivePrimaryButton(stringResource(R.string.att2_place_add), { newPlace = true },
                        modifier = Modifier.fillMaxWidth())
                }
            }
            FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ })
        }
    }

    if (newPlace || renamePlace != null) {
        PlaceEditorSheet(api = api, workplace = workplace, place = renamePlace,
            onDismiss = { newPlace = false; renamePlace = null },
            onSaved = { newPlace = false; renamePlace = null; attempt++ },
            onSessionRejected = onSessionRejected)
    }
    placeSheet?.let { place ->
        // The place sheet is also where its checkpoints, spot and printed code live.
        FiveHrBottomSheet(place.name, { placeSheet = null }) {
            if (place.checkpoints.isEmpty()) {
                Text(stringResource(R.string.att2_setup_no_checkpoints), style = FiveHrTheme.textStyles.small,
                    color = FiveHrTheme.colors.textQuiet)
            } else {
                Text(stringResource(R.string.att2_setup_checkpoints), style = FiveHrTheme.textStyles.smallBold)
                place.checkpoints.forEach { point ->
                    FiveHrGroupRow(point.name, stringResource(R.string.att2_setup_radius, point.radiusM.toString()),
                        onClick = { pinEditor = place to point })
                }
            }
            FiveSecondaryButton(stringResource(R.string.att2_checkpoint_add),
                { pinEditor = place to null }, modifier = Modifier.fillMaxWidth())
            FiveSecondaryButton(stringResource(R.string.att2_spot_photograph),
                { spotFor = place }, modifier = Modifier.fillMaxWidth())
            Text(stringResource(if (place.spotReady) R.string.att2_setup_spot_ready
            else R.string.att2_setup_spot_missing, place.spotPhotos.toString()),
                style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
            FiveSecondaryButton(stringResource(R.string.att2_qr_open),
                { qrFor = place }, modifier = Modifier.fillMaxWidth())
            FiveSecondaryButton(stringResource(R.string.att2_place_rename), {
                renamePlace = place
                placeSheet = null
            }, modifier = Modifier.fillMaxWidth())
            FiveHrDangerAction(label = stringResource(R.string.att2_place_close),
                onClick = { closingPlace = place })
            FiveSecondaryButton(stringResource(R.string.att_cancel), { placeSheet = null },
                modifier = Modifier.fillMaxWidth())
        }
    }
    pinEditor?.let { (place, point) ->
        CheckpointEditorSheet(api = api, workplace = workplace, place = place, point = point,
            onDismiss = { pinEditor = null },
            onSaved = { pinEditor = null; attempt++ },
            onDeleted = { pinEditor = null; attempt++ },
            onSessionRejected = onSessionRejected)
    }
    spotFor?.let { place ->
        FiveHrBottomSheet(stringResource(R.string.att2_spot_title), { spotFor = null }) {
            SpotCamera(onCaptured = { bytes ->
                onSpotPhoto(api, workplace, place, bytes, onDone = { spotFor = null; attempt++ },
                    onSessionRejected = onSessionRejected)
            }, onCancel = { spotFor = null })
        }
    }
    qrFor?.let { place ->
        PrintedQrSheet(api = api, workplace = workplace, place = place, onDismiss = { qrFor = null },
            onChanged = { qrFor = null; attempt++ }, onSessionRejected = onSessionRejected)
    }
    assignFor?.let { shift ->
        ShiftAssignSheet(api = api, workplace = workplace, shift = shift, onDismiss = { assignFor = null },
            onSaved = { assignFor = null; attempt++ }, onSessionRejected = onSessionRejected)
    }
    val pickingDay = weekPickerDay
    if (pickingDay != null) {
        val draft = weekDraft
        WeekDayPicker(pickingDay, draft?.get(pickingDay) ?: "inherits",
            onPick = { state ->
                weekDraft = draft?.toMutableMap()?.also { it[pickingDay] = state }
                weekPickerDay = null
            },
            onDismiss = { weekPickerDay = null })
    }
    if (exceptionForm) {
        ExceptionSheet(api = api, workplace = workplace, onDismiss = { exceptionForm = false },
            onSaved = { exceptionForm = false; attempt++ }, onSessionRejected = onSessionRejected)
    }
    closingPlace?.let { place ->
        FiveHrDangerConfirm(title = stringResource(R.string.att2_place_close),
            question = stringResource(R.string.att2_place_close_question, place.name),
            confirmLabel = stringResource(R.string.att2_place_close),
            keepLabel = stringResource(R.string.att_cancel),
            onKeep = { closingPlace = null },
            onConfirm = {
                closingPlace = null
                onArchivePlace(api, workplace, place, onDone = { placeSheet = null; attempt++ },
                    onSessionRejected = onSessionRejected)
            })
    }
}

@Composable
private fun PlaceEditorSheet(api: AttendanceApi, workplace: String, place: AttendancePlace?,
    onDismiss: () -> Unit, onSaved: () -> Unit, onSessionRejected: () -> Unit) {
    var name by remember(place?.id) { mutableStateOf(place?.name ?: "") }
    var busy by remember { mutableStateOf(false) }
    var failure by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    FiveHrBottomSheet(stringResource(if (place == null) R.string.att2_place_add else R.string.att2_place_rename),
        onDismiss) {
        FiveField(stringResource(R.string.att2_place_name), name, { name = it.take(80) })
        if (failure != 0) Text(stringResource(failure), color = FiveHrTheme.colors.failed,
            style = FiveHrTheme.textStyles.small)
        FivePrimaryButton(stringResource(R.string.att2_save), {
            if (!busy) {
                busy = true
                failure = 0
                scope.launch {
                    try {
                        val response = api.savePlace(placeBody(place?.id, name))
                        when (response.status) {
                            200, 201, 204 -> onSaved()
                            401 -> onSessionRejected()
                            403 -> failure = R.string.mobile_access_denied
                            409 -> failure = R.string.att2_place_name_taken
                            else -> failure = R.string.att2_save_failed
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        failure = R.string.att2_save_failed
                    } finally {
                        busy = false
                    }
                }
            }
        }, modifier = Modifier.fillMaxWidth(), enabled = name.isNotBlank(),
            disabledReason = stringResource(R.string.att2_place_name),
            status = if (busy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
        FiveSecondaryButton(stringResource(R.string.att_cancel), onDismiss, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun CheckpointEditorSheet(api: AttendanceApi, workplace: String, place: AttendancePlace,
    point: AttendanceCheckpoint?, onDismiss: () -> Unit, onSaved: () -> Unit, onDeleted: () -> Unit,
    onSessionRejected: () -> Unit) {
    var name by remember(point?.id) { mutableStateOf(point?.name ?: "") }
    var lat by remember(point?.id) { mutableDoubleStateOf(point?.lat ?: 0.0) }
    var lng by remember(point?.id) { mutableDoubleStateOf(point?.lng ?: 0.0) }
    var radius by remember(point?.id) { mutableStateOf((point?.radiusM ?: 120).toString()) }
    var busy by remember { mutableStateOf(false) }
    var failure by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val radiusValue = radius.toIntOrNull()

    FiveHrBottomSheet(stringResource(if (point == null) R.string.att2_checkpoint_add
    else R.string.att2_checkpoint_move), onDismiss) {
        FiveField(stringResource(R.string.att2_checkpoint_name), name, { name = it.take(80) })
        AttendancePinPicker(lat, lng, { newLat, newLng -> lat = newLat; lng = newLng })
        FiveField(stringResource(R.string.att2_checkpoint_radius), radius,
            { radius = it.filter { c -> c.isDigit() }.take(4) },
            hint = stringResource(R.string.att2_checkpoint_radius_hint),
            error = if (radiusValue != null && radiusValue in 20..2000) null
            else stringResource(R.string.att2_checkpoint_radius_invalid))
        Text(stringResource(R.string.att2_pin_value, lat.toString().take(8), lng.toString().take(8)),
            style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
        if (failure != 0) Text(stringResource(failure), color = FiveHrTheme.colors.failed,
            style = FiveHrTheme.textStyles.small)
        FivePrimaryButton(stringResource(R.string.att2_save), {
            if (!busy) {
                busy = true
                failure = 0
                scope.launch {
                    try {
                        val response = api.saveCheckpoint(place.id,
                            checkpointBody(point?.id, name, lat, lng, radiusValue ?: 0))
                        when (response.status) {
                            200, 201, 204 -> onSaved()
                            401 -> onSessionRejected()
                            403 -> failure = R.string.mobile_access_denied
                            else -> failure = R.string.att2_save_failed
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        failure = R.string.att2_save_failed
                    } finally {
                        busy = false
                    }
                }
            }
        }, modifier = Modifier.fillMaxWidth(),
            enabled = name.isNotBlank() && radiusValue != null && radiusValue in 20..2000,
            disabledReason = stringResource(R.string.att2_checkpoint_required),
            status = if (busy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
        if (point != null) {
            FiveHrDangerAction(label = stringResource(R.string.att2_checkpoint_delete), onClick = {
                if (!busy) {
                    busy = true
                    scope.launch {
                        try {
                            val response = api.deleteCheckpoint(place.id, point.id)
                            if (response.status == 401) onSessionRejected()
                            else if (response.status in 200..204) onDeleted()
                            else failure = R.string.att2_save_failed
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            failure = R.string.att2_save_failed
                        } finally {
                            busy = false
                        }
                    }
                }
            })
        }
        FiveSecondaryButton(stringResource(R.string.att_cancel), onDismiss, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun PrintedQrSheet(api: AttendanceApi, workplace: String, place: AttendancePlace,
    onDismiss: () -> Unit, onChanged: () -> Unit, onSessionRejected: () -> Unit) {
    val context = LocalContext.current
    var printed by remember(place.id) { mutableStateOf<PrintedQr?>(null) }
    var busy by remember { mutableStateOf(false) }
    var failure by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    fun send(active: Boolean) {
        if (busy) return
        busy = true
        failure = 0
        scope.launch {
            try {
                val response = api.printedQr(place.id,
                    org.json.JSONObject().put("active", active).toString())
                when (response.status) {
                    200, 201 -> {
                        printed = PrintedQr.parse(response.body, workplace)
                        onChanged()
                    }
                    401 -> onSessionRejected()
                    403 -> failure = R.string.mobile_access_denied
                    else -> failure = R.string.att2_save_failed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failure = R.string.att2_save_failed
            } finally {
                busy = false
            }
        }
    }

    FiveHrBottomSheet(stringResource(R.string.att2_setup_printed), onDismiss) {
        val code = printed?.code ?: place.printedCode
        val active = printed?.active ?: place.printedActive
        if (code != null) {
            Text(code, style = FiveHrTheme.textStyles.screenTitle, color = FiveHrTheme.colors.ink)
            Text(stringResource(if (active) R.string.att2_setup_printed_on else R.string.att2_setup_printed_off,
                code), style = FiveHrTheme.textStyles.small)
        } else {
            Text(stringResource(R.string.att2_qr_none), style = FiveHrTheme.textStyles.small,
                color = FiveHrTheme.colors.textQuiet)
        }
        if (failure != 0) Text(stringResource(failure), color = FiveHrTheme.colors.failed,
            style = FiveHrTheme.textStyles.small)
        FivePrimaryButton(stringResource(if (active) R.string.att2_qr_turn_off else R.string.att2_qr_turn_on),
            { send(!active) }, modifier = Modifier.fillMaxWidth(),
            status = if (busy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
        val sheet = printed?.imageUrl
        if (sheet != null) {
            // The printable sheet is a page the system can print; the phone hands it over.
            FiveSecondaryButton(stringResource(R.string.att2_qr_print), {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(sheet))) }
            }, modifier = Modifier.fillMaxWidth())
        }
        FiveSecondaryButton(stringResource(R.string.att_cancel), onDismiss, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun ShiftAssignSheet(api: AttendanceApi, workplace: String, shift: AttendanceShift,
    onDismiss: () -> Unit, onSaved: () -> Unit, onSessionRejected: () -> Unit) {
    var people by remember(shift.id) { mutableStateOf<ShiftPeople?>(null) }
    var chosen by remember(shift.id) { mutableStateOf<Set<String>>(emptySet()) }
    var loading by remember(shift.id) { mutableStateOf(true) }
    var failure by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var query by remember(shift.id) { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    LaunchedEffect(shift.id) {
        loading = true
        try {
            val response = api.shiftPeople(shift.id)
            when (response.status) {
                200 -> ShiftPeople.parse(response.body, workplace, shift.id).let {
                    people = it
                    chosen = it.people.filter { person -> person.assigned }.map { it.employeeId }.toSet()
                }
                401 -> onSessionRejected()
                403 -> failure = R.string.mobile_access_denied
                else -> failure = R.string.mobile_unavailable
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failure = R.string.mobile_unavailable
        } finally {
            loading = false
        }
    }

    FiveHrBottomSheet(shift.name, onDismiss) {
        Text(stringResource(R.string.att2_shift_assign_hint, shift.start + " \u2013 " + shift.end),
            style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
        FiveField(stringResource(R.string.att2_person_search), query, { query = it })
        if (loading) {
            FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
        } else if (failure != 0) {
            Text(stringResource(failure), color = FiveHrTheme.colors.failed, style = FiveHrTheme.textStyles.small)
        } else {
            val rows = people?.people?.filter {
                query.isBlank() || it.name.contains(query.trim(), true)
            } ?: emptyList()
            if (rows.isEmpty()) {
                Text(stringResource(R.string.att2_person_empty), style = FiveHrTheme.textStyles.small)
            } else FiveHrGroupedList(stringResource(R.string.att2_shift_people)) {
                rows.forEach { person ->
                    FiveHrToggleRow(person.name, person.employeeId in chosen) { on ->
                        chosen = if (on) chosen + person.employeeId else chosen - person.employeeId
                    }
                }
            }
        }
        FivePrimaryButton(stringResource(R.string.att2_shift_assign_save), {
            if (!busy) {
                busy = true
                failure = 0
                scope.launch {
                    try {
                        val response = api.assignShift(shift.id, shiftAssignBody(chosen.toList()))
                        when (response.status) {
                            200, 201, 204 -> onSaved()
                            401 -> onSessionRejected()
                            403 -> failure = R.string.mobile_access_denied
                            else -> failure = R.string.att2_save_failed
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        failure = R.string.att2_save_failed
                    } finally {
                        busy = false
                    }
                }
            }
        }, modifier = Modifier.fillMaxWidth(), enabled = chosen.isNotEmpty() && !loading,
            disabledReason = stringResource(R.string.att2_shift_assign_empty),
            status = if (busy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
        FiveSecondaryButton(stringResource(R.string.att_cancel), onDismiss, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun ExceptionSheet(api: AttendanceApi, workplace: String, onDismiss: () -> Unit,
    onSaved: () -> Unit, onSessionRejected: () -> Unit) {
    var date by remember { mutableStateOf(java.time.LocalDate.now().toString()) }
    var working by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var failure by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val dateOk = attendanceDayPattern.matches(date)

    FiveHrBottomSheet(stringResource(R.string.att2_exception_add), onDismiss) {
        FiveField(stringResource(R.string.att2_form_date), date, { date = it.take(10) },
            hint = stringResource(R.string.att2_form_date_hint),
            error = if (dateOk) null else stringResource(R.string.att2_form_date_invalid))
        FiveHrToggleRow(stringResource(R.string.att2_exception_working), working) { working = it }
        FiveHrTextareaField(stringResource(R.string.att2_exception_note), note, { note = it.take(120) })
        if (failure != 0) Text(stringResource(failure), color = FiveHrTheme.colors.failed,
            style = FiveHrTheme.textStyles.small)
        FivePrimaryButton(stringResource(R.string.att2_save), {
            if (!busy) {
                busy = true
                failure = 0
                scope.launch {
                    try {
                        val response = api.saveException(exceptionBody(date, working, note))
                        when (response.status) {
                            200, 201, 204 -> onSaved()
                            401 -> onSessionRejected()
                            403 -> failure = R.string.mobile_access_denied
                            else -> failure = R.string.att2_save_failed
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        failure = R.string.att2_save_failed
                    } finally {
                        busy = false
                    }
                }
            }
        }, modifier = Modifier.fillMaxWidth(), enabled = dateOk,
            disabledReason = stringResource(R.string.att2_form_date_invalid),
            status = if (busy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
        FiveSecondaryButton(stringResource(R.string.att_cancel), onDismiss, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun WeekSaveButton(api: AttendanceApi, workplace: String, draft: Map<String, String>,
    saved: Map<String, String>, onSaved: (Map<String, String>) -> Unit, onSessionRejected: () -> Unit) {
    var busy by remember { mutableStateOf(false) }
    var failure by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val changed = draft != saved
    if (failure != 0) Text(stringResource(failure), color = FiveHrTheme.colors.failed,
        style = FiveHrTheme.textStyles.small)
    FivePrimaryButton(stringResource(R.string.att2_save), {
        if (!busy) {
            busy = true
            failure = 0
            scope.launch {
                try {
                    val response = api.saveWeek(weekBody(draft))
                    when (response.status) {
                        200, 201 -> onSaved(WeekSaved.parse(response.body, workplace).week)
                        401 -> onSessionRejected()
                        403 -> failure = R.string.mobile_access_denied
                        else -> failure = R.string.att2_save_failed
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    failure = R.string.att2_save_failed
                } finally {
                    busy = false
                }
            }
        }
    }, modifier = Modifier.fillMaxWidth(), enabled = changed,
        disabledReason = stringResource(R.string.att2_week_unchanged),
        status = if (busy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
}

private fun onDeleteException(api: AttendanceApi, workplace: String, date: String, onDone: () -> Unit,
    onSessionRejected: () -> Unit) {
    // One call, fired from a row action; the screen re-reads on success.
    kotlinx.coroutines.MainScope().launch {
        try {
            val response = api.deleteException(date)
            if (response.status == 401) onSessionRejected()
            else if (response.status in 200..204) onDone()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // A failed delete leaves the list as it was; the refresh button is the way back.
        }
    }
}

private fun onArchivePlace(api: AttendanceApi, workplace: String, place: AttendancePlace, onDone: () -> Unit,
    onSessionRejected: () -> Unit) {
    kotlinx.coroutines.MainScope().launch {
        try {
            val response = api.archivePlace(place.id)
            if (response.status == 401) onSessionRejected()
            else if (response.status in 200..204) onDone()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }
}

private fun onSpotPhoto(api: AttendanceApi, workplace: String, place: AttendancePlace, jpeg: ByteArray,
    onDone: () -> Unit, onSessionRejected: () -> Unit) {
    kotlinx.coroutines.MainScope().launch {
        try {
            val response = api.uploadSpotPhoto(place.id,
                spotPhotoBody(jpeg, java.time.Instant.now().toString()))
            if (response.status == 401) onSessionRejected()
            else if (response.status in 200..299) onDone()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }
}

/** The three answers, in the app's plain voice. */
@Composable
private fun weekStateLabel(state: String): Int = when (state) {
    "working" -> R.string.att2_week_state_working
    "off" -> R.string.att2_week_state_off
    else -> R.string.att2_week_state_inherits
}

@Composable
private fun previewStateLabel(state: String): Int = when (state) {
    "working" -> R.string.att2_week_state_working
    "off" -> R.string.att2_week_state_off
    "on_leave" -> R.string.mobile_attendance_on_leave
    "not_started" -> R.string.att2_preview_not_started
    else -> R.string.att2_preview_ended
}

/** "12 working · 3 off", skipping whatever the server did not send. */
@Composable
private fun previewCounts(day: AttendanceWorkingDay): String? {
    val parts = listOfNotNull(
        day.working?.let { it.toString() + " " + stringResource(R.string.att2_week_state_working) },
        day.off?.let { it.toString() + " " + stringResource(R.string.att2_week_state_off) },
        day.onLeave?.let { it.toString() + " " + stringResource(R.string.mobile_attendance_on_leave) },
        day.notStarted?.let { it.toString() + " " + stringResource(R.string.att2_preview_not_started) },
        day.ended?.let { it.toString() + " " + stringResource(R.string.att2_preview_ended) },
    )
    return parts.joinToString(" · ").ifBlank { null }
}

@Composable
private fun WeekDayPicker(day: String, current: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    FiveHrBottomSheet(weekdayLabel(day), onDismiss) {
        listOf("working", "off", "inherits").forEach { state ->
            FiveHrGroupRow(stringResource(weekStateLabel(state)),
                onClick = { onPick(state) },
                end = if (state == current) ({ FiveGlyph("check", tint = FiveHrTheme.colors.brand) }) else null)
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
