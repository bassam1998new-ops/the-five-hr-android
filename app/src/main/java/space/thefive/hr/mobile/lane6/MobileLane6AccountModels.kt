package space.thefive.hr.mobile

import org.json.JSONObject

/** One device with this account's session on it. */
internal data class Lane6Session(val id: String, val device: String, val lastSeenAt: String?, val current: Boolean) {
    companion object {
        fun parse(row: JSONObject): Lane6Session {
            val id = row.getString("id")
            require(id.isNotBlank() && id.length <= 64 && id.none { it.isWhitespace() })
            return Lane6Session(id, row.optString("device", ""),
                if (row.isNull("lastSeenAt")) null else row.getString("lastSeenAt"),
                row.optBoolean("current", false))
        }
    }
}

/** What the account page shows: who you are, the company you are in, and the way back out. */
internal data class Lane6Account(
    val name: String,
    val email: String,
    val role: String,
    val company: String,
    val plan: String?,
    val seats: Int,
    val usedSeats: Int,
    val language: String,
    val mfaEnrolled: Boolean,
    val sessions: List<Lane6Session>,
    val canManageBilling: Boolean,
) {
    companion object {
        fun parse(body: String, workplace: String): Lane6Account {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace)
            val user = json.getJSONObject("user")
            val company = json.getJSONObject("company")
            val mfa = json.optJSONObject("mfa")
            val language = json.optString("language", "en")
            require(language == "en" || language == "ar")
            val rows = json.optJSONArray("sessions") ?: org.json.JSONArray()
            require(rows.length() <= 20)
            val sessions = (0 until rows.length()).map { Lane6Session.parse(rows.getJSONObject(it)) }
            require(sessions.map { it.id }.distinct().size == sessions.size)
            return Lane6Account(
                name = user.optString("name", ""),
                email = user.optString("email", ""),
                role = json.optString("role", "employee"),
                company = company.optString("name", ""),
                plan = if (company.isNull("plan")) null else company.getString("plan"),
                seats = company.optInt("seats", 0).coerceAtLeast(0),
                usedSeats = company.optInt("usedSeats", 0).coerceAtLeast(0),
                language = language,
                mfaEnrolled = mfa?.optBoolean("enrolled", false) ?: false,
                sessions = sessions,
                canManageBilling = json.optBoolean("canManageBilling", false),
            )
        }
    }
}

/** The authenticator an account is enrolled with, or the one being set up now. */
internal data class Lane6Mfa(val enrolled: Boolean, val secret: String?, val otpauth: String?,
    val recoveryCodesLeft: Int) {
    companion object {
        fun parse(body: String, workplace: String): Lane6Mfa {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace)
            return Lane6Mfa(json.optBoolean("enrolled", false),
                if (json.isNull("secret")) null else json.getString("secret").takeIf { it.isNotBlank() },
                if (json.isNull("otpauth")) null else json.getString("otpauth"),
                json.optInt("recoveryCodesLeft", 0).coerceAtLeast(0))
        }
    }
}

/** A password the server will accept. The phone checks the shape, the server decides the rest. */
internal fun lane6PasswordProblem(password: String, current: String): Int? = when {
    current.isEmpty() -> space.thefive.hr.R.string.lane6_account_password_current_missing
    password.length < 10 -> space.thefive.hr.R.string.lane6_account_password_short
    password == current -> space.thefive.hr.R.string.lane6_account_password_same
    else -> null
}

/** The secret in groups of four, the way an authenticator app asks for it. */
internal fun lane6SecretGroups(secret: String): String =
    secret.uppercase().chunked(4).joinToString(" ")
