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

enum class PreviewState { Ready, Loading, Empty, Zero, Partial, Error, NoAccess }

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

@Composable
fun FiveHrRequestAccess(grantors:List<String>,onRequest:()->Unit) {
    if(grantors.isNotEmpty()) {
        Text(grantors.joinToString(),style=FiveHrTheme.textStyles.small)
        FiveSecondaryButton(stringResource(R.string.review_request_access),onRequest)
    }
}

@Composable
fun PreviewPanel(state:PreviewState,emptyMessage:String,onRetry:()->Unit,
    content:@Composable ColumnScope.()->Unit) {
    val c=FiveHrTheme.colors
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
        if(state==PreviewState.Ready || state==PreviewState.Partial) {
            if(state==PreviewState.Partial) FiveCard {
                Text(stringResource(R.string.review_partial_message),color=c.attentionInk)
                FiveSecondaryButton(stringResource(R.string.preview_retry),onRetry)
            }
            content()
        } else if(state==PreviewState.Loading) {
            Text(stringResource(R.string.preview_loading))
            FiveHrSkeleton()
        } else FiveCard {
            Box(Modifier.size(48.dp).background(if(state==PreviewState.Error)c.failedTint else c.groupSurface,
                FiveHrTheme.shapes.control),contentAlignment=Alignment.Center) {
                FiveGlyph(when(state){PreviewState.Error->"alert";PreviewState.NoAccess->"lock";else->"empty"},
                    Modifier.size(24.dp),if(state==PreviewState.Error)c.failedInk else c.textQuiet)
            }
            Text(when(state) {
                PreviewState.Empty->emptyMessage
                PreviewState.Zero->stringResource(R.string.review_zero_message)
                PreviewState.Error->stringResource(R.string.preview_load_failed)
                PreviewState.NoAccess->stringResource(R.string.preview_access_explanation)
                else->emptyMessage
            })
            when(state) {
                PreviewState.Empty->FivePrimaryButton(stringResource(R.string.preview_retry),onRetry)
                PreviewState.Error->FiveSecondaryButton(stringResource(R.string.preview_retry),onRetry)
                PreviewState.NoAccess->FiveHrRequestAccess(emptyList(),onRetry)
                else->Unit
            }
        }
    }
}
