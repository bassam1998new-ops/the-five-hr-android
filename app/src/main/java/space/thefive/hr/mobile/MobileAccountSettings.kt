package space.thefive.hr.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import space.thefive.hr.foundation.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/** Personal session controls only. This screen does not grant company settings access. */
@Composable
internal fun MobileAccountSettings(verified: VerifiedHome, onBack: () -> Unit, onSignOut: () -> Unit) {
    BackHandler(onBack = onBack)
    val toast = remember { SnackbarHostState() }
    FiveHrScreenScaffold(topBar = { FiveHrTopBar(stringResource(R.string.foundation_account_settings), onBack) },
        bottomBar = {}, toastHostState = toast) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            FiveHrGroupedList {
                FiveHrGroupRow(verified.email, verified.company, start = { FiveGlyph("people") })
                FiveHrGroupRow(stringResource(R.string.profile_role), stringResource(verified.roleLabel))
            }
            FiveHrGroupedList(stringResource(R.string.foundation_account_settings)) {
                FiveHrGroupRow(stringResource(R.string.settings_signout), onClick = onSignOut,
                    start = { FiveGlyph("lock", tint = FiveHrTheme.colors.failed) })
            }
        }
    }
}
