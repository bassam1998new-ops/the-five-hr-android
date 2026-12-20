package space.thefive.hr.mobile

import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject
import space.thefive.hr.R

/* THE REQUESTS LANE — the records the queue, the leave detail, the payroll request, the attendance
 * requests and Dina's approvals are drawn from.
 *
 * Every type here is a READ of a record a domain already owns: the leave domain owns a leave
 * request, the attendance domain owns a correction request, payroll owns a payslip question, and
 * Dina owns a saved approval. Nothing is joined into a second truth and nothing is recomputed that
 * the server already answered — the phone keeps each domain's own status word, exactly as the web
 * queue does (lib/requests/join.ts on the web, which this mirrors).
 *
 * PURE. No Compose, no session, no network: the parsers and the classification are unit-tested
 * without a device (app/src/test/.../MobileRequestsTest.kt).
 */

internal enum class RequestKind(val code: String) {
    Leave("leave"), Attendance("attendance"), Payroll("payroll");

    companion object {
        fun of(value: String): RequestKind? = values().firstOrNull { it.code == value }
    }
}

/** Which part of the queue a row is in FOR THE VIEWER. A view, never a status. */
internal enum class RequestBucket { NeedsYou, Waiting, Resolved }

/** Which side of the queue the viewer stands on: the person waiting, or the people who decide. */
internal enum class QueueSide {
    Employee, Workspace;

    companion object {
        fun of(value: String): QueueSide = if (value == "workspace") Workspace else Employee
    }
}

internal val mobileLeaveStatuses = setOf("pending", "more_info", "approved", "rejected", "cancelled")
internal val mobileAttendanceRequestStatuses = setOf("pending", "more_info", "approved", "rejected")
internal val mobilePayrollRequestStatuses = setOf("pending", "done", "closed")
internal val mobileResolvedStatuses = setOf("approved", "rejected", "cancelled", "done", "closed")

internal fun mobileStatusesOf(kind: RequestKind): Set<String> = when (kind) {
    RequestKind.Leave -> mobileLeaveStatuses
    RequestKind.Attendance -> mobileAttendanceRequestStatuses
    RequestKind.Payroll -> mobilePayrollRequestStatuses
}

/** The longest message a request thread carries, and the longest note a decision carries. */
internal const val MOBILE_REQUEST_MESSAGE_MAX = 500

internal fun jsonText(row: JSONObject, key: String): String? {
    if (!row.has(key) || row.isNull(key)) return null
    val value = row.optString(key)
    return value.takeIf { it.isNotBlank() }
}

/**
 * WHERE A ROW IS WAITING, in the web queue's own rule (`attendanceBucket` / `leaveBucket` in
 * lib/requests/join.ts): a decided request is resolved; one the other side must answer is
 * "waiting for you" only for the person who owes the answer; an undecided request waits on
 * whoever decides it, and nobody decides their own.
 */
internal fun requestBucket(status: String, side: QueueSide, mine: Boolean): RequestBucket = when {
    status in mobileResolvedStatuses -> RequestBucket.Resolved
    status == "more_info" -> if (mine || side == QueueSide.Employee) RequestBucket.NeedsYou else RequestBucket.Waiting
    else -> if (side == QueueSide.Workspace && !mine) RequestBucket.NeedsYou else RequestBucket.Waiting
}

/**
 * THE REQUEST'S NUMBER: the kind's prefix and the first six characters of the domain's id, derived
 * from nothing else so it is the same number on every surface. A payslip question has no number
 * on the web, so it has none here either.
 */
internal fun requestNumber(kind: RequestKind, id: String): String? {
    if (kind == RequestKind.Payroll) return null
    val head = id.filter { it.isLetterOrDigit() }.take(6).uppercase()
    if (head.isEmpty()) return null
    return (if (kind == RequestKind.Leave) "LV-" else "REQ-") + head
}

