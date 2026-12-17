package space.thefive.hr.ui.entry

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import androidx.compose.ui.unit.dp
import space.thefive.hr.foundation.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.theme.FiveHrTheme

typealias PreviewState = StatePanelState

@Composable
fun PreviewStates(state: PreviewState,onState:(PreviewState)->Unit) {
    Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.preview_states),style=FiveHrTheme.textStyles.itemTitle)
        val labels=PreviewState.entries.map { option -> stringResource(when(option) {
            PreviewState.Ready->R.string.preview_ready
            PreviewState.Loading->R.string.preview_loading
            PreviewState.Empty->R.string.preview_empty
            PreviewState.Zero->R.string.review_zero
            PreviewState.Partial->R.string.review_partial
            PreviewState.Error->R.string.preview_error
            PreviewState.NoAccess->R.string.preview_no_access
        }) }
        FiveHrFilterStrip(labels,state.ordinal){onState(PreviewState.entries[it])}
    }
}

/** Compatibility wrapper for preview screens outside PR-2. */
@Composable
fun PreviewPanel(state:PreviewState,emptyMessage:String,onRetry:()->Unit,
    content:@Composable ColumnScope.()->Unit) {
    FiveHrStatePanel(state,
        message = when(state) {
            PreviewState.Empty -> emptyMessage
            PreviewState.NoAccess -> stringResource(R.string.preview_access_explanation)
            else -> null
        }, onRetry = onRetry, content = content)
}
