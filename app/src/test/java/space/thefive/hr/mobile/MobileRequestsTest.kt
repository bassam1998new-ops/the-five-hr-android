package space.thefive.hr.mobile

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import space.thefive.hr.R

/* THE REQUESTS LANE'S PURE PART: the parsers of every record it reads, the queue's own
 * classification, and the bodies its writes send. No device, no network, no session. */
class MobileRequestsTest {
    private val org = "11111111-1111-1111-1111-111111111111"
    private val user = "22222222-2222-2222-2222-222222222222"
    private val leaveId = "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee"
    private val attendanceId = "ffffffff-0000-1111-2222-333333333333"
    private val payrollId = "99999999-8888-7777-6666-555555555555"

    private fun row(kind: String, id: String, status: String, mine: Boolean,
        raisedAt: String = "2026-12-18T09:00:00Z", person: String? = null, number: String? = null): String =
        JSONObject().apply {
            put("kind", kind)
            put("id", id)
            put("status", status)
            put("title", "Annual leave")
            put("detail", "14 - 16 Sep")
            put("reason", JSONObject.NULL)
            put("raisedAt", raisedAt)
            put("mine", mine)
            put("person", person ?: JSONObject.NULL)
            put("number", number ?: JSONObject.NULL)
            put("actionHref", JSONObject.NULL)
        }.toString()

    private fun queue(side: String, vararg rows: String, notices: String = "[]", hasMore: Boolean = false) =
        """{"orgId":"$org","userId":"$user","side":"$side","items":[${rows.joinToString(",")}],
           "notices":$notices,"hasMore":$hasMore}"""

    /* ── the queue's own classification ─────────────────────────────────────────────────────── */

    @Test fun anUndecidedRequestWaitsOnWhoeverDecidesIt() {
        assertEquals(RequestBucket.Waiting, requestBucket("pending", QueueSide.Employee, true))
        assertEquals(RequestBucket.Waiting, requestBucket("pending", QueueSide.Employee, false))
        assertEquals(RequestBucket.Waiting, requestBucket("pending", QueueSide.Workspace, true))
        assertEquals(RequestBucket.NeedsYou, requestBucket("pending", QueueSide.Workspace, false))
    }

    @Test fun aRequestSentBackWaitsOnThePersonWhoOwesTheAnswer() {
        assertEquals(RequestBucket.NeedsYou, requestBucket("more_info", QueueSide.Employee, true))
        assertEquals(RequestBucket.NeedsYou, requestBucket("more_info", QueueSide.Workspace, true))
        assertEquals(RequestBucket.Waiting, requestBucket("more_info", QueueSide.Workspace, false))
    }

    @Test fun everyDecidedStateIsResolved() {
        listOf("approved", "rejected", "cancelled", "done", "closed").forEach {
            assertEquals(it, RequestBucket.Resolved, requestBucket(it, QueueSide.Workspace, false))
        }
    }

    @Test fun aRequestNumberIsDerivedFromTheIdAndNothingElse() {
        assertEquals("LV-AAAAAA", requestNumber(RequestKind.Leave, "aaaaaaaa-bbbb-cccc"))
        assertEquals("REQ-FFFFFF", requestNumber(RequestKind.Attendance, "ffffff00-1111"))
        assertNull(requestNumber(RequestKind.Payroll, payrollId))
        assertNull(requestNumber(RequestKind.Leave, "---"))
    }

    @Test fun theQueueParsesBothSidesAndSortsNewestFirst() {
        val parsed = RequestsQueue.parse(queue("workspace",
            row("leave", leaveId, "pending", mine = false, raisedAt = "2026-12-17T09:00:00Z", person = "Nour"),
            row("attendance", attendanceId, "pending", mine = false, raisedAt = "2026-12-19T09:00:00Z")), org, user)
        assertEquals(QueueSide.Workspace, parsed.side)
        assertEquals(attendanceId, parsed.rows[0].id)
        assertEquals(RequestBucket.NeedsYou, parsed.rows[0].bucket)
        assertEquals("LV-AAAAAA", parsed.rows[1].number)
        assertEquals("Nour", parsed.rows[1].person)
        assertEquals(QueueCounts(all = 2, needsYou = 2, waiting = 0, resolved = 0), queueCounts(parsed.rows))
    }