internal fun requestInstant(value: String?): Long? =
    if (value == null) null else runCatching { Instant.parse(value).toEpochMilli() }.getOrNull()

/** Newest first, and a row whose date cannot be read sorts last rather than first. */
internal fun sortRequestRows(rows: List<RequestRow>): List<RequestRow> =
    rows.sortedWith(Comparator { a, b ->
        val left = requestInstant(a.raisedAt)
        val right = requestInstant(b.raisedAt)
        when {
            left == null && right == null -> 0
            left == null -> 1
            right == null -> -1
            else -> right.compareTo(left)
        }
    })

internal data class RequestRow(
    val key: String,
    val kind: RequestKind,
    val id: String,
    val status: String,
    val bucket: RequestBucket,
    val title: String,
    val detail: String?,
    val reason: String?,
    val raisedAt: String,
    val mine: Boolean,
    val person: String?,
    val number: String?,
    val actionHref: String?,
)

internal val mobileQueueNotices = setOf(
    "leave_unavailable", "attendance_unavailable", "payroll_unavailable", "attendance_truncated",
)

internal data class RequestsQueue(
    val side: QueueSide,
    val rows: List<RequestRow>,
    val notices: List<String>,
    val hasMore: Boolean,
) {
    companion object {
        fun parse(body: String, org: String, user: String): RequestsQueue {
            val json = JSONObject(body)
            require(json.getString("orgId") == org)
            require(json.getString("userId") == user)
            val side = QueueSide.of(json.getString("side"))
            val items = json.getJSONArray("items")
            require(items.length() <= 200)
            val rows = (0 until items.length()).map { index -> row(items.getJSONObject(index), side) }
            require(rows.map { it.key }.distinct().size == rows.size)
            val notices = json.optJSONArray("notices")?.let { list: JSONArray ->
                (0 until list.length()).map { list.getString(it) }
            } ?: emptyList()
            require(notices.all { it in mobileQueueNotices })
            return RequestsQueue(side, sortRequestRows(rows), notices, json.optBoolean("hasMore", false))
        }

        private fun row(row: JSONObject, side: QueueSide): RequestRow {
            val kind = requireNotNull(RequestKind.of(row.getString("kind"))) { "request_kind_unknown" }
            val id = row.getString("id")
            require(id.isNotBlank() && id.length <= 64 && id.none { it.isWhitespace() })
            val status = row.getString("status")
            require(status in mobileStatusesOf(kind))
            val title = row.getString("title").trim()
            require(title.isNotEmpty() && title.length <= 120)
            val mine = row.getBoolean("mine")
            val raisedAt = row.getString("raisedAt")
            require(requestInstant(raisedAt) != null) { "request_date_invalid" }
            val number = jsonText(row, "number") ?: requestNumber(kind, id)
            return RequestRow(
                key = kind.code + ":" + id,
                kind = kind,
                id = id,
                status = status,
                bucket = requestBucket(status, side, mine),
                title = title,
                detail = jsonText(row, "detail"),
                reason = jsonText(row, "reason"),
                raisedAt = raisedAt,
                mine = mine,
                person = jsonText(row, "person"),
                number = number,
                actionHref = jsonText(row, "actionHref"),
            )
        }
    }
}

internal data class QueueCounts(val all: Int, val needsYou: Int, val waiting: Int, val resolved: Int)

/** The four counts, from the rows and from nothing else. */
internal fun queueCounts(rows: List<RequestRow>): QueueCounts {
    var needsYou = 0
    var waiting = 0
    var resolved = 0
    rows.forEach { row ->
        when (row.bucket) {
            RequestBucket.NeedsYou -> needsYou++
            RequestBucket.Waiting -> waiting++
            RequestBucket.Resolved -> resolved++
        }
    }
    return QueueCounts(rows.size, needsYou, waiting, resolved)
}

