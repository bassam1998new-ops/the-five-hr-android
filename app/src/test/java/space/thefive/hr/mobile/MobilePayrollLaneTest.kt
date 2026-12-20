package space.thefive.hr.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.json.JSONObject
import org.junit.Test
import space.thefive.hr.R

/* The payroll lane's own test: the model the screens draw, the escape out of a stuck run, and the
 * parsers that stand between the server's JSON and a person's money. Nothing here touches Android. */
class MobilePayrollLaneTest {
    private val org = "org-1"
    private val runId = "11111111-2222-4333-8444-555555555555"

    private fun block(id: String, fix: String, severity: String = "blocker", step: String = "earnings") =
        """{"id":"$id","step":"$step","severity":"$severity","title":"$id title","description":"$id body",""" +
            """"fix":"$fix","affectedEmployeeIds":["e1","e2"],"requiresAcknowledgement":false}"""

    private fun runJson(status: String, blocks: String, itemCount: Int = 2, checked: Boolean = true): String =
        """{"orgId":"$org","currency":"EGP","checked":$checked,"canProceed":false,"complete":false,""" +
            """"current":"earnings","canManage":true,"steps":[{"key":"employees","state":"done"},""" +
            """{"key":"earnings","state":"current"}],"blocks":[$blocks],""" +
            """"run":{"id":"$runId","companyName":"Acme","period":"2026-12","status":"$status",""" +
            """"itemCount":$itemCount,"headcount":2,"gross":20000,"net":17000,"employerCost":23000,""" +
            """"currency":"EGP","paidAt":null},""" +
            """"items":[{"id":"item-1","employeeId":"e1","name":"Mona","net":9000,"delivery":"sent"},""" +
            """{"id":"item-2","employeeId":"e2","name":"Ali","net":8000,"delivery":"failed"}]}"""

    // ── the five steps over four statuses ──────────────────────────────────────────────────────
    @Test fun aDraftWithNoPayslipsIsOnEmployees() {
        assertEquals(PayrollStep.Employees, payrollStepOf(PayrollRunStatus.Draft, 0))
        assertEquals(PayrollStep.Earnings, payrollStepOf(PayrollRunStatus.Draft, 3))
        assertEquals(PayrollStep.Review, payrollStepOf(PayrollRunStatus.Reviewed, 3))
        assertEquals(PayrollStep.Approve, payrollStepOf(PayrollRunStatus.Approved, 3))
        assertEquals(PayrollStep.Pay, payrollStepOf(PayrollRunStatus.Paid, 3))
        assertEquals(1, payrollStepOrdinal(PayrollStep.Employees))
        assertEquals(5, payrollStepOrdinal(PayrollStep.Pay))
    }

    @Test fun anUnknownStatusIsNotGuessedAt() {
        assertNull(PayrollRunStatus.parse("reopened"))
        assertNull(PayrollRunStatus.parse(null))
        assertEquals(PayrollRunStatus.Draft, PayrollRunStatus.parse("draft"))
    }

    // ── the way out of a run that cannot move ──────────────────────────────────────────────────
    @Test fun aPaidRunHasNoWayBack() {
        val run = PayrollLaneJson.run(runJson("paid", block("stale_calculation", "recalculate")), org, runId)
        assertEquals(PayrollEscapeKind.Final, payrollEscape(run))
        assertTrue(run.status.isFinal)
        assertFalse(run.status.mayReopen)
    }

    @Test fun checksThatWereNotReadAreNeverAnAllClear() {
        val run = PayrollLaneJson.run(runJson("draft", "", checked = false), org, runId)
        assertEquals(PayrollEscapeKind.NotChecked, payrollEscape(run))
    }

    @Test fun aCleanRunOffersNothingButItsOwnNextStep() {
        val run = PayrollLaneJson.run(runJson("draft", ""), org, runId)
        assertEquals(PayrollEscapeKind.None, payrollEscape(run))
        assertFalse(run.stuck)
    }

    @Test fun aDraftWithADraftOnlyFixRecalculates() {
        val run = PayrollLaneJson.run(runJson("draft", block("missing_basic_salary", "employee")), org, runId)
        assertEquals(PayrollEscapeKind.Recalculate, payrollEscape(run))
        assertTrue(run.stuck)
    }

