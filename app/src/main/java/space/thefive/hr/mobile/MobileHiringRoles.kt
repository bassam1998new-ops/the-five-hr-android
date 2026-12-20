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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/* THE COMPANY'S ROLES.
 *
 * The web's Roles screen is a grid of cards with a KPI row above it; the phone draws the same rows
 * as one list, with the same four numbers, the same band line and the same "needs a look" rule
 * (`HiringRole.needsAttention`). A card opens the role; the role opens its editor.
 *
 * The editor is the web's New role form without the parts a phone cannot do well: the five Egypt
 * bands are here as starting points, the pay band is two numbers, and a description that carries
 * rich formatting is left to the web with a sentence saying so, exactly as the web's own phone
 * editor does.
 */

internal fun roleStateLabel(state: String): Int = when (state) {
    "published" -> R.string.mobile_hiring_role_published
    "closed" -> R.string.mobile_hiring_role_closed
    "archived" -> R.string.mobile_hiring_role_archived
    else -> R.string.mobile_hiring_role_draft
}

@Composable
internal fun HiringRolesTab(gateway: HiringGateway, workplace: String, toast: SnackbarHostState,
    onSessionRejected: () -> Unit) {
    var attempt by remember(workplace) { mutableIntStateOf(0) }
    val read = rememberHiringRead(workplace, "roles", attempt, { gateway.roles() },
        { HiringRoleList.parse(it) }, onSessionRejected)
    var open by remember(workplace) { mutableStateOf<HiringRole?>(null) }
    var editing by remember(workplace) { mutableStateOf<HiringRole?>(null) }
    var creating by remember(workplace) { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val list = read.value

    val editingNow = editing
    if (creating || editingNow != null) {
        HiringRoleEditor(gateway, workplace, editingNow, toast,
            onClose = { creating = false; editing = null },
            onSaved = { attempt++; creating = false; editing = null },
            onSessionRejected = onSessionRejected)
        return
    }

    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (read !is HiringRead.Ready) {
            HiringReadPanel(read) { attempt++ }
        } else if (list == null || !list.allowed) {
            FiveHrStatePanel(StatePanelState.NoAccess, stringResource(R.string.mobile_hiring_denied))
        } else {
            if (list.roles.isEmpty()) {
                FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.mobile_hiring_roles_empty))
                if (list.canManage) {
                    FivePrimaryButton(stringResource(R.string.mobile_hiring_roles_new), { creating = true })
                }
            } else {
                val kpis = roleKpis(list.roles)
                FiveHrNumberTiles(listOf(
                    stringResource(R.string.mobile_hiring_roles_open) to kpis.open.toString(),
                    stringResource(R.string.mobile_hiring_roles_seats) to kpis.seatsLeft.toString(),
                    stringResource(R.string.mobile_hiring_roles_applicants) to kpis.applicants.toString(),
                    stringResource(R.string.mobile_hiring_roles_attention) to kpis.attention.toString()))
                FiveHrGroupedList(stringResource(R.string.mobile_hiring_tab_roles)) {
                    list.roles.forEach { role ->
                        FiveHrGroupRow(
                            title = role.title,
                            subtitle = listOfNotNull(role.city, role.department).joinToString(" · "),
                            metadata = listOfNotNull(
                                roleSalaryBand(role.salaryMin, role.salaryMax, stringResource(R.string.mobile_hiring_band_unit)),
                                stringResource(roleStateLabel(role.state)),
                                stringResource(R.string.mobile_hiring_roles_applicants_count, role.applicants),
                            ).joinToString(" · "),
                            end = if (role.needsAttention) {
                                { FiveHrStatusDot("", FiveHrTheme.colors.attentionInk) }
                            } else null,
                            onClick = { open = role },
                            modifier = Modifier.testTag("mobile-role-" + role.id))
                    }
                }
                if (list.canManage) {
                    FivePrimaryButton(stringResource(R.string.mobile_hiring_roles_new), { creating = true })
                }
            }
            FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ })
        }
    }

    val role = open
    if (role != null && list != null) {
        HiringRoleSheet(role, list.canManage, gateway, workplace, toast,
            onDismiss = { open = null },
            onChanged = { attempt++; open = null },
            onEdit = { editing = role; open = null },
            onSessionRejected = onSessionRejected)
    }
}

