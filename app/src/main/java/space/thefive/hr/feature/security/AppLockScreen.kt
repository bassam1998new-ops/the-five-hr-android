package space.thefive.hr.feature.security

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.thefive.hr.R
import space.thefive.hr.ui.components.FiveGlyph
import space.thefive.hr.ui.components.FiveHrBlueRingMedallion
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * Prototype v13 App Lock PIN screen (`first.js` `gpin` / `#2893`).
 * Supports both unlock mode and 4-digit PIN creation mode, EN (LTR) + AR (RTL).
 */
@Composable
fun AppLockScreen(
    isSetupMode: Boolean = false,
    errorMessage: String? = null,
    onSubmitPin: (String) -> Unit,
    onCancelSetup: (() -> Unit)? = null,
    onSignOut: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var entered by remember { mutableStateOf("") }
    val textStyles = FiveHrTheme.textStyles

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(FiveHrPalette.Page)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("app_lock_screen"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 400.dp)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            FiveHrBlueRingMedallion(glyph = "lock", isError = errorMessage != null, size = 84.dp)

            Text(
                text = stringResource(
                    if (isSetupMode) R.string.v13_lock_setup_title else R.string.v13_lock_title,
                ),
                style = textStyles.screenTitle,
                color = FiveHrPalette.Ink,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("app_lock_title"),
            )

            Text(
                text = errorMessage ?: stringResource(
                    if (isSetupMode) R.string.v13_lock_setup_subtitle else R.string.v13_lock_subtitle,
                ),
                style = textStyles.body,
                color = if (errorMessage != null) FiveHrPalette.Failed else FiveHrPalette.TextQuiet,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("app_lock_subtitle"),
            )

            // 4-dot PIN indicator
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(vertical = 8.dp)
                    .testTag("app_lock_dots"),
            ) {
                repeat(4) { index ->
                    val filled = index < entered.length
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    errorMessage != null && !filled -> FiveHrPalette.FailedTint
                                    filled -> FiveHrPalette.Brand
                                    else -> FiveHrPalette.Surface
                                },
                            )
                            .border(
                                width = 1.5.dp,
                                color = when {
                                    errorMessage != null -> FiveHrPalette.Failed
                                    filled -> FiveHrPalette.Brand
                                    else -> FiveHrPalette.LineStrong
                                },
                                shape = CircleShape,
                            ),
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // 3x4 numeric keypad (Latin digits 0-9 per DESIGN.md)
            val rows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("", "0", "del"),
            )
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                rows.forEach { row ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        row.forEach { key ->
                            when (key) {
                                "" -> Spacer(modifier = Modifier.size(68.dp))
                                "del" -> {
                                    val deleteLabel = stringResource(R.string.v13_lock_delete_digit)
                                    Surface(
                                        modifier = Modifier
                                            .size(68.dp)
                                            .clip(CircleShape)
                                            .clickable(role = Role.Button) {
                                                if (entered.isNotEmpty()) {
                                                    entered = entered.dropLast(1)
                                                }
                                            }
                                            .semantics { contentDescription = deleteLabel }
                                            .testTag("app_lock_key_del"),
                                        shape = CircleShape,
                                        color = FiveHrPalette.ProtoMutedSurface,
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            FiveGlyph("back", Modifier.size(22.dp), FiveHrPalette.Ink)
                                        }
                                    }
                                }
                                else -> {
                                    Surface(
                                        modifier = Modifier
                                            .size(68.dp)
                                            .clip(CircleShape)
                                            .clickable(role = Role.Button) {
                                                if (entered.length < 4) {
                                                    val next = entered + key
                                                    entered = next
                                                    if (next.length == 4) {
                                                        onSubmitPin(next)
                                                        entered = ""
                                                    }
                                                }
                                            }
                                            .testTag("app_lock_key_$key"),
                                        shape = CircleShape,
                                        color = FiveHrPalette.Surface,
                                        border = BorderStroke(1.dp, FiveHrPalette.Line),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = key,
                                                style = textStyles.screenTitle.copy(fontSize = 22.sp),
                                                color = FiveHrPalette.Ink,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isSetupMode && onCancelSetup != null) {
                TextButton(
                    onClick = onCancelSetup,
                    modifier = Modifier.testTag("app_lock_cancel"),
                ) {
                    Text(
                        text = stringResource(R.string.auth_back),
                        style = textStyles.buttonLabelDense,
                        color = FiveHrPalette.TextQuiet,
                    )
                }
            } else if (!isSetupMode && onSignOut != null) {
                TextButton(
                    onClick = onSignOut,
                    modifier = Modifier.testTag("app_lock_sign_out"),
                ) {
                    Text(
                        text = stringResource(R.string.home_more_sign_out),
                        style = textStyles.buttonLabelDense,
                        color = FiveHrPalette.Failed,
                    )
                }
            }
        }
    }
}