    /* THE TRAP THIS LANE EXISTS FOR. A reviewed run carrying a check whose fix changes the run's
     * inputs has no way forward on the web: the fix needs a draft and nothing offers the way back.
     * The phone answers Reopen, and the screen draws the button. */
    @Test fun aReviewedRunWithADraftOnlyFixIsReopenedNotLeftStuck() {
        val run = PayrollLaneJson.run(runJson("reviewed", block("stale_calculation", "recalculate")), org, runId)
        assertEquals(PayrollEscapeKind.Reopen, payrollEscape(run))
        assertTrue(run.stuck)
        assertEquals(PayrollEscapeKind.Reopen, payrollEscape(PayrollRunStatus.Approved, true,
            listOf(PayrollBlock("a", PayrollStep.Earnings, true, "t", null, PayrollFixKind.Attendance, emptyList(), false))))
    }

    @Test fun aBlockerSomebodyElseOwnsIsNamedNotButtoned() {
        val run = PayrollLaneJson.run(runJson("approved", block("missing_bank_account_pay", "payment_method")), org, runId)
        assertEquals(PayrollEscapeKind.AskManager, payrollEscape(run))
        assertEquals(PayrollEscapeKind.AskManager, payrollEscape(PayrollRunStatus.Reviewed, true,
            listOf(PayrollBlock("a", PayrollStep.Approve, true, "t", null, PayrollFixKind.Permission, emptyList(), false))))
    }

    @Test fun aWarningAloneBlocksNothing() {
        val run = PayrollLaneJson.run(runJson("draft", block("zero_net", "permission", severity = "warning")), org, runId)
        assertTrue(run.blockers.isEmpty())
        assertEquals(1, run.warnings.size)
        assertEquals(PayrollEscapeKind.None, payrollEscape(run))
    }

    @Test fun onlyInputChangingFixesNeedADraft() {
        assertTrue(PayrollFixKind.Recalculate.draftOnly)
        assertTrue(PayrollFixKind.EmployeeRecord.draftOnly)
        assertTrue(PayrollFixKind.Attendance.draftOnly)
        assertFalse(PayrollFixKind.PaymentMethod.draftOnly)
        assertFalse(PayrollFixKind.Permission.draftOnly)
        assertFalse(PayrollFixKind.System.draftOnly)
        assertEquals(PayrollFixKind.Unknown, PayrollFixKind.parse("something_new"))
    }

    // ── one run, read ─────────────────────────────────────────────────────────────────────────
    @Test fun aRunCarriesWhatTheServerSentAndNothingItDidNot() {
        val run = PayrollLaneJson.run(runJson("approved",
            block("missing_bank_account_pay", "payment_method") + "," +
                block("zero_net_review", "permission", severity = "warning")), org, runId)
        assertEquals(PayrollRunStatus.Approved, run.status)
        assertEquals(PayrollStep.Earnings, run.current)
        assertEquals(20000.0, run.gross!!, 0.001)
        assertEquals(17000.0, run.net!!, 0.001)
        assertEquals(23000.0, run.employerCost!!, 0.001)
        assertEquals("EGP", run.currency)
        assertEquals(1, run.blockers.size)
        assertEquals("missing_bank_account_pay", run.blockers.first().id)
        assertEquals(listOf("e1", "e2"), run.blockers.first().affected)
        assertEquals(PayrollDelivery.Sent, run.items[0].delivery)
        assertEquals(PayrollDelivery.Failed, run.items[1].delivery)
        assertTrue(run.canManage)
    }

    @Test fun aRunFromAnotherWorkspaceIsRefused() {
        assertThrows(IllegalArgumentException::class.java) {
            PayrollLaneJson.run(runJson("draft", "").replace("\"orgId\":\"$org\"", "\"orgId\":\"other\""), org, runId)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PayrollLaneJson.run(runJson("draft", ""), org, "99999999-2222-4333-8444-555555555555")
        }
    }

    @Test fun missingAmountsStayMissingInsteadOfBecomingZero() {
        val body = """{"orgId":"$org","currency":"EGP","run":{"id":"$runId","period":"2026-12","status":"draft",""" +
            """"itemCount":0,"net":null,"gross":null,"employerCost":null}}"""
        val run = PayrollLaneJson.run(body, org, runId)
        assertNull(run.net)
        assertNull(run.gross)
        assertEquals("\u2014", payrollMoney(run.net, run.currency))
    }

