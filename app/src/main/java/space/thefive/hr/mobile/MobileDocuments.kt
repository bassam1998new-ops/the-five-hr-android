package space.thefive.hr.mobile

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneOffset
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

internal data class MobileDocument(val id: String, val name: String, val docType: String,
    val expiresAt: LocalDate?, val status: String, val daysUntil: Int?)
internal data class MobileDocumentsPage(val items: List<MobileDocument>, val hasMore: Boolean) {
    companion object {
        fun parse(body: String, workplace: String, page: Int): MobileDocumentsPage {
            val json = JSONObject(body)
            require(json.get("orgId") == workplace && json.get("page") == page && page in 1..99999)
            require(json.get("pageSize") == 25)
            val more = json.get("hasMore") as Boolean
            val rows = json.getJSONArray("items")
            require(rows.length() <= 25 && (!more || rows.length() == 25))
            val items = (0 until rows.length()).map {
                val row = rows.getJSONObject(it)
                require(row.keys().asSequence().toSet() == setOf("id","name","docType","expiresAt","status","daysUntil"))
                val id = row.get("id") as String
                require(mobilePeopleId.matches(id))
                val status = row.get("status") as String
                require(status in setOf("none","valid","expiring","expired"))
                MobileDocument(id, row.get("name") as String, row.get("docType") as String,
                    if(row.isNull("expiresAt")) null else LocalDate.parse(row.get("expiresAt") as String), status,
                    if(row.isNull("daysUntil")) null else row.getInt("daysUntil"))
            }
            require(items.map { it.id }.distinct().size == items.size)
            return MobileDocumentsPage(items, more)
        }
    }
}

@Composable
private fun DocumentStatus(status: String) {
    val label = when(status) {
        "expired" -> R.string.mobile_documents_expired
        "expiring" -> R.string.mobile_documents_expiring
        "valid" -> R.string.mobile_documents_valid
        else -> R.string.mobile_documents_no_expiry
    }
    val color = when(status) {
        "expired" -> FiveHrTheme.colors.failed
        "expiring" -> FiveHrTheme.colors.attention
        else -> FiveHrTheme.colors.done
    }
    FiveHrStatusDot(stringResource(label), color)
}