/** The queue's own filters: a part, a kind, and a word the person can already see on the row. */
internal fun filterRequestRows(rows: List<RequestRow>, bucket: RequestBucket?, kind: RequestKind?,
    query: String): List<RequestRow> {
    val needle = query.trim().lowercase()
    return rows.filter { row ->
        if (bucket != null && row.bucket != bucket) return@filter false
        if (kind != null && row.kind != kind) return@filter false
        if (needle.isEmpty()) return@filter true
        val haystack = listOfNotNull(row.title, row.detail, row.reason, row.person, row.number)
            .joinToString(" ").lowercase()
        haystack.contains(needle)
    }
}

/** The status, in the owning domain's own word. A tone is a colour; the word is the state. */
internal fun requestStatusLabel(row: RequestRow): Int = when (row.kind) {
    RequestKind.Leave -> when (row.status) {
        "pending" -> R.string.mobile_req_status_pending
        "more_info" -> if (row.bucket == RequestBucket.NeedsYou) R.string.mobile_req_status_reply_needed
            else R.string.mobile_req_status_waiting_employee
        "approved" -> R.string.leave_approved
        "rejected" -> R.string.leave_declined
        else -> R.string.mobile_leave_cancelled
    }
    RequestKind.Attendance -> when (row.status) {
        "pending" -> R.string.mobile_att_req_pending_hr
        "more_info" -> R.string.mobile_att_req_more_info
        "approved" -> R.string.mobile_att_req_approved
        else -> R.string.mobile_att_req_rejected
    }
    RequestKind.Payroll -> when (row.status) {
        "pending" -> R.string.mobile_req_status_pending
        "done" -> R.string.mobile_pay_req_resolved
        else -> R.string.mobile_pay_req_closed
    }
}

/** The truthfulness line, said only where it is true: undecided is not approved. */
internal fun requestTruthLine(row: RequestRow): Int? = when (row.status) {
    "pending", "more_info" -> R.string.mobile_req_truth_pending
    "rejected" -> R.string.mobile_req_truth_rejected
    else -> null
}

/* ── One leave request, in the leave domain's own words ─────────────────────────────────────── */

internal data class LeaveThreadEntry(val kind: String, val text: String, val actorName: String?, val at: String?)

internal data class LeaveDetail(
    val id: String,
    val typeName: String,
    val startDate: String,
    val endDate: String,
    val days: Double,
    val status: String,
    val sentAt: String,
    val decidedAt: String?,
    val decidedByName: String?,
    val decisionNote: String?,
    val requestNote: String?,
    val employeeName: String?,
    val paid: Boolean?,
    val thread: List<LeaveThreadEntry>,
) {
    fun latestQuestion(): LeaveThreadEntry? = thread.lastOrNull { it.kind == "question" }

    fun latestReplyAfterQuestion(): LeaveThreadEntry? {
        val question = thread.indexOfLast { it.kind == "question" }
        if (question < 0) return null
        val reply = thread.indexOfLast { it.kind == "reply" }
        return if (reply > question) thread[reply] else null
    }
}

