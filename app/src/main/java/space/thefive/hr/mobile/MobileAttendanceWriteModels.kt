package space.thefive.hr.mobile

import org.json.JSONArray
import org.json.JSONObject

/** A place as the editor sends it: a name, and an id when it is an existing place. */
internal fun placeBody(id: String?, name: String): String {
    require(name.isNotBlank() && name.length <= 80) { "place_name_invalid" }
    return JSONObject().apply {
        if (id != null) put("id", id)
        put("name", name.trim())
    }.toString()
}

/** A place's one pin, as the web's own `setPlacePin` takes it: the point, how far from it counts,
 *  and how accurate the fix has to be. The bounds are the web's. */
internal fun pinBody(lat: Double, lng: Double, radiusM: Int, maxAccuracyM: Int): String {
    require(lat.isFinite() && lat in -90.0..90.0) { "pin_lat_invalid" }
    require(lng.isFinite() && lng in -180.0..180.0) { "pin_lng_invalid" }
    require(radiusM in 20..1000) { "pin_radius_invalid" }
    require(maxAccuracyM in 5..1000) { "pin_accuracy_invalid" }
    return JSONObject().apply {
        put("lat", lat); put("lng", lng); put("radiusM", radiusM); put("maxAccuracyM", maxAccuracyM)
    }.toString()
}

/** A spot photo, as the one JSON body the shared call hook can carry: base64 JPEG. */
internal fun spotPhotoBody(jpeg: ByteArray, capturedAt: String): String {
    require(jpeg.isNotEmpty() && jpeg.size <= 1_600_000) { "spot_photo_too_large" }
    return JSONObject().apply {
        put("photoBase64", java.util.Base64.getEncoder().encodeToString(jpeg))
        put("capturedAt", capturedAt)
        put("mime", "image/jpeg")
    }.toString()
}

internal data class SpotResult(val photos: Int, val ready: Boolean) {
    companion object {
        fun parse(body: String, workplace: String): SpotResult {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace) { "wrong_workspace" }
            return SpotResult(json.optInt("photos", 0), json.optBoolean("ready", false))
        }
    }
}

/** The printed code on a place's wall, and the sheet the phone hands to the printer. */
internal data class PrintedQr(val code: String, val active: Boolean, val imageUrl: String?) {
    val printable: Boolean get() = active && imageUrl != null

    companion object {
        fun parse(body: String, workplace: String): PrintedQr {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace) { "wrong_workspace" }
            val image = json.optString("imageUrl").ifBlank { null }
            require(image == null || image.startsWith("https://")) { "qr_image_insecure" }
            return PrintedQr(json.getString("code"), json.optBoolean("active", false), image)
        }
    }
}

/** Seven answers, each one of the three states, as the one JSON object every week body carries. */
private fun weekJson(week: Map<String, String>): JSONObject {
    require(week.keys == attendanceWeekdays) { "week_incomplete" }
    require(week.values.all { it in attendanceWeekStates }) { "week_state_invalid" }
    return JSONObject().apply { attendanceWeekdays.forEach { put(it, week.getValue(it)) } }
}

/** The working week, as the preview asks about it: the same seven answers, nothing else. The server
 *  builds the intent — the phone does not send a scope, a duration or a person. */
internal fun weekBody(week: Map<String, String>): String =
    JSONObject().apply { put("week", weekJson(week)) }.toString()

/** The week the apply answered: the seven days as the server now holds them. */
internal data class WeekSaved(val week: Map<String, String>) {
    companion object {
        fun parse(body: String, workplace: String): WeekSaved {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace) { "wrong_workspace" }
            val week = json.getJSONObject("week")
            val names = week.names() ?: JSONArray()
            val keys = (0 until names.length()).map { names.getString(it) }.toSet()
            require(keys == attendanceWeekdays) { "week_incomplete" }
            return WeekSaved(attendanceWeekdays.associateWith { day ->
                week.getString(day).also { require(it in attendanceWeekStates) { "week_state_invalid" } }
            })
        }
    }
}

/** The apply: the previewed week plus the three things that make this write its own — the token the
 *  preview answered, the hash of exactly what was previewed, and an operation id a retry reuses.
 *  [customCount] is sent only when the preview named people whose own week this replaces and HR has
 *  said so: it is the confirmation, not a number the phone works out. */
