package space.thefive.hr.mobile

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * Signing up inside the app.
 *
 * The web's flow, cut to what an account and a workspace actually need: email, code, password,
 * the five profile facts, review, done. The questions the web asks after those - what you need
 * first, which tools you use, whether to invite anyone - set up a workspace rather than create
 * one, and they are deferred to a card in the workspace instead of standing between a person and
 * their account.
 *
 * Every refusal is the route's own sentence, in the reader's language. Nothing here writes a
 * second opinion about what went wrong.
 */
internal interface Lane6SignupGateway {
    suspend fun get(path: String): MobileHttpResult
    suspend fun post(path: String, body: String, attemptToken: String?): MobileHttpResult
}

private enum class Lane6SignupStep { Email, Code, Password, Profile, Review, Done }

/** The attempt's two values, kept in app-private storage so a step survives a reload. */
private class Lane6SignupStore(context: android.content.Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("lane6_signup", android.content.Context.MODE_PRIVATE)

    fun save(attemptId: String, attemptToken: String) {
        prefs.edit().putString("attemptId", attemptId).putString("attemptToken", attemptToken).apply()
    }

    fun attemptId(): String? = prefs.getString("attemptId", null)
    fun attemptToken(): String? = prefs.getString("attemptToken", null)
    fun clear() = prefs.edit().clear().apply()
}

private val LANE6_SIGNUP_COUNTRIES = listOf("EG", "SA", "AE", "QA", "KW", "JO", "MA", "OT")
private val LANE6_SIGNUP_TEAM_SIZES = listOf("1", "2-10", "11-50", "51-200", "200+")