    // ── delivery ──────────────────────────────────────────────────────────────────────────────
    @Test fun everyDeliveryStateIsDrawnAndAnUnknownOneIsNotSent() {
        assertEquals(PayrollDelivery.Sent, PayrollDelivery.parse("sent"))
        assertEquals(PayrollDelivery.Failed, PayrollDelivery.parse("failed"))
        assertEquals(PayrollDelivery.Skipped, PayrollDelivery.parse("skipped"))
        assertEquals(PayrollDelivery.Pending, PayrollDelivery.parse("pending"))
        assertEquals(PayrollDelivery.Pending, PayrollDelivery.parse(null))
        assertEquals(PayrollDelivery.Pending, PayrollDelivery.parse("bounced"))
    }

    // ── the home ──────────────────────────────────────────────────────────────────────────────
    @Test fun theHomeDrawsTheRunBeingPreparedAndWhatWasPaid() {
        val body = """{"orgId":"$org","period":"2026-12","currency":"EGP","canManage":true,""" +
            """"company":{"id":"c1","name":"Acme","payDay":28,"nextPayDate":"2026-12-28"},""" +
            """"kpis":{"employees":12,"netThisMonth":51000.5,"paidRunsThisMonth":1},""" +
            """"nextRun":{"id":"$runId","period":"2026-12","status":"draft","itemCount":12,"headcount":12,""" +
            """"net":51000.5,"currency":"EGP","paidAt":null,"checked":true,""" +
            """"blocks":[${block("missing_basic_salary", "employee")}]},""" +
            """"recentRuns":[{"id":"22222222-2222-4333-8444-555555555555","period":"2026-11","status":"paid",""" +
            """"itemCount":12,"headcount":12,"net":50000,"currency":"EGP","paidAt":"2026-11-28",""" +
            """"delivery":{"sent":10,"failed":1,"skipped":1,"pending":0}}]}"""
        val home = PayrollLaneJson.home(body, org)
        assertEquals("Acme", home.companyName)
        assertEquals(28, home.payDay)
        assertEquals("2026-12-28", home.payDate)
        assertEquals(12, home.employees)
        assertEquals(51000.5, home.netThisMonth!!, 0.001)
        assertEquals(1, home.paidRunsThisMonth)
        assertEquals(PayrollRunStatus.Draft, home.nextRun!!.status)
        assertEquals(PayrollStep.Earnings, home.nextRun!!.step)
        assertTrue(home.nextRunChecked)
        assertEquals(1, home.nextRunBlockers.size)
        assertEquals(1, home.recentRuns.size)
        val delivery = home.recentRuns.first().delivery!!
        assertEquals(10, delivery.sent)
        assertEquals(1, delivery.failed)
        assertEquals(12, delivery.total)
    }

    @Test fun aHomeWithNoRunSaysSoInsteadOfInventingOne() {
        val body = """{"orgId":"$org","period":"2026-12","currency":"EGP","nextRun":null,"recentRuns":[]}"""
        val home = PayrollLaneJson.home(body, org)
        assertNull(home.nextRun)
        assertTrue(home.recentRuns.isEmpty())
        assertNull(home.employees)
        assertFalse(home.canManage)
    }

    // ── people on payroll ────────────────────────────────────────────────────────────────────
    @Test fun aPersonOnPayrollKeepsAMissingSalaryMissing() {
        val body = """{"orgId":"$org","page":1,"hasMore":true,"rows":[""" +
            """{"id":"e1","name":"Mona","jobTitle":"Designer","branch":"Cairo","basicSalary":9000,""" +
            """"currency":"EGP","payMethod":"bank","hasBankAccount":true,"active":true},""" +
            """{"id":"e2","name":"Ali","basicSalary":null,"payMethod":"bank","hasBankAccount":false}]}"""
        val page = PayrollLaneJson.employees(body, org)
        assertEquals(2, page.rows.size)
        assertTrue(page.hasMore)
        assertEquals(9000.0, page.rows[0].basicSalary!!, 0.001)
        assertNull(page.rows[1].basicSalary)
        assertFalse(page.rows[1].hasBankAccount)
    }

