package space.thefive.hr.mobile

import org.json.JSONArray
import org.json.JSONObject

/** A Cairo calendar day, the only date the attendance domain uses. */
internal val attendanceDayPattern = Regex("[0-9]{4}-(0[1-9]|1[0-2])-([0-2][0-9]|3[01])")

/** The day words the server may answer. An unknown word is a refusal, never a colour the app made up. */
internal val attendanceDayStates = setOf("present", "late", "absent", "leave", "weekend", "pending",
    "identity_review", "missing_out", "not_scheduled", "future", "not_started", "unknown",
    // The rest of the web's eligibility words. A working day before the first punch and one after
    // the last are ordinary days, not edge cases.
    "expected", "left", "on_leave", "not_applicable", "configuration_needed")

internal val correctionKinds = setOf("in", "out")
internal val correctionStatuses = setOf("pending", "more_info", "rejected", "approved")

private fun JSONObject.textOrNull(key: String): String? =
    if (isNull(key)) null else getString(key).takeIf { it.isNotBlank() }

private fun JSONObject.clockOrNull(key: String): String? = textOrNull(key)?.also {
    require(mobileClockPattern.matches(it)) { "clock_invalid" }
}

private fun JSONObject.minutesOrNull(key: String): Int? =
    if (isNull(key)) null else getInt(key).also { require(it in 0..1440) { "minutes_out_of_range" } }

private fun JSONObject.array(key: String): JSONArray = optJSONArray(key) ?: JSONArray()

/** What sits behind one punch: the photo the server minted a short-lived URL for, and the fix. */
internal data class AttendanceEvidence(val photoUrl: String?, val lat: Double?, val lng: Double?,
    val accuracyM: Double?, val capturedAt: String?) {
    val hasPhoto: Boolean get() = photoUrl != null
    val hasPoint: Boolean get() = lat != null && lng != null

    /** A maps link for the fix, built from the two numbers the server sent. */
    val mapUri: String? get() = if (lat != null && lng != null) "geo:$lat,$lng?q=$lat,$lng" else null

    companion object {
        fun parse(row: JSONObject): AttendanceEvidence {
            val photo = row.textOrNull("photoUrl")
            require(photo == null || photo.startsWith("https://")) { "photo_url_insecure" }
            fun coord(key: String, range: ClosedFloatingPointRange<Double>): Double? =
                if (row.isNull(key)) null else row.getDouble(key).also {
                    require(it.isFinite() && it in range) { "coordinate_out_of_range" }
                }
            val accuracy = if (row.isNull("accuracyM")) null else row.getDouble("accuracyM").also {
                require(it.isFinite() && it >= 0) { "accuracy_out_of_range" }
            }
            return AttendanceEvidence(photo, coord("lat", -90.0..90.0), coord("lng", -180.0..180.0),
                accuracy, row.textOrNull("capturedAt"))
        }
    }
}

/** One punch, as the day detail lists it: when, where, how, and what proves it. */
/** One line of "who changed what": the day's own history, oldest first as the server sends it. */
/** A correction on one day, whether the viewer raised it or HR did. */
internal data class AttendanceCorrection(val id: String, val kind: String, val time: String,
    val date: String?, val status: String, val note: String?, val question: String?, val decisionNote: String?,
    val decidedAt: String?, val employeeId: String?, val employeeName: String?,
    /** True when the employee asked HR to witness their attendance in person. Only such a request
     *  carries a witness code; a plain time correction has no code to give. */
    val witnessRequest: Boolean) {
    companion object {
        fun parse(row: JSONObject): AttendanceCorrection {
            val id = row.getString("correctionId")
            require(id.length in 1..64 && id.none { it.isWhitespace() }) { "correction_id_invalid" }
            val kind = row.getString("kind")
            require(kind in correctionKinds) { "correction_kind_invalid" }
            val status = row.getString("status")
            require(status in correctionStatuses) { "correction_status_invalid" }
            val date = row.textOrNull("date")
            require(date == null || attendanceDayPattern.matches(date)) { "correction_date_invalid" }
            return AttendanceCorrection(id, kind, row.clockOrNull("time") ?: throw IllegalArgumentException("correction_time_missing"),
                date, status, row.textOrNull("reason") ?: row.textOrNull("note"), row.textOrNull("question"),
                row.textOrNull("decisionNote"), row.textOrNull("decidedAt"),
                row.textOrNull("employeeId"), row.textOrNull("employeeName"),
                row.optBoolean("witnessRequest", false))
        }
    }
}