    @Test fun theQueueRefusesAnotherWorkspaceAndAnUnknownKindOrStatus() {
        assertThrows(IllegalArgumentException::class.java) {
            RequestsQueue.parse(queue("employee", row("leave", leaveId, "pending", true)), "other-org", user)
        }
        assertThrows(IllegalArgumentException::class.java) {
            RequestsQueue.parse(queue("employee", row("loan", leaveId, "pending", true)), org, user)
        }
        assertThrows(IllegalArgumentException::class.java) {
            RequestsQueue.parse(queue("employee", row("leave", leaveId, "escalated", true)), org, user)
        }
        assertThrows(IllegalArgumentException::class.java) {
            RequestsQueue.parse(queue("employee", row("leave", leaveId, "pending", true),
                row("leave", leaveId, "approved", true)), org, user)
        }
        assertThrows(IllegalArgumentException::class.java) {
            RequestsQueue.parse(queue("employee", row("leave", leaveId, "pending", true),
                notices = """["payroll_lost"]"""), org, user)
        }
    }

    @Test fun aRowWithoutAReadableDateIsRefusedRatherThanGuessed() {
        assertThrows(IllegalArgumentException::class.java) {
            RequestsQueue.parse(queue("employee",
                row("leave", leaveId, "pending", true, raisedAt = "not-a-date")), org, user)
        }
    }

    @Test fun theFiltersNarrowToAPartAKindAndAWordThePersonCanSee() {
        val parsed = RequestsQueue.parse(queue("workspace",
            row("leave", leaveId, "pending", false, person = "Nour Hassan"),
            row("attendance", attendanceId, "approved", false, person = "Omar"),
            row("payroll", payrollId, "pending", true)), org, user)
        assertEquals(1, filterRequestRows(parsed.rows, null, RequestKind.Payroll, "").size)
        assertEquals(1, filterRequestRows(parsed.rows, RequestBucket.NeedsYou, null, "").size)
        assertEquals(1, filterRequestRows(parsed.rows, null, null, "nour").size)
        assertEquals(1, filterRequestRows(parsed.rows, null, null, "LV-AAAAAA").size)
        assertEquals(0, filterRequestRows(parsed.rows, null, null, "nothing").size)
    }

    @Test fun aStatusIsSaidInItsOwnDomainsWord() {
        val mine = RequestRow("leave:$leaveId", RequestKind.Leave, leaveId, "more_info",
            RequestBucket.NeedsYou, "Annual leave", null, null, "2026-12-18T09:00:00Z", true, null, null, null)
        assertEquals(R.string.mobile_req_status_reply_needed, requestStatusLabel(mine))
        assertEquals(R.string.mobile_req_truth_pending, requestTruthLine(mine))
        val hr = mine.copy(bucket = RequestBucket.Waiting)
        assertEquals(R.string.mobile_req_status_waiting_employee, requestStatusLabel(hr))
        val rejected = mine.copy(kind = RequestKind.Attendance, status = "rejected",
            bucket = RequestBucket.Resolved)
        assertEquals(R.string.mobile_att_req_rejected, requestStatusLabel(rejected))
        assertEquals(R.string.mobile_req_truth_rejected, requestTruthLine(rejected))
        assertNull(requestTruthLine(mine.copy(status = "approved", bucket = RequestBucket.Resolved)))
    }

    /* ── one leave request ──────────────────────────────────────────────────────────────────── */

    private fun leaveBody(status: String = "more_info", thread: String = """
        [{"kind":"question","text":"Which days exactly?","actorName":"HR","at":"2026-12-18T10:00:00Z"},
         {"kind":"reply","text":"14 to 16","actorName":"Nour","at":"2026-12-18T11:00:00Z"}]
    """.trimIndent()) = """
        {"orgId":"$org","request":{"id":"$leaveId","typeName":"Annual leave","startDate":"2026-12-14",
         "endDate":"2026-12-16","days":3.0,"status":"$status","sentAt":"2026-12-13",
         "decidedAt":null,"decidedByName":null,"decisionNote":null,"requestNote":"family",
         "employeeName":"Nour Hassan","paid":true,"thread":$thread},
         "canDecide":false,"canAsk":false,"canReply":true,"canCancel":true}
    """.trimIndent()

    @Test fun oneLeaveRequestCarriesItsThreadAndItsOwnOutcome() {
        val page = LeaveDetailPage.parse(leaveBody(), org)
        assertEquals("Annual leave", page.request.typeName)
        assertEquals(3.0, page.request.days, 0.0)
        assertEquals("Which days exactly?", page.request.latestQuestion()?.text)
        assertEquals("14 to 16", page.request.latestReplyAfterQuestion()?.text)
        assertTrue(page.canReply)
        assertFalse(page.canDecide)
        val unanswered = LeaveDetailPage.parse(
            leaveBody(thread = """[{"kind":"question","text":"Why?"}]"""), org).request
        assertEquals("Why?", unanswered.latestQuestion()?.text)
        assertNull(unanswered.latestReplyAfterQuestion())
    }