    @Test fun aProfileMasksTheAccountAndTheNationalId() {
        val body = """{"orgId":"$org","employee":{"id":"e1","name":"Mona","basicSalary":9000,"currency":"EGP",""" +
            """"payMethod":"bank","bankName":"CIB","bankAccount":"12345678901234","nationalId":"29809181234567",""" +
            """"calcMethod":"monthly","earnings":[{"label":"Housing","amount":1500,"taxable":false}],""" +
            """"deductions":[{"label":"Tax","amount":300}]}}"""
        val person = PayrollLaneJson.employee(body, org, "e1")
        assertEquals("CIB", person.bankName)
        assertEquals("\u2022\u2022\u2022\u2022 1234", maskAccount(person.bankAccount!!))
        assertEquals("\u2022\u2022\u2022\u2022 4567", maskNationalId(person.nationalId!!))
        assertEquals(1, person.earnings.size)
        assertEquals(1500.0, person.earnings[0].amount!!, 0.001)
        assertEquals(1, person.deductions.size)
        assertEquals(R.string.payroll_lane_calc_monthly, payrollCalcLabel(person.calcMethod))
        assertEquals(R.string.payroll_lane_pay_method_bank, payrollPayMethodLabel(person.payMethod))
    }

    @Test fun aShortAccountIsFullyMasked() {
        assertEquals("\u2022\u2022\u2022\u2022", maskAccount("123"))
        assertEquals("\u2022\u2022\u2022\u2022", maskAccount("5678"))
        assertEquals("\u2022\u2022\u2022\u2022 9012", maskAccount("123456789012"))
    }

    // ── settings ─────────────────────────────────────────────────────────────────────────────
    @Test fun settingsComeBackAsAnEditableDraft() {
        val body = """{"orgId":"$org","currency":"EGP","canManage":true,""" +
            """"company":{"id":"c1","name":"Acme","payDay":28,"payWeekendRule":"next","calcMode":"statutory",""" +
            """"workingDaysBasis":"26","dailyHours":8,"requiredMonthlyHours":null,"contactName":"HR",""" +
            """"contactEmail":"hr@acme.test","attendanceSource":"checkin"},"workspace":{"dualApproval":true}}"""
        val settings = PayrollLaneJson.settings(body, org)
        assertEquals(28, settings.payDay)
        assertEquals("next", settings.payWeekendRule)
        assertEquals("statutory", settings.calcMode)
        assertEquals(true, settings.dualApproval)
        assertTrue(settings.canManage)
        val draft = PayrollSettingsDraft.of(settings)
        assertEquals("28", draft.payDay)
        assertEquals("8", draft.dailyHours)
        assertEquals("", draft.requiredMonthlyHours)
        assertNull(draft.problem)
    }

    @Test fun aSettingsDraftRefusesWhatTheServerWould() {
        val good = PayrollSettingsDraft("28", "previous", "simple", "30", "8", "", "HR", "hr@acme.test")
        assertNull(good.problem)
        assertEquals("pay_day", good.copy(payDay = "32").problem)
        assertEquals("pay_day", good.copy(payDay = "0").problem)
        assertEquals("daily_hours", good.copy(dailyHours = "0").problem)
        assertEquals("daily_hours", good.copy(dailyHours = "30").problem)
        assertEquals("daily_hours", good.copy(dailyHours = "").problem)
        assertEquals("required_hours", good.copy(requiredMonthlyHours = "-5").problem)
        assertEquals("contact_email", good.copy(contactEmail = "hr@").problem)
        assertEquals("calc_mode", good.copy(calcMode = "guess").problem)
        assertEquals("working_days", good.copy(workingDaysBasis = "31").problem)
        assertEquals("weekend_rule", good.copy(weekendRule = "whenever").problem)
    }

    @Test fun aSettingsDraftSendsOnlyWhatWasEntered() {
        val draft = PayrollSettingsDraft("28", "next", "simple", "actual", "7.5", "160", " HR ", "hr@acme.test")
        val json = JSONObject(draft.toJson())
        assertEquals(28, json.getInt("payDay"))
        assertEquals("next", json.getString("payWeekendRule"))
        assertEquals("actual", json.getString("workingDaysBasis"))
        assertEquals(7.5, json.getDouble("dailyHours"), 0.0001)
        assertEquals(160.0, json.getDouble("requiredMonthlyHours"), 0.0001)
        assertEquals("HR", json.getString("contactName"))
        val without = JSONObject(draft.copy(payDay = "", requiredMonthlyHours = "").toJson())
        assertFalse(without.has("payDay"))
        assertFalse(without.has("requiredMonthlyHours"))
    }