/** One person's day, as the detail screen reads it. */
/**
 * One person's day, as the web shows it: first in, last out, and the corrections on the day with
 * their evidence. The web has no reader that lists a person's individual punches or a day's change
 * history, so the phone does not carry either.
 */
internal data class AttendancePersonDay(val employeeId: String, val name: String, val state: String,
    val firstIn: String?, val lastOut: String?, val minutes: Int?, val lateMin: Int?,
    val missingCheckout: Boolean, val autoCloseNeedsReview: Boolean, val manualCorrected: Boolean,
    val corrections: List<AttendanceCorrection>) {
    companion object {
        fun parse(row: JSONObject): AttendancePersonDay {
            val state = row.optString("state", "unknown")
            require(state in attendanceDayStates) { "day_state_invalid" }
            val corrections = row.array("corrections").let { rows ->
                (0 until rows.length()).map { AttendanceCorrection.parse(rows.getJSONObject(it)) }
            }
            return AttendancePersonDay(row.getString("employeeId"), row.getString("name"), state,
                row.clockOrNull("firstIn"), row.clockOrNull("lastOut"), row.minutesOrNull("minutes"),
                row.minutesOrNull("lateMin"), row.optBoolean("missingCheckout", false),
                row.optBoolean("autoCloseNeedsReview", false), row.optBoolean("manualCorrected", false),
                corrections)
        }
    }
}

/** One row of the day's people list. */
internal data class AttendancePersonRow(val employeeId: String, val name: String, val state: String,
    val firstIn: String?, val lastOut: String?, val minutes: Int?, val lateMin: Int?) {
    companion object {
        fun parse(row: JSONObject): AttendancePersonRow {
            val state = row.optString("state", "unknown")
            require(state in attendanceDayStates) { "day_state_invalid" }
            return AttendancePersonRow(row.getString("employeeId"), row.getString("name"), state,
                row.clockOrNull("firstIn"), row.clockOrNull("lastOut"), row.minutesOrNull("minutes"),
                row.minutesOrNull("lateMin"))
        }
    }
}

internal data class AttendanceDayNumbers(val present: Int, val late: Int, val missing: Int,
    val pending: Int, val onLeave: Int) {
    companion object {
        fun parse(row: JSONObject): AttendanceDayNumbers {
            fun count(key: String): Int = row.getInt(key).also { require(it in 0..10000) { "count_out_of_range" } }
            return AttendanceDayNumbers(count("present"), count("late"), count("missing"),
                count("pending"), count("onLeave"))
        }
    }
}

/** One day, for the person whose day it is and for the workspace that has to review it. */
internal data class AttendanceDayBundle(val date: String, val today: String?, val canManage: Boolean,
    val person: AttendancePersonDay?,
    val numbers: AttendanceDayNumbers, val people: List<AttendancePersonRow>,
    val needsYou: List<AttendanceCorrection>) {
    companion object {
        fun parse(body: String, workplace: String, expectedDate: String): AttendanceDayBundle {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace) { "wrong_workspace" }
            val date = json.getString("date")
            require(date == expectedDate && attendanceDayPattern.matches(date)) { "wrong_day" }
            val person = json.optJSONObject("person")?.let { AttendancePersonDay.parse(it) }
            val numbers = json.optJSONObject("numbers")?.let { AttendanceDayNumbers.parse(it) }
                ?: AttendanceDayNumbers(0, 0, 0, 0, 0)
            val people = json.array("people").let { rows ->
                (0 until rows.length()).map { AttendancePersonRow.parse(rows.getJSONObject(it)) }
            }
            require(people.map { it.employeeId }.distinct().size == people.size) { "duplicate_person" }
            val needsYou = json.array("needsYou").let { rows ->
                (0 until rows.length()).map { AttendanceCorrection.parse(rows.getJSONObject(it)) }
            }
            // The server's own Cairo day decides what "today" is; the phone's clock does not.
            val today = json.textOrNull("evaluatedForCairoDate")
            require(today == null || attendanceDayPattern.matches(today)) { "today_invalid" }
            // The server says whether this viewer may decide; a role name would be a guess.
            return AttendanceDayBundle(date, today, json.optBoolean("canManage", false), person, numbers,
                people, needsYou)
        }
    }
}

