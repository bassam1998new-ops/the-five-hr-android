package space.thefive.hr.mobile


/**
 * Everything the attendance screens ask of the server, in the order the screens use it.
 *
 * Each call is one `/api/mobile/v1/attendance/...` route and answers the JSON the models next to
 * this file parse. The interface is here so these screens can be built, reviewed and unit tested
 * before the routes exist: the integrator supplies the implementation on the shared session client,
 * and nothing in this package reaches the session, the transport or the navigation graph itself.
 */
internal interface AttendanceApi {
    /** The month the viewer may see: their own, or one person's when [employeeId] is given. */
    suspend fun month(month: String, employeeId: String?): MobileHttpResult

    /** One day: the day's numbers and people, and the person's first in, last out and corrections
     * with their evidence. Without [employeeId] the server answers with the viewer's own day. */
    suspend fun day(date: String, employeeId: String?): MobileHttpResult

    /** The viewer's own attendance requests: open, with HR, and decided with HR's reason. */
    suspend fun myRequests(): MobileHttpResult

    /** Ask for one correction: kind, date, the time asked for, and the employee's own words. */
    suspend fun askCorrection(body: String, idempotencyKey: String): MobileHttpResult

    /** HR's queue: corrections waiting on the workspace, whoever raised them. Each row carries
     *  `witnessRequest: true` when the employee asked HR to witness their attendance in person — the
     *  only kind of correction whose approval needs a code. */
    suspend fun verifyQueue(): MobileHttpResult

    /** Decide one correction: approve, reject, or ask the employee for more.
     *
     *  A witness request's approval is not a tap: its body carries the short-lived `witnessCode` the
     *  employee shows HR in person, and the server consumes that code in the same transaction that
     *  approves. A plain correction has no code to give and is approved on its own. A refusal and a
     *  question count nothing, so their bodies carry only the words HR wrote. */
    suspend fun decideCorrection(correctionId: String, body: String, idempotencyKey: String): MobileHttpResult

    /** The company's places, each with its one pin, spot QR state and printed QR. */
    suspend fun setup(): MobileHttpResult

    /** The company's shifts. */
    suspend fun shifts(): MobileHttpResult

    /** The company's working days: the week's three states and the seven-day view. */
    suspend fun workingDays(): MobileHttpResult

    /** The directory, for opening one person's month. Names and ids only. */
    suspend fun directory(): MobileHttpResult

    /** Add a place, or rename one that exists. */
    suspend fun savePlace(body: String): MobileHttpResult

    /** Close a place. */
    suspend fun archivePlace(placeId: String): MobileHttpResult

    /** Set the place's one pin: the point, its radius and the accuracy a fix needs. */
    suspend fun setPin(placeId: String, body: String): MobileHttpResult

    /** Start a spot setup: a draft, and the reference photos it already holds. */
    suspend fun spotStart(placeId: String): MobileHttpResult

    /** Add one of the three reference photos to the draft. */
    suspend fun spotPhoto(placeId: String, body: String): MobileHttpResult

    /** Remove one reference photo from the draft, or start the three slots again. */
    suspend fun spotPhotos(placeId: String, body: String): MobileHttpResult

    /** Turn the spot on: the draft, its label, and the words HR confirmed on screen. */
    suspend fun spotActivate(placeId: String, body: String): MobileHttpResult

    /** Turn the printed code on or off, and read the sheet to print. */
    suspend fun printedQr(placeId: String, body: String): MobileHttpResult

    /** What applying a working week would do: the counts, whether it may be applied and why not, the
     *  token an apply must carry back, and the first few people it touches. Nothing is written. */
    suspend fun previewWeek(body: String): MobileHttpResult

    /** Apply the working week: the previewed week with its token and request hash, under an
     *  operation id a retry reuses. Nothing is applied without a preview of the same week. */
    suspend fun saveWeek(body: String): MobileHttpResult

    /** Who holds a shift, and who could. */
    suspend fun shiftPeople(shiftId: String): MobileHttpResult

    /** What giving the shift to these people would do. Nothing is written. */
    suspend fun previewShiftAssign(shiftId: String, body: String): MobileHttpResult

    /** Give a shift to people: the previewed people with its token and request hash, under an
     *  operation id a retry reuses. */
    suspend fun assignShift(shiftId: String, body: String): MobileHttpResult
}

/** The corrections the server takes a decision on, as the decision body spells them. */
internal val attendanceDecisions = setOf("approve", "reject", "more_info")
