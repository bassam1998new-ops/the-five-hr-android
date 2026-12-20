package space.thefive.hr.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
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
 * pin placed on a pad with a radius and an accuracy, the spot photographed from the phone's own
 * camera, the printed code turned on and handed to the printer, the working week reviewed and
 * applied, and a shift given to people.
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
    var pinEditor by remember(workplace) { mutableStateOf<AttendancePlace?>(null) }
    var spotFor by remember(workplace) { mutableStateOf<AttendancePlace?>(null) }
    var qrFor by remember(workplace) { mutableStateOf<AttendancePlace?>(null) }
    var assignFor by remember(workplace) { mutableStateOf<AttendanceShift?>(null) }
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
                        WeekReviewAndApply(api = api, workplace = workplace, draft = draft,
                            saved = current.week,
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
                                place.pin?.let { stringResource(R.string.att2_setup_pin_set, it.radiusM.toString()) }
                                    ?: stringResource(R.string.att2_setup_pin_none),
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
        // The place sheet is also where its pin, spot and printed code live.
        FiveHrBottomSheet(place.name, { placeSheet = null }) {
            /* The web keeps one pin per place: there is no second point to add and none to remove. */
            FiveHrGroupRow(
                place.pin?.let { stringResource(R.string.att2_pin_value, it.lat.toString().take(8),
                    it.lng.toString().take(8)) } ?: stringResource(R.string.att2_setup_pin_none),
                subtitle = place.pin?.let {
                    stringResource(R.string.att2_setup_pin_detail, it.radiusM.toString(),
                        it.maxAccuracyM.toString())
                },
                onClick = { pinEditor = place })
            FiveSecondaryButton(stringResource(if (place.pin == null) R.string.att2_pin_set
            else R.string.att2_pin_move), { pinEditor = place }, modifier = Modifier.fillMaxWidth())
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
    pinEditor?.let { place ->
        PinEditorSheet(api = api, workplace = workplace, place = place,
            onDismiss = { pinEditor = null },
            onSaved = { pinEditor = null; attempt++ },
            onSessionRejected = onSessionRejected)
    }
    spotFor?.let { place ->
        SpotSetupSheet(api = api, workplace = workplace, place = place,
            onDismiss = { spotFor = null }, onChanged = { spotFor = null; attempt++ },
            onSessionRejected = onSessionRejected)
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
private fun PinEditorSheet(api: AttendanceApi, workplace: String, place: AttendancePlace,
    onDismiss: () -> Unit, onSaved: () -> Unit, onSessionRejected: () -> Unit) {
    val pin = place.pin
    var lat by remember(place.id) { mutableDoubleStateOf(pin?.lat ?: 0.0) }
    var lng by remember(place.id) { mutableDoubleStateOf(pin?.lng ?: 0.0) }
    var radius by remember(place.id) { mutableStateOf((pin?.radiusM ?: 120).toString()) }
    var accuracy by remember(place.id) { mutableStateOf((pin?.maxAccuracyM ?: 150).toString()) }
    var busy by remember { mutableStateOf(false) }
    var failure by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val radiusValue = radius.toIntOrNull()
    val accuracyValue = accuracy.toIntOrNull()
    val radiusOk = radiusValue != null && radiusValue in 20..1000
    val accuracyOk = accuracyValue != null && accuracyValue in 5..1000

    FiveHrBottomSheet(stringResource(if (pin == null) R.string.att2_pin_set
    else R.string.att2_pin_move), onDismiss) {
        AttendancePinPicker(lat, lng, { newLat, newLng -> lat = newLat; lng = newLng })
        FiveField(stringResource(R.string.att2_pin_radius), radius,
            { radius = it.filter { c -> c.isDigit() }.take(4) },
            hint = stringResource(R.string.att2_pin_radius_hint),
            error = if (radiusOk) null else stringResource(R.string.att2_pin_radius_invalid))
        FiveField(stringResource(R.string.att2_pin_accuracy), accuracy,
            { accuracy = it.filter { c -> c.isDigit() }.take(4) },
            hint = stringResource(R.string.att2_pin_accuracy_hint),
            error = if (accuracyOk) null else stringResource(R.string.att2_pin_accuracy_invalid))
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
                        val response = api.setPin(place.id,
                            pinBody(lat, lng, radiusValue ?: 0, accuracyValue ?: 0))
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
        }, modifier = Modifier.fillMaxWidth(), enabled = radiusOk && accuracyOk,
            disabledReason = stringResource(R.string.att2_pin_required),
            status = if (busy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
        FiveSecondaryButton(stringResource(R.string.att_cancel), onDismiss, modifier = Modifier.fillMaxWidth())
    }
}

/**
 * The spot: three reference photos, then what it is called, then the words HR confirms before it is
 * turned on. Nothing here counts attendance; the photos are what a later punch is checked against,
 * and the screen says so.
 */
@Composable
private fun SpotSetupSheet(api: AttendanceApi, workplace: String, place: AttendancePlace,
    onDismiss: () -> Unit, onChanged: () -> Unit, onSessionRejected: () -> Unit) {
    var draft by remember(place.id) { mutableStateOf<SpotDraft?>(null) }
    var saved by remember(place.id) { mutableStateOf(listOf(false, false, false)) }
    var capturing by remember(place.id) { mutableIntStateOf(0) }
    var label by remember(place.id) { mutableStateOf("") }
    var confirmed by remember(place.id) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var failure by remember { mutableIntStateOf(0) }
    var note by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val words = spotWords(label)
    val allSaved = saved.all { it }

    fun upload(index: Int, jpeg: ByteArray) {
        val current = draft ?: return
        if (busy) return
        busy = true
        failure = 0
        note = 0
        scope.launch {
            try {
                val response = api.spotPhoto(place.id, spotPhotoBody(current.setupId, index, jpeg))
                when (response.status) {
                    200, 201 -> {
                        saved = saved.toMutableList().also { it[index - 1] = true }
                        capturing = 0
                    }
                    401 -> onSessionRejected()
                    403 -> failure = R.string.mobile_access_denied
                    422 -> failure = R.string.att2_spot_rejected
                    429 -> failure = R.string.mobile_rate_limited
                    else -> failure = R.string.att2_spot_photo_failed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failure = R.string.att2_spot_photo_failed
            } finally {
                busy = false
            }
        }
    }

    fun remove(index: Int) {
        val current = draft ?: return
        if (busy) return
        busy = true
        failure = 0
        scope.launch {
            try {
                val response = api.spotPhotos(place.id, spotPhotosBody(current.setupId, "delete_photo", index))
                when (response.status) {
                    200, 201, 204 -> saved = saved.toMutableList().also { it[index - 1] = false }
                    401 -> onSessionRejected()
                    403 -> failure = R.string.mobile_access_denied
                    else -> failure = R.string.att2_spot_photo_failed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failure = R.string.att2_spot_photo_failed
            } finally {
                busy = false
            }
        }
    }

    fun activate() {
        val current = draft ?: return
        if (busy) return
        busy = true
        failure = 0
        scope.launch {
            try {
                val response = api.spotActivate(place.id,
                    spotActivateBody(current.setupId, label, words))
                when (response.status) {
                    200, 201, 204 -> onChanged()
                    401 -> onSessionRejected()
                    403 -> failure = R.string.mobile_access_denied
                    400 -> failure = R.string.att2_spot_words_needed
                    422 -> failure = R.string.att2_spot_rejected
                    else -> failure = R.string.att2_spot_failed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failure = R.string.att2_spot_failed
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(place.id) {
        try {
            val response = api.spotStart(place.id)
            when (response.status) {
                200, 201 -> {
                    val read = SpotDraft.parse(response.body, workplace)
                    draft = read
                    saved = read.photos.map { it != null }.let { flags ->
                        (0 until 3).map { flags.getOrElse(it) { false } }
                    }
                }
                401 -> onSessionRejected()
                403 -> failure = R.string.mobile_access_denied
                429 -> failure = R.string.mobile_rate_limited
                else -> failure = R.string.att2_spot_start_failed
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failure = R.string.att2_spot_start_failed
        }
    }

    if (capturing != 0) {
        SpotCamera(onCaptured = { bytes -> upload(capturing, bytes) }, onCancel = { capturing = 0 })
        return
    }

    FiveHrBottomSheet(stringResource(R.string.att2_spot_title), onDismiss) {
        Text(stringResource(R.string.att2_spot_body), style = FiveHrTheme.textStyles.small,
            color = FiveHrTheme.colors.textQuiet)
        (1..3).forEach { index ->
            val has = saved[index - 1]
            FiveHrGroupRow(stringResource(R.string.att2_spot_photo_n, index.toString()),
                subtitle = stringResource(if (has) R.string.att2_spot_saved else R.string.att2_spot_empty),
                onClick = if (has || busy) null else ({ capturing = index }),
                end = if (has) ({
                    FiveSecondaryButton(stringResource(R.string.att2_spot_remove), { remove(index) },
                        enabled = !busy)
                }) else null)
        }
        FiveField(stringResource(R.string.att2_spot_label), label, { label = it.take(80); confirmed = false })
        if (words.isNotEmpty()) {
            Text(stringResource(R.string.att2_spot_words_title), style = FiveHrTheme.textStyles.smallBold)
            Text(words.joinToString(" · "), style = FiveHrTheme.textStyles.body)
            Text(stringResource(R.string.att2_spot_words_hint), style = FiveHrTheme.textStyles.small,
                color = FiveHrTheme.colors.textQuiet)
            FiveHrToggleRow(stringResource(R.string.att2_spot_confirm_words), confirmed, { confirmed = it })
        }
        if (failure != 0) Text(stringResource(failure), color = FiveHrTheme.colors.failed,
            style = FiveHrTheme.textStyles.small)
        if (note != 0) Text(stringResource(note), style = FiveHrTheme.textStyles.small,
            color = FiveHrTheme.colors.textQuiet)
        FivePrimaryButton(stringResource(R.string.att2_spot_activate), { activate() },
            modifier = Modifier.fillMaxWidth(),
            enabled = draft != null && allSaved && words.isNotEmpty() && confirmed && !busy,
            disabledReason = stringResource(when {
                !allSaved -> R.string.att2_spot_need_photos
                words.isEmpty() -> R.string.att2_spot_need_label
                else -> R.string.att2_spot_need_words
            }),
            status = if (busy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
        FiveSecondaryButton(stringResource(R.string.att_cancel), onDismiss, modifier = Modifier.fillMaxWidth())
    }
}

/** What giving the shift would do, in plain words, and the date nobody asked for. */
@Composable
private fun ShiftPreviewBlock(preview: ShiftAssignPreview) {
    Text(stringResource(R.string.att2_shift_starts_today), style = FiveHrTheme.textStyles.small,
        color = FiveHrTheme.colors.attentionInk)
    if (preview.people.isNotEmpty()) {
        FiveHrGroupedList(stringResource(R.string.att2_shift_preview_title)) {
            preview.people.forEach { person ->
                FiveHrGroupRow(person.name,
                    subtitle = if (person.changed) null else stringResource(R.string.att2_week_person_same))
            }
        }
    }
    if (!preview.canApply) {
        Text(stringResource(if (preview.reason == "no_changes") R.string.att2_shift_nothing
        else R.string.att2_shift_refused), style = FiveHrTheme.textStyles.small,
            color = FiveHrTheme.colors.attentionInk)
    }
}

@Composable
private fun PrintedQrSheet(api: AttendanceApi, workplace: String, place: AttendancePlace,
    onDismiss: () -> Unit, onChanged: () -> Unit, onSessionRejected: () -> Unit) {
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
        /* The printed sheet is the web's: the phone has no image and no printer to hand it to. */
        Text(stringResource(R.string.att2_qr_print_web), style = FiveHrTheme.textStyles.small,
            color = FiveHrTheme.colors.textQuiet)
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
    var preview by remember(shift.id) { mutableStateOf<ShiftAssignPreview?>(null) }
    var operationId by remember(shift.id) { mutableStateOf<String?>(null) }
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
        /* Giving a shift to people moves their whole week, so it is reviewed before it is applied,
         * and the review says the date HR was never asked for: it starts today, in Cairo. */
        preview?.let { read -> ShiftPreviewBlock(read) }
        FivePrimaryButton(stringResource(if (preview == null) R.string.att2_shift_review
        else R.string.att2_shift_apply), {
            if (!busy) {
                busy = true
                failure = 0
                val read: ShiftAssignPreview? = preview
                scope.launch {
                    try {
                        if (read == null) {
                            val response = api.previewShiftAssign(shift.id,
                                shiftAssignPreviewBody(chosen.toList()))
                            when (response.status) {
                                200 -> {
                                    preview = ShiftAssignPreview.parse(response.body, workplace, shift.id)
                                    operationId = java.util.UUID.randomUUID().toString()
                                }
                                401 -> onSessionRejected()
                                403 -> failure = R.string.mobile_access_denied
                                else -> failure = R.string.att2_shift_preview_failed
                            }
                        } else {
                            val id = operationId
                            if (id == null || weekPreviewExpired(read.expiresAt)) {
                                preview = null
                                failure = R.string.att2_shift_expired
                            } else {
                                val response = api.assignShift(shift.id,
                                    shiftAssignBody(chosen.toList(), id, read.token, read.requestHash))
                                when (response.status) {
                                    200, 201, 204 -> onSaved()
                                    401 -> onSessionRejected()
                                    403 -> failure = R.string.mobile_access_denied
                                    409 -> {
                                        failure = R.string.att2_shift_stale
                                        preview = null
                                    }
                                    else -> failure = R.string.att2_shift_refused
                                }
                            }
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
            enabled = chosen.isNotEmpty() && !loading && (preview?.canApply != false),
            disabledReason = stringResource(if (chosen.isEmpty()) R.string.att2_shift_assign_empty
            else R.string.att2_shift_nothing),
            status = if (busy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
        FiveSecondaryButton(stringResource(R.string.att_cancel), onDismiss, modifier = Modifier.fillMaxWidth())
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
    "not_applicable" -> R.string.mobile_attendance_not_applicable
    else -> R.string.att2_preview_unknown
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