    // ── payslips of a month ───────────────────────────────────────────────────────────────────
    @Test fun everyPayslipOfAMonthCarriesItsDelivery() {
        val body = """{"orgId":"$org","currency":"EGP","canManage":true,""" +
            """"runs":[{"id":"$runId","period":"2026-12"},{"id":"22222222-2222-4333-8444-555555555555","period":"2026-11"}],""" +
            """"run":{"id":"$runId","status":"paid"},"rows":[""" +
            """{"id":"item-1","name":"Mona","net":9000,"delivery":"sent","emailedAt":"2026-12-28T09:00:00Z"},""" +
            """{"id":"item-2","name":"Ali","net":8000,"delivery":"skipped","emailedAt":null}]}"""
        val page = PayrollLaneJson.payslips(body, org)
        assertEquals("EGP", page.currency)
        assertEquals(2, page.runs.size)
        assertEquals(runId, page.runId)
        assertEquals(PayrollRunStatus.Paid, page.runStatus)
        assertEquals(PayrollDelivery.Sent, page.rows[0].delivery)
        assertEquals(PayrollDelivery.Skipped, page.rows[1].delivery)
        assertNull(page.rows[1].emailedAt)
    }

    // ── resending one payslip ────────────────────────────────────────────────────────────────
    @Test fun aResendCarriesTheOneAddressItShowed() {
        val json = JSONObject(resendBody("item-2", "ali@acme.test"))
        val list = json.getJSONArray("recipients")
        assertEquals(1, list.length())
        assertEquals("item-2", list.getJSONObject(0).getString("itemId"))
        assertEquals("ali@acme.test", list.getJSONObject(0).getString("email"))
    }

    @Test fun aResendWithoutAnAddressIsNeverSent() {
        assertThrows(IllegalArgumentException::class.java) { resendBody("item-2", "") }
        assertThrows(IllegalArgumentException::class.java) { resendBody("item-2", "   ") }
        assertThrows(IllegalArgumentException::class.java) { resendBody("", "ali@acme.test") }
    }

    @Test fun theAddressOfferedForAPayslipIsTheOneTheRunListed() {
        val body = """{"orgId":"$org","runId":"$runId","status":"paid",""" +
            """"choices":["now"],"recipients":[""" +
            """{"itemId":"item-1","employeeId":"e1","name":"Mona","email":"mona@acme.test",""" +
            """"emailStatus":"sent","hasAddress":true},""" +
            """{"itemId":"item-2","employeeId":"e2","name":"Ali","email":null,""" +
            """"emailStatus":"skipped","hasAddress":false}]}"""
        val release = PayrollLaneJson.release(body, org, runId)
        assertEquals("mona@acme.test", release.addressFor("item-1"))
        assertNull(release.addressFor("item-2"))
        assertNull(release.addressFor("item-9"))
    }


    // ── the release step ─────────────────────────────────────────────────────────────────────
    @Test fun aReleasePlanSaysWhoGetsTheEmailAndWhichChoicesAreOffered() {
        val body = """{"orgId":"$org","runId":"$runId","status":"reviewed",""" +
            """"choices":["now","scheduled","remind"],"scheduleAccess":true,""" +
            """"plan":{"choice":"scheduled","state":"pending","dueAt":"2026-12-28","releasedAt":null},""" +
            """"recipients":[""" +
            """{"itemId":"item-1","employeeId":"e1","name":"Mona","email":"mona@acme.test",""" +
            """"emailStatus":"pending","hasAddress":true},""" +
            """{"itemId":"item-2","employeeId":"e2","name":"Ali","email":null,""" +
            """"emailStatus":"skipped","hasAddress":false}]}"""
        val release = PayrollLaneJson.release(body, org, runId)
        assertEquals(PayrollRunStatus.Reviewed, release.status)
        assertTrue(release.scheduleAccess)
        assertEquals(listOf(PayrollReleaseChoice.Now, PayrollReleaseChoice.Scheduled, PayrollReleaseChoice.Remind),
            release.choices)
        assertEquals(PayrollReleaseChoice.Scheduled, release.choice)
        assertEquals("pending", release.planState)
        assertEquals("2026-12-28", release.dueAt)
        assertEquals(2, release.recipients.size)
        assertEquals(1, release.emailing.size)
        assertEquals("mona@acme.test", release.emailing[0].email)
        assertEquals(1, release.missing.size)
        assertEquals(PayrollDelivery.Skipped, release.missing[0].delivery)
    }