internal fun weekApplyBody(week: Map<String, String>, operationId: String, token: String,
    requestHash: String, customCount: Int? = null): String {
    val id = operationId.trim()
    require(id.isNotEmpty() && id.length <= 64 && id.none { it.isWhitespace() }) { "operation_id_invalid" }
    val previewToken = token.trim()
    require(previewToken.isNotEmpty() && previewToken.length <= 96 && previewToken.none { it.isWhitespace() }) {
        "preview_token_invalid"
    }
    require(weekHashPattern.matches(requestHash)) { "preview_hash_invalid" }
    require(customCount == null || customCount > 0) { "custom_count_invalid" }
    return JSONObject().apply {
        put("week", weekJson(week)); put("operationId", id); put("token", previewToken)
        put("requestHash", requestHash)
        if (customCount != null) put("customCount", customCount)
    }.toString()
}

/** The preview's hash: the SHA-256 the server answers, and nothing else is one. */
internal val weekHashPattern = Regex("[a-f0-9]{64}")

/** What a refused week write said it refused with. Both halves answer a `reason`, and the apply
 *  carries it beside `outcome` rather than `ok: false`. The words the RPCs use are invalid_input,
 *  invalid_weekdays, invalid_selection, invalid_date, no_changes, preview_stale,
 *  payroll_review_required, leave_review_required, session_ended, not_allowed, unavailable and
 *  operation_key_mismatch; anything else is a refusal the phone does not name, and it says so. */
internal fun refusalReason(body: String): String? = runCatching {
    JSONObject(body).optString("reason").takeIf { it.isNotBlank() }
}.getOrNull()

/** One date of the preview's day-by-day: how many people were working, off or unknown before, and
 *  how many are after. The server works these out; the phone only draws them. */
internal data class WeekDayChange(val date: String, val beforeWorking: Int, val beforeOff: Int,
    val beforeUnknown: Int, val afterWorking: Int, val afterOff: Int, val afterUnknown: Int)

/** One person the preview names, and whether this change moves them. */
internal data class WeekPerson(val employeeId: String, val name: String, val changed: Boolean)

/**
 * What applying the week would do, as the server answered it: how many people it covers and moves,
 * how many keep their own week, how many would lose a custom week, the day-by-day counts, whether it
 * may be applied at all and why not, the token and hash an apply must carry back, when the preview
 * expires, and the first few people it names. Nothing here is computed on the phone.
 */
internal data class WeekPreview(val week: Map<String, String>, val targetCount: Int,
    val affectedCount: Int, val customCount: Int, val protectedCount: Int, val defaultMissingHours: Boolean,
    val days: List<WeekDayChange>, val canApply: Boolean, val reason: String?, val token: String,
    val requestHash: String, val expiresAt: String, val people: List<WeekPerson>) {
    companion object {
        fun parse(body: String, workplace: String): WeekPreview {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace) { "wrong_workspace" }
            val week = json.getJSONObject("week")
            val names = week.names()
            val keys = if (names == null) emptySet() else (0 until names.length()).map { names.getString(it) }.toSet()
            require(keys == attendanceWeekdays) { "week_incomplete" }
            val days = attendanceWeekdays.associateWith { day ->
                week.getString(day).also { require(it in attendanceWeekStates) { "week_state_invalid" } }
            }
            val summary = json.getJSONObject("summary")
            fun count(key: String): Int = summary.optInt(key, 0).also {
                require(it >= 0) { "preview_count_invalid" }
            }
            val targetCount = count("targetCount")
            val affectedCount = count("affectedCount")
            require(affectedCount <= targetCount) { "preview_count_inconsistent" }
            val canApply = json.getBoolean("canApply")
            val reason = json.optString("reason").takeIf { it.isNotBlank() }
            /* The server's own invariant: it may be applied exactly when it has no reason not to be. */
            require(canApply == (reason == null)) { "preview_reason_invalid" }
            val token = json.getString("token")
            require(token.isNotBlank() && token.length <= 96 && token.none { it.isWhitespace() }) {
                "preview_token_invalid"
            }
            val hash = json.getString("requestHash")
            require(weekHashPattern.matches(hash)) { "preview_hash_invalid" }
            val expiresAt = json.getString("expiresAt")
            require(expiresAt.isNotBlank()) { "preview_expiry_missing" }
            val dayRows = json.optJSONArray("daily") ?: JSONArray()
            require(dayRows.length() <= 367) { "preview_days_too_long" }
            val dayChanges = (0 until dayRows.length()).map { index ->
                val row = dayRows.getJSONObject(index)
                val date = row.getString("date")
                require(attendanceDayPattern.matches(date)) { "preview_date_invalid" }
                fun dayCount(key: String): Int = row.optInt(key, 0).also {
                    require(it >= 0) { "preview_count_invalid" }
                }
                WeekDayChange(date, dayCount("beforeWorking"), dayCount("beforeOff"),
                    dayCount("beforeUnknown"), dayCount("afterWorking"), dayCount("afterOff"),
                    dayCount("afterUnknown"))
            }
            require(dayChanges.map { it.date }.distinct().size == dayChanges.size) { "preview_day_repeated" }
            val rows = json.optJSONArray("people") ?: JSONArray()
            require(rows.length() <= 25) { "preview_people_too_long" }
            val people = (0 until rows.length()).map { index ->
                val row = rows.getJSONObject(index)
                val name = row.getString("name")
                require(name.isNotBlank()) { "preview_name_blank" }
                WeekPerson(row.getString("employeeId"), name, row.optBoolean("changed", false))
            }
            return WeekPreview(days, targetCount, affectedCount, count("customCount"),
                count("protectedCount"), summary.optBoolean("defaultMissingHours", false), dayChanges,
                canApply, reason, token.trim(), hash, expiresAt, people)
        }
    }
}

