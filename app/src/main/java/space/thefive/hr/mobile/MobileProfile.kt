package space.thefive.hr.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneOffset
import space.thefive.hr.foundation.R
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
) {
    companion object {
        fun parse(body: String, workplace: String): MobileProfileItem {
            val json = JSONObject(body)
            require(json.keys().asSequence().toSet() == setOf("orgId", "item"))
            require(json.get("orgId") == workplace)
            val item = json.getJSONObject("item")
            require(item.keys().asSequence().toSet() ==
                setOf("name", "position", "department", "branch", "startDate", "workEmail"))
            fun optional(key: String): String? = if (item.isNull(key)) null else item.get(key) as String
            return MobileProfileItem(item.get("name") as String, optional("position"),
                optional("department"), optional("branch"), optional("startDate")?.let { LocalDate.parse(it) },
                optional("workEmail"))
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
    var attempt by remember(session, workplace, userId) { mutableIntStateOf(0) }
    var profile by remember(session, workplace, userId, attempt) { mutableStateOf<MobileProfileItem?>(null) }
    var loading by remember(session, workplace, userId, attempt) { mutableStateOf(true) }
    var error by remember(session, workplace, userId, attempt) { mutableIntStateOf(0) }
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
                FiveCard(Modifier.testTag("mobile-profile-card")) {
                    ProfileField(R.string.mobile_profile_name, item.name)
                    ProfileField(R.string.mobile_profile_position, item.position)
                    ProfileField(R.string.mobile_profile_department, item.department)
                    ProfileField(R.string.mobile_profile_branch, item.branch)
                    ProfileField(R.string.mobile_profile_start_date, date)
                    ProfileField(R.string.mobile_profile_work_email, item.workEmail)
                }
                FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ })
            }
        }
    }
}
