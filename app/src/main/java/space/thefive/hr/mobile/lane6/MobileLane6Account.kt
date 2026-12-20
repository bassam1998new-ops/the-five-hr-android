package space.thefive.hr.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * Account and security, as Settings V85 draws it: who you are, the company you are in, the way
 * into your own account, the devices holding it, and the way out of all of them.
 *
 * Nothing here decides a permission. The page shows what the server says this person may do, and
 * every write is the server's answer, not an optimistic screen.
 */
@Composable
internal fun Lane6AccountScreen(api: Lane6Api, onBack: () -> Unit, onSessionRejected: () -> Unit,
    onLanguage: () -> Unit, onSignOutAll: () -> Unit, onBilling: () -> Unit, onDeleted: () -> Unit) {
    var reload by remember { mutableIntStateOf(0) }
    var deleteAccount by remember { mutableStateOf(false) }
    var passwordSheet by remember { mutableStateOf(false) }
    var mfaSheet by remember { mutableStateOf(false) }
    var confirmSignOutAll by remember { mutableStateOf(false) }
    var revoke by remember { mutableStateOf<Lane6Session?>(null) }
    var actionError by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun post(path: String, body: JSONObject, then: () -> Unit) {
        if (busy) return
        busy = true
        actionError = 0
        scope.launch {
            try {
                val response = api.write(path, body.toString(), java.util.UUID.randomUUID().toString())
                when (response.status) {
                    200, 201 -> { reload++; then() }
                    401 -> onSessionRejected()
                    403 -> actionError = R.string.lane6_denied
                    else -> actionError = lane6Error(response.status)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                actionError = R.string.lane6_unavailable
            } finally {
                busy = false
            }
        }
    }

    // Deleting the account is its own screen, drawn before this one so the account read cannot
    // stand between a person and the only exit Play requires them to have.
    if (deleteAccount) {
        Lane6DeleteAccountScreen(api, onBack = { deleteAccount = false }, onDeleted = onDeleted,
            onSessionRejected = onSessionRejected)
        return
    }

    BackHandler { onBack() }
    Lane6Page(stringResource(R.string.lane6_account_title), onBack) {
        Lane6Load(key = "account", reload = reload, onSessionRejected = onSessionRejected,
            fetch = { api.read("/api/mobile/v1/account") },
            parse = { Lane6Account.parse(it, api.workplace) }) { account ->
            if (actionError != 0) FiveHrMessage(stringResource(actionError), MessageTone.Attention)
            FiveCard {
                Text(account.name.ifBlank { account.email }, style = FiveHrTheme.textStyles.itemTitle)
                if (account.email.isNotBlank()) Lane6Caption(account.email)
                Lane6DetailRow(stringResource(R.string.lane6_account_company), account.company)
                Lane6DetailRow(stringResource(R.string.lane6_account_role), lane6AccountRole(account.role))
                account.plan?.let {
                    Lane6DetailRow(stringResource(R.string.lane6_account_plan), it)
                    Lane6DetailRow(stringResource(R.string.lane6_account_seats),
                        account.usedSeats.toString() + " / " + account.seats)
                }
                // Billing is reached from the admin hub, not from here: who may manage it is the
                // server's answer on that page, and this read does not carry it.
            }
            Lane6Section(stringResource(R.string.lane6_account_security)) {
                Lane6NavRow(stringResource(R.string.lane6_account_password), null, "lock",
                    onClick = { passwordSheet = true })
                Lane6NavRow(stringResource(R.string.lane6_account_two_factor),
                    if (account.mfaEnrolled) stringResource(R.string.lane6_account_two_factor_on)
                    else stringResource(R.string.lane6_account_two_factor_off),
                    "lock", onClick = { mfaSheet = true },
                    end = {
                        FiveHrStatusMark(account.mfaEnrolled)
                    })
                // The app knows its own language. The account read does not carry one, and
                // reading it from a payload that never has it is how an Arabic account ends up
                // saying English.
                val arabic = androidx.compose.ui.platform.LocalContext.current.resources
                    .configuration.locales[0].language == "ar"
                Lane6NavRow(stringResource(R.string.lane6_account_language),
                    if (arabic) stringResource(R.string.lane6_account_arabic)
                    else stringResource(R.string.lane6_account_english), "settings", onClick = onLanguage)
            }
            Lane6Section(stringResource(R.string.lane6_account_devices)) {
                if (account.sessions.isEmpty()) {
                    Lane6DetailRow(stringResource(R.string.lane6_account_devices_empty), null)
                } else {
                    account.sessions.forEach { session ->
                        FiveHrGroupRow(
                            session.device.ifBlank { stringResource(R.string.lane6_account_device) },
                            lane6Stamp(session.lastSeenAt)?.let {
                                stringResource(R.string.lane6_account_last_seen, it)
                            },
                            start = { Lane6GlyphTile("office") },
                            end = if (session.current) {
                                { Lane6Chip(stringResource(R.string.lane6_account_this_device)) }
                            } else {
                                {
                                    Lane6TextAction(stringResource(R.string.lane6_account_revoke),
                                        onClick = { revoke = session })
                                }
                            })
                    }
                }
            }
            FiveHrDangerAction(stringResource(R.string.lane6_account_sign_out_all),
                onClick = { confirmSignOutAll = true },
                description = stringResource(R.string.lane6_account_sign_out_all_detail))
            Lane6Caption(stringResource(R.string.lane6_account_hint))
        }
        // Outside the account read on purpose: this row must exist even when /account cannot be
        // read, because it is the route Play requires and the person may be leaving precisely
        // because something here is broken.
        Lane6Section(stringResource(R.string.mobile_delete_account_section)) {
            FiveHrGroupRow(
                title = stringResource(R.string.mobile_delete_account_title),
                subtitle = stringResource(R.string.mobile_delete_account_row),
                onClick = { deleteAccount = true },
                start = { Lane6GlyphTile("alert", Lane6Tone.Danger) })
        }
    }

    if (passwordSheet) {
        Lane6PasswordSheet(api, onDismiss = { passwordSheet = false }, onSessionRejected = onSessionRejected,
            onSaved = { passwordSheet = false; reload++ })
    }
    if (mfaSheet) {
        Lane6TwoFactorSheet(api, onDismiss = { mfaSheet = false }, onSessionRejected = onSessionRejected,
            onChanged = { mfaSheet = false; reload++ })
    }
    if (confirmSignOutAll) {
        FiveHrDangerConfirm(
            title = stringResource(R.string.lane6_account_sign_out_all),
            question = stringResource(R.string.lane6_account_sign_out_all_question),
            confirmLabel = stringResource(R.string.lane6_account_sign_out_all_confirm),
            keepLabel = stringResource(R.string.att_cancel),
            onKeep = { confirmSignOutAll = false },
            onConfirm = {
                confirmSignOutAll = false
                post("/api/mobile/v1/account/sign-out-all", JSONObject()) { onSignOutAll() }
            })
    }
    val target = revoke
    if (target != null) {
        FiveHrDangerConfirm(
            title = stringResource(R.string.lane6_account_revoke),
            question = stringResource(R.string.lane6_account_revoke_question,
                target.device.ifBlank { stringResource(R.string.lane6_account_device) }),
            confirmLabel = stringResource(R.string.lane6_account_revoke),
            keepLabel = stringResource(R.string.att_cancel),
            onKeep = { revoke = null },
            onConfirm = {
                revoke = null
                post("/api/mobile/v1/account/sessions/" + target.id + "/revoke", JSONObject()) {}
            })
    }
}

/** Changing the password needs the old one, so a stolen phone cannot lock the owner out. */
@Composable
private fun Lane6PasswordSheet(api: Lane6Api, onDismiss: () -> Unit, onSessionRejected: () -> Unit,
    onSaved: () -> Unit) {
    var current by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val problem = lane6PasswordProblem(next, current)

    FiveHrBottomSheet(stringResource(R.string.lane6_account_password), onDismiss, canDismiss = { !busy }) {
        FiveField(stringResource(R.string.lane6_account_password_current), current, { current = it },
            enabled = !busy,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
            visualTransformation = if (show) androidx.compose.ui.text.input.VisualTransformation.None
            else PasswordVisualTransformation())
        FiveField(stringResource(R.string.lane6_account_password_new), next, { next = it },
            enabled = !busy, hint = stringResource(R.string.lane6_account_password_hint),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
            visualTransformation = if (show) androidx.compose.ui.text.input.VisualTransformation.None
            else PasswordVisualTransformation())
        FiveField(stringResource(R.string.lane6_account_password_again), again, { again = it },
            enabled = !busy,
            error = if (again.isNotEmpty() && again != next) stringResource(R.string.lane6_account_password_mismatch)
            else null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            visualTransformation = if (show) androidx.compose.ui.text.input.VisualTransformation.None
            else PasswordVisualTransformation())
        Lane6TextAction(if (show) stringResource(R.string.review_hide_password)
        else stringResource(R.string.review_show_password), { show = !show })
        if (error != 0) FiveHrMessage(stringResource(error), MessageTone.Attention)
        FivePrimaryButton(stringResource(R.string.lane6_account_password_save), {
            if (!busy) {
                busy = true
                error = 0
                scope.launch {
                    try {
                        val body = JSONObject().put("current", current).put("new", next)
                        val response = api.write("/api/mobile/v1/account/password", body.toString(),
                            java.util.UUID.randomUUID().toString())
                        when (response.status) {
                            200 -> onSaved()
                            400 -> error = R.string.lane6_account_password_wrong
                            401 -> onSessionRejected()
                            422 -> error = R.string.lane6_account_password_short
                            else -> error = lane6Error(response.status)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        error = R.string.lane6_unavailable
                    } finally {
                        busy = false
                    }
                }
            }
        }, enabled = problem == null && again == next && !busy,
            disabledReason = stringResource(problem ?: R.string.lane6_account_password_again),
            status = if (busy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle,
            modifier = Modifier.testTag("lane6-password-save"))
    }
}

/** Two-factor: enrol an authenticator, prove one code, and keep the way to remove it. */
@Composable
private fun Lane6TwoFactorSheet(api: Lane6Api, onDismiss: () -> Unit, onSessionRejected: () -> Unit,
    onChanged: () -> Unit) {
    var state by remember { mutableStateOf<Lane6Mfa?>(null) }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableIntStateOf(0) }
    var reload by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(reload) {
        try {
            val response = api.read("/api/mobile/v1/account/mfa")
            when (response.status) {
                200 -> state = Lane6Mfa.parse(response.body, api.workplace)
                401 -> onSessionRejected()
                else -> error = lane6Error(response.status)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = R.string.lane6_unavailable
        }
    }

    fun write(path: String, body: JSONObject, done: () -> Unit) {
        if (busy) return
        busy = true
        error = 0
        scope.launch {
            try {
                val response = api.write(path, body.toString(), java.util.UUID.randomUUID().toString())
                when (response.status) {
                    200, 201 -> done()
                    400 -> error = R.string.lane6_account_code_invalid
                    401 -> onSessionRejected()
                    else -> error = lane6Error(response.status)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = R.string.lane6_unavailable
            } finally {
                busy = false
            }
        }
    }

    FiveHrBottomSheet(stringResource(R.string.lane6_account_two_factor), onDismiss, canDismiss = { !busy }) {
        val mfa = state
        if (error != 0) FiveHrMessage(stringResource(error), MessageTone.Attention)
        if (mfa == null) {
            FiveHrSkeleton()
        } else if (mfa.enrolled) {
            Text(stringResource(R.string.lane6_account_two_factor_on), style = FiveHrTheme.textStyles.itemTitle)
            Lane6Caption(fiveHrQuantityString(R.plurals.lane6_account_recovery_left,
                mfa.recoveryCodesLeft, mfa.recoveryCodesLeft))
            FiveField(stringResource(R.string.lane6_account_code), code,
                { entered -> code = entered.filter { it.isDigit() }.take(6) }, enabled = !busy,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done))
            FiveHrDangerAction(stringResource(R.string.lane6_account_two_factor_remove), {
                write("/api/mobile/v1/account/mfa/remove", JSONObject().put("code", code)) { onChanged() }
            }, enabled = code.length == 6)
        } else {
            Text(stringResource(R.string.lane6_account_two_factor_off), style = FiveHrTheme.textStyles.itemTitle)
            Lane6Caption(stringResource(R.string.lane6_account_two_factor_how))
            mfa.secret?.let { secret ->
                FiveCard {
                    Text(lane6SecretGroups(secret), style = FiveHrTheme.textStyles.monoData)
                    Lane6Caption(stringResource(R.string.lane6_account_two_factor_manual))
                }
            }
            FiveField(stringResource(R.string.lane6_account_code), code,
                { entered -> code = entered.filter { it.isDigit() }.take(6) }, enabled = !busy,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done))
            if (mfa.secret == null) {
                FivePrimaryButton(stringResource(R.string.lane6_account_two_factor_start), {
                    write("/api/mobile/v1/account/mfa/enroll", JSONObject()) { reload++ }
                }, enabled = !busy,
                    status = if (busy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
            } else {
                FivePrimaryButton(stringResource(R.string.lane6_account_two_factor_verify), {
                    write("/api/mobile/v1/account/mfa/verify", JSONObject().put("code", code)) { onChanged() }
                }, enabled = code.length == 6 && !busy,
                    disabledReason = stringResource(R.string.lane6_account_code),
                    status = if (busy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
            }
        }
        FiveSecondaryButton(stringResource(R.string.lane6_close), onDismiss, enabled = !busy, tinted = true)
    }
}

@Composable
private fun lane6AccountRole(role: String): String = when (role) {
    "owner", "admin" -> stringResource(R.string.mobile_role_owner)
    "hr", "accountant" -> stringResource(R.string.mobile_role_hr)
    "manager" -> stringResource(R.string.mobile_role_manager)
    "finance" -> stringResource(R.string.mobile_role_finance)
    "recruiter" -> stringResource(R.string.mobile_role_recruiter)
    else -> stringResource(R.string.mobile_role_employee)
}
