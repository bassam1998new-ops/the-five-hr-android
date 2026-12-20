package space.thefive.hr.mobile

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import space.thefive.hr.R
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * Reading the screen again, by hand.
 *
 * It is a recovery affordance, not a call to action: a screen that has loaded has nothing to
 * announce, and a full-width button at its foot reads as "this page has failed and needs a manual
 * fix". So it is a quiet line of text, the way a link is quiet.
 */
@Composable
internal fun RefreshAccessLink(onRefresh: () -> Unit) {
    TextButton(onClick = onRefresh, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(stringResource(R.string.mobile_refresh_access), style = FiveHrTheme.textStyles.small,
            color = FiveHrTheme.colors.textQuiet)
    }
}
