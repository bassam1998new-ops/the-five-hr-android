package space.thefive.hr.ui.leave

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import space.thefive.hr.foundation.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.entry.*
import space.thefive.hr.ui.theme.FiveHrTheme

private data class SampleLeave(val id:String,val kind:Int,val person:Int,val dates:Int,val status:Int,val days:String)
private val samples=listOf(
    SampleLeave("DEMO-L1",R.string.leave_annual,R.string.people_sample_one,R.string.leave_dates_one,0,"3"),
    SampleLeave("DEMO-L2",R.string.leave_sick,R.string.people_sample_two,R.string.leave_dates_two,1,"1"),
    SampleLeave("DEMO-L3",R.string.leave_annual,R.string.people_sample_one,R.string.leave_dates_three,2,"2")
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun LeavePreview(employeeRole:Boolean,initialRecordId:String?=null) {
    var state by rememberSaveable { mutableStateOf(PreviewState.Ready) }
    var history by rememberSaveable { mutableIntStateOf(if(samples.any{it.id==initialRecordId && it.status!=0}) 1 else 0) }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var sheet by rememberSaveable { mutableStateOf(initialRecordId ?: "") }
    var kind by rememberSaveable { mutableIntStateOf(0) }
    var start by rememberSaveable { mutableStateOf<Long?>(null) }
    var end by rememberSaveable { mutableStateOf<Long?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    var declineNote by remember { mutableStateOf("") }
    var cancelConfirm by rememberSaveable { mutableStateOf(false) }
    var discard by rememberSaveable { mutableStateOf(false) }
    val unavailable=stringResource(R.string.review_not_connected)
    val dateLocale=fiveHrDateLocale()
    val labels=listOf(stringResource(R.string.leave_waiting),stringResource(R.string.leave_approved),stringResource(R.string.leave_declined))
    val kinds=listOf(stringResource(R.string.leave_annual),stringResource(R.string.leave_sick))
    val rows=samples.filter{(!employeeRole||it.person==R.string.people_sample_one)&&(history==0||it.status!=0)&&(filter==0||it.status==filter-1)}
    val record=samples.firstOrNull{it.id==sheet&&(!employeeRole||it.person==R.string.people_sample_one)}
    fun clearForm(){kind=0;start=null;end=null;note="";sheet="";discard=false}
    fun dirtyForm()=start!=null||end!=null||note.isNotBlank()||kind!=0
    fun closeForm(){if(dirtyForm())discard=true else clearForm()}
    fun newForm(){kind=0;start=null;end=null;note="";sheet="new"}
    val days=if(start!=null&&end!=null)ChronoUnit.DAYS.between(Instant.ofEpochMilli(start!!).atZone(ZoneOffset.UTC).toLocalDate(),
        Instant.ofEpochMilli(end!!).atZone(ZoneOffset.UTC).toLocalDate())+1 else null
    PreviewScreenFrame(stringResource(R.string.review_leave), actions = {
        if(state == PreviewState.Ready || state == PreviewState.Partial) FiveHrTopBarAction(stringResource(R.string.review_request_leave), {newForm()})
    }) {
    Text(stringResource(R.string.preview_sample_notice),style=FiveHrTheme.textStyles.small)
    FiveHrSegmentedControl(listOf(stringResource(R.string.leave_live),stringResource(R.string.leave_history)),history){history=it;filter=0}
    FiveHrStatePanel(state, message = when(state) { PreviewState.Empty, PreviewState.Zero -> stringResource(R.string.leave_empty); PreviewState.NoAccess -> stringResource(R.string.preview_access_explanation); else -> null }, onRetry = {state=PreviewState.Ready}, actionLabel = if(employeeRole) stringResource(R.string.review_request_leave) else null, onAction = if(employeeRole) {{newForm()}} else null){
        FiveHrNumberTiles(if(employeeRole)listOf(
            stringResource(R.string.leave_annual_left) to "12",
            stringResource(R.string.leave_sick_used) to "0",
            stringResource(R.string.leave_waiting) to "1")
            else listOf(stringResource(R.string.leave_waiting) to "1",
                stringResource(R.string.leave_approved_month) to "1",
                stringResource(R.string.leave_out_today) to "0"))
        val visibleFilters=if(history==1) listOf(0,2,3) else listOf(0,1,2,3)
        FiveHrFilterStrip(visibleFilters.map{if(it==0) stringResource(R.string.review_all) else labels[it-1]},
            visibleFilters.indexOf(filter).coerceAtLeast(0),
            tags=visibleFilters.map{listOf("leave-filter-all","leave-filter-waiting","leave-filter-approved","leave-filter-declined")[it]}){filter=visibleFilters[it]}
        if(rows.isEmpty()) FiveHrStatePanel(if(employeeRole && filter == 0 && history == 0) PreviewState.Empty else PreviewState.Zero,
            stringResource(R.string.leave_empty),
            actionLabel = if(employeeRole && filter == 0 && history == 0) stringResource(R.string.review_request_leave) else null,
            onAction = if(employeeRole && filter == 0 && history == 0) {{newForm()}} else null)
        else FiveHrGroupedList{
            rows.forEach{item->
                val name=stringResource(item.person)
                val target = item.id == initialRecordId
                val requester=remember(item.id){BringIntoViewRequester()}
                LaunchedEffect(target) { if(target) { withFrameNanos{}; requester.bringIntoView() } }
                val typeLabel=stringResource(item.kind)
                val dateLabel=stringResource(item.dates)
                val dayLabel=stringResource(R.string.leave_days_count,item.days)
                val rowDescription=listOf(name,typeLabel,dateLabel,dayLabel,labels[item.status]).joinToString(", ")
                FiveHrGroupRow(typeLabel,if(employeeRole) dateLabel else name+" / "+dateLabel,
                    modifier=Modifier.bringIntoViewRequester(requester).then(if(target) Modifier.background(FiveHrTheme.colors.brandTint) else Modifier)
                        .semantics(mergeDescendants=true) { contentDescription=rowDescription },
                    onClick={sheet=item.id;cancelConfirm=false;declineNote=""},
                    start={if(employeeRole) FiveGlyph("clock") else FiveHrAvatar(name)},
                    end={FiveHrStatusDot(labels[item.status],when(item.status){
                        0->FiveHrTheme.colors.attention;1->FiveHrTheme.colors.done;else->FiveHrTheme.colors.failed})})
            }
        }
    }
    PreviewStates(state){state=it}
    }
    if(sheet=="new")FiveHrBottomSheet(stringResource(R.string.review_request_leave),{closeForm()},
        canDismiss={if(dirtyForm()){discard=true;false}else true}){
        FiveHrSelectField(stringResource(R.string.leave_type),kinds,kind){kind=it}
        val dateLabel=if(start!=null&&end!=null)
            formatPickerDate(start!!,dateLocale)+" - "+formatPickerDate(end!!,dateLocale)
            else stringResource(R.string.leave_choose_dates)
        FiveHrGroupedList { FiveHrGroupRow(dateLabel, onClick={sheet="dates"}, start={FiveGlyph("calendar")}) }
        if(days!=null)Text(stringResource(R.string.leave_days_count,days.toString()))
        FiveHrTextareaField(stringResource(R.string.leave_note),note,{note=it})
        FiveHrGroupRow(stringResource(R.string.detail_balance_impact),
            if(days!=null && days>0 && kind==0 && employeeRole) stringResource(R.string.detail_sample_balance, (12-days).toString())
            else stringResource(R.string.review_not_set))
        FivePrimaryButton(stringResource(R.string.leave_send),{},enabled=false,disabledReason=unavailable)
        FiveSecondaryButton(stringResource(R.string.att_cancel),{closeForm()})
    }
    if(sheet=="dates"){
        val dateState=rememberDateRangePickerState(initialSelectedStartDateMillis=start,initialSelectedEndDateMillis=end)
        DatePickerDialog(onDismissRequest={sheet="new"},
            confirmButton={TextButton(onClick={start=dateState.selectedStartDateMillis;end=dateState.selectedEndDateMillis;sheet="new"},
                enabled=dateState.selectedStartDateMillis!=null&&dateState.selectedEndDateMillis!=null){Text(stringResource(R.string.leave_use_dates))}},
            dismissButton={TextButton(onClick={sheet="new"}){Text(stringResource(R.string.att_cancel))}}){
            DateRangePicker(state=dateState,modifier=Modifier.heightIn(min=360.dp,max=480.dp))
        }
    }
    if(discard) FiveHrDangerConfirm(stringResource(R.string.leave_discard),
        confirmLabel=stringResource(R.string.leave_discard_action), keepLabel=stringResource(R.string.leave_keep_editing),
        onKeep={discard=false}, onConfirm={clearForm()})
    if(record!=null)FiveHrBottomSheet(stringResource(record.kind),{sheet="";cancelConfirm=false}){
        Text(stringResource(record.person),style=FiveHrTheme.textStyles.itemTitle)
        Text(stringResource(record.dates))
        FiveHrStatusDot(labels[record.status],when(record.status){0->FiveHrTheme.colors.attention;1->FiveHrTheme.colors.done;else->FiveHrTheme.colors.failed})
        Text(stringResource(R.string.leave_days_count,record.days))
        Text(stringResource(R.string.leave_note)+": "+stringResource(R.string.review_not_set))
        Text(stringResource(R.string.leave_attachment)+": "+stringResource(R.string.review_not_set))
        if(record.status==0){
            if(employeeRole){
                if(!cancelConfirm)FiveSecondaryButton(stringResource(R.string.leave_cancel_request),{cancelConfirm=true})
                else FiveHrInlineConfirm(stringResource(R.string.leave_cancel_question),
                    stringResource(R.string.leave_cancel_request), stringResource(R.string.leave_keep),
                    onKeep={cancelConfirm=false}, onConfirm={}, enabled=false, disabledReason=unavailable)
            }else{
                val requesterName=stringResource(record.person)
                val approveLabel=stringResource(R.string.a11y_approve_request,requesterName)
                FivePrimaryButton(stringResource(R.string.leave_approve),{},modifier=Modifier.semantics {
                    contentDescription=approveLabel
                },enabled=false,disabledReason=unavailable)
                FiveHrTextareaField(stringResource(R.string.leave_decline_reason),declineNote,{declineNote=it})
                FiveHrDangerAction(stringResource(R.string.leave_decline),{},enabled=false,
                    description=stringResource(R.string.a11y_decline_request,requesterName))
                Text(unavailable,style=FiveHrTheme.textStyles.small)
            }
        }
    }
}
