package space.thefive.hr.ui.attendance

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.stringResource
import space.thefive.hr.foundation.R
import space.thefive.hr.ui.components.FiveCard
import space.thefive.hr.ui.components.FivePrimaryButton
import space.thefive.hr.ui.components.FiveSecondaryButton
import space.thefive.hr.ui.entry.PreviewPanel
import space.thefive.hr.ui.entry.PreviewState
import space.thefive.hr.ui.entry.PreviewStates
import space.thefive.hr.ui.theme.FiveHrSpacing
import space.thefive.hr.ui.theme.FiveHrTheme

@Composable
fun AttendancePreview(embedded: Boolean = false, onExit: () -> Unit = {}) {
    var open by rememberSaveable { mutableStateOf(embedded) }
    var checkin by rememberSaveable { mutableStateOf(false) }
    var state by rememberSaveable { mutableStateOf(PreviewState.Ready) }
    var method by rememberSaveable { mutableStateOf(0) }
    fun back() { if (checkin) { checkin = false; method = 0 } else if (embedded) onExit() else open = false }
    BackHandler(open) { back() }
    if (!open) {
        FiveSecondaryButton(stringResource(R.string.attendance_title), onClick = { open = true })
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(FiveHrSpacing.Space3)) {
        FiveSecondaryButton(stringResource(R.string.people_back), onClick = { back() })
        Text(stringResource(if (checkin) R.string.attendance_checkin else R.string.attendance_title),
            style = FiveHrTheme.textStyles.sectionTitle)
        Text(stringResource(R.string.preview_sample_notice))
        PreviewPanel(state, stringResource(R.string.attendance_empty), onRetry = { state = PreviewState.Ready }) {
            if (!checkin) {
                Text(stringResource(R.string.attendance_today), style = FiveHrTheme.textStyles.itemTitle)
                Text(stringResource(R.string.attendance_not_recorded))
                FivePrimaryButton(stringResource(R.string.attendance_checkin), onClick = { checkin = true })
                Text(stringResource(R.string.attendance_history), style = FiveHrTheme.textStyles.itemTitle)
                Text(stringResource(R.string.attendance_empty))
            } else {
                Text(stringResource(R.string.attendance_methods), style = FiveHrTheme.textStyles.itemTitle)
                FiveSecondaryButton(stringResource(R.string.attendance_qr), onClick = { method = 1 })
                FiveSecondaryButton(stringResource(R.string.attendance_face), onClick = { method = 2 })
                if (method != 0) {
                    FiveCard {
                        Text(stringResource(if (method == 1) R.string.attendance_qr else R.string.attendance_face),
                            style = FiveHrTheme.textStyles.itemTitle)
                        Text(stringResource(R.string.attendance_unavailable))
                        Text(stringResource(R.string.attendance_not_recorded))
                    }
                }
            }
        }
        PreviewStates(state) { state = it; if (it != PreviewState.Ready) method = 0 }
    }
}
