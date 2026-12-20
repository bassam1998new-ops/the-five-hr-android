package space.thefive.hr.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneOffset
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

internal data class MobileProfileItem(
    val name: String,
    val position: String?,
    val department: String?,
    val branch: String?,
    val startDate: LocalDate?,
    val workEmail: String?,
    val phone: String? = null,
    val managerName: String? = null,
    val code: String? = null,
    val paymentMethod: String? = null,
    val account: String? = null,
    val emergencyName: String? = null,
    val emergencyPhone: String? = null,
) {
    companion object {
        fun parse(body: String, workplace: String): MobileProfileItem {
            val json = JSONObject(body)
            require(json.keys().asSequence().toSet() == setOf("orgId", "item"))
            require(json.get("orgId") == workplace)
            val item = json.getJSONObject("item")
            // Only the fields this screen knows: an unexpected key means the server and the app
            // disagree, and showing it could put a field we never meant to show on the screen.
            val allowed = setOf("name", "position", "department", "branch", "startDate", "workEmail", "phone",
                "managerName", "code", "paymentMethod", "account", "emergency")
            require(item.keys().asSequence().all { it in allowed })
            require(item.has("name"))
            fun optional(key: String): String? =
                if (!item.has(key) || item.isNull(key)) null else item.get(key) as String
            val emergency = if (item.has("emergency") && !item.isNull("emergency")) item.getJSONObject("emergency") else null
            fun emergencyField(key: String): String? =
                if (emergency == null || emergency.isNull(key)) null else emergency.optString(key).takeIf { it.isNotBlank() }
            return MobileProfileItem(item.get("name") as String, optional("position"),
                optional("department"), optional("branch"), optional("startDate")?.let { LocalDate.parse(it) },
                optional("workEmail"), optional("phone"),
                optional("managerName"), optional("code"), optional("paymentMethod"), optional("account"),
                emergencyField("name"), emergencyField("phone"))
        }
    }
}

@Composable
private fun ProfileField(label: Int, value: String?) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(label), style = FiveHrTheme.textStyles.smallBold,
            color = FiveHrTheme.colors.textQuiet)
        Text(value?.takeIf { it.isNotBlank() } ?: stringResource(R.string.mobile_profile_not_provided),
            style = FiveHrTheme.textStyles.itemTitle.copy(textDirection = TextDirection.Content))
    }
}

