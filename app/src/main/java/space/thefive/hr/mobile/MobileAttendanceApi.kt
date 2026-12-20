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

    /** One day: the day's numbers and people, and the person's punches, evidence, corrections and
     * history. Without [employeeId] the server answers with the viewer's own day. */
    suspend fun day(date: String, employeeId: String?): MobileHttpResult

    /** The viewer's own attendance requests: open, with HR, and decided with HR's reason. */
    suspend fun myRequests(): MobileHttpResult

    /** Ask for one correction: kind, date, the time asked for, and the employee's own words. */
    suspend fun askCorrection(body: String, idempotencyKey: String): MobileHttpResult

    /** HR's queue: corrections waiting on the workspace, whoever raised them. */
    suspend fun verifyQueue(): MobileHttpResult

    /** Decide one correction: approve, reject, or ask the employee for more. */
    suspend fun decideCorrection(correctionId: String, body: String, idempotencyKey: String): MobileHttpResult

    /** The company's places with their checkpoints, spot QR state and printed QR. */
    suspend fun setup(): MobileHttpResult

    /** The company's shifts. */
    suspend fun shifts(): MobileHttpResult

    /** The company's working days: the week's pattern and the exceptions to it. */
    suspend fun workingDays(): MobileHttpResult

    /** The directory, for opening one person's month. Names and ids only. */
    suspend fun directory(): MobileHttpResult
}

/** The corrections the server takes a decision on, as the decision body spells them. */
internal val attendanceDecisions = setOf("approve", "reject", "more_info")