/** The viewer's own requests, as the requests screen lists them. */
internal data class MyAttendanceRequests(val requests: List<AttendanceCorrection>) {
    val open: List<AttendanceCorrection> get() = requests.filter { it.status == "pending" || it.status == "more_info" }
    val decided: List<AttendanceCorrection> get() = requests.filter { it.status == "rejected" || it.status == "approved" }

    companion object {
        fun parse(body: String, workplace: String): MyAttendanceRequests {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace) { "wrong_workspace" }
            val rows = json.array("requests")
            val requests = (0 until rows.length()).map { AttendanceCorrection.parse(rows.getJSONObject(it)) }
            require(requests.map { it.id }.distinct().size == requests.size) { "duplicate_request" }
            return MyAttendanceRequests(requests)
        }
    }
}

/** HR's queue: the corrections still waiting on the workspace. */
internal data class AttendanceVerifyQueue(val requests: List<AttendanceCorrection>) {
    val waitingOnWorkspace: List<AttendanceCorrection> get() = requests.filter { it.status == "pending" }
    val waitingOnEmployee: List<AttendanceCorrection> get() = requests.filter { it.status == "more_info" }

    companion object {
        fun parse(body: String, workplace: String): AttendanceVerifyQueue {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace) { "wrong_workspace" }
            val rows = json.array("requests")
            val requests = (0 until rows.length()).map { AttendanceCorrection.parse(rows.getJSONObject(it)) }
            require(requests.all { it.employeeName != null }) { "queue_row_without_name" }
            return AttendanceVerifyQueue(requests)
        }
    }
}

/**
 * A place's pin: the one point a check-in has to be near, how far from it still counts, and how good
 * the fix has to be. The web keeps exactly one per place — there is no second point, no name and no
 * list — so neither does the phone.
 */
internal data class AttendancePin(val lat: Double, val lng: Double, val radiusM: Int, val maxAccuracyM: Int) {
    val mapUri: String get() = "geo:$lat,$lng?q=$lat,$lng"
}

/** A place the company checks in at, with what proves a person was there. */
internal data class AttendancePlace(val id: String, val name: String, val active: Boolean,
    val pin: AttendancePin?, val spotPhotos: Int, val spotReady: Boolean,
    val printedCode: String?, val printedActive: Boolean)

internal data class AttendanceSetup(val places: List<AttendancePlace>) {
    companion object {
        fun parse(body: String, workplace: String): AttendanceSetup {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace) { "wrong_workspace" }
            val rows = json.array("places")
            val places = (0 until rows.length()).map { index ->
                val row = rows.getJSONObject(index)
                /* The pin arrives as `pin`, or as the single entry of `checkpoints`; a place with a
                 * second point is not a shape the web has, so the phone takes the first and no more. */
                val pin = (row.optJSONObject("pin") ?: row.optJSONArray("checkpoints")?.optJSONObject(0))?.let { point ->
                    val lat = point.getDouble("lat")
                    val lng = point.getDouble("lng")
                    require(lat in -90.0..90.0 && lng in -180.0..180.0) { "pin_out_of_range" }
                    AttendancePin(lat, lng,
                        point.optInt("radiusM", 100).also { require(it in 20..1000) { "pin_radius_out_of_range" } },
                        point.optInt("maxAccuracyM", 150).also {
                            require(it in 5..1000) { "pin_accuracy_out_of_range" }
                        })
                }
                val spot = row.optJSONObject("spot")
                val printed = row.optJSONObject("printedQr")
                AttendancePlace(row.getString("id"), row.getString("name"), row.optBoolean("active", true),
                    pin, spot?.optInt("photos", 0) ?: 0, spot?.optBoolean("ready", false) ?: false,
                    printed?.textOrNull("code"), printed?.optBoolean("active", false) ?: false)
            }
            return AttendanceSetup(places)
        }
    }
}

