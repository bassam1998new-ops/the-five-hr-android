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
 *
 * The network work lives in plain suspend functions below and the composable only renders what
 * came back: Compose forbids a try/catch around composable calls, and a composable cannot be
 * invoked from a coroutine.
 */
internal interface Lane6SignupGateway {
    suspend fun get(path: String): MobileHttpResult
    suspend fun post(path: String, body: String, attemptToken: String?): MobileHttpResult
}

/**
 * Wires the flow to MobileSession.publicCall, the one public route path.
 *
 * Accept-Language travels because every refusal's sentence is written server-side in the reader's
 * language; without it an Arabic app would show English refusals.
 */
internal class Lane6SessionSignupGateway(
    private val session: MobileSession,
    private val language: String = java.util.Locale.getDefault().language,
) : Lane6SignupGateway {
    private val acceptLanguage: Map<String, String> =
        if (language == "ar") mapOf("Accept-Language" to "ar") else mapOf("Accept-Language" to "en")

    override suspend fun get(path: String): MobileHttpResult =
        session.publicCall(path, "GET", null, acceptLanguage)

    override suspend fun post(path: String, body: String, attemptToken: String?): MobileHttpResult =
        session.publicCall(path, "POST", body,
            acceptLanguage + if (attemptToken == null) emptyMap() else mapOf("X-Signup-Attempt" to attemptToken))
}

internal enum class Lane6SignupStep { Email, Code, Password, Profile, Review, Done }

/** What one step came back with, so the composable never catches anything itself. */
internal sealed interface Lane6SignupOutcome {
    data class Done(val next: Lane6SignupStep, val session: Lane6SignupSession?) : Lane6SignupOutcome
    /** Start answered: the attempt and its token, which the caller keeps and sends back. */
    data class Attempt(val attempt: Lane6SignupAttempt) : Lane6SignupOutcome
    data class Refused(
        val message: String?,
        val code: String,
        val attemptsRemaining: Int?,
        val status: Int,
    ) : Lane6SignupOutcome
    object Failed : Lane6SignupOutcome
    /** The route itself did not answer: down, a 5xx, a redirect to a page, a timeout. */
    object Unreachable : Lane6SignupOutcome
}

/** The attempt's two values, kept in app-private storage so a step survives a reload. */
private class Lane6SignupStore(context: android.content.Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("lane6_signup", android.content.Context.MODE_PRIVATE)

    fun save(attemptId: String, attemptToken: String) {
        prefs.edit().putString("attemptId", attemptId).putString("attemptToken", attemptToken).apply()
    }

    fun attemptToken(): String? = prefs.getString("attemptToken", null)
    fun clear() = prefs.edit().clear().apply()
}

private val LANE6_SIGNUP_COUNTRIES = listOf("EG", "SA", "AE", "QA", "KW", "JO", "MA", "OT")
private val LANE6_SIGNUP_TEAM_SIZES = listOf("1", "2-10", "11-50", "51-200", "200+")

/** Everything one step needs, so the call itself is a plain function. */
private data class Lane6SignupInput(
    val email: String = "",
    val code: String = "",
    val password: String = "",
    val confirm: String = "",
    val profile: Lane6SignupProfile? = null,
    val terms: Boolean = false,
    val marketing: Boolean = false,
)

/**
 * One step against the route. Catches here, not in the composable, and returns what to render.
 */
