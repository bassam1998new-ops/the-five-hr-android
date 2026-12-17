package space.thefive.hr.ui.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import androidx.compose.ui.unit.dp
import space.thefive.hr.foundation.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.entry.*
import space.thefive.hr.ui.theme.FiveHrTheme

private data class SampleNotice(val index:Int,val title:Int,val body:Int,val route:String,val recordId:String?,val glyph:String,val update:Boolean=false)
private val notices=listOf(
    SampleNotice(0,R.string.notice_leave_title,R.string.notice_leave_body,"leave","DEMO-L1","clock"),
    SampleNotice(1,R.string.notice_approval_title,R.string.notice_approval_body,"approvals","DEMO-A3","people"),
    SampleNotice(2,R.string.notice_payroll_title,R.string.notice_payroll_body,"payroll","DEMO-P1","payroll"),
    SampleNotice(3,R.string.notice_update_title,R.string.notice_update_body,"",null,"alert",true)
)

@Composable
fun NotificationsPreview(employeeRole:Boolean,readMask:Int,onReadMask:(Int)->Unit,onNavigate:(String,String?)->Unit,onSettings:()->Unit,notificationsBlocked:Boolean=false) {
    var state by rememberSaveable { mutableStateOf(PreviewState.Ready) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var updateOpen by rememberSaveable { mutableStateOf(false) }
    val visible=notices.filter{!employeeRole||it.index!=1}
    val unread=visible.count{readMask and (1 shl it.index)==0}
    val rows=visible.filter{tab==0||tab==1&&readMask and (1 shl it.index)==0||tab==2&&it.update}
    PreviewScreenFrame(stringResource(R.string.review_notifications), actions = {
        if(state == PreviewState.Ready || state == PreviewState.Partial)
            FiveHrTopBarAction(stringResource(R.string.notice_mark_all), {
                onReadMask(visible.fold(readMask){mask,item->mask or (1 shl item.index)})
            }, enabled = unread > 0)
        FiveHrIconButton("settings", stringResource(R.string.notice_settings), onSettings)
    }) {
    Text(stringResource(R.string.preview_sample_notice),style=FiveHrTheme.textStyles.small)
    if(notificationsBlocked) FiveHrMessage(stringResource(R.string.detail_notifications_blocked))
    FiveHrTabs(listOf(stringResource(R.string.review_all),stringResource(R.string.notice_tab_unread)+" ("+unread+")",
        stringResource(R.string.notice_updates)),tab){tab=it}
    FiveHrStatePanel(state, message = when(state) { PreviewState.Empty, PreviewState.Zero -> stringResource(R.string.notice_caught_up); PreviewState.Error -> stringResource(R.string.notice_load_error); PreviewState.NoAccess -> stringResource(R.string.preview_access_explanation); else -> null }, onRetry = {state=PreviewState.Ready}){
        if(rows.isEmpty()) FiveHrStatePanel(PreviewState.Zero, stringResource(R.string.notice_caught_up))
        else listOf(false,true).forEach{older->
            val group=rows.filter{(it.index>=2)==older}
            if(group.isNotEmpty())FiveHrGroupedList(stringResource(if(older)R.string.notice_earlier else R.string.attendance_today)){
                group.forEach{item->
                    val isUnread=readMask and (1 shl item.index)==0
                    val title=stringResource(item.title)
                    val detail=stringResource(item.body)
                    val timestamp=stringResource(if(older)R.string.notice_old_time else R.string.notice_recent_time)
                    FiveHrGroupRow(title,detail,onClick={
                        onReadMask(readMask or (1 shl item.index))
                        if(item.update)updateOpen=true else onNavigate(item.route,item.recordId)
                    },start={
                        val c=FiveHrTheme.colors
                        val tint=when(item.index){0->c.doneTint;1->c.attentionTint;2->c.brandTint;else->c.groupSurface}
                        val ink=when(item.index){0->c.doneInk;1->c.attentionInk;2->c.brand;else->c.textQuiet}
                        if(item.index==1)FiveHrDinaRowPortrait()
                        else Box(Modifier.size(30.dp).background(tint,FiveHrTheme.shapes.tile),contentAlignment=Alignment.Center){
                            FiveGlyph(item.glyph,tint=ink)
                        }
                    },end={if(isUnread)FiveHrUnreadDot(stringResource(R.string.notice_unread))}, emphasized=isUnread, metadata=timestamp)
                }
            }
        }
    }
    PreviewStates(state){state=it}
    }
    if(updateOpen)FiveHrBottomSheet(stringResource(R.string.notice_update_title),{updateOpen=false}){
        Text(stringResource(R.string.notice_old_time),style=FiveHrTheme.textStyles.small)
        Text(stringResource(R.string.notice_update_body))
        FiveSecondaryButton(stringResource(R.string.detail_close),{updateOpen=false})
    }
}
