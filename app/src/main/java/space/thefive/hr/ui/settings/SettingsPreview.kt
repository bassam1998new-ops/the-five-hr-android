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
        val profileIds=listOf(R.string.profile_title,R.string.settings_language,R.string.notice_settings,
            R.string.settings_security,R.string.dina_settings_title,if(employeeRole)R.string.doc_mine else R.string.doc_title)
        val companyIds=listOf(R.string.settings_company_profile,R.string.settings_week,R.string.settings_attendance_rules,
            R.string.settings_payroll_rules,R.string.settings_leave_policies)
        val teamIds=listOf(R.string.settings_access,R.string.settings_roles,R.string.settings_billing)
        val roleId=if(employeeRole) R.string.review_employee_role else R.string.review_hr_role
        val matches=(profileIds+(if(employeeRole) emptyList() else companyIds+teamIds)+
            listOf(roleId,R.string.settings_signout)).map{settingMatches(query,it)}
        if(matches.none{it}) FiveHrStatePanel(PreviewState.Empty,stringResource(R.string.detail_settings_no_match),
            actionLabel=stringResource(R.string.people_clear),onAction={query=""})
        if(profileIds.map{settingMatches(query,it)}.any{it}) FiveHrGroupedList(stringResource(R.string.settings_preferences)){
            if(settingMatches(query,R.string.profile_title))FiveHrGroupRow(stringResource(R.string.profile_title),onClick={onNavigate("profile")},start={FiveGlyph("people")})
            if(settingMatches(query,R.string.settings_language))FiveHrGroupRow(stringResource(R.string.settings_language),
                if(arabic)stringResource(R.string.review_arabic) else "English",onClick={sheet="language"},start={FiveGlyph("more")})
            if(settingMatches(query,R.string.notice_settings))FiveHrGroupRow(stringResource(R.string.notice_settings),onClick={sheet="notifications"},start={FiveGlyph("bell")})
            if(settingMatches(query,R.string.settings_security))FiveHrGroupRow(stringResource(R.string.settings_security),onClick={sheet="security"},start={FiveGlyph("lock")})
            if(settingMatches(query,R.string.dina_settings_title))FiveHrGroupRow(stringResource(R.string.dina_settings_title),onClick={onNavigate("dina-settings")},start={FiveHrDinaRowPortrait()})
            if(settingMatches(query,if(employeeRole)R.string.doc_mine else R.string.doc_title))FiveHrGroupRow(stringResource(if(employeeRole)R.string.doc_mine else R.string.doc_title),onClick={onNavigate("documents")},start={FiveGlyph("document")})
        }
        if(!employeeRole){
            if(companyIds.map{settingMatches(query,it)}.any{it}) FiveHrGroupedList(stringResource(R.string.settings_company)){
                listOf(R.string.settings_company_profile,R.string.settings_week,R.string.settings_attendance_rules,R.string.settings_payroll_rules,R.string.settings_leave_policies).forEach{
                    if(settingMatches(query,it))FiveHrGroupRow(stringResource(it),unavailable)
                }
            }
            if(teamIds.map{settingMatches(query,it)}.any{it}) FiveHrGroupedList(stringResource(R.string.settings_team)){
                if(settingMatches(query,R.string.settings_access))FiveHrGroupRow(stringResource(R.string.settings_access),onClick={onNavigate("approvals")},start={FiveGlyph("lock")})
                listOf(R.string.settings_roles,R.string.settings_billing).forEach{
                    if(settingMatches(query,it))FiveHrGroupRow(stringResource(it),unavailable)
                }
            }
        }
        if(settingMatches(query,roleId)) FiveHrGroupedList(stringResource(R.string.review_sample_role)){
            FiveHrGroupRow(stringResource(if(employeeRole)R.string.review_employee_role else R.string.review_hr_role),
                onClick={sheet="role"})
        }
        if(settingMatches(query,R.string.settings_signout)) FiveHrGroupedList{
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
    if(sheet=="signout") FiveHrDangerConfirm(stringResource(R.string.settings_signout),
        question=stringResource(R.string.settings_signout_question), confirmLabel=stringResource(R.string.settings_signout),
        keepLabel=stringResource(R.string.att_cancel), onKeep={sheet=""}, onConfirm={sheet="";onExit()})
}

@Composable
private fun settingMatches(query:String,id:Int)=stringResource(id).contains(query.trim(),ignoreCase=true)