internal data class LeaveDetailPage(
    val request: LeaveDetail,
    val canDecide: Boolean,
    val canAsk: Boolean,
    val canReply: Boolean,
    val canCancel: Boolean,
) {
    companion object {
        fun parse(body: String, org: String): LeaveDetailPage {
            val json = JSONObject(body)
            require(json.getString("orgId") == org)
            val row = json.getJSONObject("request")
            val id = row.getString("id")
            require(id.isNotBlank() && id.length <= 64)
            val start = row.getString("startDate")
            val end = row.getString("endDate")
            require(!LocalDate.parse(end).isBefore(LocalDate.parse(start)))
            val days = row.getDouble("days")
            require(days.isFinite() && days >= 0)
            val status = row.getString("status")
            require(status in mobileLeaveStatuses)
            val typeName = row.optString("typeName").trim()
            val thread = row.optJSONArray("thread")?.let { list: JSONArray ->
                (0 until list.length()).map { index -> entry(list.getJSONObject(index)) }
            } ?: emptyList()
            require(thread.size <= 100)
            return LeaveDetailPage(
                request = LeaveDetail(
                    id = id,
                    typeName = typeName,
                    startDate = start,
                    endDate = end,
                    days = days,
                    status = status,
                    sentAt = row.getString("sentAt"),
                    decidedAt = jsonText(row, "decidedAt"),
                    decidedByName = jsonText(row, "decidedByName"),
                    decisionNote = jsonText(row, "decisionNote"),
                    requestNote = jsonText(row, "requestNote"),
                    employeeName = jsonText(row, "employeeName"),
                    paid = if (row.has("paid") && !row.isNull("paid")) row.getBoolean("paid") else null,
                    thread = thread,
                ),
                canDecide = json.optBoolean("canDecide", false),
                canAsk = json.optBoolean("canAsk", false),
                canReply = json.optBoolean("canReply", false),
                canCancel = json.optBoolean("canCancel", false),
            )
        }

        private fun entry(row: JSONObject): LeaveThreadEntry {
            val kind = row.getString("kind")
            require(kind == "question" || kind == "reply")
            val text = row.getString("text")
            require(text.isNotBlank() && text.length <= 1000)
            val at = jsonText(row, "at")
            require(at == null || requestInstant(at) != null) { "leave_thread_date_invalid" }
            return LeaveThreadEntry(kind, text, jsonText(row, "actorName"), at)
        }
    }
}

/** The writes one leave request offers. Every one is a decision or a message, never a read. */
internal enum class LeaveAction(val code: String) {
    Approve("approve"), Decline("decline"), Ask("ask"), Reply("reply"), Cancel("cancel"),
}

/** 0 when the write may be sent, otherwise the string resource that says why not. */
internal fun leaveActionError(action: LeaveAction, text: String): Int {
    val trimmed = text.trim()
    return when (action) {
        LeaveAction.Approve, LeaveAction.Cancel -> 0
        LeaveAction.Decline -> when {
            trimmed.isEmpty() -> R.string.mobile_req_note_required
            trimmed.length > MOBILE_REQUEST_MESSAGE_MAX -> R.string.mobile_req_note_long
            else -> 0
        }
        LeaveAction.Ask -> when {
            trimmed.isEmpty() -> R.string.mobile_req_question_required
            trimmed.length > MOBILE_REQUEST_MESSAGE_MAX -> R.string.mobile_req_note_long
            else -> 0
        }
        LeaveAction.Reply -> when {
            trimmed.isEmpty() -> R.string.mobile_req_reply_required
            trimmed.length > MOBILE_REQUEST_MESSAGE_MAX -> R.string.mobile_req_note_long
            else -> 0
        }
    }
}

/** The decision body the leave route takes: approve, decline with a note, or ask for information. */
internal fun leaveDecisionBody(action: LeaveAction, text: String): String {
    require(action == LeaveAction.Approve || action == LeaveAction.Decline || action == LeaveAction.Ask)
    val note = text.trim()
    require(action == LeaveAction.Approve || note.isNotEmpty())
    return JSONObject().apply {
        put("decision", action.code)
        if (note.isNotEmpty()) put("note", note)
    }.toString()
}

/** A reply or a question on the request's own thread. */
internal fun leaveMessageBody(action: LeaveAction, text: String): String {
    require(action == LeaveAction.Reply || action == LeaveAction.Ask)
    val message = text.trim()
    require(message.isNotEmpty() && message.length <= MOBILE_REQUEST_MESSAGE_MAX)
    return JSONObject().apply {
        put("action", action.code)
        put("message", message)
    }.toString()
}

/* ── The leave history: closed requests, filtered and paged ──────────────────────────────────── */

internal data class LeaveHistoryRow(
    val id: String,
    val employeeName: String?,
    val typeName: String?,
    val startDate: String,
    val endDate: String,
    val days: Double,
    val status: String,
)

