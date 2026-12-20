package space.thefive.hr.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneOffset
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

internal val mobilePeopleId = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
internal const val MOBILE_PEOPLE_MAX_PAGE = 99999

internal data class MobilePerson(
    val id: String, val name: String, val position: String?, val department: String?,
    val branch: String?, val status: String?, val startDate: LocalDate? = null,
) {
    companion object {
        internal fun parse(row: JSONObject, directory: Boolean, detail: Boolean = false): MobilePerson {
            val fields = setOf("id", "name", "position", "department", "branch") +
                (if (directory) emptySet() else setOf("status")) +
                (if (detail) setOf("startDate") else emptySet())
            require(row.keys().asSequence().toSet() == fields)
            fun required(key: String): String = (row.get(key) as? String ?: error("invalid_people_field"))
                .also { require(it.isNotBlank()) }
            fun optional(key: String): String? = if (row.isNull(key)) null else row.get(key) as String
            val id = required("id").also { require(mobilePeopleId.matches(it)) }
            val status = if(directory) null else required("status").also { require(it in setOf("active", "on_leave")) }
            return MobilePerson(id, required("name"), optional("position"), optional("department"),
                optional("branch"), status, if(detail) optional("startDate")?.let(LocalDate::parse) else null)
        }
        fun detail(body: String, workplace: String, id: String): MobilePerson {
            val json = JSONObject(body)
            require(json.get("orgId") == workplace)
            return parse(json.getJSONObject("item"), directory = false, detail = true).also { require(it.id == id) }
        }
    }
}

internal data class MobilePeoplePage(val scope: String, val page: Int, val canOpenDetail: Boolean,
    val items: List<MobilePerson>, val hasMore: Boolean) {
    companion object {
        fun parse(body: String, workplace: String, expectedPage: Int): MobilePeoplePage {
            val json = JSONObject(body)
            require(json.get("orgId") == workplace)
            require(json.get("page") == expectedPage && expectedPage in 1..MOBILE_PEOPLE_MAX_PAGE)
            require(json.get("pageSize") == 25)
            val scope = json.get("scope") as String
            require(scope in setOf("all", "team", "directory"))
            val detail = json.get("canOpenDetail") as Boolean
            require(detail == (scope != "directory"))
            val more = json.get("hasMore") as Boolean
            val records = json.getJSONArray("items")
            require(records.length() <= 25 && (!more || records.length() == 25))
            val rows = (0 until records.length()).map { MobilePerson.parse(records.getJSONObject(it), !detail) }
            require(rows.map { it.id }.distinct().size == rows.size)
            return MobilePeoplePage(scope, expectedPage, detail, rows, more)
        }
    }
}

@Composable
private fun PeopleStatus(status: String?) {
    if(status != null) FiveHrStatusDot(stringResource(if(status == "active") R.string.mobile_people_active else R.string.mobile_people_on_leave),
        if(status == "active") FiveHrTheme.colors.done else FiveHrTheme.colors.attention)
}

