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

/** One checkpoint: a name, a point and a radius in metres. */
internal fun checkpointBody(id: String?, name: String, lat: Double, lng: Double, radiusM: Int): String {
    require(name.isNotBlank() && name.length <= 80) { "checkpoint_name_invalid" }
    require(lat.isFinite() && lat in -90.0..90.0) { "checkpoint_lat_invalid" }
    require(lng.isFinite() && lng in -180.0..180.0) { "checkpoint_lng_invalid" }
    require(radiusM in 20..2000) { "checkpoint_radius_invalid" }
    return JSONObject().apply {
        if (id != null) put("id", id)
        put("name", name.trim()); put("lat", lat); put("lng", lng); put("radiusM", radiusM)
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

/** The working week, as the editor sends it: seven answers, each one of the three states. */
internal fun weekBody(week: Map<String, String>): String {
    require(week.keys == attendanceWeekdays) { "week_incomplete" }
    require(week.values.all { it in attendanceWeekStates }) { "week_state_invalid" }
    return JSONObject().apply {
        put("week", JSONObject().apply { attendanceWeekdays.forEach { put(it, week.getValue(it)) } })
    }.toString()
}

/** One day that is not what the week says. */
internal fun exceptionBody(date: String, working: Boolean, note: String): String {
    require(attendanceDayPattern.matches(date)) { "exception_date_invalid" }
    require(note.length <= 120) { "exception_note_invalid" }
    return JSONObject().apply {
        put("date", date); put("working", working)
        if (note.isNotBlank()) put("note", note.trim())
    }.toString()
}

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

internal data class ExceptionsSaved(val exceptions: List<AttendanceWorkingDayException>) {
    companion object {
        fun parse(body: String, workplace: String): ExceptionsSaved {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace) { "wrong_workspace" }
            val rows = json.optJSONArray("exceptions") ?: JSONArray()
            val exceptions = (0 until rows.length()).map { index ->
                val row = rows.getJSONObject(index)
                val date = row.getString("date")
                require(attendanceDayPattern.matches(date)) { "exception_date_invalid" }
                AttendanceWorkingDayException(date, row.getBoolean("working"),
                    row.optString("note").ifBlank { null })
            }
            return ExceptionsSaved(exceptions.sortedBy { it.date })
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
