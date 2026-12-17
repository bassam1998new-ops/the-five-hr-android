package space.thefive.hr.ui.entry

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import space.thefive.hr.foundation.R
import space.thefive.hr.ui.components.FiveCard
import space.thefive.hr.ui.components.FiveSecondaryButton

enum class PreviewState { Ready, Loading, Empty, Error, NoAccess }

@Composable
fun PreviewStates(state: PreviewState, onState: (PreviewState) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.preview_states), style = MaterialTheme.typography.titleMedium)
        PreviewState.entries.forEach { option ->
            FilterChip(selected = option == state, onClick = { onState(option) },
                label = { Text(stringResource(when(option) {
                    PreviewState.Ready -> R.string.preview_ready
                    PreviewState.Loading -> R.string.preview_loading
                    PreviewState.Empty -> R.string.preview_empty
                    PreviewState.Error -> R.string.preview_error
                    PreviewState.NoAccess -> R.string.preview_no_access
                })) })
        }
    }
}

@Composable
fun PreviewPanel(state: PreviewState, emptyMessage: String, onRetry: () -> Unit,
                 content: @Composable ColumnScope.() -> Unit) {
    FiveCard {
        when (state) {
            PreviewState.Ready -> content()
            PreviewState.Loading -> {
                CircularProgressIndicator()
                Text(stringResource(R.string.preview_loading))
            }
            PreviewState.Empty -> Text(emptyMessage)
            PreviewState.Error -> {
                Text(stringResource(R.string.preview_load_failed), color = MaterialTheme.colorScheme.error)
                FiveSecondaryButton(stringResource(R.string.preview_retry), onClick = onRetry)
            }
            PreviewState.NoAccess -> Text(stringResource(R.string.preview_access_explanation))
        }
    }
}
