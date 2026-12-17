package space.thefive.hr.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import space.thefive.hr.ui.theme.FiveHrTheme

/** Safe action receives initial keyboard focus; dismiss never invokes the danger action. */
@Composable
fun FiveHrSafeConfirmButton(label: String, onClick: () -> Unit) {
    val focus = remember { FocusRequester() }
    TextButton(onClick = onClick, modifier = Modifier.focusRequester(focus).heightIn(min = 48.dp)) {
        Text(label)
    }
    LaunchedEffect(focus) {
        withFrameNanos { }
        focus.requestFocus()
    }
}

@Composable
fun FiveHrDangerAction(label: String, onClick: () -> Unit, enabled: Boolean = true, description: String? = null) {
    TextButton(onClick = onClick, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp)
        .then(if(description!=null) Modifier.semantics { contentDescription=description } else Modifier),
        colors = ButtonDefaults.textButtonColors(contentColor = FiveHrTheme.colors.failed,
            disabledContentColor = FiveHrTheme.colors.disabledText)) {
        Text(label, style = FiveHrTheme.textStyles.smallBold)
    }
}

/** An inline confirmation for an already selected record. Unavailable actions stay disabled. */
@Composable
fun FiveHrInlineConfirm(question: String, confirmLabel: String, keepLabel: String,
    onKeep: () -> Unit, onConfirm: () -> Unit, enabled: Boolean = true, disabledReason: String? = null) {
    FiveCard {
        Text(question, style = FiveHrTheme.textStyles.itemTitle)
        if (!enabled && disabledReason != null) Text(disabledReason, style = FiveHrTheme.textStyles.small)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            FiveHrSafeConfirmButton(keepLabel, onKeep)
            FiveHrDangerAction(confirmLabel, onConfirm, enabled)
        }
    }
}

@Composable
fun FiveHrDangerConfirm(title: String, question: String? = null, confirmLabel: String,
    keepLabel: String, onKeep: () -> Unit, onConfirm: () -> Unit) {
    FiveHrAlertDialog(onDismissRequest = onKeep, title = { Text(title) },
        text = if (question != null) {{ Text(question) }} else null,
        confirmButton = { FiveHrDangerAction(confirmLabel, onConfirm) },
        dismissButton = { FiveHrSafeConfirmButton(keepLabel, onKeep) })
}
