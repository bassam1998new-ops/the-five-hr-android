package space.thefive.hr.telemetry

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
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
 * A screen's guarded state: the work that can fail, kept out of composition.
 *
 * Compose cannot catch an exception raised while a composable is being built - a `try` around a
 * composable call does not compile - so a boundary that wraps composition cannot exist. What can
 * be caught is the work a screen does for itself: a read, a parse, a mapping. That work runs in a
 * coroutine through [rememberScreenLoad], and its failure lands here as [Failed] instead of
 * travelling up as a crash.
 */
internal sealed interface ScreenLoad<out T> {
    data object Loading : ScreenLoad<Nothing>
    data class Content<T>(val value: T) : ScreenLoad<T>
    data class Failed(val message: String?) : ScreenLoad<Nothing>
}

/** The state a screen draws plus the way to run its load again. */
internal class ScreenLoadHandle<T>(val state: ScreenLoad<T>, val retry: () -> Unit)

/**
 * Runs [load] away from composition and reports what it produced. A failure is recorded with
 * telemetry and kept as [ScreenLoad.Failed]; it does not leave the coroutine.
 *
 * Scope, stated plainly: this catches the load a screen asks for. A failure raised while the
 * screen composes cannot be caught anywhere, and a crash in a coroutine that outlives the screen
 * still ends the process - both reach [TelemetryCrashHandler], which records them and lets Android
 * finish as it requires.
 */
@Composable
internal fun <T> rememberScreenLoad(
    screen: String,
    key: Any?,
    load: suspend () -> T,
): ScreenLoadHandle<T> {
    var generation by remember { mutableIntStateOf(0) }
    var state by remember(key, generation) { mutableStateOf<ScreenLoad<T>>(ScreenLoad.Loading) }
    LaunchedEffect(key, generation) {
        state = ScreenLoad.Loading
        state = try {
            ScreenLoad.Content(load())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (thrown: Throwable) {
            Telemetry.error(thrown, TelemetryNames.SCREEN_FAILED, screen)
            ScreenLoad.Failed(thrown.message)
        }
    }
    return ScreenLoadHandle(state, retry = { generation += 1 })
}

/** Raised by a screen that caught its own failure, so the host can draw the recovery card. */
internal val LocalScreenFailure = compositionLocalOf<(String) -> Unit> { {} }

/**
 * Draws [content] while the screen is fine, and the recovery card when its state is [ScreenLoad.Failed],
 * so one screen failing leaves the rest of the app alive and gives the person a way out.
 */
@Composable
internal fun TelemetryScreenGuard(
    screen: String,
    state: ScreenLoad<*>,
    onRetry: () -> Unit,
    onLeave: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    if (state is ScreenLoad.Failed) {
        TelemetryRecoveryCard(onRetry = onRetry, onLeave = onLeave)
    } else {
        content()
    }
}

/** The card a failed screen falls back to: what happened, and the two ways out. */
@Composable
internal fun TelemetryRecoveryCard(onRetry: () -> Unit, onLeave: (() -> Unit)? = null) {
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
        FivePrimaryButton(stringResource(R.string.telemetry_screen_failed_retry), onRetry)
        if (onLeave != null) {
            FivePrimaryButton(stringResource(R.string.telemetry_screen_failed_home), onLeave)
        }
    }
}
