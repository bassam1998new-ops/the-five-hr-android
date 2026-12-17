package space.thefive.hr.ui.leave

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeavePreview(employeeRole:Boolean,initialRecordId:String?=null) {
    var state by rememberSaveable { mutableStateOf(PreviewState.Ready) }
    var history by rememberSaveable { mutableIntStateOf(0) }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var sheet by rememberSaveable { mutableStateOf(initialRecordId ?: "") }
    var kind by rememberSaveable { mutableIntStateOf(0) }
    var start by rememberSaveable { mutableStateOf<Long?>(null) }
    var end by rememberSaveable { mutableStateOf<Long?>(null) }
    var note by remember { mutableStateOf("") }
    var declineNote by remember { mutableStateOf("") }
    var cancelConfirm by rememberSaveable { mutableStateOf(false) }
    var discard by rememberSaveable { mutableStateOf(false) }
    val unavailable=stringResource(R.string.review_not_connected)
    val labels=listOf(stringResource(R.string.leave_waiting),stringResource(R.string.leave_approved),stringResource(R.string.leave_declined))
    val kinds=listOf(stringResource(R.string.leave_annual),stringResource(R.string.leave_sick))
    val rows=samples.filter{(!employeeRole||it.person==R.string.people_sample_one)&&(history==0||it.status!=0)&&(filter==0||it.status==filter-1)}
    val record=samples.firstOrNull{it.id==sheet&&(!employeeRole||it.person==R.string.people_sample_one)}
    fun clearForm(){kind=0;start=null;end=null;note="";sheet="";discard=false}
    fun closeForm(){if(start!=null||end!=null||note.isNotBlank()||kind!=0)discard=true else clearForm()}
    fun newForm(){kind=0;start=null;end=null;note="";sheet="new"}
    val days=if(start!=null&&end!=null)ChronoUnit.DAYS.between(Instant.ofEpochMilli(start!!).atZone(ZoneOffset.UTC).toLocalDate(),
        Instant.ofEpochMilli(end!!).atZone(ZoneOffset.UTC).toLocalDate())+1 else null
    PreviewScreenFrame(stringResource(R.string.review_leave), actions = {
        if(state == PreviewState.Ready || state == PreviewState.Partial) FiveHrTopBarAction(stringResource(R.string.review_request_leave), {newForm()})
    }) {
    Text(stringResource(R.string.preview_sample_notice),style=FiveHrTheme.textStyles.small)
    FiveHrSegmentedControl(listOf(stringResource(R.string.leave_live),stringResource(R.string.leave_history)),history){history=it}
    FiveHrStatePanel(state, message = when(state) { PreviewState.Empty, PreviewState.Zero -> stringResource(R.string.leave_empty); PreviewState.NoAccess -> stringResource(R.string.preview_access_explanation); else -> null }, onRetry = {state=PreviewState.Ready}, actionLabel = if(employeeRole) stringResource(R.string.review_request_leave) else null, onAction = if(employeeRole) {{newForm()}} else null){
        FiveHrNumberTiles(if(employeeRole)listOf(
            stringResource(R.string.leave_annual_left) to "12",
            stringResource(R.string.leave_sick_used) to "0",
            stringResource(R.string.leave_waiting) to "1")
            else listOf(stringResource(R.string.leave_waiting) to "1",
                stringResource(R.string.leave_approved_month) to "1",
                stringResource(R.string.leave_out_today) to "0"))
        FiveHrFilterStrip(listOf(stringResource(R.string.review_all))+labels,filter){filter=it}
        if(rows.isEmpty()) FiveHrStatePanel(if(employeeRole && filter == 0 && history == 0) PreviewState.Empty else PreviewState.Zero,
            stringResource(R.string.leave_empty),
            actionLabel = if(employeeRole && filter == 0 && history == 0) stringResource(R.string.review_request_leave) else null,
            onAction = if(employeeRole && filter == 0 && history == 0) {{newForm()}} else null)
        else FiveHrGroupedList{
            rows.forEach{item->
                val name=stringResource(item.person)
                FiveHrGroupRow(stringResource(item.kind),stringResource(item.dates),
                    onClick={sheet=item.id;cancelConfirm=false;declineNote=""},
                    start={if(employeeRole) FiveGlyph("clock") else FiveHrAvatar(name)},
                    end={FiveHrStatusDot(labels[item.status],when(item.status){
                        0->FiveHrTheme.colors.attention;1->FiveHrTheme.colors.done;else->FiveHrTheme.colors.failed})})
            }
        }
    }
    PreviewStates(state){state=it}
    }
    if(sheet=="new")FiveHrBottomSheet(stringResource(R.string.review_request_leave),{closeForm()}){
        FiveHrSelectField(stringResource(R.string.leave_type),kinds,kind){kind=it}
        val dateLabel=if(start!=null&&end!=null)
            Instant.ofEpochMilli(start!!).atZone(ZoneOffset.UTC).toLocalDate().toString()+" - "+
                Instant.ofEpochMilli(end!!).atZone(ZoneOffset.UTC).toLocalDate().toString()
            else stringResource(R.string.leave_choose_dates)
        FiveSecondaryButton(dateLabel,{sheet="dates"})
        if(days!=null)Text(stringResource(R.string.leave_days_count,days.toString()))
        FiveField(stringResource(R.string.leave_note),note,{note=it})
        FivePrimaryButton(stringResource(R.string.leave_send),{},enabled=false,disabledReason=unavailable)
        FiveSecondaryButton(stringResource(R.string.att_cancel),{closeForm()})
    }
    if(sheet=="dates"){
        val dateState=rememberDateRangePickerState(initialSelectedStartDateMillis=start,initialSelectedEndDateMillis=end)
        DatePickerDialog(onDismissRequest={sheet="new"},
            confirmButton={TextButton(onClick={start=dateState.selectedStartDateMillis;end=dateState.selectedEndDateMillis;sheet="new"},
                enabled=dateState.selectedStartDateMillis!=null&&dateState.selectedEndDateMillis!=null){Text(stringResource(R.string.leave_use_dates))}},
            dismissButton={TextButton(onClick={sheet="new"}){Text(stringResource(R.string.att_cancel))}}){
            DateRangePicker(state=dateState,modifier=Modifier.height(400.dp))
        }
    }
    if(discard)FiveHrAlertDialog(onDismissRequest={discard=false},
        title={Text(stringResource(R.string.leave_discard))},
        confirmButton={TextButton(onClick={clearForm()}){Text(stringResource(R.string.leave_discard_action))}},
        dismissButton={TextButton(onClick={discard=false}){Text(stringResource(R.string.leave_keep_editing))}})
    if(record!=null)FiveHrBottomSheet(stringResource(record.kind),{sheet=""}){
        Text(stringResource(record.person),style=FiveHrTheme.textStyles.itemTitle)
        Text(stringResource(record.dates))
        FiveHrStatusDot(labels[record.status])
        Text(stringResource(R.string.leave_days_count,record.days))
        Text(stringResource(R.string.leave_note)+": "+stringResource(R.string.review_not_set))
        Text(stringResource(R.string.leave_attachment)+": "+stringResource(R.string.review_not_set))
        if(record.status==0){
            if(employeeRole){
                if(!cancelConfirm)FiveSecondaryButton(stringResource(R.string.leave_cancel_request),{cancelConfirm=true})
                else {
                    Text(stringResource(R.string.leave_cancel_question))
                    FiveSecondaryButton(stringResource(R.string.leave_keep),{cancelConfirm=false})
                    FivePrimaryButton(stringResource(R.string.leave_cancel_request),{},enabled=false,disabledReason=unavailable)
                }
            }else{
                FivePrimaryButton(stringResource(R.string.leave_approve),{},enabled=false,disabledReason=unavailable)
                FiveField(stringResource(R.string.leave_decline_reason),declineNote,{declineNote=it})
                FiveSecondaryButton(stringResource(R.string.leave_decline),{},enabled=false,disabledReason=unavailable)
            }
        }
    }
}