/** One shift: its name, its hours, the weekdays it runs, and how many people hold it. */
internal data class AttendanceShift(val id: String, val name: String, val start: String, val end: String,
    val days: List<String>, val assigned: Int)

internal data class AttendanceShifts(val shifts: List<AttendanceShift>) {
    companion object {
        fun parse(body: String, workplace: String): AttendanceShifts {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace) { "wrong_workspace" }
            val rows = json.array("shifts")
            val shifts = (0 until rows.length()).map { index ->
                val row = rows.getJSONObject(index)
                val days = row.array("days").let { list -> (0 until list.length()).map { list.getString(it) } }
                require(days.all { it in attendanceWeekdays }) { "shift_day_invalid" }
                AttendanceShift(row.getString("id"), row.getString("name"),
                    row.clockOrNull("start") ?: throw IllegalArgumentException("shift_start_missing"),
                    row.clockOrNull("end") ?: throw IllegalArgumentException("shift_end_missing"), days, row.optInt("assigned", 0))
            }
            return AttendanceShifts(shifts)
        }
    }
}

internal val attendanceWeekdays = setOf("sun", "mon", "tue", "wed", "thu", "fri", "sat")

/** The three answers a day of the week may carry, in the web's own words. A day that inherits the
 * pattern is not a day off: mapping it to one would tell somebody a working day is a rest day. */
internal val attendanceWeekStates = setOf("working", "off", "inherits")

/** The states the web's computed seven-day view reports, and only those four: on leave, not
 * started and ended are counts that travel beside the day, never the day's own state. */
internal val attendancePreviewStates = setOf("working", "off", "unknown", "not_applicable")

/**
 * The company's working days, in the web's own shape: three states per day of the week, and the
 * seven-day view the web computes (each date with its own state and, where the server gives them,
 * the counts). The web stores no list of exception days, so the phone does not carry one either.
 */
internal data class AttendanceWorkingDays(val week: Map<String, String>,
    val preview: List<AttendanceWorkingDay>) {
    companion object {
        fun parse(body: String, workplace: String): AttendanceWorkingDays {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace) { "wrong_workspace" }
            val week = json.optJSONObject("week")
            require(week != null) { "week_missing" }
            val names = week.names()
            val keys = if (names == null) emptySet() else (0 until names.length()).map { names.getString(it) }.toSet()
            require(keys == attendanceWeekdays) { "week_incomplete" }
            val days = attendanceWeekdays.associateWith { day ->
                week.getString(day).also { require(it in attendanceWeekStates) { "week_state_invalid" } }
            }
            val rows = json.array("preview")
            require(rows.length() <= 7) { "preview_too_long" }
            val preview = (0 until rows.length()).map { index ->
                val row = rows.getJSONObject(index)
                val date = row.getString("date")
                require(attendanceDayPattern.matches(date)) { "preview_date_invalid" }
                val state = row.getString("state")
                require(state in attendancePreviewStates) { "preview_state_invalid" }
                fun count(key: String): Int? =
                    if (!row.has(key) || row.isNull(key)) null else row.getInt(key).also { require(it >= 0) }
                AttendanceWorkingDay(date, state, count("working"), count("off"), count("onLeave"),
                    count("notStarted"), count("ended"))
            }
            return AttendanceWorkingDays(days, preview)
        }
    }
}

/** One date of the seven-day view: its state, and the counts when the server sends them. */
internal data class AttendanceWorkingDay(val date: String, val state: String, val working: Int?,
    val off: Int?, val onLeave: Int?, val notStarted: Int?, val ended: Int?)

/** One person in the directory, as far as picking whose month to open needs. */
internal data class AttendancePerson(val employeeId: String, val name: String, val position: String?)

internal data class AttendanceDirectory(val people: List<AttendancePerson>) {
    companion object {
        fun parse(body: String, workplace: String): AttendanceDirectory {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace) { "wrong_workspace" }
            val rows = json.array("people")
            require(rows.length() <= 500) { "directory_too_long" }
            val people = (0 until rows.length()).map { index ->
                val row = rows.getJSONObject(index)
                AttendancePerson(row.getString("employeeId"), row.getString("name"),
                    row.textOrNull("position"))
            }
            require(people.map { it.employeeId }.distinct().size == people.size) { "duplicate_person" }
            return AttendanceDirectory(people)
        }
    }
}