/** One filter option the server says this viewer may filter by (the employees and types they can see). */
internal data class LeaveHistoryOption(val id: String, val name: String)

internal data class LeaveHistoryPage(
    val rows: List<LeaveHistoryRow>,
    val nextCursor: String?,
    val total: Int?,
    val employees: List<LeaveHistoryOption> = emptyList(),
    val types: List<LeaveHistoryOption> = emptyList(),
) {
    companion object {
        fun parse(body: String, org: String): LeaveHistoryPage {
            val json = JSONObject(body)
            require(json.getString("orgId") == org)
            fun options(key: String): List<LeaveHistoryOption> = json.optJSONArray(key)?.let { list: JSONArray ->
                (0 until list.length()).map { index ->
                    val row = list.getJSONObject(index)
                    LeaveHistoryOption(row.getString("id"), row.getString("name"))
                }
            } ?: emptyList()
            val records = json.getJSONArray("rows")
            require(records.length() <= 50)
            val rows = (0 until records.length()).map { index ->
                val row = records.getJSONObject(index)
                val id = row.getString("id")
                require(id.isNotBlank() && id.length <= 64)
                val start = row.getString("startDate")
                val end = row.getString("endDate")
                require(!LocalDate.parse(end).isBefore(LocalDate.parse(start)))
                val days = row.getDouble("days")
                require(days.isFinite() && days >= 0)
                val status = row.getString("status")
                require(status in mobileLeaveStatuses && status != "pending" && status != "more_info")
                LeaveHistoryRow(id, jsonText(row, "employeeName"), jsonText(row, "typeName"), start, end,
                    days, status)
            }
            require(rows.map { it.id }.distinct().size == rows.size)
            return LeaveHistoryPage(rows, jsonText(json, "nextCursor"),
                if (json.has("total") && !json.isNull("total")) json.getInt("total") else null,
                options("employees"), options("types"))
        }
    }
}

internal data class LeaveHistoryQuery(
    val employeeId: String = "",
    val leaveTypeId: String = "",
    val status: String = "",
    val from: String = "",
    val to: String = "",
    val cursor: String? = null,
) {
    /** Only what the person chose travels; the scope is the server's, never the address's. */
    fun toQuery(): String {
        val parts = buildList {
            if (employeeId.isNotBlank()) add("employeeId=" + URLEncoder.encode(employeeId, "UTF-8"))
            if (leaveTypeId.isNotBlank()) add("typeId=" + URLEncoder.encode(leaveTypeId, "UTF-8"))
            if (status.isNotBlank()) add("status=" + URLEncoder.encode(status, "UTF-8"))
            if (from.isNotBlank()) add("from=" + URLEncoder.encode(from, "UTF-8"))
            if (to.isNotBlank()) add("to=" + URLEncoder.encode(to, "UTF-8"))
            if (cursor != null && cursor.isNotBlank()) add("cursor=" + URLEncoder.encode(cursor, "UTF-8"))
        }
        return if (parts.isEmpty()) "" else "?" + parts.joinToString("&")
    }

    val rangeInvalid: Boolean get() = from.isNotBlank() && to.isNotBlank() && from > to
}

/* ── One payslip question, on its own page ──────────────────────────────────────────────────── */

internal data class PayrollRequestLine(val label: String, val amount: Double)

internal data class PayrollMessage(val id: String, val fromHr: Boolean, val text: String, val at: String?)

