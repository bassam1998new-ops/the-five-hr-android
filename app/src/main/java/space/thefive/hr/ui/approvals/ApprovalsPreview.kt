package space.thefive.hr.ui.approvals

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.saveable.rememberSaveable
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.foundation.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.entry.*
import space.thefive.hr.ui.theme.FiveHrTheme

private data class SampleApproval(val id:String,val title:Int,val category:Int,val bucket:Int)
private val entries=listOf(
    SampleApproval("DEMO-A1",R.string.approval_leave,1,0),
    SampleApproval("DEMO-A2",R.string.approval_attendance,2,0),
    SampleApproval("DEMO-A3",R.string.approval_dina,3,0),
    SampleApproval("DEMO-A4",R.string.approval_receipt,3,1),
    SampleApproval("DEMO-A5",R.string.approval_access,4,2)
)

@Composable
fun ApprovalsPreview(employeeRole:Boolean,initialRecordId:String?=null) {
    var state by rememberSaveable { mutableStateOf(PreviewState.Ready) }
    var bucket by rememberSaveable { mutableIntStateOf(0) }
    var category by rememberSaveable { mutableIntStateOf(0) }
    var selected by rememberSaveable { mutableStateOf(initialRecordId) }
    var note by remember { mutableStateOf("") }
    val unavailable=stringResource(R.string.review_not_connected)
    val buckets=if(employeeRole)listOf(stringResource(R.string.approval_needs_you),stringResource(R.string.approval_mine))
        else listOf(stringResource(R.string.approval_waiting),stringResource(R.string.approval_to_check),stringResource(R.string.leave_history))
    val rows=entries.filter{(!employeeRole||it.id=="DEMO-A1")&&
        (if(employeeRole)bucket==1 else it.bucket==bucket)&&(category==0||it.category==category)}
    val record=if(state==PreviewState.Ready||state==PreviewState.Partial) rows.firstOrNull{it.id==selected} else null
    val pendingCount=entries.count{it.bucket==0 && (!employeeRole || it.id=="DEMO-A1")}
    PreviewScreenFrame(stringResource(R.string.approval_title),actions={
        if(!employeeRole && (state==PreviewState.Ready || state==PreviewState.Partial)) {
            val pendingLabel=stringResource(R.string.a11y_pending_count,pendingCount.toString())
            Box(Modifier.background(FiveHrTheme.colors.brandTint,FiveHrTheme.shapes.circle)
                .padding(horizontal=12.dp,vertical=6.dp).semantics(mergeDescendants=true) { contentDescription=pendingLabel },
                contentAlignment=Alignment.Center) {
                Text(pendingCount.toString(),style=FiveHrTheme.textStyles.smallBold,color=FiveHrTheme.colors.brand)
            }
        }
    }) {
    Text(stringResource(R.string.preview_sample_notice),style=FiveHrTheme.textStyles.small)
    FiveHrSegmentedControl(buckets,bucket){bucket=it;selected=null}
    FiveHrFilterStrip(listOf(stringResource(R.string.review_all),stringResource(R.string.review_leave),
        stringResource(R.string.attendance_title),stringResource(R.string.approval_dina_actions),
        stringResource(R.string.approval_access_category),stringResource(R.string.approval_payslip_help)),category){category=it;selected=null}
    FiveHrStatePanel(state, message = when(state) { PreviewState.Empty, PreviewState.Zero -> stringResource(R.string.approval_zero); PreviewState.NoAccess -> stringResource(R.string.preview_access_explanation); else -> null }, onRetry = {state=PreviewState.Ready}){
        if(rows.isEmpty()) FiveHrStatePanel(PreviewState.Zero, stringResource(R.string.approval_zero))
        else FiveHrGroupedList{
            rows.forEach{item->
                FiveHrGroupRow(stringResource(item.title),stringResource(when(item.id){
                    "DEMO-A1"->R.string.detail_approval_leave
                    "DEMO-A2"->R.string.detail_approval_attendance
                    "DEMO-A3"->R.string.detail_approval_dina
                    "DEMO-A4"->R.string.detail_approval_receipt
                    else->R.string.detail_approval_access
                }) + when(item.id){
                    "DEMO-A1" -> " / " + stringResource(R.string.people_sample_one)
                    "DEMO-A2" -> " / " + stringResource(R.string.people_sample_two)
                    "DEMO-A5" -> " / " + stringResource(R.string.people_sample_three)
                    else -> ""
                },
                    onClick={selected=item.id;note=""},
                    start={if(item.category==3) FiveHrDinaRowPortrait() else FiveHrAvatar(stringResource(R.string.people_sample_one))},
                    modifier=Modifier.testTag("approval-row-"+item.id),
                    end={FiveHrStatusDot(stringResource(when(item.bucket){
                        0->R.string.approval_waiting;1->R.string.approval_to_check;else->R.string.leave_history
                    }),when(item.bucket){0->FiveHrTheme.colors.attention;1->FiveHrTheme.colors.brand;else->FiveHrTheme.colors.done})})
            }
        }
    }
    PreviewStates(state){state=it;selected=null}
    }
    if(record!=null)FiveHrBottomSheet(stringResource(record.title),{selected=null}){
        Text(stringResource(R.string.approval_sample_meta),style=FiveHrTheme.textStyles.small)
        if(record.category==3&&record.bucket==0){
            FiveCard{
                Text(stringResource(R.string.approval_before),style=FiveHrTheme.textStyles.itemTitle)
                Text(stringResource(R.string.approval_sample_before))
                HorizontalDivider(color=FiveHrTheme.colors.line)
                Text(stringResource(R.string.approval_after),style=FiveHrTheme.textStyles.itemTitle)
                Text(stringResource(R.string.approval_sample_after))
            }
            FiveHrMessage(stringResource(R.string.approval_stale), MessageTone.Attention)
        }else if(record.bucket==1){
            Text(stringResource(R.string.approval_receipt_notice))
            FivePrimaryButton(stringResource(R.string.approval_checked),{},enabled=false,disabledReason=unavailable)
        }else if(record.bucket==0&&!employeeRole){
            Text(stringResource(R.string.approval_context))
            FiveField(stringResource(R.string.leave_note),note,{note=it})
            FivePrimaryButton(stringResource(R.string.leave_approve),{},enabled=false,disabledReason=unavailable)
            FiveSecondaryButton(stringResource(R.string.leave_decline),{},enabled=false,disabledReason=unavailable)
        }else Text(stringResource(R.string.approval_read_only))
    }
}
