package space.thefive.hr.mobile

import org.json.JSONObject
import java.security.MessageDigest

/**
 * The signup route's shapes, parsed where they arrive. Every refusal carries the product's own
 * sentence in the reader's language, so nothing here writes a message of its own.
 */
internal data class Lane6SignupAttempt(
    val attemptId: String,
    val attemptToken: String,
    val codeExpiresAt: String?,
    val retryAfterSeconds: Int,
) {
    companion object {
        fun parse(body: String): Lane6SignupAttempt {
            val json = JSONObject(body)
            val id = json.getString("attemptId")
            val token = json.getString("attemptToken")
            require(id.isNotBlank() && id.length <= 128)
            require(token.isNotBlank() && token.length <= 512)
            return Lane6SignupAttempt(
                attemptId = id,
                attemptToken = token,
                codeExpiresAt = if (json.isNull("codeExpiresAt")) null else json.optString("codeExpiresAt"),
                retryAfterSeconds = json.optInt("retryAfterSeconds", 0).coerceIn(0, 3600),
            )
        }
    }
}

/** A refusal: the code the route used, and the sentence the person should read. */
internal data class Lane6SignupRefusal(
    val code: String,
    val message: String,
    val attemptsRemaining: Int?,
    /** The revision the server holds, when a draft save lost the race to one. */
    val revision: Int?,
) {
    companion object {
        fun parse(body: String): Lane6SignupRefusal? = try {
            val json = JSONObject(body)
            val message = json.optString("message").trim()
            val code = json.optString("code").trim()
            if (message.isEmpty() && code.isEmpty()) null
            else Lane6SignupRefusal(
                code = code,
                message = message,
                attemptsRemaining = if (json.isNull("attemptsRemaining")) null
                else json.optInt("attemptsRemaining", -1).takeIf { it >= 0 },
                revision = if (json.isNull("revision")) null
                else json.optInt("revision", -1).takeIf { it >= 0 },
            )
        } catch (_: Exception) {
            null
        }
    }
}

/** The session completion hands back, so the person is inside the app rather than asked to sign in. */
internal data class Lane6SignupSession(
    val accessToken: String,
    val refreshToken: String,
    val expiresAt: String?,
    val userId: String,
) {
    companion object {
        /**
         * The completion body, not the session object: the route returns
         * `{ ok, phase, userId, session: { accessToken, refreshToken, expiresAt } }`, so the
         * person's id sits beside the session rather than inside it.
         */
        fun parse(body: JSONObject?): Lane6SignupSession? {
            if (body == null) return null
            val session = if (body.isNull("session")) null else body.optJSONObject("session") ?: return null
            val access = session.optString("accessToken")
            val refresh = session.optString("refreshToken")
            val user = body.optString("userId")
            if (access.isBlank() || refresh.isBlank() || user.isBlank()) return null
            return Lane6SignupSession(
                accessToken = access,
                refreshToken = refresh,
                // Epoch seconds on the wire, and absent when the provider did not say.
                expiresAt = if (session.isNull("expiresAt")) null else session.optString("expiresAt"),
                userId = user,
            )
        }
    }
}

/** The proof-of-work the signup route asks for before it will spend a send. */
internal fun interface Lane6SignupChallengeSolver {
    /** The counter that satisfies the challenge, in whatever form the start body expects. */
    fun solve(nonce: String, difficulty: Int): String
}

/**
 * The default solver: find a counter whose hash carries the required number of leading zero bits.
 *
 * The route's own rule: the hash input is exactly nonce + ":" + solution as UTF-8, SHA-256, and
 * the solution is any string of 1 to 256 characters - decimal counting from "0" is the obvious
 * choice. A pass is 18 or more leading zero bits across the 32-byte digest, which is about one
 * counter in 262144.
 */
internal object Lane6Sha256ChallengeSolver : Lane6SignupChallengeSolver {
    override fun solve(nonce: String, difficulty: Int): String {
        require(difficulty in 1..32) { "signup_challenge_difficulty" }
        val digest = MessageDigest.getInstance("SHA-256")
        var counter = 0L
        while (counter < 50_000_000L) {
            val hash = digest.digest((nonce + ":" + counter.toString()).toByteArray(Charsets.UTF_8))
            if (lane6LeadingZeroBits(hash) >= difficulty) return counter.toString()
            counter++
        }
        throw IllegalStateException("signup_challenge_unsolved")
    }
}

