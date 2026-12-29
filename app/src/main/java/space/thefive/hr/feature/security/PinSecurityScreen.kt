package space.thefive.hr.feature.security

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import space.thefive.hr.R
import space.thefive.hr.ui.components.FiveGlyph
import space.thefive.hr.ui.components.FiveHrTopBar
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * Prototype v13 PIN & Fingerprint security screen (`profile.js` `mylock`).
 * Lets the user turn 4-digit PIN on/off (verified by current PIN before turning off),
 * change PIN, enable biometric unlock, choose auto-lock timeout, and open active sessions.
 */
@Composable
fun PinSecurityScreen(
    isLockEnabled: Boolean,
    biometricEnabled: Boolean,
    autoLockMinutes: Int,
    onRequestEnablePin: () -> Unit,
    onRequestDisablePin: () -> Unit,
    onRequestChangePin: () -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onSelectAutoLockMinutes: (Int) -> Unit,
    onOpenSessions: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(FiveHrPalette.Page)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = spacing.PageEdgePhone, vertical = spacing.Space3)
            .testTag("pin_security_screen"),
        verticalArrangement = Arrangement.spacedBy(spacing.CardGapPhone),
    ) {
        FiveHrTopBar(
            title = stringResource(R.string.v13_security_title),
            onBack = onBack,
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = FiveHrPalette.Surface,
            border = BorderStroke(1.dp, FiveHrPalette.Line),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.v13_security_pin_toggle),
                            style = textStyles.itemTitle,
                            color = FiveHrPalette.Ink,
                        )
                        Text(
                            text = stringResource(
                                if (isLockEnabled) R.string.v13_security_pin_on else R.string.v13_security_pin_off,
                            ),
                            style = textStyles.small,
                            color = FiveHrPalette.TextQuiet,
                        )
                    }
                    Switch(
                        checked = isLockEnabled,
                        onCheckedChange = { wantEnabled ->
                            if (wantEnabled) onRequestEnablePin() else onRequestDisablePin()
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = FiveHrPalette.Surface,
                            checkedTrackColor = FiveHrPalette.Brand,
                        ),
                        modifier = Modifier.testTag("security_pin_switch"),
                    )
                }

                if (isLockEnabled) {
                    HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                            .clickable(role = Role.Button, onClick = onRequestChangePin)
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("security_change_pin_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.v13_security_change_pin),
                            style = textStyles.itemTitle,
                            color = FiveHrPalette.Ink,
                        )
                        FiveGlyph("chevron", Modifier.size(18.dp), FiveHrPalette.TextQuiet)
                    }

                    HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.v13_security_biometric_toggle),
                            style = textStyles.itemTitle,
                            color = FiveHrPalette.Ink,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = biometricEnabled,
                            onCheckedChange = onToggleBiometric,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = FiveHrPalette.Surface,
                                checkedTrackColor = FiveHrPalette.Brand,
                            ),
                            modifier = Modifier.testTag("security_biometric_switch"),
                        )
                    }
                }
            }
        }

        if (isLockEnabled) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = FiveHrPalette.Surface,
                border = BorderStroke(1.dp, FiveHrPalette.Line),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.v13_security_timeout_title),
                        style = textStyles.itemTitle,
                        color = FiveHrPalette.Ink,
                    )
                    val options = listOf(
                        0 to stringResource(R.string.v13_security_timeout_immediate),
                        1 to stringResource(R.string.v13_security_timeout_1m),
                        5 to stringResource(R.string.v13_security_timeout_5m),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        options.forEach { (minutes, label) ->
                            val selected = autoLockMinutes == minutes
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                                    .clickable(role = Role.RadioButton) {
                                        onSelectAutoLockMinutes(minutes)
                                    }
                                    .testTag("security_timeout_$minutes"),
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) FiveHrPalette.Brand else FiveHrPalette.ProtoMutedSurface,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = label,
                                        style = textStyles.smallBold,
                                        color = if (selected) FiveHrPalette.Surface else FiveHrPalette.Ink,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onOpenSessions)
                .testTag("security_open_devices"),
            shape = RoundedCornerShape(18.dp),
            color = FiveHrPalette.Surface,
            border = BorderStroke(1.dp, FiveHrPalette.Line),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FiveGlyph("lock", Modifier.size(20.dp), FiveHrPalette.Brand)
                    Text(
                        text = stringResource(R.string.v13_security_devices_row),
                        style = textStyles.itemTitle,
                        color = FiveHrPalette.Ink,
                    )
                }
                FiveGlyph("chevron", Modifier.size(18.dp), FiveHrPalette.TextQuiet)
            }
        }
    }
}
