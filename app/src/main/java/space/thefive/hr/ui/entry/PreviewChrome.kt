package space.thefive.hr.ui.entry

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import space.thefive.hr.ui.components.FiveHrTopBar

/** The authenticated preview shell owns the pinned chrome; standalone screen tests
 * use the same title and actions without a second scrolling container. */
interface PreviewChrome {
    @Composable fun Render(title: String, onBack: (() -> Unit)?,
        actions: @Composable RowScope.() -> Unit, footer: (@Composable () -> Unit)?, content: @Composable () -> Unit)
}
val LocalPreviewChrome = staticCompositionLocalOf<PreviewChrome?> { null }

@Composable
fun PreviewScreenFrame(title: String, onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}, footer: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {
    val chrome = LocalPreviewChrome.current
    if (chrome != null) chrome.Render(title, onBack, actions, footer, content)
    else Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FiveHrTopBar(title, onBack, actions)
        content()
        footer?.invoke()
    }
}
