package space.thefive.hr.core.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import space.thefive.hr.R
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme
import java.util.UUID

/**
 * The four Undo-first action classes defined by the product architecture:
 * - [CLIENT_REVERSIBLE]: instant local undo before sync settles.
 * - [SERVER_COMPENSATING]: undo issues a compensating server request.
 * - [DELAYED_COMMIT]: server write is delayed until the undo window expires.
 * - [IRREVERSIBLE]: permanent action with no undo option (explicit dismiss only).
 */
enum class UndoClass {
    CLIENT_REVERSIBLE,
    SERVER_COMPENSATING,
    DELAYED_COMMIT,
    IRREVERSIBLE,
}

/**
 * Immutable event rendered by [UndoToastHost].
 */
data class UndoToastEvent(
    val id: String = UUID.randomUUID().toString(),
    val message: String,
    val undoClass: UndoClass,
    val actionLabel: String? = null,
    val durationMs: Long = 4_000L,
    val onUndo: (() -> Unit)? = null,
)

/**
 * Shared state holder for toast notifications and Undo-first actions.
 */
class UndoController {
    private val _currentEvent = MutableStateFlow<UndoToastEvent?>(null)
    val currentEvent: StateFlow<UndoToastEvent?> = _currentEvent.asStateFlow()

    fun show(
        message: String,
        undoClass: UndoClass,
        actionLabel: String? = null,
        durationMs: Long = if (undoClass == UndoClass.DELAYED_COMMIT) 6_000L else 4_000L,
        onUndo: (() -> Unit)? = null,
    ): UndoToastEvent {
        val event = UndoToastEvent(
            message = message,
            undoClass = undoClass,
            actionLabel = actionLabel,
            durationMs = durationMs,
            onUndo = onUndo,
        )
        _currentEvent.value = event
        return event
    }

    fun performUndo() {
        val active = _currentEvent.value ?: return
        if (active.undoClass != UndoClass.IRREVERSIBLE) {
            active.onUndo?.invoke()
            _currentEvent.value = null
        }
    }

    fun dismiss() {
        _currentEvent.value = null
    }
}

/**
 * Floating white card toast host using Settings V85 light-only tokens.
 * Non-irreversible classes auto-dismiss after [UndoToastEvent.durationMs];
 * [UndoClass.IRREVERSIBLE] stays visible without an Undo button until dismissed.
 */
@Composable
fun UndoToastHost(
    controller: UndoController,
    modifier: Modifier = Modifier,
) {
    val event by controller.currentEvent.collectAsStateWithLifecycle()

    LaunchedEffect(event?.id) {
        val current = event ?: return@LaunchedEffect
        if (current.undoClass != UndoClass.IRREVERSIBLE) {
            delay(current.durationMs)
            if (controller.currentEvent.value?.id == current.id) {
                controller.dismiss()
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = FiveHrTheme.spacing.PageEdgePhone, vertical = FiveHrTheme.spacing.Space4),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = event != null,
            enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 2 }),
        ) {
            val active = event ?: return@AnimatedVisibility
            val canUndo = active.undoClass != UndoClass.IRREVERSIBLE && active.onUndo != null
            val actionText = when {
                canUndo -> active.actionLabel ?: stringResource(R.string.undo_action)
                else -> stringResource(R.string.undo_dismiss)
            }
            val accentColor = when (active.undoClass) {
                UndoClass.IRREVERSIBLE -> FiveHrPalette.Failed
                UndoClass.DELAYED_COMMIT -> FiveHrPalette.AttentionInk
                UndoClass.SERVER_COMPENSATING,
                UndoClass.CLIENT_REVERSIBLE,
                -> FiveHrPalette.Brand
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("undo_toast")
                    .semantics { liveRegion = LiveRegionMode.Polite },
                shape = RoundedCornerShape(14.dp),
                color = FiveHrPalette.Surface,
                shadowElevation = FiveHrTheme.elevation.Lifted,
                border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = FiveHrTheme.spacing.MinTouchTarget)
                        .padding(
                            start = FiveHrTheme.spacing.Space4,
                            end = FiveHrTheme.spacing.Space2,
                            top = FiveHrTheme.spacing.Space2,
                            bottom = FiveHrTheme.spacing.Space2,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = active.message,
                        style = FiveHrTheme.textStyles.smallBold,
                        color = FiveHrPalette.Ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = FiveHrTheme.spacing.Space2),
                    )
                    TextButton(
                        onClick = {
                            if (canUndo) {
                                controller.performUndo()
                            } else {
                                controller.dismiss()
                            }
                        },
                        modifier = Modifier
                            .heightIn(min = FiveHrTheme.spacing.MinTouchTarget)
                            .testTag("undo_toast_action"),
                    ) {
                        Text(
                            text = actionText,
                            style = FiveHrTheme.textStyles.buttonLabelDense,
                            color = accentColor,
                        )
                    }
                }
            }
        }
    }
}