/** Who holds a shift, and who could: the picker's one read. */
internal data class ShiftPerson(val employeeId: String, val name: String, val assigned: Boolean)

internal data class ShiftPeople(val shiftId: String, val people: List<ShiftPerson>) {
    companion object {
        fun parse(body: String, workplace: String, expected: String): ShiftPeople {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace) { "wrong_workspace" }
            require(json.getString("shiftId") == expected) { "wrong_shift" }
            val rows = json.optJSONArray("people") ?: JSONArray()
            require(rows.length() <= 500) { "shift_people_too_long" }
            val people = (0 until rows.length()).map { index ->
                val row = rows.getJSONObject(index)
                ShiftPerson(row.getString("employeeId"), row.getString("name"),
                    row.optBoolean("assigned", false))
            }
            return ShiftPeople(expected, people)
        }
    }
}

internal fun shiftAssignBody(employeeIds: List<String>): String {
    require(employeeIds.isNotEmpty()) { "assignment_empty" }
    require(employeeIds.all { it.isNotBlank() && it.length <= 64 }) { "assignment_id_invalid" }
    return JSONObject().apply {
        put("employeeIds", JSONArray().apply { employeeIds.distinct().forEach { put(it) } })
    }.toString()
}

internal data class ShiftAssigned(val assigned: Int) {
    companion object {
        fun parse(body: String, workplace: String): ShiftAssigned {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace) { "wrong_workspace" }
            return ShiftAssigned(json.optInt("assigned", 0))
        }
    }
}

/** A room as the office editor sends it: where it sits on the floor and what it is for. */
internal fun roomBody(id: String?, name: String, description: String, kind: String, privacy: String,
    capacity: Int, x: Int, y: Int, width: Int, height: Int): String {
    require(name.isNotBlank() && name.length <= 60) { "room_name_invalid" }
    require(kind in setOf("meeting", "focus", "lounge", "open")) { "room_kind_invalid" }
    require(privacy in setOf("open", "restricted")) { "room_privacy_invalid" }
    require(capacity in 1..200) { "room_capacity_invalid" }
    require(x in 0..4000 && y in 0..4000 && width in 40..4000 && height in 40..4000) { "room_geometry_invalid" }
    return JSONObject().apply {
        if (id != null) put("id", id)
        put("name", name.trim()); put("description", description.trim().take(160))
        put("kind", kind); put("privacy", privacy); put("capacity", capacity)
        put("worldX", x); put("worldY", y); put("worldWidth", width); put("worldHeight", height)
    }.toString()
}

/** One published floor: its size and every room on it, in one body. */
internal fun layoutBody(width: Int, height: Int, rooms: List<FloorRoom>): String {
    require(width in 200..8000 && height in 200..8000) { "layout_size_invalid" }
    require(rooms.isNotEmpty()) { "layout_empty" }
    return JSONObject().apply {
        put("width", width); put("height", height)
        put("rooms", JSONArray().apply {
            rooms.forEach { room ->
                put(JSONObject().apply {
                    put("id", room.id); put("name", room.name); put("description", room.description)
                    put("kind", room.kind); put("privacy", room.privacy); put("capacity", room.capacity)
                    put("worldX", room.x); put("worldY", room.y)
                    put("worldWidth", room.width); put("worldHeight", room.height)
                })
            }
        })
    }.toString()
}

internal data class RoomSaved(val roomId: String, val version: Int?) {
    companion object {
        fun parse(body: String, workplace: String): RoomSaved {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace) { "wrong_workspace" }
            return RoomSaved(json.getString("roomId"),
                if (json.isNull("version")) null else json.getInt("version"))
        }
    }
}
