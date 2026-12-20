package space.thefive.hr.mobile

import org.json.JSONObject

/** The one rule every path segment this lane sends has to keep: no whitespace, no traversal. */
private fun segment(value: String, max: Int = 64): String {
    require(value.isNotBlank() && value.length <= max && value.none { it.isWhitespace() || it == '/' || it == '?' }) {
        "segment_invalid"
    }
    return value
}

/** The body a write sends, with the request's own key so a retry is the same request. */
private fun keyedBody(body: String, idempotencyKey: String): String =
    JSONObject(body).put("idempotencyKey", segment(idempotencyKey, 64)).toString()

/**
 * The attendance screens' reads and writes, over the session's one route hook.
 *
 * Every route is `/api/mobile/v1/attendance/...` and the shapes are the ones the models beside this
 * file parse. The session owns the token, the workspace and the single refresh; nothing here touches
 * either.
 */
internal class SessionAttendanceApi(private val session: MobileSession) : AttendanceApi {
    override suspend fun month(month: String, employeeId: String?) =
        session.call("/api/mobile/v1/attendance?month=" + segment(month, 7) +
            (employeeId?.let { "&employeeId=" + segment(it) } ?: ""))

    override suspend fun day(date: String, employeeId: String?) =
        session.call("/api/mobile/v1/attendance/day?date=" + segment(date, 10) +
            (employeeId?.let { "&employeeId=" + segment(it) } ?: ""))

    override suspend fun myRequests() = session.call("/api/mobile/v1/attendance/requests")

    override suspend fun askCorrection(body: String, idempotencyKey: String) =
        session.call("/api/mobile/v1/attendance/requests", "POST", keyedBody(body, idempotencyKey))

    override suspend fun verifyQueue() = session.call("/api/mobile/v1/attendance/verify")

    override suspend fun decideCorrection(correctionId: String, body: String, idempotencyKey: String) =
        session.call("/api/mobile/v1/attendance/corrections/" + segment(correctionId) + "/decision",
            "POST", keyedBody(body, idempotencyKey))

    override suspend fun setup() = session.call("/api/mobile/v1/attendance/setup")

    override suspend fun shifts() = session.call("/api/mobile/v1/attendance/shifts")

    override suspend fun workingDays() = session.call("/api/mobile/v1/attendance/working-days")

    override suspend fun directory() = session.call("/api/mobile/v1/attendance/people")

    override suspend fun savePlace(body: String) =
        session.call("/api/mobile/v1/attendance/places", "POST", body)

    override suspend fun archivePlace(placeId: String) =
        session.call("/api/mobile/v1/attendance/places/" + segment(placeId), "DELETE", "{}")

    override suspend fun setPin(placeId: String, body: String) =
        session.call("/api/mobile/v1/attendance/places/" + segment(placeId) + "/pin", "POST", body)

    override suspend fun spotStart(placeId: String) =
        session.call("/api/mobile/v1/attendance/places/" + segment(placeId) + "/spot/start", "POST", "{}")

    override suspend fun spotPhoto(placeId: String, body: String) =
        session.call("/api/mobile/v1/attendance/places/" + segment(placeId) + "/spot/photo", "POST", body)

    override suspend fun spotPhotos(placeId: String, body: String) =
        session.call("/api/mobile/v1/attendance/places/" + segment(placeId) + "/spot/photos", "POST", body)

    override suspend fun spotActivate(placeId: String, body: String) =
        session.call("/api/mobile/v1/attendance/places/" + segment(placeId) + "/spot/activate", "POST", body)

    override suspend fun printedQr(placeId: String, body: String) =
        session.call("/api/mobile/v1/attendance/places/" + segment(placeId) + "/printed-qr", "POST", body)

    override suspend fun previewWeek(body: String) =
        session.call("/api/mobile/v1/attendance/working-days/preview", "POST", body)

    override suspend fun saveWeek(body: String) =
        session.call("/api/mobile/v1/attendance/working-days", "POST", body)

    override suspend fun shiftPeople(shiftId: String) =
        session.call("/api/mobile/v1/attendance/shifts/" + segment(shiftId) + "/people")

    override suspend fun previewShiftAssign(shiftId: String, body: String) =
        session.call("/api/mobile/v1/attendance/shifts/" + segment(shiftId) + "/assign/preview", "POST", body)

    override suspend fun assignShift(shiftId: String, body: String) =
        session.call("/api/mobile/v1/attendance/shifts/" + segment(shiftId) + "/assign", "POST", body)
}

/** The office, over the same hook. The route the web's door already answers is the one used here. */
internal class SessionWorkplaceApi(private val session: MobileSession) : WorkplaceApi {
    override suspend fun office() = session.call("/api/mobile/v1/workplace")

    override suspend fun saveRoom(body: String) =
        session.call("/api/mobile/v1/workplace/rooms", "POST", body)

    override suspend fun publishLayout(body: String) =
        session.call("/api/mobile/v1/workplace/layout", "POST", body)
}