    @Test fun aLeaveThreadEntryMustSayWhetherItIsAQuestionOrAReply() {
        assertThrows(IllegalArgumentException::class.java) {
            LeaveDetailPage.parse(leaveBody(thread = """[{"kind":"note","text":"hello"}]"""), org)
        }
        assertThrows(IllegalArgumentException::class.java) {
            LeaveDetailPage.parse(leaveBody(thread = """[{"kind":"reply","text":"  "}]"""), org)
        }
        assertThrows(IllegalArgumentException::class.java) {
            LeaveDetailPage.parse(leaveBody(status = "escalated"), org)
        }
    }

    @Test fun everyLeaveWriteSaysWhatItNeedsBeforeItIsSent() {
        assertEquals(0, leaveActionError(LeaveAction.Approve, ""))
        assertEquals(R.string.mobile_req_note_required, leaveActionError(LeaveAction.Decline, "  "))
        assertEquals(R.string.mobile_req_question_required, leaveActionError(LeaveAction.Ask, ""))
        assertEquals(R.string.mobile_req_reply_required, leaveActionError(LeaveAction.Reply, ""))
        assertEquals(R.string.mobile_req_note_long,
            leaveActionError(LeaveAction.Decline, "x".repeat(MOBILE_REQUEST_MESSAGE_MAX + 1)))
        assertEquals(0, leaveActionError(LeaveAction.Decline, "not enough balance"))
    }

    @Test fun theDecisionBodyMatchesTheRoute() {
        assertEquals("approve", JSONObject(leaveDecisionBody(LeaveAction.Approve, " ")).getString("decision"))
        assertFalse(JSONObject(leaveDecisionBody(LeaveAction.Approve, "")).has("note"))
        val decline = JSONObject(leaveDecisionBody(LeaveAction.Decline, "  clash  "))
        assertEquals("decline", decline.getString("decision"))
        assertEquals("clash", decline.getString("note"))
        val ask = JSONObject(leaveDecisionBody(LeaveAction.Ask, "which days?"))
        assertEquals("ask", ask.getString("decision"))
        assertEquals("which days?", ask.getString("note"))
        assertThrows(IllegalArgumentException::class.java) {
            leaveDecisionBody(LeaveAction.Decline, "")
        }
        assertThrows(IllegalArgumentException::class.java) {
            leaveDecisionBody(LeaveAction.Cancel, "why not")
        }
        val reply = JSONObject(leaveMessageBody(LeaveAction.Reply, " 14 to 16 "))
        assertEquals("reply", reply.getString("action"))
        assertEquals("14 to 16", reply.getString("message"))
    }

    /* ── the history ────────────────────────────────────────────────────────────────────────── */

    @Test fun theHistoryQueryCarriesOnlyWhatThePersonChose() {
        assertEquals("", LeaveHistoryQuery().toQuery())
        val query = LeaveHistoryQuery(employeeId = "e 1", status = "approved", from = "2026-01-01",
            cursor = "abc/def").toQuery()
        assertTrue(query.startsWith("?"))
        assertTrue(query.contains("employeeId=e+1"))
        assertTrue(query.contains("status=approved"))
        assertTrue(query.contains("from=2026-01-01"))
        assertTrue(query.contains("cursor=abc%2Fdef"))
        assertFalse(query.contains("typeId"))
        assertTrue(LeaveHistoryQuery(from = "2026-02-01", to = "2026-01-01").rangeInvalid)
        assertFalse(LeaveHistoryQuery(from = "2026-01-01", to = "2026-02-01").rangeInvalid)
    }

    @Test fun aHistoryPageParsesItsRowsAndItsFilterOptions() {
        val body = """{"orgId":"$org",
          "rows":[{"id":"$leaveId","employeeName":"Nour","typeName":"Annual leave",
                   "startDate":"2026-09-14","endDate":"2026-09-16","days":3.0,"status":"approved"}],
          "nextCursor":"page-2","total":31,
          "employees":[{"id":"emp-1","name":"Nour"}],"types":[{"id":"type-1","name":"Annual leave"}]}"""
        val page = LeaveHistoryPage.parse(body, org)
        assertEquals(1, page.rows.size)
        assertEquals("page-2", page.nextCursor)
        assertEquals(31, page.total)
        assertEquals("emp-1", page.employees.single().id)
        assertEquals("type-1", page.types.single().id)
        assertThrows(IllegalArgumentException::class.java) {
            LeaveHistoryPage.parse(body.replace("\"status\":\"approved\"", "\"status\":\"pending\""), org)
        }
    }

    /* ── one payroll request ────────────────────────────────────────────────────────────────── */

    private val payrollBody = """{"orgId":"$org","request":{"id":"$payrollId","employeeName":"Nour Hassan",
      "role":"Designer","code":"EMP-14","period":"2026-11","category":"deduction","status":"pending",
      "superseded":false,"currency":"EGP",
      "messages":[{"id":"m1","action":"ask","message":"Why is the tax higher?","at":"2026-12-02T10:00:00Z"}],
      "slip":{"earnings":[{"label":"Basic","amount":12000.0}],
              "deductions":[{"label":"Tax","amount":900.0}],
              "gross":12000.0,"deductionsTotal":900.0,"net":11100.0}},
      "canReply":true}"""

