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

/** The plural of a string, read from the screen's own resources when the walk sets a locale and
 *  from the device's otherwise. One day is a day, and Arabic has its own counts for it. */
@Composable
fun fiveHrQuantityString(id: Int, count: Int, vararg args: Any): String {
    val resources = LocalFiveHrResources.current
    return if (resources != null) resources.getQuantityString(id, count, *args)
    else androidx.compose.ui.res.pluralStringResource(id, count, *args)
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