/** How many high bits of a hash are zero. */
internal fun lane6LeadingZeroBits(hash: ByteArray): Int {
    var bits = 0
    for (byte in hash) {
        val value = byte.toInt() and 0xFF
        if (value == 0) {
            bits += 8
            continue
        }
        return bits + (Integer.numberOfLeadingZeros(value) - 24)
    }
    return bits
}

/** One challenge from GET /api/mobile/v1/signup/challenge. */
internal data class Lane6SignupChallenge(val nonce: String, val difficulty: Int, val expiresAt: String?) {
    companion object {
        fun parse(body: String): Lane6SignupChallenge {
            val json = JSONObject(body)
            val nonce = json.getString("nonce")
            require(nonce.isNotBlank() && nonce.length <= 256)
            return Lane6SignupChallenge(
                nonce = nonce,
                difficulty = json.optInt("difficulty", 0).coerceIn(1, 32),
                expiresAt = if (json.isNull("expiresAt")) null else json.optString("expiresAt"),
            )
        }
    }
}

/** The five things the profile screen asks, plus the three defaults lane 7 chose for the rest. */
internal data class Lane6SignupProfile(
    val accountType: String,
    val name: String,
    val workspaceName: String,
    val country: String,
    val teamSize: String,
) {
    /** The draft the route stores once. No revisions, no resume, no conversation. */
    fun draft(): JSONObject = JSONObject()
        .put("accountType", accountType)
        .put("displayName", name.trim())
        .put("workspaceName", workspaceName.trim())
        .put("country", country)
        .put("teamSize", teamSize)
        // The three lane 7 chose as defaults: the questions the web asks here are deferred to a
        // card in the workspace, not dropped.
        .put("invitationChoice", "invite_later")
        .put("firstHelp", "explore")
        .put("orgKind", "other")
}

/**
 * The route's own text rule, applied while the person types instead of after they submit.
 *
 * The web's draft validator trims, refuses anything longer than 80 characters for a name or a
 * workspace, and refuses ASCII control characters plus the bidi and zero-width set that pasted
 * text carries. A phone that only discovered that on submit would refuse a person for a character
 * they cannot see, so the same rule runs on every keystroke here: the invisible characters are
 * removed, and the field stops at the length the route accepts.
 */
internal fun lane6SignupText(value: String, max: Int): String {
    val cleaned = buildString {
        value.forEach { character ->
            val code = character.code
            val invisible = code in 0..0x1F || code == 0x7F || code == 0x61C ||
                code in 0x200B..0x200F || code in 0x202A..0x202E || code == 0x2060 ||
                code in 0x2066..0x2069 || code == 0xFEFF
            if (!invisible) append(character)
        }
    }
    return cleaned.take(max)
}

/**
 * What the route says about an attempt already in flight. The web's own signup page calls this on
 * load and puts the person back where they were, so the phone does the same rather than starting
 * someone over who closed the app between the code and the password.
 */
internal data class Lane6SignupProgress(
    /** code_sent, verified, claimed or completed. */
    val phase: String,
    val email: String?,
    val accountType: String?,
    val displayName: String?,
    val workspaceName: String?,
    val country: String?,
    val teamSize: String?,
) {
    companion object {
        fun parse(body: String): Lane6SignupProgress {
            val json = JSONObject(body)
            val draft = if (json.isNull("draft")) null else json.optJSONObject("draft")
            fun field(name: String): String? =
                if (draft == null || draft.isNull(name)) null else draft.optString(name).ifBlank { null }
            return Lane6SignupProgress(
                phase = json.optString("phase", "code_sent"),
                email = if (json.isNull("email")) null else json.optString("email").ifBlank { null },
                accountType = field("accountType"),
                displayName = field("displayName"),
                workspaceName = field("workspaceName"),
                country = field("country"),
                teamSize = field("teamSize"),
            )
        }
    }
}
