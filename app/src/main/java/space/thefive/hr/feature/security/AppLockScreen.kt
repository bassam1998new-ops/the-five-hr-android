package space.thefive.hr.feature.security

import android.content.Context
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import space.thefive.hr.R
import space.thefive.hr.ui.components.FiveGlyph
import space.thefive.hr.ui.components.FiveHrBlueRingMedallion
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme

enum class AppLockMode {
    UNLOCK,
    SETUP,
    VERIFY_DISABLE,
    CHANGE_PIN,
}

/**
 * Prototype v13 App Lock PIN screen (`first.js` `gpin` / `#2893`):
 * - 2-step Confirm PIN during setup & PIN change (prevents single-typo lockouts)
 * - PIN verification required before turning off App Lock
 * - 5-attempt lockout cooldown (30s)
 * - Framework BiometricPrompt (fingerprint / face) on Android 9+ when enabled
 * - EN (LTR) + AR (RTL) with Latin 0-9 keypad digits
 */
@Composable
fun AppLockScreen(
    isSetupMode: Boolean = false,
    mode: AppLockMode = if (isSetupMode) AppLockMode.SETUP else AppLockMode.UNLOCK,
    errorMessage: String? = null,
    biometricEnabled: Boolean = false,
    onBiometricSuccess: (() -> Unit)? = null,
    onVerifyCurrentPin: (suspend (String) -> Boolean)? = null,
    onSubmitPin: (String) -> Unit,
    onCancelSetup: (() -> Unit)? = null,
    onSignOut: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val textStyles = FiveHrTheme.textStyles

    var entered by remember(mode) { mutableStateOf("") }
    // For SETUP / CHANGE_PIN: firstPin holds the 1st entry waiting for confirmation
    var firstNewPin by remember(mode) { mutableStateOf<String?>(null) }
    // For CHANGE_PIN: true once the user verified their old PIN
    var verifiedCurrentForChange by remember(mode) { mutableStateOf(mode != AppLockMode.CHANGE_PIN) }
    var localError by remember(mode, errorMessage) { mutableStateOf(errorMessage) }
    var failedAttempts by remember(mode) { mutableIntStateOf(0) }
    var lockoutSecondsLeft by remember(mode) { mutableIntStateOf(0) }
    var pendingVerifyPin by remember { mutableStateOf<String?>(null) }

    val mismatchMsg = stringResource(R.string.v13_lock_mismatch)
    val wrongPinMsg = stringResource(R.string.v13_lock_wrong_pin)
    val bioTitle = stringResource(R.string.v13_lock_biometric_title)
    val bioSubtitle = stringResource(R.string.v13_lock_biometric_subtitle)
    val bioCancel = stringResource(R.string.v13_lock_biometric_cancel)

    LaunchedEffect(lockoutSecondsLeft) {
        if (lockoutSecondsLeft > 0) {
            delay(1_000L)
            lockoutSecondsLeft -= 1
        }
    }

    // Track failed attempts reported by parent on UNLOCK
    LaunchedEffect(errorMessage) {
        if (!errorMessage.isNullOrBlank() && mode == AppLockMode.UNLOCK) {
            failedAttempts += 1
            if (failedAttempts >= MAX_ATTEMPTS_BEFORE_LOCKOUT) {
                lockoutSecondsLeft = LOCKOUT_DURATION_SECONDS
                failedAttempts = 0
            }
        }
    }

    // Async current-PIN verification for CHANGE_PIN step 0
    LaunchedEffect(pendingVerifyPin) {
        val candidate = pendingVerifyPin ?: return@LaunchedEffect
        pendingVerifyPin = null
        val ok = onVerifyCurrentPin?.invoke(candidate) ?: true
        if (ok) {
            verifiedCurrentForChange = true
            localError = null
            failedAttempts = 0
        } else {
            failedAttempts += 1
            if (failedAttempts >= MAX_ATTEMPTS_BEFORE_LOCKOUT) {
                lockoutSecondsLeft = LOCKOUT_DURATION_SECONDS
                failedAttempts = 0
            }
            localError = wrongPinMsg
        }
    }

    val effectiveError = when {
        lockoutSecondsLeft > 0 -> stringResource(R.string.v13_lock_locked_out, lockoutSecondsLeft)
        else -> localError ?: errorMessage
    }

    val titleText = when {
        mode == AppLockMode.VERIFY_DISABLE -> stringResource(R.string.v13_lock_verify_disable_title)
        mode == AppLockMode.CHANGE_PIN && !verifiedCurrentForChange -> stringResource(R.string.v13_lock_change_title)
        (mode == AppLockMode.SETUP || mode == AppLockMode.CHANGE_PIN) && firstNewPin != null ->
            stringResource(R.string.v13_lock_confirm_title)
        mode == AppLockMode.SETUP || mode == AppLockMode.CHANGE_PIN ->
            stringResource(R.string.v13_lock_setup_title)
        else -> stringResource(R.string.v13_lock_title)
    }

    val subtitleText = effectiveError ?: when {
        mode == AppLockMode.VERIFY_DISABLE -> stringResource(R.string.v13_lock_verify_disable_subtitle)
        mode == AppLockMode.CHANGE_PIN && !verifiedCurrentForChange -> stringResource(R.string.v13_lock_change_subtitle)
        (mode == AppLockMode.SETUP || mode == AppLockMode.CHANGE_PIN) && firstNewPin != null ->
            stringResource(R.string.v13_lock_confirm_subtitle)
        mode == AppLockMode.SETUP || mode == AppLockMode.CHANGE_PIN ->
            stringResource(R.string.v13_lock_setup_subtitle)
        else -> stringResource(R.string.v13_lock_subtitle)
    }

    val handleFourDigits: (String) -> Unit = { pin ->
        when {
            lockoutSecondsLeft > 0 -> Unit
            mode == AppLockMode.CHANGE_PIN && !verifiedCurrentForChange -> {
                pendingVerifyPin = pin
            }
            mode == AppLockMode.SETUP || mode == AppLockMode.CHANGE_PIN -> {
                val first = firstNewPin
                if (first == null) {
                    firstNewPin = pin
                    localError = null
                } else if (first == pin) {
                    firstNewPin = null
                    localError = null
                    onSubmitPin(pin)
                } else {
                    firstNewPin = null
                    localError = mismatchMsg
                }
            }
            else -> {
                localError = null
                onSubmitPin(pin)
            }
        }
    }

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
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            FiveHrBlueRingMedallion(glyph = "lock", isError = effectiveError != null, size = 80.dp)

            Text(
                text = titleText,
                style = textStyles.screenTitle,
                color = FiveHrPalette.Ink,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("app_lock_title"),
            )

            Text(
                text = subtitleText,
                style = textStyles.body,
                color = if (effectiveError != null) FiveHrPalette.Failed else FiveHrPalette.TextQuiet,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("app_lock_subtitle"),
            )

            // 4-dot PIN indicator
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(vertical = 6.dp)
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
                                    effectiveError != null && !filled -> FiveHrPalette.FailedTint
                                    filled -> FiveHrPalette.Brand
                                    else -> FiveHrPalette.Surface
                                },
                            )
                            .border(
                                width = 1.5.dp,
                                color = when {
                                    effectiveError != null -> FiveHrPalette.Failed
                                    filled -> FiveHrPalette.Brand
                                    else -> FiveHrPalette.LineStrong
                                },
                                shape = CircleShape,
                            ),
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            // 3x4 numeric keypad (Latin digits 0-9 per DESIGN.md)
            val keypadEnabled = lockoutSecondsLeft == 0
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
                                "" -> Spacer(modifier = Modifier.size(66.dp))
                                "del" -> {
                                    val deleteLabel = stringResource(R.string.v13_lock_delete_digit)
                                    Surface(
                                        modifier = Modifier
                                            .size(66.dp)
                                            .clip(CircleShape)
                                            .clickable(enabled = keypadEnabled, role = Role.Button) {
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
                                            .size(66.dp)
                                            .clip(CircleShape)
                                            .clickable(enabled = keypadEnabled, role = Role.Button) {
                                                if (entered.length < 4) {
                                                    val next = entered + key
                                                    entered = next
                                                    if (next.length == 4) {
                                                        entered = ""
                                                        handleFourDigits(next)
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
                                                color = if (keypadEnabled) FiveHrPalette.Ink else FiveHrPalette.OffText,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (mode == AppLockMode.UNLOCK && biometricEnabled && onBiometricSuccess != null &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
            ) {
                OutlinedButton(
                    onClick = {
                        launchFrameworkBiometricPrompt(
                            context = context,
                            title = bioTitle,
                            subtitle = bioSubtitle,
                            cancelLabel = bioCancel,
                            onSuccess = onBiometricSuccess,
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, FiveHrPalette.LineStrong),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("app_lock_biometric_button"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FiveGlyph("lock", Modifier.size(18.dp), FiveHrPalette.Brand)
                        Text(
                            text = stringResource(R.string.v13_lock_use_biometric),
                            style = textStyles.buttonLabelDense,
                            color = FiveHrPalette.Brand,
                        )
                    }
                }
            }

            if (mode != AppLockMode.UNLOCK && onCancelSetup != null) {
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
            } else if (mode == AppLockMode.UNLOCK && onSignOut != null) {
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

private const val MAX_ATTEMPTS_BEFORE_LOCKOUT = 5
private const val LOCKOUT_DURATION_SECONDS = 30

private fun launchFrameworkBiometricPrompt(
    context: Context,
    title: String,
    subtitle: String,
    cancelLabel: String,
    onSuccess: () -> Unit,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
    runCatching {
        val executor = context.mainExecutor
        val prompt = BiometricPrompt.Builder(context)
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButton(cancelLabel, executor) { _, _ -> }
            .build()
        prompt.authenticate(
            CancellationSignal(),
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                    onSuccess()
                }
            },
        )
    }
}
