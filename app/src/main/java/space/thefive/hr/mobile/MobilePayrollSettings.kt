package space.thefive.hr.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/* PAYROLL SETTINGS.
 *
 * The pay date, how a month's pay is worked out, and the payroll contact. Every value here changes
 * FUTURE runs only — an existing run keeps the figures it was calculated with — so the screen says
 * so instead of letting a person believe they just changed a paid month.
 *
 * The second-approver switch is read here and changed in the workspace settings on the web: it is a
 * rule about who may approve, not a payroll figure, and half of it living on two screens is how two
 * screens come to disagree.
 */

@Composable
internal fun MobilePayrollSettings(gateway: PayrollGateway, workplace: String,
    onChanged: () -> Unit, onBack: () -> Unit, onSessionRejected: () -> Unit) {
    val scope = rememberCoroutineScope()
    var attempt by remember(workplace) { mutableIntStateOf(0) }
    var settings by remember(workplace) { mutableStateOf<PayrollSettings?>(null) }
    var draft by remember(workplace) { mutableStateOf<PayrollSettingsDraft?>(null) }
    var loading by remember(workplace) { mutableStateOf(true) }
    var error by remember(workplace) { mutableIntStateOf(0) }
    var saving by remember(workplace) { mutableStateOf(false) }
    var saveError by remember(workplace) { mutableIntStateOf(0) }
    var saveDone by remember(workplace) { mutableStateOf(false) }
    var askDiscard by remember(workplace) { mutableStateOf(false) }
    val scroll = rememberScrollState()

    LaunchedEffect(workplace, attempt) {
        loading = true
        error = 0
        try {
            val response = gateway.settings()
            when (response.status) {
                200 -> {
                    val parsed = PayrollLaneJson.settings(response.body, workplace)
                    settings = parsed
                    draft = PayrollSettingsDraft.of(parsed)
                }
                401 -> onSessionRejected()
                403 -> error = R.string.payroll_lane_denied
                404 -> error = R.string.payroll_lane_missing
                429 -> error = R.string.payroll_lane_rate_limited
                else -> error = R.string.payroll_lane_unavailable
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = R.string.payroll_lane_unavailable
        } finally {
            loading = false
        }
    }

    val loaded = settings
    val current = draft
    val dirty = loaded != null && current != null && current != PayrollSettingsDraft.of(loaded)
    val leave: () -> Unit = { if (dirty) askDiscard = true else onBack() }
    BackHandler(enabled = true) { leave() }

    fun save() {
        val body = current ?: return
        if (saving || body.problem != null) return
        saving = true
        saveError = 0
        saveDone = false
        val key = UUID.randomUUID().toString()
        scope.launch {
            try {
                val response = gateway.saveSettings(body.toJson(), key)
                when (response.status) {
                    200 -> { saveDone = true; onChanged(); attempt++ }
                    401 -> onSessionRejected()
                    409, 422 -> saveError = R.string.payroll_lane_action_failed
                    else -> saveError = R.string.payroll_lane_action_failed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                saveError = R.string.payroll_lane_action_unknown
            } finally {
                saving = false
            }
        }
    }

    FiveHrScreenScaffold(topBar = {
        FiveHrTopBar(stringResource(R.string.payroll_lane_settings_title), leave)
    }, bottomBar = {}, toastHostState = remember { SnackbarHostState() }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            when {
                loading -> FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.payroll_lane_loading))
                error != 0 -> FiveHrStatePanel(
                    if (error == R.string.payroll_lane_denied) StatePanelState.NoAccess else StatePanelState.Error,
                    stringResource(error),
                    onRetry = if (error == R.string.payroll_lane_denied) null else ({ attempt++ }))
                loaded == null || current == null -> FiveHrStatePanel(StatePanelState.Error,
                    stringResource(R.string.payroll_lane_unavailable))
                else -> {
                    val editable = loaded.canManage
                    if (saveError != 0) Text(stringResource(saveError), color = FiveHrTheme.colors.failed)
                    if (saveDone) Text(stringResource(R.string.payroll_lane_settings_saved),
                        color = FiveHrTheme.colors.done)

                    FiveCard {
                        Text(stringResource(R.string.payroll_lane_settings_pay_date),
                            style = FiveHrTheme.textStyles.smallBold, color = FiveHrTheme.colors.textQuiet)
                        FiveField(stringResource(R.string.payroll_lane_settings_pay_day), current.payDay,
                            { draft = current.copy(payDay = it.filter(Char::isDigit).take(2)) },
                            enabled = editable,
                            error = if (current.payDay.isNotEmpty() && current.payDayValue == null)
                                stringResource(R.string.payroll_lane_err_pay_day) else null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next))
                        val rules = listOf("previous", "next", "exact")
                        FiveHrSelectField(stringResource(R.string.payroll_lane_settings_weekend),
                            options = listOf(
                                stringResource(R.string.payroll_lane_weekend_previous),
                                stringResource(R.string.payroll_lane_weekend_next),
                                stringResource(R.string.payroll_lane_weekend_exact)),
                            selected = rules.indexOf(current.weekendRule).coerceAtLeast(0),
                            onSelect = { draft = current.copy(weekendRule = rules[it]) })
                        loaded.attendanceSource?.let { source ->
                            val word = when (source) {
                                "checkin" -> R.string.payroll_lane_attendance_checkin
                                "external", "import" -> R.string.payroll_lane_attendance_external
                                else -> R.string.payroll_lane_attendance_none
                            }
                            Text(stringResource(R.string.payroll_lane_settings_attendance, stringResource(word)),
                                style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                        }
                    }

                    FiveCard {
                        Text(stringResource(R.string.payroll_lane_settings_approval),
                            style = FiveHrTheme.textStyles.smallBold, color = FiveHrTheme.colors.textQuiet)
                        Text(stringResource(if (loaded.dualApproval == true) R.string.payroll_lane_settings_dual_on
                            else R.string.payroll_lane_settings_dual_off),
                            style = FiveHrTheme.textStyles.itemTitle)
                        Text(stringResource(R.string.payroll_lane_settings_dual_note),
                            style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                    }

                    FiveCard {
                        Text(stringResource(R.string.payroll_lane_settings_calc),
                            style = FiveHrTheme.textStyles.smallBold, color = FiveHrTheme.colors.textQuiet)
                        val modes = listOf("simple", "statutory")
                        FiveHrSegmentedControl(
                            options = listOf(stringResource(R.string.payroll_lane_calc_simple),
                                stringResource(R.string.payroll_lane_calc_statutory)),
                            selected = modes.indexOf(current.calcMode).coerceAtLeast(0),
                            onSelect = { draft = current.copy(calcMode = modes[it]) })
                        val bases = listOf("26", "30", "actual")
                        FiveHrSegmentedControl(
                            options = listOf(stringResource(R.string.payroll_lane_basis_26),
                                stringResource(R.string.payroll_lane_basis_30),
                                stringResource(R.string.payroll_lane_basis_actual)),
                            selected = bases.indexOf(current.workingDaysBasis).coerceAtLeast(0),
                            onSelect = { draft = current.copy(workingDaysBasis = bases[it]) })
                        FiveField(stringResource(R.string.payroll_lane_settings_daily_hours), current.dailyHours,
                            { draft = current.copy(dailyHours = it.filter { ch -> ch.isDigit() || ch == '.' }.take(5)) },
                            enabled = editable,
                            error = if (current.dailyHoursValue == null)
                                stringResource(R.string.payroll_lane_err_daily_hours) else null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next))
                        FiveField(stringResource(R.string.payroll_lane_settings_required_hours),
                            current.requiredMonthlyHours,
                            { draft = current.copy(requiredMonthlyHours = it.filter { ch -> ch.isDigit() || ch == '.' }.take(6)) },
                            enabled = editable,
                            hint = stringResource(R.string.payroll_lane_settings_required_hours_hint),
                            error = if (current.requiredMonthlyHours.isNotEmpty() && current.requiredHoursValue == null)
                                stringResource(R.string.payroll_lane_err_required_hours) else null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next))
                    }

                    FiveCard {
                        Text(stringResource(R.string.payroll_lane_settings_contact),
                            style = FiveHrTheme.textStyles.smallBold, color = FiveHrTheme.colors.textQuiet)
                        FiveField(stringResource(R.string.payroll_lane_settings_contact_name), current.contactName,
                            { draft = current.copy(contactName = it.take(200)) }, enabled = editable)
                        FiveField(stringResource(R.string.payroll_lane_settings_contact_email), current.contactEmail,
                            { draft = current.copy(contactEmail = it.take(320)) },
                            enabled = editable,
                            error = if (!current.emailValid) stringResource(R.string.payroll_lane_err_email) else null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done))
                        Text(stringResource(R.string.payroll_lane_settings_future),
                            style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                    }

                    if (editable) {
                        val problem = current.problem
                        FivePrimaryButton(stringResource(R.string.payroll_lane_settings_save), { save() },
                            Modifier.fillMaxWidth().testTag("payroll-settings-save"),
                            enabled = dirty && problem == null && !saving,
                            disabledReason = when {
                                problem == "pay_day" -> stringResource(R.string.payroll_lane_err_pay_day)
                                problem == "daily_hours" -> stringResource(R.string.payroll_lane_err_daily_hours)
                                problem == "required_hours" -> stringResource(R.string.payroll_lane_err_required_hours)
                                problem == "contact_email" -> stringResource(R.string.payroll_lane_err_email)
                                !dirty -> stringResource(R.string.payroll_lane_settings_saved)
                                else -> stringResource(R.string.payroll_lane_unavailable)
                            },
                            status = if (saving) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
                    }
                }
            }
        }
    }

    if (askDiscard) {
        FiveHrDangerConfirm(
            title = stringResource(R.string.payroll_lane_discard_title),
            question = stringResource(R.string.payroll_lane_discard_body),
            confirmLabel = stringResource(R.string.payroll_lane_discard_leave),
            keepLabel = stringResource(R.string.payroll_lane_discard_keep),
            onKeep = { askDiscard = false },
            onConfirm = { askDiscard = false; draft = loaded?.let { PayrollSettingsDraft.of(it) }; onBack() })
    }
}