/** One person's month, for the month view HR opens from People. */
internal data class PersonMonthDay(val date: String, val state: String, val firstIn: String?,
    val lastOut: String?, val minutes: Int?, val lateMin: Int?, val missingCheckout: Boolean)

internal data class PersonMonth(val month: String, val person: AttendancePerson,
    val present: Int, val absent: Int, val leave: Int, val hours: String, val days: List<PersonMonthDay>) {
    companion object {
        fun parse(body: String, workplace: String, expectedMonth: String): PersonMonth {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace) { "wrong_workspace" }
            val month = json.getString("month")
            require(month == expectedMonth && mobileMonthPattern.matches(month)) { "wrong_month" }
            val personRow = json.getJSONObject("person")
            val summary = json.getJSONObject("summary")
            val hours = summary.optString("hours", "")
            require(hours.length <= 16) { "hours_invalid" }
            val rows = json.array("days")
            require(rows.length() <= 31) { "month_too_long" }
            val days = (0 until rows.length()).map { index ->
                val row = rows.getJSONObject(index)
                val date = row.getString("date")
                require(attendanceDayPattern.matches(date) && date.startsWith(month)) { "day_outside_month" }
                val state = row.optString("state", "unknown")
                require(state in attendanceDayStates) { "day_state_invalid" }
                PersonMonthDay(date, state, row.clockOrNull("firstIn"), row.clockOrNull("lastOut"),
                    row.minutesOrNull("minutes"), row.minutesOrNull("lateMin"),
                    row.optBoolean("missingCheckout", false))
            }
            require(days.map { it.date }.distinct().size == days.size) { "duplicate_day" }
            require(days.zipWithNext().all { (a, b) -> a.date > b.date }) { "days_out_of_order" }
            return PersonMonth(month, AttendancePerson(personRow.getString("employeeId"),
                personRow.getString("name"), personRow.textOrNull("position")),
                summary.optInt("present", 0), summary.optInt("absent", 0), summary.optInt("leave", 0),
                hours, days)
        }
    }
}

/** The body one correction request sends. Only the fields the person actually chose are sent. */
internal fun correctionRequestBody(kind: String, date: String, time: String, note: String,
    placeId: String?): String {
    require(kind in correctionKinds) { "correction_kind_invalid" }
    require(attendanceDayPattern.matches(date)) { "correction_date_invalid" }
    require(mobileClockPattern.matches(time)) { "correction_time_invalid" }
    require(note.isNotBlank() && note.length <= 500) { "correction_note_invalid" }
    return JSONObject().apply {
        put("kind", kind); put("date", date); put("time", time); put("reason", note.trim())
        if (placeId != null) put("placeId", placeId)
    }.toString()
}

/** The body one HR decision sends: the decision, the words HR wrote, and — for an approval — the
 *  witness code the employee showed them. The code is the proof the person was there, and the server
 *  consumes it in the same transaction that approves; a refusal and a question count nothing, so they
 *  carry no code. */
internal fun decisionRequestBody(decision: String, note: String, witnessCode: String,
    witnessRequired: Boolean): String {
    require(decision in attendanceDecisions) { "decision_invalid" }
    require(note.length <= 500) { "decision_note_invalid" }
    if (decision != "approve") require(note.isNotBlank()) { "decision_note_required" }
    val approvingWithCode = decision == "approve" && witnessRequired
    val trimmedCode = witnessCode.trim()
    if (approvingWithCode) {
        require(trimmedCode.isNotEmpty() && trimmedCode.length <= 128) { "witness_code_required" }
    }
    return JSONObject().apply {
        put("decision", decision); put("note", note.trim())
        if (approvingWithCode) put("witnessCode", trimmedCode)
    }.toString()
}

/** The word a refused write answered with, when it sent one. The body is the server's, so a body
 *  that is not JSON is simply a refusal with no word. */
internal fun refusalWord(body: String): String? = runCatching {
    JSONObject(body).optString("code").takeIf { it.isNotBlank() }
}.getOrNull()
