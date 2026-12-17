package space.thefive.hr.ui.dina

import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import androidx.compose.ui.unit.dp
import space.thefive.hr.foundation.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.entry.*
import space.thefive.hr.ui.theme.FiveHrTheme

@Composable
fun DinaPreview(employeeRole:Boolean,onApprovals:()->Unit,onSettings:()->Unit) {
    var state by rememberSaveable { mutableStateOf(PreviewState.Ready) }
    var draft by remember { mutableStateOf("") }
    var history by rememberSaveable { mutableStateOf(false) }
    var thread by rememberSaveable { mutableStateOf(false) }
    val unavailable=stringResource(R.string.review_not_connected)
    Text(stringResource(R.string.preview_sample_notice),style=FiveHrTheme.textStyles.small)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){
        Image(painterResource(R.drawable.dina_guide),stringResource(R.string.review_dina),Modifier.size(32.dp).clip(CircleShape))
        Text(stringResource(R.string.review_dina),Modifier.weight(1f),style=FiveHrTheme.textStyles.sectionTitle)
        FiveHrIconButton("clock",stringResource(R.string.dina_history)){history=true}
        FiveHrIconButton("more",stringResource(R.string.dina_settings_title),onSettings)
    }
    FiveHrGroupedList{
        FiveHrGroupRow(stringResource(R.string.dina_new_chat),onClick={draft="";thread=false;state=PreviewState.Ready})
        FiveHrGroupRow(stringResource(R.string.approval_title),onClick=onApprovals)
    }
    PreviewPanel(state,stringResource(R.string.dina_welcome),{state=PreviewState.Ready}){
        if(!thread){
            FiveCard{
                Image(painterResource(R.drawable.dina_guide),stringResource(R.string.review_dina),Modifier.size(84.dp).clip(CircleShape))
                Text(stringResource(R.string.dina_welcome),style=FiveHrTheme.textStyles.sectionTitle)
                Text(stringResource(R.string.dina_welcome_body))
            }
            val suggestions=(if(employeeRole)listOf(R.string.dina_suggest_attendance,R.string.dina_suggest_leave,R.string.dina_suggest_pay)
                else listOf(R.string.dina_suggest_people,R.string.dina_suggest_attendance,R.string.dina_suggest_pay)).map{stringResource(it)}
            FiveHrFilterStrip(suggestions,-1){draft=suggestions[it]}
        }else{
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End){
                Text(stringResource(R.string.dina_example_question),Modifier.fillMaxWidth(0.75f)
                    .background(FiveHrTheme.colors.brandTint,FiveHrTheme.shapes.chatUserBubble).padding(12.dp))
            }
            Row(verticalAlignment=Alignment.Top,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Image(painterResource(R.drawable.dina_guide),stringResource(R.string.review_dina),Modifier.size(32.dp).clip(CircleShape))
                Text(stringResource(R.string.dina_example_notice),Modifier.weight(1f))
            }
        }
    }
    PreviewStates(state){state=it}
    FiveCard{
        OutlinedTextField(draft,{draft=it},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp),
            placeholder={Text(stringResource(R.string.dina_input))},minLines=1,maxLines=6,
            shape=FiveHrTheme.shapes.control,
            colors=OutlinedTextFieldDefaults.colors(focusedBorderColor=FiveHrTheme.colors.brand,
                unfocusedBorderColor=FiveHrTheme.colors.lineStrong,focusedContainerColor=FiveHrTheme.colors.surface,
                unfocusedContainerColor=FiveHrTheme.colors.surface))
        FivePrimaryButton(stringResource(R.string.dina_send),{},enabled=false,disabledReason=unavailable)
    }
    if(history)FiveHrBottomSheet(stringResource(R.string.dina_history),{history=false}){
        FiveHrGroupedList{
            FiveHrGroupRow(stringResource(R.string.dina_example_thread),onClick={thread=true;history=false;state=PreviewState.Ready})
        }
    }
}

@Composable
fun DinaSettingsPreview(employeeRole:Boolean) {
    var state by rememberSaveable { mutableStateOf(PreviewState.Ready) }
    var language by rememberSaveable { mutableIntStateOf(0) }
    var typing by rememberSaveable { mutableStateOf(false) }
    var vibration by rememberSaveable { mutableStateOf(false) }
    var sheet by rememberSaveable { mutableStateOf("") }
    val unavailable=stringResource(R.string.review_not_connected)
    Text(stringResource(R.string.preview_sample_notice),style=FiveHrTheme.textStyles.small)
    PreviewPanel(state,stringResource(R.string.dina_no_settings),{state=PreviewState.Ready}){
        FiveHrGroupedList(stringResource(R.string.dina_preferences)){
            FiveHrGroupRow(stringResource(R.string.dina_language),onClick={sheet="language"})
            FiveHrGroupRow(stringResource(R.string.dina_focus),unavailable)
            FiveHrGroupRow(stringResource(R.string.dina_typing),end={Switch(typing,{typing=it})})
            FiveHrGroupRow(stringResource(R.string.dina_vibration),end={Switch(vibration,{vibration=it})})
        }
        FiveHrGroupedList(stringResource(R.string.dina_permissions)){
            FiveHrGroupRow(stringResource(R.string.dina_permissions_read),unavailable)
            FiveHrGroupRow(stringResource(R.string.dina_confirm_rule))
        }
        FiveHrGroupedList(stringResource(R.string.dina_memory)){
            FiveHrGroupRow(stringResource(R.string.dina_manage_memory),onClick={sheet="memory"})
            if(!employeeRole)FiveHrGroupRow(stringResource(R.string.dina_company_knowledge),unavailable)
        }
        FiveCard{
            Text(stringResource(R.string.dina_usage),style=FiveHrTheme.textStyles.itemTitle)
            Text(stringResource(R.string.dina_usage_sample),style=FiveHrTheme.textStyles.metricNumber)
            LinearProgressIndicator(progress={0.24f},modifier=Modifier.fillMaxWidth(),color=FiveHrTheme.colors.brand,trackColor=FiveHrTheme.colors.brandTint)
            if(!employeeRole)Text(stringResource(R.string.dina_limit),style=FiveHrTheme.textStyles.small)
        }
        FiveSecondaryButton(stringResource(R.string.dina_reset),{sheet="reset"})
    }
    PreviewStates(state){state=it}
    if(sheet=="language")FiveHrBottomSheet(stringResource(R.string.dina_language),{sheet=""}){
        FiveHrSelectField(stringResource(R.string.dina_language),listOf(stringResource(R.string.dina_auto),"English",stringResource(R.string.review_arabic)),language){language=it}
        FiveSecondaryButton(stringResource(R.string.att_cancel),{sheet=""})
    }
    if(sheet=="memory")FiveHrBottomSheet(stringResource(R.string.dina_manage_memory),{sheet=""}){
        Text(stringResource(R.string.dina_no_memory))
        Text(unavailable,style=FiveHrTheme.textStyles.small)
    }
    if(sheet=="reset")FiveHrAlertDialog(onDismissRequest={sheet=""},title={Text(stringResource(R.string.dina_reset))},
        text={Text(stringResource(R.string.dina_reset_local))},
        confirmButton={TextButton(onClick={language=0;typing=false;vibration=false;sheet=""}){Text(stringResource(R.string.dina_reset_action))}},
        dismissButton={TextButton(onClick={sheet=""}){Text(stringResource(R.string.att_cancel))}})
}