@Composable
internal fun MobileProfile(session: MobileSession, workplace: String, userId: String,
    onBack: () -> Unit, onSessionRejected: () -> Unit) {
    val scope = rememberCoroutineScope()
    var attempt by remember(session, workplace, userId) { mutableIntStateOf(0) }
    var profile by remember(session, workplace, userId, attempt) { mutableStateOf<MobileProfileItem?>(null) }
    var loading by remember(session, workplace, userId, attempt) { mutableStateOf(true) }
    var error by remember(session, workplace, userId, attempt) { mutableIntStateOf(0) }
    var editing by remember(session, workplace, userId) { mutableStateOf(false) }
    var saving by remember(session, workplace, userId) { mutableStateOf(false) }
    var saveError by remember(session, workplace, userId) { mutableIntStateOf(0) }
    var saved by remember(session, workplace, userId) { mutableStateOf(false) }
    var phone by remember(session, workplace, userId, profile) { mutableStateOf(profile?.phone ?: "") }
    var emergencyName by remember(session, workplace, userId) { mutableStateOf("") }
    var emergencyPhone by remember(session, workplace, userId) { mutableStateOf("") }
    val toast = remember { SnackbarHostState() }
    LaunchedEffect(session, workplace, userId, attempt) {
        try {
            val response = session.profile()
            when (response.status) {
                200 -> profile = MobileProfileItem.parse(response.body, workplace)
                401 -> onSessionRejected()
                403 -> error = R.string.mobile_access_denied
                429 -> error = R.string.mobile_rate_limited
                else -> error = R.string.mobile_unavailable
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { error = R.string.mobile_unavailable }
        finally { loading = false }
    }
    BackHandler(onBack = onBack)
    FiveHrScreenScaffold(topBar = { FiveHrTopBar(stringResource(R.string.mobile_profile_title), onBack) },
        bottomBar = {}, toastHostState = toast) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (loading) FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
            else if (error != 0) FiveHrStatePanel(
                if (error == R.string.mobile_access_denied) StatePanelState.NoAccess else StatePanelState.Error,
                stringResource(error), onRetry = if (error == R.string.mobile_access_denied) null else {{ attempt++ }})
            else profile?.let { item ->
                val date = item.startDate?.let {
                    formatPickerDate(it.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), fiveHrDateLocale(), true)
                }
                Row(Modifier.fillMaxWidth().testTag("mobile-profile-card"),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FiveHrAvatar(item.name, 56.dp)
                    Column(Modifier.weight(1f)) {
                        Text(item.name, style = FiveHrTheme.textStyles.sectionTitle)
                        Text(listOfNotNull(item.position, item.department).joinToString(" · "),
                            style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                    }
                }
                FiveHrGroupedList {
                    item.managerName?.let { ProfileField(R.string.mobile_profile_manager, it) }
                    ProfileField(R.string.mobile_profile_start_date, date)
                    item.code?.let { ProfileField(R.string.mobile_profile_code, it) }
                    ProfileField(R.string.mobile_profile_branch, item.branch)
                }
                FiveHrGroupedList(stringResource(R.string.mobile_profile_contact)) {
                    FiveHrGroupRow(stringResource(R.string.mobile_profile_phone), item.phone ?: "—",
                        onClick = { saveError = 0; saved = false; phone = item.phone ?: ""; editing = true },
                        end = { Text(stringResource(R.string.mobile_profile_edit),
                            style = FiveHrTheme.textStyles.smallBold, color = FiveHrTheme.colors.brand) })
                    ProfileField(R.string.mobile_profile_work_email, item.workEmail)
                }
                if(item.emergencyName != null || item.emergencyPhone != null) {
                    FiveHrGroupedList(stringResource(R.string.mobile_profile_emergency)) {
                        FiveHrGroupRow(item.emergencyName ?: "—", item.emergencyPhone)
                    }
                }
                if(item.account != null || item.paymentMethod != null) {
                    FiveHrGroupedList(stringResource(R.string.mobile_profile_pay)) {
                        item.account?.let { ProfileField(R.string.mobile_profile_bank, it) }
                        item.paymentMethod?.let { ProfileField(R.string.mobile_profile_method, methodLabel(it)) }
                    }
                }
                Text(stringResource(R.string.mobile_profile_ask_hr), style = FiveHrTheme.textStyles.small,
                    color = FiveHrTheme.colors.textQuiet)
                FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ }, tinted = true)
            }
        }
    }
    if (editing) {
        FiveHrBottomSheet(stringResource(R.string.mobile_profile_edit), onDismiss = { if(!saving) editing = false }) {
            Text(stringResource(R.string.mobile_profile_edit_detail), style = FiveHrTheme.textStyles.small)
            // A phone number is left to right even in an Arabic screen: without this the digit
            // groups are reordered while the person types, in the field that reaches payroll.
            FiveField(stringResource(R.string.mobile_profile_phone), phone, { phone = it.take(40) },
                error = if (saveError == R.string.mobile_profile_phone_invalid) stringResource(saveError) else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                textDirection = androidx.compose.ui.text.style.TextDirection.Ltr)
            Text(stringResource(R.string.mobile_profile_emergency), style = FiveHrTheme.textStyles.smallBold)
            FiveField(stringResource(R.string.mobile_profile_emergency_name), emergencyName, { emergencyName = it.take(120) },
                error = if (saveError == R.string.mobile_profile_emergency_incomplete) stringResource(saveError) else null)
            FiveField(stringResource(R.string.mobile_profile_emergency_phone), emergencyPhone, { emergencyPhone = it.take(40) },
                error = if (saveError == R.string.mobile_profile_emergency_incomplete) stringResource(saveError) else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                textDirection = androidx.compose.ui.text.style.TextDirection.Ltr)
            if(saveError != 0) Text(stringResource(saveError), color = FiveHrTheme.colors.failed,
                style = FiveHrTheme.textStyles.small)
            if(saved) Text(stringResource(R.string.mobile_profile_saved), color = FiveHrTheme.colors.done,
                style = FiveHrTheme.textStyles.small)
            FivePrimaryButton(stringResource(R.string.mobile_profile_save), {
                val draft = profileContactDraft(phone, emergencyName, emergencyPhone)
                val body = draft.body
                if (body == null) {
                    saveError = draft.error
                    return@FivePrimaryButton
                }
                saving = true; saveError = 0; saved = false
                scope.launch {
                    try {
                        val response = session.updateProfileContact(body)
                        when(response.status) {
                            200 -> { saved = true; editing = false; attempt++ }
                            401 -> onSessionRejected()
                            400 -> saveError = R.string.mobile_profile_invalid
                            403 -> saveError = R.string.mobile_access_denied
                            503 -> saveError = R.string.mobile_profile_unavailable
                            else -> saveError = R.string.mobile_profile_unavailable
                        }
                    } catch(e: CancellationException) { throw e }
                    catch(_: Exception) { saveError = R.string.mobile_profile_unavailable }
                    finally { saving = false }
                }
            }, enabled = !saving, status = if(saving) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
        }
    }
}

/** One self-service change, or the field error that stops it. Never throws out of a click handler. */
internal data class ProfileContactDraft(val body: String?, val error: Int)

internal fun profileContactDraft(phone: String, emergencyName: String, emergencyPhone: String): ProfileContactDraft {
    val cleanPhone = phone.trim()
    val cleanName = emergencyName.trim()
    val cleanEmergencyPhone = emergencyPhone.trim()
    if (cleanPhone.isEmpty() && cleanName.isEmpty() && cleanEmergencyPhone.isEmpty())
        return ProfileContactDraft(null, R.string.mobile_profile_nothing_changed)
    if (cleanPhone.isNotEmpty() && cleanPhone.length !in 6..40)
        return ProfileContactDraft(null, R.string.mobile_profile_phone_invalid)
    // A number too short to be a number is a phone error whichever field it is in, and it is said
    // before the pair is called half-filled - the person has to fix the digits either way.
    if (cleanEmergencyPhone.isNotEmpty() && cleanEmergencyPhone.length !in 6..40)
        return ProfileContactDraft(null, R.string.mobile_profile_phone_invalid)
    if (cleanName.isEmpty() != cleanEmergencyPhone.isEmpty())
        return ProfileContactDraft(null, R.string.mobile_profile_emergency_incomplete)
    val body = JSONObject()
    val json = if (cleanPhone.isNotEmpty() && cleanName.isEmpty()) body.put("phone", cleanPhone).toString()
    else body.put("emergency", JSONObject().put("name", cleanName).put("phone", cleanEmergencyPhone)).toString()
    return ProfileContactDraft(json, 0)
}

/** The stored method, in the words the web uses. */
@Composable
private fun methodLabel(method: String): String = when(method) {
    "bank" -> stringResource(R.string.mobile_profile_bank_transfer)
    "wallet" -> stringResource(R.string.mobile_profile_wallet)
    else -> method
}