    @Test fun onePayrollRequestCarriesItsThreadAndItsSlip() {
        val request = PayrollRequest.parse(payrollBody, org)
        assertEquals("Nour Hassan", request.employeeName)
        assertEquals("2026-11", request.period)
        assertEquals("deduction", request.category)
        assertEquals(1, request.messages.size)
        assertFalse(request.messages.single().fromHr)
        assertEquals("Basic", request.earnings.single().label)
        assertEquals(900.0, request.deductionsTotal, 0.0)
        assertEquals(11100.0, request.net, 0.0)
        assertTrue(request.canReply)
        assertEquals(R.string.mobile_pay_req_cat_deduction, payrollCategoryLabel(request.category))
        assertEquals("Nour", firstNameOf(request.employeeName))
        assertEquals(R.string.mobile_pay_req_pending, payrollStatusLabel(request.status))
    }

    @Test fun aPayrollReplyIsAThreadMessageAndNeverEmpty() {
        val reply = JSONObject(payrollReplyBody(false, " Checking with finance "))
        assertEquals("reply", reply.getString("action"))
        assertEquals("Checking with finance", reply.getString("message"))
        assertEquals("resolve", JSONObject(payrollReplyBody(true, "Done")).getString("action"))
        assertThrows(IllegalArgumentException::class.java) { payrollReplyBody(false, " ") }
        assertThrows(IllegalArgumentException::class.java) { PayrollRequest.parse(payrollBody, "other") }
    }

    /* ── attendance requests ───────────────────────────────────────────────────────────────── */

    @Test fun attendanceRequestsAreReadInTheAttendanceDomainsOwnShape() {
        val body = """{"orgId":"$org","requests":[
          {"correctionId":"$attendanceId","kind":"in","time":"09:12","date":"2026-12-14",
           "status":"more_info","reason":"I was at the client","question":"Which door?",
           "decisionNote":null,"decidedAt":null,"employeeId":"emp-1","employeeName":"Omar"}]}"""
        val page = AttendanceRequestsPage.parse(body, org)
        val row = page.rows.single()
        assertEquals(attendanceId, row.id)
        assertEquals("in", row.kind)
        assertEquals("I was at the client", row.reason)
        assertEquals("Which door?", row.question)
        assertEquals("Omar", row.employeeName)
        assertEquals(R.string.mobile_att_req_more_info, attendanceRequestStatusLabel(row.status))
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceRequestsPage.parse(body.replace("\"kind\":\"in\"", "\"kind\":\"break\""), org)
        }
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceRequestsPage.parse(body, "other-org")
        }
    }

    /* ── one of Dina's approvals ───────────────────────────────────────────────────────────── */

    private val approvalBody = """{"orgId":"$org","userId":"$user","request":{"id":"conf-1",
      "action":"payroll.run.pay","risk":"critical","requestedAt":"2026-12-19T08:00:00Z","status":"waiting",
      "summary":"Pay November","changes":[{"field":"Net total","before":"0","after":"182000"}],
      "consequences":"Money leaves the account."},"canConfirm":true}"""

    @Test fun oneApprovalCarriesWhatItWouldChange() {
        val approval = DinaApproval.parse(approvalBody, org, user)
        assertEquals("payroll.run.pay", approval.action)
        assertEquals("critical", approval.risk)
        assertEquals("Net total", approval.changes.single().field)
        assertEquals("182000", approval.changes.single().after)
        assertTrue(approval.canConfirm)
        assertThrows(IllegalArgumentException::class.java) {
            DinaApproval.parse(approvalBody, org, "another-user")
        }
        assertThrows(IllegalArgumentException::class.java) {
            DinaApproval.parse(approvalBody.replace("\"critical\"", "\"catastrophic\""), org, user)
        }
    }

    @Test fun anApprovalIsAnsweredYesOrNoAndNoIsAlwaysExplained() {
        assertEquals("approve", JSONObject(approvalDecisionBody(ApprovalAction.Approve, "")).getString("decision"))
        val decline = JSONObject(approvalDecisionBody(ApprovalAction.Decline, " not this run "))
        assertEquals("decline", decline.getString("decision"))
        assertEquals("not this run", decline.getString("note"))
        assertEquals(R.string.mobile_req_note_required, approvalActionError(ApprovalAction.Decline, ""))
        assertEquals(0, approvalActionError(ApprovalAction.Approve, ""))
        /* There is no "ask" path on any surface, so there is no such decision to send. */
        assertEquals(2, ApprovalAction.values().size)
    }
}