@Composable
private fun HiringRoleSheet(role: HiringRole, canManage: Boolean, gateway: HiringGateway,
    workplace: String, toast: SnackbarHostState, onDismiss: () -> Unit, onChanged: () -> Unit,
    onEdit: () -> Unit, onSessionRejected: () -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember(role.id) { mutableStateOf(false) }
    var error by remember(role.id) { mutableIntStateOf(0) }
    var confirmingArchive by remember(role.id) { mutableStateOf(false) }
    val published = role.state == "published"
    val archived = role.state == "archived"
    val publishedMessage = stringResource(R.string.mobile_hiring_role_now_live)
    val hiddenMessage = stringResource(R.string.mobile_hiring_role_now_hidden)
    val archivedMessage = stringResource(R.string.mobile_hiring_role_now_archived)
    val restoredMessage = stringResource(R.string.mobile_hiring_role_now_restored)
    val band = roleSalaryBand(role.salaryMin, role.salaryMax, stringResource(R.string.mobile_hiring_band_unit))

    fun act(action: String, done: String) {
        if (busy) return
        busy = true; error = 0
        scope.launch {
            try {
                val response = gateway.roleState(role.id, action, role.version)
                when (response.status) {
                    200, 204 -> { toast.showSnackbar(done); onChanged() }
                    401 -> onSessionRejected()
                    403 -> error = R.string.mobile_access_denied
                    409 -> error = R.string.mobile_hiring_changed_elsewhere
                    HIRING_ROUTE_MISSING -> error = R.string.mobile_hiring_not_on_phone
                    else -> error = R.string.mobile_hiring_role_save_failed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = R.string.mobile_unavailable
            } finally {
                busy = false
            }
        }
    }

    FiveHrBottomSheet(stringResource(R.string.mobile_hiring_role), onDismiss, canDismiss = { !busy }) {
        Text(role.title, style = FiveHrTheme.textStyles.sectionTitle)
        Text(listOfNotNull(role.city, role.department, role.seniority).joinToString(" · "),
            style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
        FiveHrGroupedList {
            FiveHrGroupRow(stringResource(R.string.mobile_hiring_role_state), stringResource(roleStateLabel(role.state)))
            band?.let { FiveHrGroupRow(stringResource(R.string.mobile_hiring_role_band), it) }
            FiveHrGroupRow(stringResource(R.string.mobile_hiring_role_vacancies_short),
                role.seatsLeft.toString() + " / " + role.vacancies.toString())
            FiveHrGroupRow(stringResource(R.string.mobile_hiring_roles_applicants_count, role.applicants))
            role.deadline?.let {
                FiveHrGroupRow(stringResource(R.string.mobile_hiring_role_deadline), shortDate(it.take(10)))
            }
            role.questionCount?.let {
                FiveHrGroupRow(stringResource(R.string.mobile_hiring_role_questions), it.toString())
            }
        }
        role.description?.let {
            FiveCard {
                Text(it, style = FiveHrTheme.textStyles.body)
            }
        }
        if (canManage && !archived) {
            FiveHrToggleRow(
                label = stringResource(R.string.mobile_hiring_role_live),
                checked = published,
                onChange = { next ->
                    if (next) act("publish", publishedMessage) else act("unpublish", hiddenMessage)
                })
            Text(stringResource(if (published) R.string.mobile_hiring_role_live_hint else R.string.mobile_hiring_role_hidden_hint),
                style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
        }
        if (error != 0) FiveHrMessage(stringResource(error), MessageTone.Attention)
        if (busy) FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_hiring_working))
        if (canManage) {
            FivePrimaryButton(stringResource(R.string.mobile_hiring_role_edit), onEdit, enabled = !busy,
                disabledReason = stringResource(R.string.mobile_hiring_working))
            if (archived) {
                FiveSecondaryButton(stringResource(R.string.mobile_hiring_restore),
                    { act("restore", restoredMessage) }, enabled = !busy,
                    disabledReason = stringResource(R.string.mobile_hiring_working))
            } else {
                FiveSecondaryButton(stringResource(R.string.mobile_hiring_role_archive),
                    { confirmingArchive = true }, enabled = !busy,
                    disabledReason = stringResource(R.string.mobile_hiring_working))
            }
        }
        Text(stringResource(R.string.mobile_hiring_role_web_note), style = FiveHrTheme.textStyles.small,
            color = FiveHrTheme.colors.textQuiet)
    }
    if (confirmingArchive) {
        FiveHrDangerConfirm(
            title = stringResource(R.string.mobile_hiring_role_archive),
            question = stringResource(R.string.mobile_hiring_role_archive_question, role.title),
            confirmLabel = stringResource(R.string.mobile_hiring_role_archive),
            keepLabel = stringResource(R.string.att_cancel),
            onKeep = { confirmingArchive = false },
            onConfirm = { confirmingArchive = false; act("archive", archivedMessage) })
    }
}

/** The role form: the web's Details fields, the five Egypt bands as starting points, and one Save
 * that carries the version it read so a colleague's edit is never overwritten. */
@Composable
private fun HiringRoleEditor(gateway: HiringGateway, workplace: String, role: HiringRole?,
    toast: SnackbarHostState, onClose: () -> Unit, onSaved: () -> Unit,
    onSessionRejected: () -> Unit) {
    val scope = rememberCoroutineScope()
    var title by remember(role?.id) { mutableStateOf(role?.title ?: "") }
    var city by remember(role?.id) { mutableStateOf(role?.city ?: "") }
    var seniorityIndex by remember(role?.id) {
        mutableIntStateOf(ROLE_SENIORITY.indexOf(role?.seniority ?: "Mid").coerceAtLeast(0))
    }
    var vacancies by remember(role?.id) { mutableStateOf((role?.vacancies ?: 1).toString()) }
    var bandMin by remember(role?.id) { mutableStateOf(role?.salaryMin?.toString() ?: "") }
    var bandMax by remember(role?.id) { mutableStateOf(role?.salaryMax?.toString() ?: "") }
    var description by remember(role?.id) { mutableStateOf(role?.description ?: "") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableIntStateOf(0) }
    var titleTouched by remember { mutableStateOf(false) }
    val rich = role?.descriptionRich == true
    val scroll = rememberScrollState()
    val savedMessage = stringResource(if (role == null) R.string.mobile_hiring_role_created else R.string.mobile_hiring_role_saved)
    BackHandler(enabled = !busy) { onClose() }

    fun save() {
        if (busy) return
        val trimmed = title.trim()
        val min = salaryText(bandMin)
        val max = salaryText(bandMax)
        val seats = vacancies.toIntOrNull()
        error = when {
            trimmed.isEmpty() -> R.string.mobile_hiring_role_title_required
            (bandMin.isNotBlank() && min == null) || (bandMax.isNotBlank() && max == null) -> R.string.mobile_hiring_role_band_invalid
            !salaryRangeValid(min, max) -> R.string.mobile_hiring_role_band_order
            seats == null || seats !in 1..999 -> R.string.mobile_hiring_role_vacancies_invalid
            else -> 0
        }
        if (error != 0) return
        busy = true
        val body = hiringJson(
            "title" to trimmed,
            "city" to city.trim().ifBlank { null },
            "seniority" to ROLE_SENIORITY[seniorityIndex],
            "vacancies" to seats,
            "salaryMin" to min,
            "salaryMax" to max,
            "description" to if (rich) null else description.trim().ifBlank { null },
            "expectedVersion" to role?.version,
        )
        scope.launch {
            try {
                val response = if (role == null) gateway.createRole(body) else gateway.saveRole(role.id, body)
                when (response.status) {
                    200, 201, 204 -> { toast.showSnackbar(savedMessage); onSaved() }
                    401 -> onSessionRejected()
                    403 -> error = R.string.mobile_access_denied
                    409 -> error = R.string.mobile_hiring_changed_elsewhere
                    HIRING_ROUTE_MISSING -> error = R.string.mobile_hiring_not_on_phone
                    else -> error = R.string.mobile_hiring_role_save_failed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = R.string.mobile_unavailable
            } finally {
                busy = false
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        FiveHrTopBar(stringResource(if (role == null) R.string.mobile_hiring_roles_new else R.string.mobile_hiring_role_edit), onClose)
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (role == null) {
                Text(stringResource(R.string.mobile_hiring_blueprints), style = FiveHrTheme.textStyles.smallBold)
                FiveHrGroupedList {
                    EGYPT_ROLE_BLUEPRINTS.forEach { blueprint ->
                        val name = blueprint.titleEn
                        FiveHrGroupRow(name,
                            subtitle = blueprint.city + " · " + blueprint.experience,
                            metadata = roleSalaryBand(blueprint.salaryMin, blueprint.salaryMax,
                                stringResource(R.string.mobile_hiring_band_unit)),
                            onClick = {
                                title = name
                                city = blueprint.city
                                seniorityIndex = ROLE_SENIORITY.indexOf(blueprint.seniority).coerceAtLeast(0)
                                vacancies = blueprint.vacancies.toString()
                                bandMin = blueprint.salaryMin.toString()
                                bandMax = blueprint.salaryMax.toString()
                                titleTouched = true
                                error = 0
                            },
                            modifier = Modifier.testTag("mobile-blueprint-" + blueprint.id))
                    }
                }
                Text(stringResource(R.string.mobile_hiring_blueprint_hint),
                    style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
            }
            FiveField(stringResource(R.string.mobile_hiring_role_title_field), title,
                { title = it; titleTouched = true },
                error = if (titleTouched && title.isBlank()) stringResource(R.string.mobile_hiring_role_title_required) else null,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next))
            FiveField(stringResource(R.string.mobile_hiring_role_city), city, { city = it },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next))
            FiveHrSelectField(stringResource(R.string.mobile_hiring_role_seniority), ROLE_SENIORITY,
                seniorityIndex) { seniorityIndex = it }
            FiveField(stringResource(R.string.mobile_hiring_role_vacancies), vacancies,
                { entered -> vacancies = entered.filter(Char::isDigit).take(3) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FiveField(stringResource(R.string.mobile_hiring_role_band_min), bandMin,
                    { entered -> bandMin = entered.filter(Char::isDigit).take(8) },
                    modifier = Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next))
                FiveField(stringResource(R.string.mobile_hiring_role_band_max), bandMax,
                    { entered -> bandMax = entered.filter(Char::isDigit).take(8) },
                    modifier = Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done))
            }
            val preview = roleSalaryBand(salaryText(bandMin), salaryText(bandMax),
                stringResource(R.string.mobile_hiring_band_unit))
            if (preview != null) {
                Text(preview, style = FiveHrTheme.textStyles.itemTitle, color = FiveHrTheme.colors.brand)
            }
            if (rich) {
                FiveHrMessage(stringResource(R.string.mobile_hiring_role_rich_note), MessageTone.Attention)
            } else {
                FiveHrTextareaField(stringResource(R.string.mobile_hiring_role_description), description,
                    { description = it })
            }
            if (error != 0) FiveHrMessage(stringResource(error), MessageTone.Attention)
            FivePrimaryButton(stringResource(if (role == null) R.string.mobile_hiring_role_create else R.string.mobile_hiring_role_save),
                { save() }, enabled = !busy, disabledReason = stringResource(R.string.mobile_hiring_working),
                status = if (busy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
        }
    }
}
