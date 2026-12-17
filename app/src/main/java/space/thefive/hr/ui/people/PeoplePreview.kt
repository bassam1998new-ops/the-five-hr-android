package space.thefive.hr.ui.people

import androidx.activity.compose.BackHandler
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
import space.thefive.hr.ui.theme.FiveHrSpacing
import space.thefive.hr.ui.theme.FiveHrTheme

private data class SampleEmployee(val id:String,val name:Int,val department:Int,val status:Int)
private val employees=listOf(
    SampleEmployee("DEMO-001",R.string.people_sample_one,R.string.people_operations,0),
    SampleEmployee("DEMO-002",R.string.people_sample_two,R.string.people_finance,1),
    SampleEmployee("DEMO-003",R.string.people_sample_three,R.string.people_operations,2)
)

@Composable
fun PeoplePreview(embedded:Boolean=false,onExit:()->Unit={},canViewPayroll:Boolean=true,canViewDocuments:Boolean=true) {
    var open by rememberSaveable { mutableStateOf(embedded) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var department by rememberSaveable { mutableStateOf(0) }
    var filter by rememberSaveable { mutableStateOf(0) }
    var tab by rememberSaveable { mutableStateOf(0) }
    var state by rememberSaveable { mutableStateOf(PreviewState.Ready) }
    fun back(){if(selected!=null){selected=null;tab=0}else if(embedded)onExit() else open=false}
    BackHandler(open){back()}
    if(!open){FiveSecondaryButton(stringResource(R.string.people_title),{open=true});return}
    val record=employees.firstOrNull{it.id==selected}
    val departments=listOf(stringResource(R.string.review_all),stringResource(R.string.people_operations),stringResource(R.string.people_finance))
    val statuses=listOf(stringResource(R.string.people_active),stringResource(R.string.review_setup),stringResource(R.string.review_on_leave))
    val visible=employees.filter{
        val name=stringResource(it.name)
        val dept=stringResource(it.department)
        (name.contains(query.trim(),true)||dept.contains(query.trim(),true)||it.id.contains(query.trim(),true)) &&
            (department==0||dept==departments[department]) &&
            (filter==0||filter==1&&it.status==1||filter==2&&it.status==1||filter==3&&it.status==2)
    }
    Column(verticalArrangement=Arrangement.spacedBy(FiveHrSpacing.Space3)){
        if(!embedded||record!=null) FiveHrTopBar(if(record==null)stringResource(R.string.people_title) else stringResource(record.name),{back()})
        Text(stringResource(R.string.preview_sample_notice),style=FiveHrTheme.textStyles.small)
        if(record==null && state in listOf(PreviewState.Ready,PreviewState.Partial)){
            FiveHrNumberTiles(listOf(stringResource(R.string.review_active_employees) to "1",
                stringResource(R.string.review_setup) to "1",stringResource(R.string.review_on_leave) to "1"))
            FiveField(stringResource(R.string.people_search),query,{query=it})
            FiveHrSelectField(stringResource(R.string.people_department),departments,department){department=it}
            FiveHrFilterStrip(listOf(stringResource(R.string.review_all),stringResource(R.string.review_setup),
                stringResource(R.string.review_unlinked),stringResource(R.string.review_on_leave)),filter){filter=it}
        }
        PreviewPanel(state,stringResource(R.string.people_empty),{state=PreviewState.Ready}){
            if(record!=null){
                val name=stringResource(record.name)
                FiveCard{
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                        FiveHrAvatar(name,56.dp)
                        Column(Modifier.weight(1f)){
                            Text(name,style=FiveHrTheme.textStyles.sectionTitle)
                            Text(stringResource(record.department),style=FiveHrTheme.textStyles.small)
                            FiveHrStatusDot(statuses[record.status],if(record.status==0)FiveHrTheme.colors.done else FiveHrTheme.colors.attention)
                        }
                    }
                }
                val tabs=buildList{
                    add(R.string.review_overview);add(R.string.attendance_title);add(R.string.review_leave)
                    if(canViewPayroll)add(R.string.review_payroll)
                    if(canViewDocuments)add(R.string.review_documents)
                }
                val safeTab=tab.coerceIn(tabs.indices)
                FiveHrTabs(tabs.map{stringResource(it)},safeTab){tab=it}
                if(tabs[safeTab]==R.string.review_overview){
                    FiveHrGroupedList {
                        FiveHrGroupRow(stringResource(R.string.review_employee_id),end={Text(record.id,style=FiveHrTheme.textStyles.monoData)})
                        FiveHrGroupRow(stringResource(R.string.people_department),end={Text(stringResource(record.department))})
                        FiveHrGroupRow(stringResource(R.string.preview_email),end={Text(stringResource(R.string.review_not_set))})
                    }
                    FiveHrGroupedList(stringResource(R.string.review_readiness)){
                        FiveHrGroupRow(stringResource(R.string.review_profile_record),end={FiveHrStatusMark(true)})
                        FiveHrGroupRow(stringResource(R.string.review_login_link),end={FiveHrStatusMark(record.status!=1)})
                    }
                }else FiveCard{Text(stringResource(R.string.review_not_connected))}
            }else if(visible.isEmpty()){
                FiveCard{
                    Text(stringResource(R.string.people_no_matches))
                    FiveSecondaryButton(stringResource(R.string.people_clear),{query="";department=0;filter=0})
                }
            }else FiveHrGroupedList {
                visible.forEach{person->
                    val name=stringResource(person.name)
                    FiveHrGroupRow(name,stringResource(person.department),onClick={selected=person.id;tab=0},
                        start={FiveHrAvatar(name)},end={FiveHrStatusDot(statuses[person.status],
                            if(person.status==0)FiveHrTheme.colors.done else FiveHrTheme.colors.attention)})
                }
            }
        }
        PreviewStates(state){state=it;if(it!=PreviewState.Ready&&it!=PreviewState.Partial)selected=null}
    }
}