@Composable
internal fun MobileDocuments(session: MobileSession, workplace: String, userId: String,
    onBack: () -> Unit, onSessionRejected: () -> Unit,
    onOpenDocument: (MobileDocument) -> Unit = {}) {
    var page by remember(workplace,userId) { mutableIntStateOf(1) }
    var attempt by remember(workplace,userId) { mutableIntStateOf(0) }
    var data by remember(workplace,userId,page,attempt) { mutableStateOf<MobileDocumentsPage?>(null) }
    var loading by remember(workplace,userId,page,attempt) { mutableStateOf(true) }
    var error by remember(workplace,userId,page,attempt) { mutableIntStateOf(0) }
    val toast = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showUpload by remember(workplace) { mutableStateOf(false) }
    // The document itself opens over the list: the sheet shows it, its expiry and its file.
    var opened by remember(workplace) { mutableStateOf<MobileDocument?>(null) }
    var docType by remember(workplace) { mutableStateOf("other") }
    var expiry by remember(workplace) { mutableStateOf("") }
    var uploading by remember(workplace) { mutableStateOf(false) }
    var uploadError by remember(workplace) { mutableIntStateOf(0) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        uploading = true
        uploadError = 0
        scope.launch {
            try {
                val bytes: ByteArray? = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }
                val name = uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "document"
                val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
                if (bytes == null || bytes.isEmpty()) { uploadError = R.string.mobile_documents_upload_failed; return@launch }
                val response = session.uploadDocument(docType, expiry.takeIf { it.isNotBlank() }, name, mime, bytes)
                when (response.status) {
                    200 -> { showUpload = false; expiry = ""; attempt++ }
                    401 -> onSessionRejected()
                    400 -> uploadError = R.string.mobile_documents_upload_refused
                    else -> uploadError = R.string.mobile_documents_upload_failed
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { uploadError = R.string.mobile_documents_upload_failed }
            finally { uploading = false }
        }
    }
    val scroll = rememberScrollState()
    LaunchedEffect(workplace,userId,page,attempt) {
        try {
            scroll.scrollTo(0)
            val response = session.docs(page)
            when(response.status) {
                200 -> data = MobileDocumentsPage.parse(response.body,workplace,page)
                401 -> onSessionRejected()
                403 -> error = R.string.mobile_access_denied
                429 -> error = R.string.mobile_rate_limited
                else -> error = R.string.mobile_unavailable
            }
        } catch(e: CancellationException) { throw e }
        catch(_: Exception) { error = R.string.mobile_unavailable }
        finally { loading = false }
    }
    BackHandler { onBack() }
    FiveHrScreenScaffold(topBar = { FiveHrTopBar(stringResource(R.string.mobile_documents_title), onBack) },
        bottomBar = {}, toastHostState = toast) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if(loading) FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
            else if(error != 0) FiveHrStatePanel(
                if(error == R.string.mobile_access_denied) StatePanelState.NoAccess else StatePanelState.Error,
                stringResource(error), onRetry = if(error == R.string.mobile_access_denied) null else {{ attempt++ }})
            else data?.let { result ->
                result.items.firstOrNull { it.status == "expiring" && it.daysUntil != null }?.let { soon ->
                    FiveCard {
                        Text(stringResource(R.string.mobile_documents_alert, soon.name, soon.daysUntil ?: 0),
                            style = FiveHrTheme.textStyles.itemTitle)
                        Text(stringResource(R.string.mobile_documents_alert_body),
                            style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                    }
                }
                FivePrimaryButton(stringResource(R.string.mobile_documents_upload),
                    { uploadError = 0; showUpload = true },
                    modifier = Modifier.fillMaxWidth().testTag("mobile-documents-upload"))
                if(result.items.isEmpty()) FiveHrStatePanel(StatePanelState.Empty,stringResource(R.string.mobile_documents_empty))
                else FiveHrGroupedList {
                    result.items.forEach { row ->
                        val date = row.expiresAt?.let {
                            formatPickerDate(it.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),fiveHrDateLocale(),true)
                        }
                        val meta = docTypeLabel(row.docType) + " · " + when {
                            row.status == "expired" && date != null -> stringResource(R.string.mobile_documents_expired_on, date)
                            date != null -> stringResource(R.string.mobile_documents_expires, date)
                            else -> stringResource(R.string.mobile_documents_no_expiry).lowercase()
                        }
                        FiveHrGroupRow(row.name, meta, end = { DocumentStatus(row.status) },
                            onClick = { onOpenDocument(row); opened = row },
                            modifier = Modifier.testTag("mobile-document-" + row.id))
                    }
                }
                if(page > 1 || result.hasMore) Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.SpaceBetween) {
                    if(page > 1) TextButton(onClick={page--},modifier=Modifier.heightIn(min=48.dp)) { Text(stringResource(R.string.mobile_people_previous)) }
                    Text(stringResource(R.string.mobile_people_page,page.toString()),style=FiveHrTheme.textStyles.smallBold)
                    if(result.hasMore && page < 99999) TextButton(onClick={page++},modifier=Modifier.heightIn(min=48.dp)) { Text(stringResource(R.string.mobile_people_next)) }
                }
                Text(stringResource(R.string.mobile_documents_read_only), style = FiveHrTheme.textStyles.small,
                    color = FiveHrTheme.colors.textQuiet)
                FiveSecondaryButton(stringResource(R.string.mobile_refresh_access),{attempt++})
            }
        }
    }
    opened?.let { document ->
        MobileDocumentSheet(document, canArchive = false, api = peopleDocsApi(session),
            onDismiss = { opened = null }, onArchive = {}, onSessionRejected = onSessionRejected)
    }
    if (showUpload) {
        FiveHrBottomSheet(stringResource(R.string.mobile_documents_upload), onDismiss = { if (!uploading) showUpload = false },
            canDismiss = { !uploading }) {
            Text(stringResource(R.string.mobile_documents_upload_type), style = FiveHrTheme.textStyles.smallBold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("national_id", "passport", "visa", "certificate", "other").forEach { type ->
                    TextButton(onClick = { docType = type }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(docTypeLabel(type), style = FiveHrTheme.textStyles.smallBold,
                            color = if (docType == type) FiveHrTheme.colors.brand else FiveHrTheme.colors.textQuiet)
                    }
                }
            }
            FiveField(stringResource(R.string.mobile_documents_upload_expiry), expiry, { expiry = it.take(10) })
            if (uploadError != 0) Text(stringResource(uploadError), color = FiveHrTheme.colors.failed,
                style = FiveHrTheme.textStyles.small)
            FivePrimaryButton(stringResource(if (uploading) R.string.mobile_documents_uploading else R.string.mobile_documents_upload_choose),
                { picker.launch(arrayOf("application/pdf", "image/*")) },
                modifier = Modifier.fillMaxWidth().testTag("mobile-documents-choose"),
                enabled = !uploading,
                disabledReason = if (uploading) stringResource(R.string.mobile_documents_uploading) else null,
                status = if (uploading) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
            FiveSecondaryButton(stringResource(R.string.mobile_leave_cancel), { showUpload = false }, enabled = !uploading,
                disabledReason = if (uploading) stringResource(R.string.mobile_documents_uploading) else null)
        }
    }
}

/** The register's own words for a type, so what the person picks is what HR sees. */
@Composable
internal fun docTypeLabel(type: String): String = when (type) {
    "national_id" -> stringResource(R.string.mobile_documents_type_national_id)
    "passport" -> stringResource(R.string.mobile_documents_type_passport)
    "visa" -> stringResource(R.string.mobile_documents_type_visa)
    "certificate" -> stringResource(R.string.mobile_documents_type_certificate)
    else -> stringResource(R.string.mobile_documents_type_other)
}
