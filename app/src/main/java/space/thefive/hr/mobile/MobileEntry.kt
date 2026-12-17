package space.thefive.hr.mobile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import space.thefive.hr.foundation.BuildConfig
import space.thefive.hr.foundation.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

private data class VerifiedHome(val userId: String, val email: String, val workplace: String,
    val company: String, val role: String, val aal: String, val capabilities: Map<String, Boolean>) {
    companion object {
        fun parse(body: String): VerifiedHome {
            val json = JSONObject(body)
            val user = json.getJSONObject("user")
            val id = json.getString("orgId")
            val workspaces = json.getJSONArray("workspaces")
            require(workspaces.length() == 1 && workspaces.getJSONObject(0).getString("id") == id)
            val caps = json.getJSONObject("capabilities")
            val role = json.getString("role")
            val aal = json.getString("aal")
            require(aal == "aal1" || aal == "aal2")
            return VerifiedHome(user.getString("id"), user.optString("email", ""),
                id, workspaces.getJSONObject(0).getString("name"), role, aal,
                caps.keys().asSequence().associateWith { caps.getBoolean(it) })
        }
    }
}

@Composable
internal fun MobileEntry(arabic: Boolean, onLanguage: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val config = remember {
        runCatching { MobileConfig.parse(BuildConfig.FIVEHR_API_BASE_URL,
            BuildConfig.FIVEHR_SUPABASE_URL, BuildConfig.FIVEHR_SUPABASE_ANON_KEY) }.getOrNull()
    }
    val scope = rememberCoroutineScope()
    val session = remember(context, config) {
        config?.let { MobileSession(StagingAuth(it), KeystoreRefreshStore(context), StagingMeTransport(it)) }
    }
    var home by remember { mutableStateOf<VerifiedHome?>(null) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    var rememberMe by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(session != null) }
    var message by remember { mutableIntStateOf(0) }
    var confirmSignOut by remember { mutableStateOf(false) }

    suspend fun load(active: MobileSession) {
        val response = active.me()
        if (response.status == 200) {
            val verified = VerifiedHome.parse(response.body)
            active.selectWorkspace(verified.workplace)
            home = verified
            message = 0
        } else {
            // A valid Auth token is not enough to admit a user to the app.
            active.signOut()
            home = null
            message = when(response.status) {
                403 -> R.string.mobile_access_denied
                429 -> R.string.mobile_rate_limited
                401 -> R.string.mobile_signin_error
                else -> R.string.mobile_unavailable
            }
        }
    }

    LaunchedEffect(session) {
        if (session != null) {
            try {
                if (withContext(Dispatchers.IO) { session.restore() }) load(session)
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                withContext(Dispatchers.IO) { session.signOut() }
                message = R.string.mobile_unavailable
            } finally { busy = false }
        }
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.app_name), Modifier.weight(1f), style = FiveHrTheme.textStyles.itemTitle)
            TextButton(onClick = onLanguage, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (arabic) "EN" else stringResource(R.string.review_arabic))
            }
        }
        if (session == null) {
            FiveCard { Text(stringResource(R.string.mobile_config_error)); Text(stringResource(R.string.mobile_config_detail)) }
        } else if (busy) {
            CircularProgressIndicator()
            Text(stringResource(R.string.mobile_connecting))
        } else if (home == null) {
            Text(stringResource(R.string.review_sign_in), style = FiveHrTheme.textStyles.screenTitle)
            Text(stringResource(R.string.mobile_staging), style = FiveHrTheme.textStyles.small)
            if (message != 0) Text(stringResource(message), color = FiveHrTheme.colors.failed)
            FiveCard {
                FiveField(stringResource(R.string.preview_email), email, { email = it },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                FiveField(stringResource(R.string.review_password), password, { password = it },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingContent = { FiveHrIconButton(if (show) "eye-off" else "eye",
                        stringResource(if (show) R.string.review_hide_password else R.string.review_show_password)) { show = !show } })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(rememberMe, { rememberMe = it })
                    Text(stringResource(R.string.review_keep_signed_in))
                }
                FivePrimaryButton(stringResource(R.string.review_sign_in), {
                    val submittedEmail = email.trim()
                    val submittedPassword = password
                    password = ""; show = false; busy = true; message = 0
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { session.signIn(submittedEmail, submittedPassword, rememberMe) }
                            load(session)
                        } catch (e: CancellationException) { throw e }
                        catch (_: Exception) {
                            withContext(Dispatchers.IO) { session.signOut() }
                            message = R.string.mobile_signin_error
                        } finally { busy = false }
                    }
                }, enabled = email.trim().isNotEmpty() && password.isNotEmpty(),
                    disabledReason = stringResource(R.string.mobile_enter_credentials))
            }
        } else {
            val verified = home!!
            FiveHrTopBar(verified.company)
            Text(stringResource(R.string.review_greeting), style = FiveHrTheme.textStyles.screenTitle)
            FiveCard {
                Text(verified.email, style = FiveHrTheme.textStyles.itemTitle)
                Text(verified.company)
                Text(stringResource(R.string.profile_role) + ": " + verified.role)
                Text(stringResource(R.string.mobile_verified))
            }
            if (message != 0) Text(stringResource(message), color = FiveHrTheme.colors.failed)
            FiveHrGroupedList(stringResource(R.string.settings_preferences)) {
                listOf("people" to R.string.people_title, "fingerprint" to R.string.attendance_title,
                    "leaves" to R.string.review_leave, "payroll" to R.string.review_payroll,
                    "ai" to R.string.review_dina, "settings" to R.string.review_settings).forEach { (key, label) ->
                    if (verified.capabilities[key] == true)
                        FiveHrGroupRow(stringResource(label), stringResource(R.string.mobile_later_slice))
                }
            }
            FiveSecondaryButton(stringResource(R.string.settings_signout), { confirmSignOut = true })
        }
    }
    if (confirmSignOut && session != null) FiveHrAlertDialog(onDismissRequest = { confirmSignOut = false },
        title = { Text(stringResource(R.string.settings_signout)) },
        text = { Text(stringResource(R.string.mobile_signout_question)) },
        confirmButton = { TextButton(onClick = {
            confirmSignOut = false; busy = true; home = null; email = ""; password = ""
            scope.launch {
                try {
                    val revoked = withContext(Dispatchers.IO) { session.signOut() }
                    message = if (revoked) 0 else R.string.mobile_revocation_unknown
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { message = R.string.mobile_revocation_unknown }
                finally { busy = false }
            }
        }) { Text(stringResource(R.string.settings_signout)) } },
        dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text(stringResource(R.string.att_cancel)) } })
}
