package space.thefive.hr.ui.documents

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import androidx.compose.ui.unit.dp
import space.thefive.hr.foundation.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.entry.*
import space.thefive.hr.ui.theme.FiveHrTheme

private data class SampleDoc(val id:String,val title:Int,val owner:Int,val category:Int,val expiry:Int,val status:Int)
private val records=listOf(
    SampleDoc("DEMO-D1",R.string.doc_contract,R.string.people_sample_one,3,R.string.doc_expiry_one,0),
    SampleDoc("DEMO-D2",R.string.doc_id,R.string.people_sample_one,4,R.string.doc_expiry_two,1),
    SampleDoc("DEMO-D3",R.string.doc_contract,R.string.people_sample_two,3,R.string.doc_expiry_three,2)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentsPreview(employeeRole:Boolean, initialPickerMonthMillis:Long?=null) {
    var state by rememberSaveable { mutableStateOf(PreviewState.Ready) }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var sheet by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableIntStateOf(0) }
    var owner by rememberSaveable { mutableIntStateOf(0) }
    var expiry by rememberSaveable { mutableStateOf<Long?>(null) }
    var confirm by rememberSaveable { mutableStateOf(false) }
    var discardUpload by rememberSaveable { mutableStateOf(false) }
    fun resetUpload() { type=0; owner=0; expiry=null; discardUpload=false; sheet="" }
    fun dirtyUpload() = type!=0 || owner!=0 || expiry!=null
    fun closeUpload() {
        if(dirtyUpload()) discardUpload=true
        else resetUpload()
    }
    val dateLocale=fiveHrDateLocale()
    val unavailable=stringResource(R.string.review_not_connected)
    val statuses=listOf(stringResource(R.string.doc_valid),stringResource(R.string.doc_expiring),stringResource(R.string.doc_expired))
    val visible=records.filter{!employeeRole||it.owner==R.string.people_sample_one}
    val rows=visible.filter{
        (stringResource(it.title).contains(query,true)||stringResource(it.owner).contains(query,true)) &&
            (filter==0||filter<=2&&it.status==filter||filter>=3&&it.category==filter)
    }
    val selected=visible.firstOrNull{it.id==sheet}
    PreviewScreenFrame(stringResource(if(employeeRole) R.string.doc_mine else R.string.doc_title), actions = {
        if(!employeeRole && (state == PreviewState.Ready || state == PreviewState.Partial))
            FiveHrTopBarAction(stringResource(R.string.doc_upload), {resetUpload();sheet="upload"})
    }) {
    Text(stringResource(R.string.preview_sample_notice),style=FiveHrTheme.textStyles.small)
    FiveHrStatePanel(state, message = when(state) { PreviewState.Empty, PreviewState.Zero -> stringResource(R.string.doc_empty); PreviewState.NoAccess -> stringResource(R.string.preview_access_explanation); else -> null }, onRetry = {state=PreviewState.Ready}, actionLabel = if(!employeeRole) stringResource(R.string.people_clear) else null, onAction = if(!employeeRole) {{query="";filter=0;state=PreviewState.Ready}} else null){
        if(!employeeRole){
            FiveHrNumberTiles(listOf(stringResource(R.string.doc_total) to "3",statuses[1] to "1",statuses[2] to "1",stringResource(R.string.doc_pending) to "0"))
            FiveField(stringResource(R.string.review_search),query,{query=it})
            FiveHrFilterStrip(listOf(stringResource(R.string.review_all),statuses[1],statuses[2],
                stringResource(R.string.doc_contracts),stringResource(R.string.doc_ids)),filter){filter=it}
        }
        if(rows.isEmpty()) FiveHrStatePanel(PreviewState.Empty, stringResource(R.string.doc_empty),
            actionLabel = if(!employeeRole && (query.isNotBlank() || filter != 0)) stringResource(R.string.people_clear) else null,
            onAction = if(!employeeRole && (query.isNotBlank() || filter != 0)) {{query="";filter=0}} else null)
        else FiveHrGroupedList{
            rows.forEach{item->
                FiveHrGroupRow(stringResource(item.title),stringResource(item.owner)+" / "+stringResource(item.expiry),
                    onClick={sheet=item.id;confirm=false},start={FiveGlyph("document")},
                    end={FiveHrStatusDot(statuses[item.status],when(item.status){
                        0->FiveHrTheme.colors.done;1->FiveHrTheme.colors.attention;else->FiveHrTheme.colors.failed})})
            }
        }
    }
    PreviewStates(state){state=it;sheet=""}
    }
    if(sheet=="upload"&&!employeeRole)FiveHrBottomSheet(stringResource(R.string.doc_upload),{closeUpload()},
        canDismiss={if(dirtyUpload()){discardUpload=true;false}else true}){
        FiveHrSelectField(stringResource(R.string.doc_type),listOf(stringResource(R.string.doc_contract),stringResource(R.string.doc_id)),type){type=it}
        FiveHrSelectField(stringResource(R.string.people_title),listOf(stringResource(R.string.people_sample_one),stringResource(R.string.people_sample_two)),owner){owner=it}
        val expiryLabel=stringResource(R.string.doc_expiry)
        Text(expiryLabel,style=FiveHrTheme.textStyles.smallBold)
        FiveHrGroupedList {
            FiveHrGroupRow(expiry?.let{formatPickerDate(it,dateLocale,includeYear=true)}
                ?: stringResource(R.string.a11y_choose_expiry),onClick={sheet="expiry"},
                start={FiveGlyph("calendar")},modifier=Modifier.testTag("document-expiry-date")
                    .semantics { contentDescription=expiryLabel })
        }
        FiveSecondaryButton(stringResource(R.string.doc_choose_file),{},enabled=false,disabledReason=unavailable)
        FivePrimaryButton(stringResource(R.string.doc_upload),{},enabled=false,disabledReason=unavailable)
        FiveSecondaryButton(stringResource(R.string.att_cancel),{closeUpload()})
    }
    if(sheet=="expiry"&&!employeeRole) {
        val dateState=rememberDatePickerState(initialSelectedDateMillis=expiry,
            initialDisplayedMonthMillis=expiry ?: initialPickerMonthMillis ?: System.currentTimeMillis())
        DatePickerDialog(onDismissRequest={sheet="upload"},
            confirmButton={TextButton(onClick={expiry=dateState.selectedDateMillis;sheet="upload"},
                enabled=dateState.selectedDateMillis!=null,modifier=Modifier.testTag("document-expiry-confirm")) {
                Text(stringResource(R.string.a11y_use_date))
            }},dismissButton={TextButton(onClick={sheet="upload"}){Text(stringResource(R.string.att_cancel))}}) {
            FiveHrModalContent { DatePicker(state=dateState) }
        }
    }
    if(discardUpload) FiveHrDangerConfirm(stringResource(R.string.leave_discard),
        confirmLabel=stringResource(R.string.leave_discard_action), keepLabel=stringResource(R.string.leave_keep_editing),
        onKeep={discardUpload=false}, onConfirm={resetUpload()})
    if(selected!=null)FiveHrBottomSheet(stringResource(selected.title),{sheet=""}){
        FiveHrGroupedList{
            FiveHrGroupRow(stringResource(R.string.doc_owner),stringResource(selected.owner))
            FiveHrGroupRow(stringResource(R.string.doc_type),stringResource(selected.title))
            FiveHrGroupRow(stringResource(R.string.doc_expiry),stringResource(selected.expiry))
            FiveHrGroupRow(stringResource(R.string.doc_uploaded),stringResource(R.string.review_not_set))
            FiveHrGroupRow(stringResource(R.string.doc_status),end={FiveHrStatusDot(statuses[selected.status],
                when(selected.status){0->FiveHrTheme.colors.done;1->FiveHrTheme.colors.attention;else->FiveHrTheme.colors.failed})})
        }
        FivePrimaryButton(stringResource(R.string.doc_open),{},enabled=false,disabledReason=unavailable)
        FiveSecondaryButton(stringResource(R.string.doc_download),{},enabled=false,disabledReason=unavailable)
        if(employeeRole&&selected.status!=0)FiveSecondaryButton(stringResource(R.string.doc_renew),{},enabled=false,disabledReason=unavailable)
        if(!employeeRole){
            if(!confirm)FiveSecondaryButton(stringResource(R.string.doc_delete),{confirm=true})
            else FiveHrInlineConfirm(stringResource(R.string.doc_delete_question),
                stringResource(R.string.doc_delete), stringResource(R.string.leave_keep),
                onKeep={confirm=false}, onConfirm={}, enabled=false, disabledReason=unavailable)
        }
    }
}
