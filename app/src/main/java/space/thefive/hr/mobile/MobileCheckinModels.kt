package space.thefive.hr.mobile

import org.json.JSONObject
import java.time.Instant
import java.time.format.DateTimeParseException

/** One GPS reading, exactly what the server preflight accepts. */
internal data class CheckinFix(val lat: Double, val lng: Double, val accuracyM: Double, val fixAt: Instant) {
    fun toJson(): String = JSONObject().apply {
        put("lat", lat); put("lng", lng); put("accuracyM", accuracyM); put("fixAt", fixAt.toString())
    }.toString()
    companion object {
        fun of(lat: Double, lng: Double, accuracyM: Double, fixAt: Instant): CheckinFix? {
            if(!lat.isFinite() || lat !in -90.0..90.0) return null
            if(!lng.isFinite() || lng !in -180.0..180.0) return null
            if(!accuracyM.isFinite() || accuracyM < 0 || accuracyM > 100000) return null
            return CheckinFix(lat, lng, accuracyM, fixAt)
        }
    }
}

internal data class OfficeCodeRequest(val code: String, val kind: PunchKind) {
    fun toJson(): String = JSONObject().apply { put("code", code); put("kind", kind.code) }.toString()
}

internal data class OfficeRedemption(val redemptionId: String, val placeId: String) {
    companion object {
        fun parse(body: String): OfficeRedemption {
            val json = JSONObject(body)
            require(json.get("attendanceCounted") == false)
            val redemption = json.getString("redemptionId")
            val place = json.getString("placeId")
            require(mobilePunchKey.matches(redemption) && mobilePunchKey.matches(place))
            return OfficeRedemption(redemption, place)
        }
    }
}

internal data class AttemptStart(val kind: PunchKind, val gps: CheckinFix?, val officeQrRedemptionId: String?,
    val clientRetryId: String, val clientReportedAt: Instant) {
    fun toJson(): String = JSONObject().apply {
        put("kind", kind.code)
        if(gps == null) put("gps", JSONObject.NULL) else put("gps", JSONObject(gps.toJson()))
        officeQrRedemptionId?.let { put("officeQrRedemptionId", it) }
        put("clientRetryId", clientRetryId)
        put("clientReportedAt", clientReportedAt.toString())
    }.toString()
}

/** The short-lived AWS session the capture component needs. Nothing long-lived is stored. */
internal data class LivenessSession(val sessionId: String, val region: String, val accessKeyId: String,
    val secretAccessKey: String, val sessionToken: String, val expiration: Instant) {
    companion object {
        fun parse(row: JSONObject): LivenessSession {
            val sessionId = row.getString("sessionId")
            val region = row.getString("region")
            require(sessionId.isNotBlank() && sessionId.length <= 128)
            require(region.matches(Regex("[a-z]{2}-[a-z]+-[0-9]")))
            val credentials = row.getJSONObject("credentials")
            val expiration = try { Instant.parse(credentials.getString("expiration")) }
                catch(_: DateTimeParseException) { error("invalid_liveness_credentials") }
            return LivenessSession(sessionId, region, credentials.getString("accessKeyId"),
                credentials.getString("secretAccessKey"), credentials.getString("sessionToken"), expiration)
        }
    }
}

internal data class AttemptStarted(val attemptId: String, val liveness: LivenessSession?) {
    companion object {
        fun parse(body: String): AttemptStarted {
            val json = JSONObject(body)
            val attemptId = json.getString("attemptId")
            require(mobilePunchKey.matches(attemptId))
            val liveness = if(json.has("liveness") && !json.isNull("liveness"))
                LivenessSession.parse(json.getJSONObject("liveness")) else null
            return AttemptStarted(attemptId, liveness)
        }
    }
}

/** The server's own verdict on the reading. Only "inside" may open a face capture. */
internal data class LocationAssessment(val status: String, val placeId: String?, val distanceM: Double?,
    val accuracyM: Double?, val requiredAccuracyM: Double?) {
    val inside: Boolean get() = status == "inside"
    companion object {
        fun parse(body: String): LocationAssessment {
            val row = JSONObject(body).getJSONObject("assessment")
            val status = row.getString("status")
            require(status in setOf("inside", "uncertain", "outside", "stale", "unavailable"))
            fun number(key: String): Double? = if(row.isNull(key)) null else row.getDouble(key).also {
                require(it.isFinite() && it >= 0)
            }
            return LocationAssessment(status,
                if(row.isNull("placeId")) null else row.getString("placeId"),
                number("distanceM"), number("accuracyM"), number("requiredAccuracyM"))
        }
    }
}

internal data class AttemptResult(val attemptId: String, val status: String, val reason: String?) {
    val counted: Boolean get() = status == "present"
    val pending: Boolean get() = status == "pending" || status == "processing"
}
