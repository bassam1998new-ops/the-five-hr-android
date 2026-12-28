package space.thefive.hr.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import space.thefive.hr.R
import space.thefive.hr.ui.theme.FiveHrTheme

enum class StatePanelState { Ready, Loading, Empty, Zero, Partial, Error, NoAccess }

/** Grantors must be verified by the backend. No invented grantors or submission receipt. */
@Composable
fun FiveHrRequestAccess(grantors: List<String>, onRequest: (() -> Unit)?) {
    if (grantors.isNotEmpty() && onRequest != null) {
        Text(grantors.joinToString(), style = FiveHrTheme.textStyles.small)
        FiveSecondaryButton(fiveHrStringResource(R.string.review_request_access), onRequest)
    }
}

/** Loading, denied and failed never render stale or fabricated content.
 * Partial is the only non-ready state permitted to retain verified loaded rows. */
@Composable
fun FiveHrStatePanel(
    state: StatePanelState,
    message: String? = null,
    onRetry: (() -> Unit)? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    grantors: List<String> = emptyList(),
    onRequestAccess: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    val c = FiveHrTheme.colors
    val retry = fiveHrStringResource(R.string.preview_retry)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (state) {
            StatePanelState.Ready -> content()
            StatePanelState.Loading -> {
                Text(message ?: fiveHrStringResource(R.string.preview_loading),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = FiveHrTheme.textStyles.small)
                FiveHrSkeleton()
            }
            StatePanelState.Partial -> {
                Surface(shape = FiveHrTheme.shapes.control, color = c.surface,
                    border = BorderStroke(1.dp, c.attentionTint)) {
                    Row(Modifier.fillMaxWidth().padding(12.dp).semantics { liveRegion = LiveRegionMode.Polite },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(34.dp).background(c.attentionTint, FiveHrTheme.shapes.control),
                            contentAlignment = Alignment.Center) {
                            FiveGlyph("alert", Modifier.size(20.dp), c.attentionInk)
                        }
                        Text(message ?: fiveHrStringResource(R.string.review_partial_message),
                            Modifier.weight(1f), style = FiveHrTheme.textStyles.small, color = c.attentionInk)
                        if (onRetry != null) TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp)) { Text(retry) }
                    }
                }
                content()
            }
            else -> FiveCard {
                val failed = state == StatePanelState.Error
                val denied = state == StatePanelState.NoAccess
                val glyph = if (failed) "alert" else if (denied) "lock" else if (state == StatePanelState.Zero) "check" else "empty"
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FiveHrBlueRingMedallion(
                        glyph = glyph,
                        isError = failed,
                        size = 76.dp,
                    )
                    Text(
                        message ?: fiveHrStringResource(
                            when (state) {
                                StatePanelState.Empty -> R.string.preview_empty
                                StatePanelState.Zero -> R.string.review_zero_message
                                StatePanelState.Error -> R.string.preview_load_failed
                                else -> R.string.state_access_denied
                            },
                        ),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    when (state) {
                        StatePanelState.Empty -> if (actionLabel != null && onAction != null) {
                            FivePrimaryButton(actionLabel, onAction)
                        } else if (onRetry != null) {
                            FivePrimaryButton(retry, onRetry)
                        }
                        StatePanelState.Error -> if (onRetry != null) FiveSecondaryButton(retry, onRetry)
                        StatePanelState.NoAccess -> FiveHrRequestAccess(grantors, onRequestAccess)
                        else -> Unit
                    }
                }
            }
        }
    }
}
