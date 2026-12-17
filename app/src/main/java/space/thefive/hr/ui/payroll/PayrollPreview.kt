package space.thefive.hr.ui.payroll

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

private data class DemoPay(val id:Int,val name:Int,val base:String,val bonus:String,val deduct:String,val net:String)
private val pay=listOf(
    DemoPay(0,R.string.people_sample_one,"10,000","500","500","10,000"),
    DemoPay(1,R.string.people_sample_two,"9,000","300","300","9,000"),
    DemoPay(2,R.string.people_sample_three,"8,000","400","200","8,200")
)

@Composable
fun PayrollPreview(employeeRole:Boolean,initialRecordId:String?=null) {
    var state by rememberSaveable { mutableStateOf(PreviewState.Ready) }
    var period by rememberSaveable { mutableIntStateOf(0) }
    var detail by rememberSaveable { mutableIntStateOf(if(employeeRole&&initialRecordId!=null)0 else -1) }
    var sheet by rememberSaveable { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val months=listOf(stringResource(R.string.att_month_oct),stringResource(R.string.att_month_sep))
    val paydayMillis=java.time.LocalDate.of(2026,if(period==0) 10 else 9,28).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
    val payday=stringResource(R.string.a11y_payday_date,formatPickerDate(paydayMillis,fiveHrDateLocale()))
    val unavailable=stringResource(R.string.review_not_connected)
    val selected=pay.firstOrNull{it.id==detail&&(!employeeRole||it.id==0)}
    BackHandler(selected!=null && sheet.isBlank()){detail=-1}
    Text(stringResource(R.string.preview_sample_notice),style=FiveHrTheme.textStyles.small)
    if(selected==null) {
        PreviewPanel(state,stringResource(R.string.pay_empty),{state=PreviewState.Ready}){
            if(employeeRole){
                FiveCard{
                    Text(months[0],style=FiveHrTheme.textStyles.itemTitle)
                    Text(stringResource(R.string.pay_net),style=FiveHrTheme.textStyles.small)
                    Text(stringResource(R.string.pay_amount,pay[0].net),style=FiveHrTheme.textStyles.metricNumber)
                    Text(stringResource(R.string.pay_sample_paid))
                    FivePrimaryButton(stringResource(R.string.pay_breakdown),{period=0;detail=0})
                    FiveSecondaryButton(stringResource(R.string.pay_download),{},enabled=false,disabledReason=unavailable)
                }
                FiveHrGroupedList(stringResource(R.string.pay_past)){
                    FiveHrGroupRow(months[1],stringResource(R.string.pay_amount,pay[0].net),onClick={period=1;detail=0})
                }
            }else{
                FiveHrSelectField(stringResource(R.string.pay_period),months,period){period=it}
                FiveHrNumberTiles(listOf(stringResource(R.string.pay_total) to stringResource(R.string.pay_amount,"27,200"),
                    stringResource(R.string.preview_people_count) to "3",
                    stringResource(R.string.pay_adjustments) to stringResource(R.string.pay_amount,"200"),
                    stringResource(R.string.pay_payday) to payday))
                FiveHrGroupedList(stringResource(R.string.review_attention)){
                    FiveHrGroupRow(stringResource(R.string.pay_profiles),end={FiveHrStatusMark(true)})
                    FiveHrGroupRow(stringResource(R.string.pay_attendance),end={FiveHrStatusMark(false)})
                }
                FiveHrGroupedList(stringResource(R.string.pay_run)){
                    pay.forEach{item->
                        val name=stringResource(item.name)
                        FiveHrGroupRow(name,stringResource(R.string.pay_sample_draft),onClick={detail=item.id},
                            start={FiveHrAvatar(name)},end={Text(stringResource(R.string.pay_amount,item.net),style=FiveHrTheme.textStyles.monoData)})
                    }
                }
                FivePrimaryButton(stringResource(R.string.pay_approve),{},enabled=false,
                    disabledReason=stringResource(R.string.pay_approval_blocked))
                FiveSecondaryButton(stringResource(R.string.pay_review_confirm),{sheet="confirm"})
            }
        }
        PreviewStates(state){state=it}
    }else{
        FiveHrTopBar(months[period],{detail=-1})
        FiveCard{
            Text(stringResource(selected.name),style=FiveHrTheme.textStyles.itemTitle)
            Text(stringResource(R.string.pay_net),style=FiveHrTheme.textStyles.small)
            Text(stringResource(R.string.pay_amount,selected.net),style=FiveHrTheme.textStyles.metricNumber)
            FiveHrStatusDot(stringResource(if(employeeRole)R.string.pay_sample_paid else R.string.pay_sample_draft),
                if(employeeRole)FiveHrTheme.colors.done else FiveHrTheme.colors.textQuiet)
            Text(stringResource(R.string.pay_payday)+": "+payday)
            Text(stringResource(R.string.pay_bank_transfer))
        }
        FiveHrNumberTiles(listOf(stringResource(R.string.pay_gross) to stringResource(R.string.pay_amount,
            java.text.NumberFormat.getIntegerInstance(java.util.Locale.US).format(
                selected.base.replace(",","").toLong()+selected.bonus.replace(",","").toLong())),
            stringResource(R.string.pay_deductions) to stringResource(R.string.pay_amount,selected.deduct),
            stringResource(R.string.pay_net) to stringResource(R.string.pay_amount,selected.net)))
        FiveHrGroupedList(stringResource(R.string.pay_earnings)){
            FiveHrGroupRow(stringResource(R.string.pay_base),end={Text(stringResource(R.string.pay_plus,selected.base),style=FiveHrTheme.textStyles.monoData)})
            FiveHrGroupRow(stringResource(R.string.pay_bonus),end={Text(stringResource(R.string.pay_plus,selected.bonus),style=FiveHrTheme.textStyles.monoData)})
        }
        FiveHrGroupedList(stringResource(R.string.pay_deductions)){
            FiveHrGroupRow(stringResource(R.string.detail_pay_other_deductions),end={Text(stringResource(R.string.pay_minus,selected.deduct),style=FiveHrTheme.textStyles.monoData)})
            FiveHrGroupRow(stringResource(R.string.pay_loans),end={Text(stringResource(R.string.pay_amount,"0"),style=FiveHrTheme.textStyles.monoData)})
        }
        if(employeeRole){
            FivePrimaryButton(stringResource(R.string.pay_download),{},enabled=false,disabledReason=unavailable)
            FiveSecondaryButton(stringResource(R.string.pay_help),{sheet="help";note=""})
        }else{
            FiveSecondaryButton(stringResource(R.string.pay_adjustment),{},enabled=false,disabledReason=unavailable)
            FiveSecondaryButton(stringResource(R.string.pay_remove),{sheet="remove"})
        }
    }
    if(sheet.isNotBlank())FiveHrBottomSheet(stringResource(when(sheet){
        "confirm"->R.string.pay_approve;"remove"->R.string.pay_remove;else->R.string.pay_help
    }),{sheet=""}){
        when(sheet){
            "confirm"->{
                Text(stringResource(R.string.pay_confirm_message))
                FivePrimaryButton(stringResource(R.string.pay_approve),{},enabled=false,disabledReason=unavailable)
                FiveSecondaryButton(stringResource(R.string.att_cancel),{sheet=""})
            }
            "remove"->{
                FiveHrInlineConfirm(stringResource(R.string.pay_remove_question),
                    stringResource(R.string.pay_remove), stringResource(R.string.leave_keep),
                    onKeep={sheet=""}, onConfirm={}, enabled=false, disabledReason=unavailable)
            }
            else->{
                FiveHrTextareaField(stringResource(R.string.pay_question),note,{note=it})
                FivePrimaryButton(stringResource(R.string.leave_send),{},enabled=false,disabledReason=unavailable)
            }
        }
    }
}
