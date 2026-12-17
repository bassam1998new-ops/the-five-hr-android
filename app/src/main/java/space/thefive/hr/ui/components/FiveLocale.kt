package space.thefive.hr.ui.components

import android.content.res.Resources
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

// Android dialog windows can provide their own platform resource context.
val LocalFiveHrResources = staticCompositionLocalOf<Resources?> { null }
val LocalFiveHrDirection = staticCompositionLocalOf<LayoutDirection?> { null }

@Composable
fun fiveHrStringResource(id: Int, vararg args: Any): String {
    val resources = LocalFiveHrResources.current
    return if (resources != null) {
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
    } else {
        if (args.isEmpty()) androidx.compose.ui.res.stringResource(id)
        else androidx.compose.ui.res.stringResource(id, *args)
    }
}

@Composable
fun FiveHrModalContent(content: @Composable () -> Unit) {
    val direction = LocalFiveHrDirection.current ?: LocalLayoutDirection.current
    CompositionLocalProvider(LocalLayoutDirection provides direction, content = content)
}

@Composable
fun FiveHrAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit,
    title: @Composable () -> Unit,
    text: (@Composable () -> Unit)? = null,
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest=onDismissRequest,
        confirmButton={FiveHrModalContent(confirmButton)},
        dismissButton={FiveHrModalContent(dismissButton)},
        title={FiveHrModalContent(title)},
        text=if(text!=null) {{FiveHrModalContent(text)}} else null,
    )
}