@Composable
internal fun Lane6SignupScreen(
    gateway: Lane6SignupGateway,
    onClose: () -> Unit,
    onSignedIn: (Lane6SignupSession) -> Unit,
    solver: Lane6SignupChallengeSolver = Lane6Sha256ChallengeSolver,
) {
    val context = LocalContext.current
    val store = remember { Lane6SignupStore(context) }
    val scope = rememberCoroutineScope()

    var step by remember { mutableStateOf(Lane6SignupStep.Email) }
    var email by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var accountType by remember { mutableStateOf<Int?>(null) }
    var name by remember { mutableStateOf("") }
    var workspace by remember { mutableStateOf("") }
    var country by remember { mutableStateOf<Int?>(null) }
    var teamSize by remember { mutableStateOf<Int?>(null) }
    var terms by remember { mutableStateOf(false) }
    var marketing by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var attemptsRemaining by remember { mutableStateOf<Int?>(null) }
    var session by remember { mutableStateOf<Lane6SignupSession?>(null) }
    var attemptToken by remember { mutableStateOf(store.attemptToken()) }

    // Resolved here because a refusal is handled inside a coroutine, where a composable call is
    // not allowed; the route's own sentence still wins whenever it sends one.
    val failedText = stringResource(R.string.lane6_signup_failed)
    val fallbackFor = mapOf(
        R.string.lane6_denied to stringResource(R.string.lane6_denied),
        R.string.lane6_missing to stringResource(R.string.lane6_missing),
        R.string.lane6_rate_limited to stringResource(R.string.lane6_rate_limited),
        R.string.lane6_unavailable to stringResource(R.string.lane6_unavailable),
    )

    // One place for every refusal: the route's sentence if it sent one, ours if it did not.
    val powText = stringResource(R.string.lane6_signup_pow)
    fun refusal(status: Int, body: String) {
        val parsed = Lane6SignupRefusal.parse(body)
        val own = when (parsed?.code) {
            "pow_required", "pow_invalid" -> powText
            else -> fallbackFor[lane6Error(status)] ?: failedText
        }
        error = parsed?.message?.takeIf { it.isNotBlank() } ?: own
        attemptsRemaining = parsed?.attemptsRemaining
    }

    fun send(target: Lane6SignupStep) {
        if (busy) return
        busy = true
        error = ""
        scope.launch {
            try {
                when (target) {
                    Lane6SignupStep.Email -> {
                        checking = true
                        val challenge = withContext(Dispatchers.Default) {
                            val response = gateway.get("/api/mobile/v1/signup/challenge")
                            require(response.status == 200) { "signup_challenge" }
                            Lane6SignupChallenge.parse(response.body)
                        }
                        val counter = withContext(Dispatchers.Default) {
                            solver.solve(challenge.nonce, challenge.difficulty)
                        }
                        checking = false
                        // The nonce goes back exactly as it was issued, beside the solution.
                        val body = JSONObject()
                            .put("email", email.trim())
                            .put("challenge", JSONObject()
                                .put("nonce", challenge.nonce)
                                .put("solution", counter))
                            .toString()
                        val response = gateway.post("/api/mobile/v1/signup/start", body, null)
                        when (response.status) {
                            200, 201 -> {
                                val attempt = Lane6SignupAttempt.parse(response.body)
                                attemptToken = attempt.attemptToken
                                store.save(attempt.attemptId, attempt.attemptToken)
                                step = Lane6SignupStep.Code
                            }
                            else -> refusal(response.status, response.body)
                        }
                    }
                    Lane6SignupStep.Code -> {
                        val response = gateway.post("/api/mobile/v1/signup/verify",
                            JSONObject().put("code", code.trim()).toString(), attemptToken)
                        when (response.status) {
                            200 -> {
                                error = ""
                                attemptsRemaining = null
                                step = Lane6SignupStep.Password
                            }
                            else -> refusal(response.status, response.body)
                        }
                    }
                    Lane6SignupStep.Password -> {
                        val response = gateway.post("/api/mobile/v1/signup/password",
                            JSONObject().put("password", password).toString(), attemptToken)
                        when (response.status) {
                            200 -> {
                                error = ""
                                step = Lane6SignupStep.Profile
                            }
                            else -> refusal(response.status, response.body)
                        }
                    }
                    Lane6SignupStep.Profile -> {
                        val profile = Lane6SignupProfile(
                            accountType = if (accountType == 1) "freelancer" else "company",
                            name = name,
                            workspaceName = workspace,
                            country = LANE6_SIGNUP_COUNTRIES[country ?: 0],
                            teamSize = LANE6_SIGNUP_TEAM_SIZES[teamSize ?: 0],
                        )
                        val body = JSONObject()
                            .put("expectedRevision", 0)
                            .put("draft", profile.draft())
                            .toString()
                        val response = gateway.post("/api/mobile/v1/signup/draft", body, attemptToken)
                        when (response.status) {
                            200, 201 -> {
                                error = ""
                                step = Lane6SignupStep.Review
                            }
                            else -> refusal(response.status, response.body)
                        }
                    }
                    Lane6SignupStep.Review -> {
                        val body = JSONObject()
                            .put("accountType", if (accountType == 1) "freelancer" else "company")
                            .put("name", name.trim())
                            .put("email", email.trim())
                            .put("password", password)
                            .put("confirmPassword", confirm)
                            .put("acceptTerms", terms)
                            .put("marketingConsent", marketing)
                            .toString()
                        val response = gateway.post("/api/mobile/v1/signup/complete", body, attemptToken)
                        when (response.status) {
                            200, 201 -> {
                                val json = try {
                                    JSONObject(response.body)
                                } catch (_: Exception) {
                                    null
                                }
                                val returned = Lane6SignupSession.parse(
                                    if (json == null || json.isNull("session")) null
                                    else json.optJSONObject("session"))
                                if (returned == null) {
                                    // The route always returns a session; if it ever does not, the
                                    // password the person just chose is still the way in.
                                    error = stringResource(R.string.lane6_signup_no_session)
                                } else {
                                    session = returned
                                    store.clear()
                                    step = Lane6SignupStep.Done
                                }
                            }
                            else -> refusal(response.status, response.body)
                        }
                    }
                    Lane6SignupStep.Done -> Unit
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = failedText
            } finally {
                checking = false
                busy = false
            }
        }
    }

    fun resend() {
        if (busy) return
        busy = true
        error = ""
        scope.launch {
            try {
                val response = gateway.post("/api/mobile/v1/signup/resend", "{}", attemptToken)
                if (response.status != 200 && response.status != 201) refusal(response.status, response.body)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = failedText
            } finally {
                busy = false
            }
        }
    }

    when (step) {
        Lane6SignupStep.Email -> Lane6Page(stringResource(R.string.lane6_signup_title), onClose) {
            FiveHrMessage(stringResource(R.string.lane6_signup_email_help))
            FiveCard {
                FiveField(stringResource(R.string.lane6_signup_email), email, { email = it.trim().take(254) },
                    enabled = !busy)
            }
            if (error.isNotBlank()) FiveHrMessage(error, MessageTone.Attention)
            if (checking) FiveHrMessage(stringResource(R.string.lane6_signup_checking))
            FivePrimaryButton(stringResource(R.string.lane6_signup_continue), { send(Lane6SignupStep.Email) },
                enabled = !busy && email.contains("@") && email.contains("."),
                status = if (busy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
            FiveSecondaryButton(stringResource(R.string.lane6_signup_back), onClose)
        }

        Lane6SignupStep.Code -> Lane6Page(stringResource(R.string.lane6_signup_code_title), onClose) {
            FiveHrMessage(stringResource(R.string.lane6_signup_code_help).replace("%s", email))
            FiveCard {
                FiveField(stringResource(R.string.lane6_signup_code), code,
                    { code = it.filter { c -> c.isDigit() }.take(6) }, enabled = !busy)
            }
            if (attemptsRemaining != null) FiveHrMessage(
                stringResource(R.string.lane6_signup_attempts).replace("%d", attemptsRemaining.toString()),
                MessageTone.Attention)
            if (error.isNotBlank()) FiveHrMessage(error, MessageTone.Attention)
            FivePrimaryButton(stringResource(R.string.lane6_signup_verify), { send(Lane6SignupStep.Code) },
                enabled = !busy && code.length == 6,
                status = if (busy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
            FiveSecondaryButton(stringResource(R.string.lane6_signup_resend), { resend() }, enabled = !busy)
            FiveSecondaryButton(stringResource(R.string.lane6_signup_change_email), {
                if (!busy) {
                    step = Lane6SignupStep.Email
                    code = ""
                    error = ""
                }
            })
        }

        Lane6SignupStep.Password -> Lane6Page(stringResource(R.string.lane6_signup_password_title), onClose) {
            FiveHrMessage(stringResource(R.string.lane6_signup_password_help))
            FiveCard {
                FiveField(stringResource(R.string.lane6_signup_password), password, { password = it.take(200) },
                    enabled = !busy)
                FiveField(stringResource(R.string.lane6_signup_confirm), confirm, { confirm = it.take(200) },
                    enabled = !busy,
                    error = if (confirm.isNotEmpty() && confirm != password)
                        stringResource(R.string.lane6_signup_mismatch) else null)
            }
            if (error.isNotBlank()) FiveHrMessage(error, MessageTone.Attention)
            FivePrimaryButton(stringResource(R.string.lane6_signup_continue), { send(Lane6SignupStep.Password) },
                enabled = !busy && password.length >= 12 && password == confirm,
                disabledReason = stringResource(R.string.lane6_signup_password_rule),
                status = if (busy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
        }

        Lane6SignupStep.Profile -> Lane6Page(stringResource(R.string.lane6_signup_profile_title), onClose) {
            FiveHrMessage(stringResource(R.string.lane6_signup_profile_help))
            FiveCard {
                Lane6ChoiceRow(stringResource(R.string.lane6_signup_account_type),
                    listOf(stringResource(R.string.lane6_signup_company),
                        stringResource(R.string.lane6_signup_freelancer)), accountType) { accountType = it }
                FiveField(stringResource(R.string.lane6_signup_name), name, { name = it.take(120) },
                    enabled = !busy)
                FiveField(stringResource(R.string.lane6_signup_workspace), workspace,
                    { workspace = it.take(120) }, enabled = !busy)
                Lane6ChoiceRow(stringResource(R.string.lane6_signup_country),
                    LANE6_SIGNUP_COUNTRIES, country) { country = it }
                Lane6ChoiceRow(stringResource(R.string.lane6_signup_team_size),
                    LANE6_SIGNUP_TEAM_SIZES, teamSize) { teamSize = it }
            }
            if (error.isNotBlank()) FiveHrMessage(error, MessageTone.Attention)
            FivePrimaryButton(stringResource(R.string.lane6_signup_continue), { send(Lane6SignupStep.Profile) },
                enabled = !busy && accountType != null && name.trim().isNotEmpty() &&
                    workspace.trim().isNotEmpty() && country != null && teamSize != null,
                status = if (busy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
        }

        Lane6SignupStep.Review -> Lane6Page(stringResource(R.string.lane6_signup_review_title), onClose) {
            FiveCard {
                FiveHrGroupRow(stringResource(R.string.lane6_signup_email), email)
                FiveHrGroupRow(stringResource(R.string.lane6_signup_name), name)
                FiveHrGroupRow(stringResource(R.string.lane6_signup_workspace), workspace)
                FiveHrGroupRow(stringResource(R.string.lane6_signup_account_type),
                    stringResource(if (accountType == 1) R.string.lane6_signup_freelancer
                    else R.string.lane6_signup_company))
                FiveHrGroupRow(stringResource(R.string.lane6_signup_team_size),
                    LANE6_SIGNUP_TEAM_SIZES[teamSize ?: 0])
            }
            FiveHrGroupRow(stringResource(R.string.lane6_signup_terms), onClick = { terms = !terms },
                end = {
                    Text(if (terms) stringResource(R.string.lane6_signup_agreed)
                    else stringResource(R.string.lane6_signup_agree),
                        style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.brand)
                })
            FiveHrGroupRow(stringResource(R.string.lane6_signup_marketing), onClick = { marketing = !marketing },
                end = {
                    Text(if (marketing) stringResource(R.string.lane6_signup_agreed)
                    else stringResource(R.string.lane6_signup_agree),
                        style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                })
            if (error.isNotBlank()) FiveHrMessage(error, MessageTone.Attention)
            FivePrimaryButton(stringResource(R.string.lane6_signup_create), { send(Lane6SignupStep.Review) },
                enabled = !busy && terms,
                disabledReason = stringResource(R.string.lane6_signup_terms_required),
                status = if (busy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
        }

        Lane6SignupStep.Done -> Lane6Page(stringResource(R.string.lane6_signup_done_title), onClose) {
            FiveHrMessage(stringResource(R.string.lane6_signup_done_help))
            FivePrimaryButton(stringResource(R.string.lane6_signup_enter), {
                val signedIn = session
                if (signedIn != null) onSignedIn(signedIn) else onClose()
            })
        }
    }
}
