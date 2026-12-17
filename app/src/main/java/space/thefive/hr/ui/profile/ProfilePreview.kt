package space.thefive.hr.ui.profile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import space.thefive.hr.foundation.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.entry.*
import space.thefive.hr.ui.theme.FiveHrTheme

@Composable
fun ProfilePreview(onSettings:()->Unit) {
    var state by rememberSaveable { mutableStateOf(PreviewState.Ready) }
    var contactHr by remember { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var discard by rememberSaveable { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var emergency by remember { mutableStateOf("") }
    var emergencyPhone by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    val sample=stringResource(R.string.people_sample_one)
    val unavailable=stringResource(R.string.review_not_connected)
    fun reset(){name=sample;phone="";emergency="";emergencyPhone="";address="";editing=false;discard=false}
    fun close(){if(name!=sample||phone.isNotBlank()||emergency.isNotBlank()||emergencyPhone.isNotBlank()||address.isNotBlank())discard=true else reset()}
    BackHandler(editing){close()}
    PreviewScreenFrame(stringResource(R.string.profile_title), onBack = if(editing) {{close()}} else null, actions = {
        if(!editing && (state == PreviewState.Ready || state == PreviewState.Partial))
            FiveHrIconButton("edit", stringResource(R.string.profile_edit)) {reset();editing=true}
    }) {
    Text(stringResource(R.string.preview_sample_notice),style=FiveHrTheme.textStyles.small)
    FiveHrStatePanel(state, message = when(state) { PreviewState.Empty, PreviewState.Zero -> stringResource(R.string.profile_unlinked); PreviewState.NoAccess -> stringResource(R.string.preview_access_explanation); else -> null }, onRetry = {state=PreviewState.Ready}, actionLabel = stringResource(R.string.state_contact_hr), onAction = {contactHr = true}){
        FiveCard {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Box {
                    FiveHrAvatar(sample,64.dp)
                    if(editing) FiveHrIconButton("camera", stringResource(R.string.profile_photo), {}, enabled=false,
                        modifier=Modifier.align(Alignment.BottomEnd).offset(x=8.dp,y=8.dp))
                }
                Column(Modifier.weight(1f)){
                    Text(sample,style=FiveHrTheme.textStyles.sectionTitle)
                    Text(stringResource(R.string.people_operations))
                    Text("DEMO-001",style=FiveHrTheme.textStyles.monoData)
                    FiveHrStatusDot(stringResource(R.string.people_active))
                }
            }
            if(editing)Text(unavailable,style=FiveHrTheme.textStyles.small)
        }
        if(editing) FiveCard{
            FiveField(stringResource(R.string.profile_name),name,{name=it},error=if(name.isBlank())stringResource(R.string.profile_name_required)else null)
            FiveField(stringResource(R.string.profile_phone),phone,{phone=it},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Phone))
            FiveField(stringResource(R.string.profile_emergency),emergency,{emergency=it})
            FiveField(stringResource(R.string.profile_emergency_phone),emergencyPhone,{emergencyPhone=it},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Phone))
            FiveField(stringResource(R.string.profile_address),address,{address=it})
            FivePrimaryButton(stringResource(R.string.profile_save),{},enabled=false,disabledReason=unavailable)
            FiveSecondaryButton(stringResource(R.string.att_cancel),{close()})
        }
        FiveHrGroupedList(stringResource(R.string.profile_company_fields)){
            listOf(R.string.preview_email,R.string.profile_role,R.string.people_department,R.string.profile_manager,R.string.profile_hire_date,R.string.review_payroll).forEach{
                FiveHrGroupRow(stringResource(it),stringResource(R.string.profile_managed))
            }
        }
        FiveSecondaryButton(stringResource(R.string.review_settings),onSettings)
    }
    PreviewStates(state){state=it;if(editing)reset()}
    }
    if(contactHr) FiveHrBottomSheet(stringResource(R.string.state_contact_hr), {contactHr=false}) { Text(stringResource(R.string.state_contact_hr_detail)) }
    if(discard)FiveHrAlertDialog(onDismissRequest={discard=false},title={Text(stringResource(R.string.leave_discard))},
        confirmButton={TextButton(onClick={reset()}){Text(stringResource(R.string.leave_discard_action))}},
        dismissButton={TextButton(onClick={discard=false}){Text(stringResource(R.string.leave_keep_editing))}})
}
