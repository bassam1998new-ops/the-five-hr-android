package space.thefive.hr.ui.entry

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import space.thefive.hr.foundation.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.people.PeoplePreview
import space.thefive.hr.ui.attendance.AttendancePreview
import space.thefive.hr.ui.leave.LeavePreview
import space.thefive.hr.ui.approvals.ApprovalsPreview
import space.thefive.hr.ui.notifications.NotificationsPreview
import space.thefive.hr.ui.profile.ProfilePreview
import space.thefive.hr.ui.documents.DocumentsPreview
import space.thefive.hr.ui.payroll.PayrollPreview
import space.thefive.hr.ui.dina.DinaPreview
import space.thefive.hr.ui.dina.DinaSettingsPreview
import space.thefive.hr.ui.settings.SettingsPreview
import space.thefive.hr.ui.theme.FiveHrTheme

@Composable
fun EntryHome(arabic:Boolean,onLanguage:()->Unit) {
    var entered by rememberSaveable { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var attempted by remember { mutableStateOf(false) }
    var keepSignedIn by remember { mutableStateOf(false) }
    var homeState by rememberSaveable { mutableStateOf(PreviewState.Ready) }
    var route by rememberSaveable { mutableStateOf("home") }
    var noticeReadMask by rememberSaveable { mutableIntStateOf(0) }
    var noticeTarget by remember { mutableStateOf<String?>(null) }
    var noticeReturn by rememberSaveable { mutableStateOf(false) }
    var sheet by rememberSaveable { mutableStateOf("") }
    var employeeRole by rememberSaveable { mutableStateOf(false) }
    val toast=remember { SnackbarHostState() }
    val unavailable=stringResource(R.string.review_not_connected)
    val validEmail=email.endsWith("@example.test") && email.substringBefore("@").isNotBlank()
    fun exit(){ entered=false; email=""; password=""; attempted=false; showPassword=false; keepSignedIn=false; route="home";sheet="";employeeRole=false;homeState=PreviewState.Ready;noticeReadMask=0;noticeTarget=null;noticeReturn=false }
    fun navigate(id:String){ noticeTarget=null;noticeReturn=false;if(id=="more") sheet="more" else route=id }
    fun backToRoot(){route=if(noticeReturn)"notifications" else "home";noticeTarget=null;noticeReturn=false}
    BackHandler(entered && route!="home"){backToRoot()}
    if(!entered){
        Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement=Arrangement.spacedBy(16.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Text(stringResource(R.string.app_name),Modifier.weight(1f),style=FiveHrTheme.textStyles.itemTitle)
                TextButton(onClick=onLanguage,modifier=Modifier.heightIn(min=48.dp)){Text(if(arabic)"EN" else stringResource(R.string.review_arabic))}
            }
            Text(stringResource(R.string.review_sign_in),style=FiveHrTheme.textStyles.screenTitle)
            Text(stringResource(R.string.foundation_description),style=FiveHrTheme.textStyles.small)
            FiveCard {
                FiveField(stringResource(R.string.preview_email),email,{email=it},
                    hint=stringResource(R.string.preview_email_hint),
                    error=if(attempted&&!validEmail)stringResource(R.string.preview_email_error)else null,
                    keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Email,imeAction=ImeAction.Next))
                FiveField(stringResource(R.string.review_password),password,{password=it},
                    hint=stringResource(R.string.preview_password_hint),
                    error=if(attempted&&password.isBlank())stringResource(R.string.review_password_error)else null,
                    keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password,imeAction=ImeAction.Done),
                    visualTransformation=if(showPassword)VisualTransformation.None else PasswordVisualTransformation(),
                    trailingContent={FiveHrIconButton(if(showPassword)"eye-off" else "eye",
                        stringResource(if(showPassword)R.string.review_hide_password else R.string.review_show_password)){showPassword=!showPassword}})
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Checkbox(keepSignedIn,{keepSignedIn=it})
                    Text(stringResource(R.string.review_keep_signed_in),Modifier.weight(1f),style=FiveHrTheme.textStyles.small)
                    TextButton(onClick={sheet="forgot"},modifier=Modifier.heightIn(min=48.dp)){Text(stringResource(R.string.review_forgot))}
                }
                FivePrimaryButton(stringResource(R.string.review_sign_in),onClick={
                    attempted=true
                    if(validEmail&&password.isNotBlank()){password="";email="";entered=true}
                })
                FiveSecondaryButton(stringResource(R.string.review_google),{},enabled=false,disabledReason=unavailable)
            }
            TextButton(onClick={sheet="create"},modifier=Modifier.heightIn(min=48.dp)){Text(stringResource(R.string.review_create_account))}
        }
    } else {
        val tabs=if(employeeRole)listOf(
            NavDestination("home",stringResource(R.string.preview_home),"home"),
            NavDestination("attendance",stringResource(R.string.attendance_title),"clock"),
            NavDestination("payroll",stringResource(R.string.review_payslips),"payroll"),
            NavDestination("leave",stringResource(R.string.review_leave),"more"),
            NavDestination("profile",stringResource(R.string.review_me),"people"))
        else listOf(
            NavDestination("home",stringResource(R.string.preview_home),"home"),
            NavDestination("people",stringResource(R.string.people_title),"people"),
            NavDestination("attendance",stringResource(R.string.attendance_title),"clock"),
            NavDestination("payroll",stringResource(R.string.review_payroll),"payroll"),
            NavDestination("more",stringResource(R.string.review_more),"more"))
        val title=when(route){
            "home"->stringResource(R.string.preview_sample_company)
            "people"->stringResource(R.string.people_title)
            "attendance"->stringResource(R.string.attendance_title)
            "payroll"->stringResource(if(employeeRole)R.string.review_payslips else R.string.review_payroll)
            "leave"->stringResource(R.string.review_leave)
            "approvals"->stringResource(R.string.approval_title)
            "notifications"->stringResource(R.string.review_notifications)
            "dina-settings"->stringResource(R.string.dina_settings_title)
            "profile"->stringResource(R.string.profile_title)
            "documents"->stringResource(if(employeeRole)R.string.doc_mine else R.string.doc_title)
            "settings"->stringResource(R.string.review_settings)
            else->stringResource(R.string.review_dina)
        }
        val ownChrome = route in setOf("payroll","people","attendance","leave","approvals","notifications","profile","documents","dina")
        if (ownChrome) {
            val chrome = object : PreviewChrome {
                @Composable override fun Render(title: String, onBack: (() -> Unit)?,
                    actions: @Composable RowScope.() -> Unit, footer: (@Composable () -> Unit)?, content: @Composable () -> Unit) {
                    FiveHrScreenScaffold(topBar = { FiveHrTopBar(title, onBack ?: {backToRoot()}, actions) },
                        bottomBar = { if(footer==null) FiveHrBottomBar(tabs, route, ::navigate) }, toastHostState = toast) { padding ->
                        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
                            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                Text(stringResource(R.string.foundation_description), style = FiveHrTheme.textStyles.small)
                                content()
                            }
                            if(footer!=null) Surface(color=FiveHrTheme.colors.surface) {
                                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp)) { footer() }
                            }
                        }
                    }
                }
            }
            CompositionLocalProvider(LocalPreviewChrome provides chrome) {
                when(route) {
                    "people" -> PeoplePreview(embedded=true,onExit={backToRoot()})
                    "attendance" -> AttendancePreview(embedded=true,onExit={backToRoot()},employeeRole=employeeRole)
                    "leave" -> LeavePreview(employeeRole,noticeTarget)
                    "approvals" -> ApprovalsPreview(employeeRole,noticeTarget)
                    "notifications" -> NotificationsPreview(employeeRole,noticeReadMask,{noticeReadMask=it},
                        onNavigate={id,record->noticeTarget=record;noticeReturn=true;route=id},
                        onSettings={noticeReturn=true;route="settings"})
                    "profile" -> ProfilePreview{route="settings"}
                    "documents" -> DocumentsPreview(employeeRole)
                    "dina" -> DinaPreview(employeeRole,{route="approvals"},{route="dina-settings"})
                }
            }
        } else {
        FiveHrScreenScaffold(topBar={FiveHrTopBar(title,if(route=="home")null else {{backToRoot()}}){
            if(route=="home"){
                FiveHrIconButton("search",stringResource(R.string.review_search)){sheet="search"}
                FiveHrIconButton("bell",stringResource(R.string.review_notifications)){navigate("notifications")}
                FiveHrDinaPortrait{route="dina"}
            }
        }},bottomBar={FiveHrBottomBar(tabs,route,::navigate)},toastHostState=toast){padding->
            Column(Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement=Arrangement.spacedBy(16.dp)){
                Text(stringResource(R.string.foundation_description),style=FiveHrTheme.textStyles.small)
                when(route){
                    "home"->{
                        Text(stringResource(R.string.review_greeting),style=FiveHrTheme.textStyles.screenTitle)
                        Text(stringResource(R.string.review_sample_date),style=FiveHrTheme.textStyles.small)
                        PreviewPanel(homeState,stringResource(R.string.preview_home_empty),{homeState=PreviewState.Ready}){
                            FiveHrNumberTiles(if(employeeRole)listOf(
                                stringResource(R.string.review_checked_in) to "0",stringResource(R.string.review_leave_days) to "12")
                                else listOf(stringResource(R.string.review_checked_in) to "2",
                                    stringResource(R.string.preview_requests_count) to "1",
                                    stringResource(R.string.review_days_payday) to "8",
                                    stringResource(R.string.preview_people_count) to "3"))
                            FiveHrGroupedList(stringResource(R.string.review_attention)){
                                FiveHrGroupRow(stringResource(R.string.review_pending_leave),onClick={route="leave"},
                                    start={FiveHrStatusMark(false)})
                            }
                            FiveCard{
                                Text(stringResource(R.string.review_quick_actions),style=FiveHrTheme.textStyles.itemTitle)
                                FivePrimaryButton(stringResource(if(employeeRole)R.string.attendance_checkin else R.string.people_title),
                                    {route=if(employeeRole)"attendance" else "people"})
                                FiveSecondaryButton(stringResource(if(employeeRole)R.string.review_request_leave else R.string.review_payroll),
                                    {route=if(employeeRole)"leave" else "payroll"}, tinted = true)
                                FiveSecondaryButton(stringResource(R.string.review_dina),{route="dina"})
                            }
                            FiveHrGroupedList(stringResource(R.string.review_activity)){
                                FiveHrGroupRow(stringResource(R.string.people_sample_one),stringResource(R.string.review_sample_activity),
                                    start={FiveHrAvatar(stringResource(R.string.people_sample_one))},
                                    end={FiveHrStatusDot(stringResource(R.string.people_active))})
                            }
                        }
                        PreviewStates(homeState){homeState=it}
                    }
                    "payroll"->PayrollPreview(employeeRole,noticeTarget)
                    "dina-settings"->DinaSettingsPreview(employeeRole)
                    "settings"->SettingsPreview(employeeRole,arabic,onLanguage,
                        onRole={employeeRole=it;route="home"},
                        onNavigate={navigate(it)},onExit={exit()})
                    else->FiveCard{
                        Text(title,style=FiveHrTheme.textStyles.sectionTitle)
                        Text(unavailable)
                    }
                }
            }
        }
        }
    }
    if(sheet.isNotBlank()){
        val current=sheet
        val title=stringResource(when(current){
            "forgot"->R.string.review_forgot;"create"->R.string.review_create_account
            "more"->R.string.review_more;"search"->R.string.review_search
            else->R.string.review_notifications
        })
        FiveHrBottomSheet(title,{sheet=""}){
            when(current){
                "more"->{
                    FiveHrGroupRow(stringResource(R.string.approval_title),onClick={sheet="";route="approvals"})
                    FiveHrGroupRow(stringResource(R.string.doc_title),onClick={sheet="";route="documents"})
                    FiveHrGroupRow(stringResource(R.string.review_leave),onClick={sheet="";route="leave"})
                    FiveHrGroupRow(stringResource(R.string.review_dina),onClick={sheet="";route="dina"})
                    FiveHrGroupRow(stringResource(R.string.review_settings),onClick={sheet="";route="settings"})
                }
                "forgot"->{
                    var recoveryEmail by remember {mutableStateOf("")}
                    FiveField(stringResource(R.string.preview_email),recoveryEmail,{recoveryEmail=it},
                        keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Email))
                    FivePrimaryButton(stringResource(R.string.review_reset_link),{},enabled=false,disabledReason=unavailable)
                }
                "search"->{
                    var search by remember {mutableStateOf("")}
                    FiveField(stringResource(R.string.review_search),search,{search=it})
                    listOf("people" to R.string.people_title,"attendance" to R.string.attendance_title,
                        "payroll" to R.string.review_payroll,"leave" to R.string.review_leave,
                        "documents" to R.string.doc_title,"approvals" to R.string.approval_title,"settings" to R.string.review_settings).filter { !employeeRole || it.first!="people" }.forEach{(id,label)->
                        val name=stringResource(label)
                        if(name.contains(search,ignoreCase=true)) FiveHrGroupRow(name,onClick={sheet="";route=id})
                    }
                }
                else->Text(unavailable)
            }
        }
    }
}