private suspend fun lane6SignupStep(
    gateway: Lane6SignupGateway,
    solver: Lane6SignupChallengeSolver,
    step: Lane6SignupStep,
    input: Lane6SignupInput,
    attemptToken: String?,
): Lane6SignupOutcome {
    try {
        when (step) {
            Lane6SignupStep.Email -> {
                val challengeResponse = gateway.get("/api/mobile/v1/signup/challenge")
                // The first call of the flow: if the service is down, say so plainly rather than
                // reading a redirect or an HTML error page as a refusal about the address.
                if (challengeResponse.status != 200) return Lane6SignupOutcome.Unreachable
                val challenge = try {
                    withContext(Dispatchers.Default) {
                        Lane6SignupChallenge.parse(challengeResponse.body)
                    }
                } catch (_: Exception) {
                    return Lane6SignupOutcome.Unreachable
                }
                val solution = withContext(Dispatchers.Default) {
                    solver.solve(challenge.nonce, challenge.difficulty)
                }
                val body = JSONObject()
                    .put("email", input.email.trim())
                    .put("challenge", JSONObject()
                        .put("nonce", challenge.nonce)
                        .put("solution", solution))
                    .toString()
                val response = gateway.post("/api/mobile/v1/signup/start", body, null)
                if (response.status != 200 && response.status != 201) return lane6Refused(response)
                return Lane6SignupOutcome.Attempt(Lane6SignupAttempt.parse(response.body))
            }

            Lane6SignupStep.Code -> {
                val response = gateway.post("/api/mobile/v1/signup/verify",
                    JSONObject().put("code", input.code.trim()).toString(), attemptToken)
                if (response.status != 200) return lane6Refused(response)
                return Lane6SignupOutcome.Done(Lane6SignupStep.Password, null)
            }

            Lane6SignupStep.Password -> {
                val response = gateway.post("/api/mobile/v1/signup/password",
                    JSONObject().put("password", input.password).toString(), attemptToken)
                if (response.status != 200) return lane6Refused(response)
                return Lane6SignupOutcome.Done(Lane6SignupStep.Profile, null)
            }

            Lane6SignupStep.Profile -> {
                val profile = input.profile ?: return Lane6SignupOutcome.Failed
                fun body(revision: Int) = JSONObject()
                    .put("expectedRevision", revision)
                    .put("draft", profile.draft())
                    .toString()
                var response = gateway.post("/api/mobile/v1/signup/draft", body(0), attemptToken)
                if (response.status != 200 && response.status != 201) {
                    /* The draft is written once per attempt, but a resumed flow can find the
                     * server already holding one. The refusal names the revision it holds, so
                     * the save is retried at that revision instead of failing the person for a
                     * race they cannot see. */
                    val refusal = Lane6SignupRefusal.parse(response.body)
                    val held = refusal?.revision
                    if (refusal?.code == "revision_conflict" && held != null) {
                        response = gateway.post("/api/mobile/v1/signup/draft", body(held), attemptToken)
                    }
                }
                if (response.status != 200 && response.status != 201) return lane6Refused(response)
                return Lane6SignupOutcome.Done(Lane6SignupStep.Review, null)
            }

            Lane6SignupStep.Review -> {
                val body = JSONObject()
                    .put("accountType", input.profile?.accountType ?: "company")
                    .put("name", input.profile?.name?.trim() ?: "")
                    .put("email", input.email.trim())
                    .put("password", input.password)
                    .put("confirmPassword", input.confirm)
                    .put("acceptTerms", input.terms)
                    .put("marketingConsent", input.marketing)
                    .toString()
                val response = gateway.post("/api/mobile/v1/signup/complete", body, attemptToken)
                if (response.status != 200 && response.status != 201) return lane6Refused(response)
                val json = try {
                    JSONObject(response.body)
                } catch (_: Exception) {
                    null
                }
                val session = Lane6SignupSession.parse(json)
                return Lane6SignupOutcome.Done(Lane6SignupStep.Done, session)
            }

            Lane6SignupStep.Done -> return Lane6SignupOutcome.Done(Lane6SignupStep.Done, null)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        return Lane6SignupOutcome.Unreachable
    }
}

private suspend fun lane6SignupResend(gateway: Lane6SignupGateway, attemptToken: String?): Lane6SignupOutcome =
    try {
        val response = gateway.post("/api/mobile/v1/signup/resend", "{}", attemptToken)
        if (response.status == 200 || response.status == 201) Lane6SignupOutcome.Done(Lane6SignupStep.Code, null)
        else lane6Refused(response)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        Lane6SignupOutcome.Failed
    }

/** Which step an attempt already in flight belongs at, or null when there is nothing to resume. */
private suspend fun lane6SignupResume(
    gateway: Lane6SignupGateway,
    attemptToken: String,
): Lane6SignupProgress? = try {
    val response = gateway.post("/api/mobile/v1/signup/progress", "{}", attemptToken)
    if (response.status == 200) Lane6SignupProgress.parse(response.body) else null
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    null
}

private fun lane6Refused(response: MobileHttpResult): Lane6SignupOutcome {
    val parsed = Lane6SignupRefusal.parse(response.body)
    return Lane6SignupOutcome.Refused(
        message = parsed?.message?.takeIf { it.isNotBlank() },
        code = parsed?.code ?: "status_" + response.status,
        attemptsRemaining = parsed?.attemptsRemaining,
        status = response.status,
    )
}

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
    var error by remember { mutableStateOf("") }
    var attemptsRemaining by remember { mutableStateOf<Int?>(null) }
    var session by remember { mutableStateOf<Lane6SignupSession?>(null) }
    var attemptToken by remember { mutableStateOf(store.attemptToken()) }
    var restoring by remember { mutableStateOf(store.attemptToken() != null) }

    // Resolved once, because the coroutine below cannot call a composable.
    val failedText = stringResource(R.string.lane6_signup_failed)
    val powText = stringResource(R.string.lane6_signup_pow)
    val noSessionText = stringResource(R.string.lane6_signup_no_session)
    val unreachableText = stringResource(R.string.lane6_signup_unreachable)
    val expiredText = stringResource(R.string.lane6_signup_expired)
    val fallbackFor = mapOf(
        R.string.lane6_denied to stringResource(R.string.lane6_denied),
        R.string.lane6_missing to stringResource(R.string.lane6_missing),
        R.string.lane6_rate_limited to stringResource(R.string.lane6_rate_limited),
        R.string.lane6_unavailable to stringResource(R.string.lane6_unavailable),
    )

    fun render(outcome: Lane6SignupOutcome) {
        when (outcome) {
            is Lane6SignupOutcome.Done -> {
                attemptsRemaining = null
                if (outcome.next == Lane6SignupStep.Done && outcome.session == null) {
                    // The account exists but the route did not sign the person in: say so plainly
                    // and send them to the sign-in screen, where the password they chose works.
                    error = noSessionText
                } else {
                    error = ""
                }
                session = outcome.session ?: session
                if (outcome.session != null) store.clear()
                step = outcome.next
            }
            is Lane6SignupOutcome.Attempt -> {
                error = ""
                attemptsRemaining = null
                attemptToken = outcome.attempt.attemptToken
                store.save(outcome.attempt.attemptId, outcome.attempt.attemptToken)
                step = Lane6SignupStep.Code
            }
            is Lane6SignupOutcome.Refused -> {
                // The route's token refusals carry a code and no sentence, so an expired attempt
                // has to be said here rather than left as "unavailable".
                if (outcome.code == "invalid_attempt") {
                    store.clear()
                    attemptToken = null
                    step = Lane6SignupStep.Email
                }
                error = outcome.message
                    ?: when (outcome.code) {
                        "pow_required", "pow_invalid" -> powText
                        "invalid_attempt" -> expiredText
                        else -> fallbackFor[lane6Error(outcome.status)] ?: failedText
                    }
                attemptsRemaining = outcome.attemptsRemaining
            }
            Lane6SignupOutcome.Unreachable -> error = unreachableText
            Lane6SignupOutcome.Failed -> error = failedText
        }
    }

    fun run(target: Lane6SignupStep) {
        if (busy) return
        busy = true
        error = ""
        val input = Lane6SignupInput(
            email = email,
            code = code,
            password = password,
            confirm = confirm,
            profile = if (target == Lane6SignupStep.Review || target == Lane6SignupStep.Profile) {
                Lane6SignupProfile(
                    accountType = if (accountType == 1) "freelancer" else "company",
                    name = name,
                    workspaceName = workspace,
                    country = LANE6_SIGNUP_COUNTRIES[country ?: 0],
                    teamSize = LANE6_SIGNUP_TEAM_SIZES[teamSize ?: 0],
                )
            } else null,
            terms = terms,
            marketing = marketing,
        )
        scope.launch {
            val outcome = lane6SignupStep(gateway, solver, target, input, attemptToken)
            render(outcome)
            busy = false
        }
    }

    fun resend() {
        if (busy) return
        busy = true
        error = ""
        scope.launch {
            render(lane6SignupResend(gateway, attemptToken))
            busy = false
        }
    }

    // The web resumes at the phase the attempt reached; the phone does the same, because a person
    // who closed the app between the code and the password should not start again.
    LaunchedEffect(Unit) {
        val token = attemptToken ?: return@LaunchedEffect
        val progress = lane6SignupResume(gateway, token)
        if (progress == null) {
            store.clear()
            attemptToken = null
        } else {
            progress.email?.let { email = it }
            progress.accountType?.let { accountType = if (it == "freelancer") 1 else 0 }
            progress.displayName?.let { name = it }
            progress.workspaceName?.let { workspace = it }
            progress.country?.let { value -> LANE6_SIGNUP_COUNTRIES.indexOf(value).takeIf { it >= 0 }?.let { country = it } }
            progress.teamSize?.let { value -> LANE6_SIGNUP_TEAM_SIZES.indexOf(value).takeIf { it >= 0 }?.let { teamSize = it } }
            step = when (progress.phase) {
                "verified", "claimed" -> Lane6SignupStep.Password
                "completed" -> Lane6SignupStep.Done
                else -> Lane6SignupStep.Code
            }
        }
        restoring = false
    }

    if (restoring) {
        Lane6Page(stringResource(R.string.lane6_signup_title), onClose) {
            FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.lane6_signup_restoring))
        }
        return
    }

    when (step) {
        Lane6SignupStep.Email -> Lane6Page(stringResource(R.string.lane6_signup_title), onClose) {
            FiveCard {
                FiveField(stringResource(R.string.lane6_signup_email), email,
                    { email = it.trim().take(254) }, enabled = !busy)
            }
            if (error.isNotBlank()) FiveHrMessage(error, MessageTone.Attention)
            FivePrimaryButton(stringResource(R.string.lane6_signup_continue), { run(Lane6SignupStep.Email) },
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
            FivePrimaryButton(stringResource(R.string.lane6_signup_verify), { run(Lane6SignupStep.Code) },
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
            FivePrimaryButton(stringResource(R.string.lane6_signup_continue), { run(Lane6SignupStep.Password) },
                enabled = !busy && password.length >= 12 && password == confirm,
                status = if (busy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
        }

        Lane6SignupStep.Profile -> Lane6Page(stringResource(R.string.lane6_signup_profile_title), onClose) {
            FiveCard {
                Lane6ChoiceRow(stringResource(R.string.lane6_signup_account_type),
                    listOf(stringResource(R.string.lane6_signup_company),
                        stringResource(R.string.lane6_signup_freelancer)), accountType) { accountType = it }
                FiveField(stringResource(R.string.lane6_signup_name), name,
                    { name = lane6SignupText(it, 80) }, enabled = !busy)
                FiveField(stringResource(R.string.lane6_signup_workspace), workspace,
                    { workspace = lane6SignupText(it, 80) }, enabled = !busy)
                Lane6ChoiceRow(stringResource(R.string.lane6_signup_country),
                    LANE6_SIGNUP_COUNTRIES, country) { country = it }
                Lane6ChoiceRow(stringResource(R.string.lane6_signup_team_size),
                    LANE6_SIGNUP_TEAM_SIZES, teamSize) { teamSize = it }
            }
            if (error.isNotBlank()) FiveHrMessage(error, MessageTone.Attention)
            FivePrimaryButton(stringResource(R.string.lane6_signup_continue), { run(Lane6SignupStep.Profile) },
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
            FivePrimaryButton(stringResource(R.string.lane6_signup_create), { run(Lane6SignupStep.Review) },
                enabled = !busy && terms,
                status = if (busy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
        }

        Lane6SignupStep.Done -> Lane6Page(stringResource(R.string.lane6_signup_done_title), onClose) {
            FivePrimaryButton(stringResource(R.string.lane6_signup_enter), {
                val signedIn = session
                if (signedIn != null) onSignedIn(signedIn) else onClose()
            })
        }
    }
}