@Composable
internal fun MobilePeople(session: MobileSession, workplace: String, userId: String,
    onBack: () -> Unit, onSessionRejected: () -> Unit, onOpenPerson: (String) -> Unit = {}) {
    var page by remember(workplace,userId) { mutableIntStateOf(1) }
    var selected by remember(workplace,userId) { mutableStateOf<String?>(null) }
    var attempt by remember(workplace,userId) { mutableIntStateOf(0) }
    var list by remember(workplace,userId,page,selected,attempt) { mutableStateOf<MobilePeoplePage?>(null) }
    var person by remember(workplace,userId,page,selected,attempt) { mutableStateOf<MobilePerson?>(null) }
    var loading by remember(workplace,userId,page,selected,attempt) { mutableStateOf(true) }
    var error by remember(workplace,userId,page,selected,attempt) { mutableIntStateOf(0) }
    val toast = remember { SnackbarHostState() }
    val scroll = rememberScrollState()
    LaunchedEffect(workplace,userId,page,selected,attempt) {
        val target = selected
        try {
            scroll.scrollTo(0)
            val response = if(target == null) session.people(page) else session.person(target)
            when(response.status) {
                200 -> if(target == null) list = MobilePeoplePage.parse(response.body, workplace, page)
                    else person = MobilePerson.detail(response.body, workplace, target)
                401 -> onSessionRejected()
                403 -> error = R.string.mobile_access_denied
                404 -> error = R.string.mobile_people_not_found
                429 -> error = R.string.mobile_rate_limited
                else -> error = R.string.mobile_unavailable
            }
        } catch(e: CancellationException) { throw e }
        catch(_: Exception) { error = R.string.mobile_unavailable }
        finally { loading = false }
    }
    val back: () -> Unit = { if(selected != null) selected = null else onBack() }
    BackHandler { back() }
    FiveHrScreenScaffold(topBar = { FiveHrTopBar(stringResource(if(selected == null) R.string.people_title else R.string.people_profile), back) },
        bottomBar = {}, toastHostState = toast) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.mobile_people_read_only), style = FiveHrTheme.textStyles.small)
            if(loading) FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
            else if(error != 0) FiveHrStatePanel(
                if(error == R.string.mobile_access_denied) StatePanelState.NoAccess else StatePanelState.Error,
                stringResource(error), onRetry = if(error == R.string.mobile_access_denied || error == R.string.mobile_people_not_found) null else {{ attempt++ }})
            else if(selected == null) list?.let { data ->
                if(!data.canOpenDetail) FiveHrMessage(stringResource(R.string.mobile_people_directory_only))
                else if(data.scope == "team") Text(stringResource(R.string.mobile_people_team),style=FiveHrTheme.textStyles.small)
                if(data.items.isEmpty()) FiveHrStatePanel(StatePanelState.Empty,stringResource(R.string.people_empty))
                else FiveHrGroupedList {
                    data.items.forEach { row ->
                        FiveHrGroupRow(row.name, listOfNotNull(row.position,row.department,row.branch).filter { it.isNotBlank() }.joinToString(" / ").ifBlank { null },
                            onClick = if(data.canOpenDetail) {{ onOpenPerson(row.id) }} else null,
                            start = { FiveHrAvatar(row.name) }, end = { PeopleStatus(row.status) },
                            modifier = Modifier.testTag("mobile-person-" + row.id))
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.SpaceBetween) {
                    if(page > 1) TextButton(onClick={page--},modifier=Modifier.heightIn(min=48.dp).testTag("mobile-people-prev")) { Text(stringResource(R.string.mobile_people_previous)) }
                    Text(stringResource(R.string.mobile_people_page,page.toString()),style=FiveHrTheme.textStyles.smallBold)
                    if(data.hasMore && page < MOBILE_PEOPLE_MAX_PAGE) TextButton(onClick={page++},modifier=Modifier.heightIn(min=48.dp).testTag("mobile-people-next")) { Text(stringResource(R.string.mobile_people_next)) }
                }
                if(data.hasMore && page == MOBILE_PEOPLE_MAX_PAGE) Text(stringResource(R.string.mobile_people_limit),style=FiveHrTheme.textStyles.small)
                FiveSecondaryButton(stringResource(R.string.mobile_refresh_access),{attempt++})
            } else person?.let { row ->
                FiveCard {
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                        FiveHrAvatar(row.name,56.dp)
                        Column(Modifier.weight(1f)) {
                            Text(row.name,style=FiveHrTheme.textStyles.sectionTitle)
                            row.position?.let { Text(it) }
                            PeopleStatus(row.status)
                        }
                    }
                }
                val unset=stringResource(R.string.review_not_set)
                val locale=fiveHrDateLocale()
                FiveHrGroupedList {
                    FiveHrGroupRow(stringResource(R.string.mobile_people_position),row.position ?: unset)
                    FiveHrGroupRow(stringResource(R.string.people_department),row.department ?: unset)
                    FiveHrGroupRow(stringResource(R.string.mobile_people_branch),row.branch ?: unset)
                    FiveHrGroupRow(stringResource(R.string.profile_hire_date),row.startDate?.let {
                        formatPickerDate(it.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),locale,true)
                    } ?: unset)
                }
                FiveSecondaryButton(stringResource(R.string.mobile_refresh_access),{attempt++})
            }
        }
    }
}