internal data class PayrollRequest(
    val id: String,
    val employeeName: String,
    val role: String?,
    val code: String?,
    val period: String,
    val category: String?,
    val status: String,
    val superseded: Boolean,
    val currency: String,
    val messages: List<PayrollMessage>,
    val earnings: List<PayrollRequestLine>,
    val deductions: List<PayrollRequestLine>,
    val gross: Double,
    val deductionsTotal: Double,
    val net: Double,
    val canReply: Boolean,
) {
    companion object {
        fun parse(body: String, org: String): PayrollRequest {
            val json = JSONObject(body)
            require(json.getString("orgId") == org)
            val row = json.getJSONObject("request")
            val id = row.getString("id")
            require(id.isNotBlank() && id.length <= 64)
            val status = row.getString("status")
            require(status in mobilePayrollRequestStatuses)
            val name = row.getString("employeeName").trim()
            require(name.isNotEmpty() && name.length <= 120)
            val period = row.getString("period")
            require(Regex("[0-9]{4}-[0-9]{2}").matches(period))
            val messages = row.optJSONArray("messages")?.let { list: JSONArray ->
                (0 until list.length()).map { index ->
                    val message = list.getJSONObject(index)
                    val text = message.getString("message")
                    require(text.isNotBlank() && text.length <= MOBILE_REQUEST_MESSAGE_MAX)
                    PayrollMessage(message.getString("id"), message.getString("action") != "ask", text,
                        jsonText(message, "at"))
                }
            } ?: emptyList()
            val slip = row.optJSONObject("slip")
            fun lines(key: String): List<PayrollRequestLine> = slip?.optJSONArray(key)?.let { list: JSONArray ->
                (0 until list.length()).map { index ->
                    val line = list.getJSONObject(index)
                    PayrollRequestLine(line.getString("label"), line.optDouble("amount", 0.0))
                }
            } ?: emptyList()
            return PayrollRequest(
                id = id,
                employeeName = name,
                role = jsonText(row, "role"),
                code = jsonText(row, "code"),
                period = period,
                category = jsonText(row, "category"),
                status = status,
                superseded = row.optBoolean("superseded", false),
                currency = row.optString("currency", "EGP"),
                messages = messages,
                earnings = lines("earnings"),
                deductions = lines("deductions"),
                gross = slip?.optDouble("gross", 0.0) ?: 0.0,
                deductionsTotal = slip?.optDouble("deductionsTotal", 0.0) ?: 0.0,
                net = slip?.optDouble("net", 0.0) ?: 0.0,
                canReply = json.optBoolean("canReply", false),
            )
        }
    }
}

internal fun payrollReplyBody(resolve: Boolean, text: String): String {
    val message = text.trim()
    require(message.isNotEmpty() && message.length <= MOBILE_REQUEST_MESSAGE_MAX)
    return JSONObject().apply {
        put("action", if (resolve) "resolve" else "reply")
        put("message", message)
    }.toString()
}

/* ── Attendance requests, and their outcomes ────────────────────────────────────────────────── */

internal data class AttendanceRequestRow(
    /** The correction's own id: the identity the attendance domain gives the request. */
    val id: String,
    val kind: String,
    val date: String,
    val time: String,
    val status: String,
    /** The employee's own words. */
    val reason: String?,
    /** HR's question, while the request waits on the employee. */
    val question: String?,
    val decisionNote: String?,
    val decidedAt: String?,
    val employeeId: String?,
    val employeeName: String?,
)

/**
 * The attendance domain's own read of its requests — LANE 5'S SHAPE, because attendance owns the
 * route: `{"orgId","requests":[Correction]}`, one Correction per request. This lane only draws it.
 */
internal data class AttendanceRequestsPage(val rows: List<AttendanceRequestRow>) {
    companion object {
        fun parse(body: String, org: String): AttendanceRequestsPage {
            val json = JSONObject(body)
            require(json.getString("orgId") == org)
            val items = json.getJSONArray("requests")
            require(items.length() <= 200)
            val rows = (0 until items.length()).map { index ->
                val row = items.getJSONObject(index)
                val id = row.getString("correctionId")
                require(id.isNotBlank() && id.length <= 64)
                val kind = row.getString("kind")
                require(kind == "in" || kind == "out")
                val status = row.getString("status")
                require(status in mobileAttendanceRequestStatuses)
                LocalDate.parse(row.getString("date"))
                val time = row.optString("time")
                require(time.isEmpty() || Regex("[0-9]{2}:[0-9]{2}").matches(time))
                val decidedAt = jsonText(row, "decidedAt")
                require(decidedAt == null || requestInstant(decidedAt) != null) {
                    "attendance_decided_invalid"
                }
                AttendanceRequestRow(
                    id = id,
                    kind = kind,
                    date = row.getString("date"),
                    time = time,
                    status = status,
                    reason = jsonText(row, "reason"),
                    question = jsonText(row, "question"),
                    decisionNote = jsonText(row, "decisionNote"),
                    decidedAt = decidedAt,
                    employeeId = jsonText(row, "employeeId"),
                    employeeName = jsonText(row, "employeeName"),
                )
            }
            require(rows.map { it.id }.distinct().size == rows.size)
            return AttendanceRequestsPage(rows)
        }
    }
}

