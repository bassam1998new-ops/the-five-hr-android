package space.thefive.hr.telemetry

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import space.thefive.hr.R
import space.thefive.hr.ui.components.FiveCard
import space.thefive.hr.ui.components.FivePrimaryButton
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * A screen that throws while it is being built is reported and replaced by a small recovery
 * card, so the rest of the app stays alive and the person can get back to Home instead of
 * watching the app close.
 *
 * Scope, stated plainly: this catches failures raised while the wrapped screen composes. A
 * failure raised later, inside a screen's own coroutine or from the platform's draw pass,
 * cannot be caught here; it reaches [TelemetryCrashHandler], which records it and lets the
 * process end as Android requires.
 */
@Composable
internal fun TelemetryErrorBoundary(
    screen: String,
    onLeave: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    var failure by remember { mutableStateOf<Throwable?>(null) }
    var generation by remember { mutableIntStateOf(0) }
    val current = failure
    if (current == null) {
        try {
            key(generation) { content() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (thrown: Throwable) {
            Telemetry.error(thrown, TelemetryNames.SCREEN_FAILED, screen)
            failure = thrown
        }
    } else {
        Column(
            Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                stringResource(R.string.telemetry_screen_failed_title),
                style = FiveHrTheme.textStyles.screenTitle,
            )
            FiveCard {
                Text(
                    stringResource(R.string.telemetry_screen_failed_body),
                    style = FiveHrTheme.textStyles.small,
                )
            }
            FivePrimaryButton(stringResource(R.string.telemetry_screen_failed_retry), {
                failure = null
                generation += 1
            })
            if (onLeave != null) {
                FivePrimaryButton(stringResource(R.string.telemetry_screen_failed_home), {
                    failure = null
                    generation += 1
                    onLeave()
                })
            }
        }
    }
}
