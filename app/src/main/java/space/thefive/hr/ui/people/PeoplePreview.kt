package space.thefive.hr.ui.people

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.stringResource
import space.thefive.hr.foundation.R
import space.thefive.hr.ui.components.FiveCard
import space.thefive.hr.ui.components.FiveField
import space.thefive.hr.ui.components.FiveSecondaryButton
import space.thefive.hr.ui.entry.PreviewPanel
import space.thefive.hr.ui.entry.PreviewState
import space.thefive.hr.ui.entry.PreviewStates
import space.thefive.hr.ui.theme.FiveHrSpacing
import space.thefive.hr.ui.theme.FiveHrTheme

private data class SampleEmployee(val id: String, val name: Int, val department: Int)
private val employees = listOf(
    SampleEmployee("DEMO-001", R.string.people_sample_one, R.string.people_operations),
    SampleEmployee("DEMO-002", R.string.people_sample_two, R.string.people_finance),
    SampleEmployee("DEMO-003", R.string.people_sample_three, R.string.people_operations)
)

@Composable
fun PeoplePreview() {
    var open by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var state by rememberSaveable { mutableStateOf(PreviewState.Ready) }
    fun back() { if (selected != null) selected = null else open = false }
    BackHandler(open) { back() }
    if (!open) {
        FiveSecondaryButton(stringResource(R.string.people_title), onClick = { open = true })
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(FiveHrSpacing.Space3)) {
        FiveSecondaryButton(stringResource(R.string.people_back), onClick = { back() })
        Text(stringResource(if (selected == null) R.string.people_title else R.string.people_profile),
            style = FiveHrTheme.textStyles.sectionTitle)
        Text(stringResource(R.string.preview_sample_notice))
        val record = employees.firstOrNull { it.id == selected }
        val matching = employees.filter {
            stringResource(it.name).contains(query.trim(), ignoreCase = true) ||
                stringResource(it.department).contains(query.trim(), ignoreCase = true) ||
                it.id.contains(query.trim(), ignoreCase = true)
        }
        if (state == PreviewState.Ready && record == null) {
            FiveField(stringResource(R.string.people_search), query, { query = it })
        }
        PreviewPanel(state, stringResource(R.string.people_empty), onRetry = { state = PreviewState.Ready }) {
            if (record != null) {
                Text(stringResource(record.name), style = FiveHrTheme.textStyles.itemTitle)
                Text(record.id, style = FiveHrTheme.textStyles.monoData)
                Text(stringResource(R.string.people_department))
                Text(stringResource(record.department), style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(R.string.people_active), color = FiveHrTheme.colors.doneInk)
            } else if (matching.isEmpty()) {
                Text(stringResource(R.string.people_no_matches))
                FiveSecondaryButton(stringResource(R.string.people_clear), onClick = { query = "" })
            } else {
                matching.forEach { employee ->
                    FiveCard {
                        Text(stringResource(employee.department))
                        FiveSecondaryButton(stringResource(employee.name), onClick = { selected = employee.id })
                    }
                }
            }
        }
        PreviewStates(state) { state = it; if (it != PreviewState.Ready) selected = null }
    }
}