internal fun attendanceRequestStatusLabel(status: String): Int = when (status) {
    "pending" -> R.string.mobile_att_req_pending_hr
    "more_info" -> R.string.mobile_att_req_more_info
    "approved" -> R.string.mobile_att_req_approved
    else -> R.string.mobile_att_req_rejected
}

/* ── One of Dina's saved approvals, and what it would change ───────────────────────────────── */

internal data class ApprovalChange(val field: String, val before: String, val after: String)

internal data class DinaApproval(
    val id: String,
    val action: String,
    val risk: String,
    val requestedAt: String,
    val status: String,
    val summary: String?,
    val changes: List<ApprovalChange>,
    val consequences: String?,
    val canConfirm: Boolean,
) {
    companion object {
        fun parse(body: String, org: String, user: String): DinaApproval {
            val json = JSONObject(body)
            require(json.getString("orgId") == org)
            require(json.getString("userId") == user)
            val row = json.getJSONObject("request")
            val id = row.getString("id")
            require(id.isNotBlank() && id.length <= 64)
            val action = row.getString("action")
            require(Regex("[a-zA-Z0-9_.-]{1,100}").matches(action))
            val risk = row.getString("risk")
            require(risk == "standard" || risk == "high_impact" || risk == "critical")
            require(requestInstant(row.getString("requestedAt")) != null) { "approval_date_invalid" }
            val status = row.getString("status")
            require(status in setOf("waiting", "result_unknown", "needs_review", "approved", "declined",
                "expired", "cancelled"))
            val changes = row.optJSONArray("changes")?.let { list: JSONArray ->
                (0 until list.length()).map { index ->
                    val change = list.getJSONObject(index)
                    ApprovalChange(change.getString("field"), change.optString("before"),
                        change.optString("after"))
                }
            } ?: emptyList()
            require(changes.size <= 40)
            return DinaApproval(id, action, risk, row.getString("requestedAt"), status,
                jsonText(row, "summary"), changes, jsonText(row, "consequences"),
                json.optBoolean("canConfirm", false))
        }
    }
}

internal enum class ApprovalAction(val code: String) { Approve("approve"), Decline("decline"), Ask("ask") }

internal fun approvalActionError(action: ApprovalAction, text: String): Int {
    val trimmed = text.trim()
    return when (action) {
        ApprovalAction.Approve -> 0
        ApprovalAction.Decline -> when {
            trimmed.isEmpty() -> R.string.mobile_req_note_required
            trimmed.length > MOBILE_REQUEST_MESSAGE_MAX -> R.string.mobile_req_note_long
            else -> 0
        }
        ApprovalAction.Ask -> when {
            trimmed.isEmpty() -> R.string.mobile_req_question_required
            trimmed.length > MOBILE_REQUEST_MESSAGE_MAX -> R.string.mobile_req_note_long
            else -> 0
        }
    }
}

internal fun approvalDecisionBody(action: ApprovalAction, text: String): String {
    val note = text.trim()
    require(action == ApprovalAction.Approve || note.isNotEmpty())
    return JSONObject().apply {
        put("decision", action.code)
        if (note.isNotEmpty()) put("note", note)
    }.toString()
}