    @Test fun onlyTheChoicesTheServerOfferedAreDrawn() {
        val body = """{"orgId":"$org","runId":"$runId","status":"reviewed","choices":["now","remind"],""" +
            """"scheduleAccess":false,"plan":null,"recipients":[]}"""
        val release = PayrollLaneJson.release(body, org, runId)
        assertEquals(listOf(PayrollReleaseChoice.Now, PayrollReleaseChoice.Remind), release.choices)
        assertFalse(release.scheduleAccess)
        assertNull(release.choice)
        assertNull(release.planState)
        assertTrue(release.emailing.isEmpty())
    }

    @Test fun aReleasePlanForAnotherRunIsRefused() {
        val body = """{"orgId":"$org","runId":"99999999-2222-4333-8444-555555555555","status":"reviewed",""" +
            """"choices":["now"],"recipients":[]}"""
        assertThrows(IllegalArgumentException::class.java) { PayrollLaneJson.release(body, org, runId) }
    }

    @Test fun anApprovalCarriesTheChoiceAndExactlyWhoWasShown() {
        val people = listOf(
            PayrollReleaseRecipient("item-1", "e1", "Mona", "mona@acme.test", PayrollDelivery.Pending, true),
            PayrollReleaseRecipient("item-2", "e2", "Ali", null, PayrollDelivery.Skipped, false),
        )
        val json = JSONObject(approveBody(listOf("missing_bank_account_pay"), PayrollReleaseChoice.Now, null, people))
        assertEquals("now", json.getString("choice"))
        assertFalse(json.has("dueAt"))
        assertEquals(1, json.getJSONArray("recipients").length())
        val only = json.getJSONArray("recipients").getJSONObject(0)
        assertEquals("item-1", only.getString("itemId"))
        assertEquals("mona@acme.test", only.getString("email"))
        assertEquals(1, json.getJSONArray("acknowledged").length())
    }

    @Test fun aScheduledApprovalCarriesTheDay() {
        val json = JSONObject(approveBody(emptyList(), PayrollReleaseChoice.Scheduled, "2026-12-28", emptyList()))
        assertEquals("scheduled", json.getString("choice"))
        assertEquals("2026-12-28", json.getString("dueAt"))
        assertEquals(0, json.getJSONArray("recipients").length())
        val remind = JSONObject(approveBody(emptyList(), PayrollReleaseChoice.Remind, null, emptyList()))
        assertEquals("remind", remind.getString("choice"))
        assertFalse(remind.has("dueAt"))
    }

    // ── the run's own transitions ─────────────────────────────────────────────────────────────
    @Test fun anActionBodyCarriesOnlyTheChecksThatWereAcknowledged() {
        assertEquals("{}", PayrollRunAction.Approve.body(emptyList()))
        val json = JSONObject(PayrollRunAction.Pay.body(listOf("missing_bank_account_pay")))
        assertEquals(1, json.getJSONArray("acknowledged").length())
        assertEquals("missing_bank_account_pay", json.getJSONArray("acknowledged").getString(0))
        assertEquals("reopen", PayrollRunAction.Reopen.wire)
        assertEquals("xlsx", PayrollExport.Sheet.extension)
    }

    @Test fun aHistoryPageKnowsWhetherThereIsMore() {
        val body = """{"orgId":"$org","currency":"EGP","page":2,"hasMore":false,"rows":[""" +
            """{"id":"$runId","period":"2026-10","status":"paid","itemCount":3,"headcount":3,"net":20000}]}"""
        val page = PayrollLaneJson.history(body, org)
        assertEquals(2, page.page)
        assertFalse(page.hasMore)
        assertEquals(PayrollRunStatus.Paid, page.rows[0].status)
        assertEquals(PayrollStep.Pay, page.rows[0].step)
    }
}
