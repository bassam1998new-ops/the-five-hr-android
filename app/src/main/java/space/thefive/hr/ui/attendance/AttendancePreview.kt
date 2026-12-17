package space.thefive.hr.ui.attendance

import androidx.activity.compose.BackHandler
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

@Composable
fun AttendancePreview(embedded:Boolean=false,onExit:()->Unit={},employeeRole:Boolean=true) {
    var open by rememberSaveable { mutableStateOf(embedded) }
    var checkin by rememberSaveable { mutableStateOf(false) }
    var state by rememberSaveable { mutableStateOf(PreviewState.Ready) }
    var method by rememberSaveable { mutableStateOf(0) }
    var month by rememberSaveable { mutableIntStateOf(0) }
    var view by rememberSaveable { mutableIntStateOf(0) }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var sheet by rememberSaveable { mutableStateOf("") }
    fun back(){ if(checkin){checkin=false;method=0}else if(embedded)onExit() else open=false }
    BackHandler(open){back()}
    if(!open){FiveSecondaryButton(stringResource(R.string.attendance_title),{open=true});return}
    val months=listOf(stringResource(R.string.att_month_oct),stringResource(R.string.att_month_sep),stringResource(R.string.att_month_aug))
    val unavailable=stringResource(R.string.attendance_unavailable)
    PreviewScreenFrame(stringResource(if(checkin) R.string.attendance_checkin else R.string.attendance_title), {back()}, actions = {
        if(!checkin) FiveHrTopBarAction(months[month], {sheet="month"})
    }) {
        Text(stringResource(R.string.preview_sample_notice),style=FiveHrTheme.textStyles.small)
        if(!checkin){
            if(!employeeRole){
                FiveHrSegmentedControl(listOf(stringResource(R.string.att_calendar),stringResource(R.string.att_by_person)),view){view=it}
                FiveField(stringResource(R.string.people_search),query,{query=it})
                FiveHrFilterStrip(listOf(stringResource(R.string.review_all),stringResource(R.string.att_review),stringResource(R.string.att_evidence),stringResource(R.string.att_absent)),filter){filter=it}
            }
        }
        FiveHrStatePanel(state, message = when(state) { PreviewState.Empty, PreviewState.Zero -> stringResource(R.string.attendance_empty); PreviewState.NoAccess -> stringResource(R.string.preview_access_explanation); else -> null }, onRetry = {state=PreviewState.Ready}){
            if(!checkin){
                if(employeeRole) FiveCard {
                    Text(stringResource(R.string.attendance_today),style=FiveHrTheme.textStyles.itemTitle)
                    FiveHrStatusDot(stringResource(R.string.att_not_checked),FiveHrTheme.colors.textQuiet)
                    Text(stringResource(R.string.attendance_not_recorded))
                    FivePrimaryButton(stringResource(R.string.attendance_checkin),{checkin=true})
                }
                FiveHrNumberTiles(listOf(
                    stringResource(R.string.att_present) to "0",
                    stringResource(R.string.att_late) to "0",
                    stringResource(R.string.att_absent) to "0",
                    stringResource(if(employeeRole) R.string.att_hours else R.string.att_review) to "0"))
                Text(stringResource(R.string.attendance_history),style=FiveHrTheme.textStyles.sectionTitle)
                FiveHrStatePanel(PreviewState.Zero, stringResource(R.string.attendance_empty))
            }else{
                FiveCard{
                    Text(stringResource(R.string.att_steps),style=FiveHrTheme.textStyles.itemTitle)
                    listOf(R.string.att_location,R.string.attendance_qr,R.string.attendance_face).forEachIndexed{i,label->
                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            Box(Modifier.size(28.dp).background(FiveHrTheme.colors.brandTint,FiveHrTheme.shapes.circle),contentAlignment=Alignment.Center){Text((i+1).toString())}
                            Text(stringResource(label),color=FiveHrTheme.colors.brand)
                        }
                    }
                    Text(stringResource(R.string.att_location_unverified),style=FiveHrTheme.textStyles.small)
                    FiveSecondaryButton(stringResource(R.string.att_recovery),{sheet="gps"})
                }
                FiveHrGroupedList(stringResource(R.string.attendance_methods)){
                    FiveHrGroupRow(stringResource(R.string.attendance_qr),onClick={method=1},
                        start={FiveGlyph("payroll")},end={if(method==1)FiveGlyph("check",tint=FiveHrTheme.colors.brand)})
                    FiveHrGroupRow(stringResource(R.string.attendance_face),onClick={method=2},
                        start={FiveGlyph("people")},end={if(method==2)FiveGlyph("check",tint=FiveHrTheme.colors.brand)})
                }
                if(method!=0) {
                    Column(Modifier.fillMaxWidth().background(FiveHrTheme.colors.groupSurface,FiveHrTheme.shapes.card).padding(12.dp),
                        verticalArrangement=Arrangement.spacedBy(8.dp)){
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){
                            Box(Modifier.size(30.dp).background(FiveHrTheme.colors.brand,FiveHrTheme.shapes.tile),contentAlignment=Alignment.Center){
                                FiveGlyph("alert",tint=FiveHrTheme.colors.surface)
                            }
                            Text(stringResource(if(method==1)R.string.attendance_qr else R.string.attendance_face),style=FiveHrTheme.textStyles.itemTitle)
                        }
                        Text(unavailable,style=FiveHrTheme.textStyles.small)
                        Text(stringResource(R.string.attendance_not_recorded))
                        if(method==2) FiveSecondaryButton(stringResource(R.string.att_camera_explanation),{sheet="camera"})
                    }
                }
            }
        }
        PreviewStates(state){state=it;if(it!=PreviewState.Ready&&it!=PreviewState.Partial)method=0}
    }
    if(sheet=="month") FiveHrBottomSheet(stringResource(R.string.att_month), {sheet=""}) {
        months.forEachIndexed { index, label ->
            FiveHrGroupRow(label, onClick={month=index;sheet=""}, end={if(index==month) FiveGlyph("check")})
        }
    }
    else if(sheet!="") FiveHrBottomSheet(stringResource(if(sheet=="gps")R.string.att_recovery else R.string.att_camera_explanation),{sheet=""}){
        if(sheet=="gps"){
            Text(stringResource(R.string.att_location_unverified))
            FiveSecondaryButton(stringResource(R.string.att_retry_gps),{},enabled=false,disabledReason=unavailable)
            FiveSecondaryButton(stringResource(R.string.att_scan_qr),{method=1;sheet=""})
            FiveSecondaryButton(stringResource(R.string.att_witness),{},enabled=false,disabledReason=unavailable)
        }else{
            Text(stringResource(R.string.att_camera_notice),color=FiveHrTheme.colors.brand)
            Box(Modifier.fillMaxWidth().height(120.dp).background(FiveHrTheme.colors.surface),contentAlignment=Alignment.Center){
                Text(unavailable,style=FiveHrTheme.textStyles.small)
            }
            FiveSecondaryButton(stringResource(R.string.att_cancel),{sheet=""})
        }
    }
}
