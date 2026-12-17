package space.thefive.hr.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import androidx.compose.ui.unit.dp
import space.thefive.hr.foundation.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.entry.*
import space.thefive.hr.ui.theme.FiveHrTheme

@Composable
fun SettingsPreview(employeeRole:Boolean,arabic:Boolean,onLanguage:()->Unit,
    onRole:(Boolean)->Unit,onNavigate:(String)->Unit,onExit:()->Unit) {
    var state by rememberSaveable { mutableStateOf(PreviewState.Ready) }
    var sheet by rememberSaveable { mutableStateOf("") }
    var notify by rememberSaveable { mutableStateOf(true) }
    var sound by rememberSaveable { mutableStateOf(true) }
    var dinaSound by rememberSaveable { mutableStateOf(false) }
    var vibration by rememberSaveable { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val unavailable=stringResource(R.string.review_not_connected)
    Text(stringResource(R.string.preview_sample_notice),style=FiveHrTheme.textStyles.small)
    FiveField(stringResource(R.string.review_search),query,{query=it})
    PreviewPanel(state,stringResource(R.string.settings_empty),{state=PreviewState.Ready}){
        FiveHrGroupedList(stringResource(R.string.settings_preferences)){
            if(settingMatches(query,R.string.profile_title))FiveHrGroupRow(stringResource(R.string.profile_title),onClick={onNavigate("profile")},start={FiveGlyph("people")})
            if(settingMatches(query,R.string.settings_language))FiveHrGroupRow(stringResource(R.string.settings_language),
                if(arabic)stringResource(R.string.review_arabic) else "English",onClick={sheet="language"},start={FiveGlyph("more")})
            if(settingMatches(query,R.string.notice_settings))FiveHrGroupRow(stringResource(R.string.notice_settings),onClick={sheet="notifications"},start={FiveGlyph("bell")})
            if(settingMatches(query,R.string.settings_security))FiveHrGroupRow(stringResource(R.string.settings_security),onClick={sheet="security"},start={FiveGlyph("lock")})
            if(settingMatches(query,R.string.dina_settings_title))FiveHrGroupRow(stringResource(R.string.dina_settings_title),onClick={onNavigate("dina-settings")})
            if(settingMatches(query,R.string.doc_title))FiveHrGroupRow(stringResource(if(employeeRole)R.string.doc_mine else R.string.doc_title),onClick={onNavigate("documents")})
        }
        if(!employeeRole){
            FiveHrGroupedList(stringResource(R.string.settings_company)){
                listOf(R.string.settings_company_profile,R.string.settings_week,R.string.settings_attendance_rules,R.string.settings_payroll_rules,R.string.settings_leave_policies).forEach{
                    if(settingMatches(query,it))FiveHrGroupRow(stringResource(it),unavailable)
                }
            }
            FiveHrGroupedList(stringResource(R.string.settings_team)){
                if(settingMatches(query,R.string.settings_access))FiveHrGroupRow(stringResource(R.string.settings_access),onClick={onNavigate("approvals")})
                listOf(R.string.settings_roles,R.string.settings_billing).forEach{
                    if(settingMatches(query,it))FiveHrGroupRow(stringResource(it),unavailable)
                }
            }
        }
        FiveHrGroupedList(stringResource(R.string.review_sample_role)){
            FiveHrGroupRow(stringResource(if(employeeRole)R.string.review_employee_role else R.string.review_hr_role),
                onClick={sheet="role"})
        }
        FiveHrGroupedList{
            FiveHrGroupRow(stringResource(R.string.settings_signout),onClick={sheet="signout"},start={FiveGlyph("lock",tint=FiveHrTheme.colors.failed)})
        }
    }
    PreviewStates(state){state=it}
    if(sheet=="language")FiveHrBottomSheet(stringResource(R.string.settings_language),{sheet=""}){
        FiveHrGroupRow("English",onClick={if(arabic)onLanguage();sheet=""},end={if(!arabic)FiveGlyph("check")})
        FiveHrGroupRow(stringResource(R.string.review_arabic),onClick={if(!arabic)onLanguage();sheet=""},end={if(arabic)FiveGlyph("check")})
    }
    if(sheet=="role")FiveHrBottomSheet(stringResource(R.string.review_sample_role),{sheet=""}){
        FiveHrGroupRow(stringResource(R.string.review_hr_role),onClick={sheet="";onRole(false)})
        FiveHrGroupRow(stringResource(R.string.review_employee_role),onClick={sheet="";onRole(true)})
    }
    if(sheet=="notifications")FiveHrBottomSheet(stringResource(R.string.notice_settings),{sheet=""}){
        Text(stringResource(R.string.settings_local_preferences))
        FiveHrGroupedList{
            FiveHrGroupRow(stringResource(R.string.review_notifications),end={Switch(notify,{notify=it})})
            FiveHrGroupRow(stringResource(R.string.settings_sound),end={Switch(sound,{sound=it})})
            FiveHrGroupRow(stringResource(R.string.dina_typing),end={Switch(dinaSound,{dinaSound=it})})
            FiveHrGroupRow(stringResource(R.string.dina_vibration),end={Switch(vibration,{vibration=it})})
        }
        Text(unavailable,style=FiveHrTheme.textStyles.small)
    }
    if(sheet=="security")FiveHrBottomSheet(stringResource(R.string.settings_security),{sheet=""}){
        FiveHrGroupedList{
            FiveHrGroupRow(stringResource(R.string.settings_two_step),unavailable)
            FiveHrGroupRow(stringResource(R.string.settings_sessions),unavailable)
            FiveHrGroupRow(stringResource(R.string.settings_biometrics),unavailable)
        }
        Text(stringResource(R.string.settings_bio_notice))
    }
    if(sheet=="signout")FiveHrAlertDialog(onDismissRequest={sheet=""},title={Text(stringResource(R.string.settings_signout))},
        text={Text(stringResource(R.string.settings_signout_question))},
        confirmButton={TextButton(onClick={sheet="";onExit()}){Text(stringResource(R.string.settings_signout),color=FiveHrTheme.colors.failed)}},
        dismissButton={TextButton(onClick={sheet=""}){Text(stringResource(R.string.att_cancel))}})
}

@Composable
private fun settingMatches(query:String,id:Int)=stringResource(id).contains(query.trim(),ignoreCase=true)
