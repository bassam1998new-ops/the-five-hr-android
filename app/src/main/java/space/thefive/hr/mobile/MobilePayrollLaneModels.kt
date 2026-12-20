package space.thefive.hr.mobile

import org.json.JSONArray
import org.json.JSONObject

/* Payroll for the people who run it, on the phone.
 *
 * The web app draws a run as five steps over four statuses (lib/payroll/run-state.ts):
 *
 *   Employees -> Earnings -> Review -> Approve -> Pay
 *   draft                    -> reviewed -> approved -> paid
 *
 * Every screen in this lane is built on that model, and every model here is parsed from what the
 * server sent. Nothing is computed into a number a person reads: the totals, the delivery counts and
 * the blockers are the server's, and a missing one is `null`, never a nought.
 *
 * THE ONE THING THIS LANE ADDS TO THE WEB. The web can leave a run standing on a blocker whose only
 * fix belongs to the draft, on a run that is no longer a draft. Nothing on that screen offers the way
 * back to draft, so the run is stuck. `payrollEscape` below answers that question once, for the
 * screen to draw: reopen it, recalculate it, or say plainly who has to act. See
 * `MobilePayrollRun.kt` for the words.
 */

internal enum class PayrollRunStatus {
    Draft, Reviewed, Approved, Paid;

    val isFinal: Boolean get() = this == Paid
    val mayReopen: Boolean get() = this == Reviewed || this == Approved

    companion object {
        fun parse(raw: String?): PayrollRunStatus? = when (raw) {
            "draft" -> Draft
            "reviewed" -> Reviewed
            "approved" -> Approved
            "paid" -> Paid
            else -> null
        }
    }
}

/** The five steps, in the order the web draws them. */
internal enum class PayrollStep {
    Employees, Earnings, Review, Approve, Pay;

    companion object {
        fun parse(raw: String?): PayrollStep? = when (raw) {
            "employees" -> Employees
            "earnings" -> Earnings
            "review" -> Review
            "approve" -> Approve
            "pay" -> Pay
            else -> null
        }
    }
}

/** A draft with no payslips is still on Employees; with payslips it is on Earnings. A reviewed run
 *  has items by definition, so the status alone decides. Anything unrecognised resolves to the
 *  beginning rather than to a step nobody has reached. */
internal fun payrollStepOf(status: PayrollRunStatus, itemCount: Int): PayrollStep = when (status) {
    PayrollRunStatus.Reviewed -> PayrollStep.Review
    PayrollRunStatus.Approved -> PayrollStep.Approve
    PayrollRunStatus.Paid -> PayrollStep.Pay
    PayrollRunStatus.Draft -> if (itemCount > 0) PayrollStep.Earnings else PayrollStep.Employees
}

/** What applying a fix actually changes. `draftOnly` is the whole reason this lane exists: a fix that
 *  changes the run's inputs can only be made while the run is a draft. */
internal enum class PayrollFixKind {
    Recalculate, EmployeeRecord, Attendance, PaymentMethod, Permission, System, Unknown;

    val draftOnly: Boolean
        get() = this == Recalculate || this == EmployeeRecord || this == Attendance

    companion object {
        fun parse(raw: String?): PayrollFixKind = when (raw) {
            "recalculate" -> Recalculate
            "employee", "employee_record" -> EmployeeRecord
            "attendance" -> Attendance
            "payment_method" -> PaymentMethod
            "permission" -> Permission
            "system" -> System
            else -> Unknown
        }
    }
}

internal data class PayrollBlock(
    val id: String,
    val step: PayrollStep,
    val blocking: Boolean,
    val title: String,
    val description: String?,
    val fix: PayrollFixKind,
    val affected: List<String>,
    val acknowledgement: Boolean,
)

/** How a payslip left the building. Every state is drawn, including the ones at nought: a missing
 *  row would read as "no failures" exactly as loudly as a zero does. */
internal enum class PayrollDelivery { Sent, Failed, Skipped, Pending;

    companion object {
        fun parse(raw: String?): PayrollDelivery = when (raw) {
            "sent" -> Sent
            "failed" -> Failed
            "skipped" -> Skipped
            else -> Pending
        }
    }
}

internal data class PayrollDeliveryCounts(val sent: Int, val failed: Int, val skipped: Int, val pending: Int) {
    val total: Int get() = sent + failed + skipped + pending

    companion object {
        fun parse(row: JSONObject?): PayrollDeliveryCounts? {
            if (row == null) return null
            fun count(key: String) = row.optInt(key, 0).coerceAtLeast(0)
            return PayrollDeliveryCounts(count("sent"), count("failed"), count("skipped"), count("pending"))
        }
    }
}

internal data class PayrollItem(
    val id: String,
    val employeeId: String?,
    val name: String,
    val net: Double?,
    val delivery: PayrollDelivery,
    val emailedAt: String?,
    val payMethod: String?,
    val hasBankAccount: Boolean,
)

internal data class PayrollRunSummary(
    val id: String,
    val companyName: String?,
    val period: String,
    val status: PayrollRunStatus,
    val itemCount: Int,
    val headcount: Int,
    val net: Double?,
    val currency: String,
    val paidAt: String?,
    val delivery: PayrollDeliveryCounts?,
) {
    val step: PayrollStep get() = payrollStepOf(status, itemCount)
}

/** One run, read: where it stands, what is blocking it, and the people on it. */
internal data class PayrollRunDetail(
    val id: String,
    val companyId: String?,
    val companyName: String?,
    val period: String,
    val status: PayrollRunStatus,
    val itemCount: Int,
    val headcount: Int?,
    val gross: Double?,
    val net: Double?,
    val employerCost: Double?,
    val currency: String,
    val paidAt: String?,
    val current: PayrollStep,
    val steps: Map<PayrollStep, String>,
    val checked: Boolean,
    val canProceed: Boolean,
    val complete: Boolean,
    val selfApprovalUnchecked: Boolean,
    val canManage: Boolean,
    val blocks: List<PayrollBlock>,
    val items: List<PayrollItem>,
    val delivery: PayrollDeliveryCounts?,
    val calculationNote: String?,
) {
    val blockers: List<PayrollBlock> get() = blocks.filter { it.blocking }
    val warnings: List<PayrollBlock> get() = blocks.filter { !it.blocking }

    /** True when the run cannot move forward and nothing on this screen can move it. */
    val stuck: Boolean get() = status != PayrollRunStatus.Paid && checked && blockers.isNotEmpty()
}

/** THE WAY OUT OF A RUN THAT CANNOT MOVE.
 *
 *  `None`        nothing is wrong: the next action is the run's own transition.
 *  `Recalculate` the run is a draft and its inputs need recalculating here.
 *  `Reopen`      the run has left draft, and the only fix changes inputs, which a non-draft run
 *                refuses. Reopening is the way back, and the phone offers it.
 *  `AskManager`  what is blocking is somebody else's to fix (a permission, a system failure, a
 *                person's payment method). Saying so is the honest answer, not a button.
 *  `Final`       paid. There is no way back, and the screen says that instead of offering one.
 *  `NotChecked`  the server could not read the signals. Never drawn as an all-clear.
 */
internal enum class PayrollEscapeKind { None, Recalculate, Reopen, AskManager, Final, NotChecked }

internal fun payrollEscape(status: PayrollRunStatus, checked: Boolean, blockers: List<PayrollBlock>): PayrollEscapeKind {
    if (status == PayrollRunStatus.Paid) return PayrollEscapeKind.Final
    if (!checked) return PayrollEscapeKind.NotChecked
    if (blockers.isEmpty()) return PayrollEscapeKind.None
    val draftOnly = blockers.count { it.fix.draftOnly }
    return when {
        status == PayrollRunStatus.Draft && draftOnly > 0 -> PayrollEscapeKind.Recalculate
        status.mayReopen && draftOnly > 0 -> PayrollEscapeKind.Reopen
        else -> PayrollEscapeKind.AskManager
    }
}

internal fun payrollEscape(run: PayrollRunDetail): PayrollEscapeKind =
    payrollEscape(run.status, run.checked, run.blockers)

internal data class PayrollHome(
    val period: String,
    val currency: String,
    val companyName: String?,
    val payDay: Int?,
    val payDate: String?,
    val canManage: Boolean,
    val employees: Int?,
    val netThisMonth: Double?,
    val paidRunsThisMonth: Int?,
    val nextRun: PayrollRunSummary?,
    val nextRunBlocks: List<PayrollBlock>,
    val nextRunChecked: Boolean,
    val recentRuns: List<PayrollRunSummary>,
) {
    val nextRunBlockers: List<PayrollBlock> get() = nextRunBlocks.filter { it.blocking }
}

internal data class PayrollEmployeeRow(
    val id: String,
    val name: String,
    val jobTitle: String?,
    val branch: String?,
    val basicSalary: Double?,
    val currency: String?,
    val payMethod: String?,
    val hasBankAccount: Boolean,
    val active: Boolean,
)

internal data class PayrollEmployeePage(val rows: List<PayrollEmployeeRow>, val page: Int, val hasMore: Boolean)

internal data class PayrollAmount(val label: String, val amount: Double?, val taxable: Boolean)

internal data class PayrollEmployeeProfile(
    val id: String,
    val name: String,
    val jobTitle: String?,
    val branch: String?,
    val basicSalary: Double?,
    val currency: String?,
    val calcMethod: String?,
    val payMethod: String?,
    val bankName: String?,
    val bankAccount: String?,
    val insuranceNo: String?,
    val nationalId: String?,
    val active: Boolean,
    val earnings: List<PayrollAmount>,
    val deductions: List<PayrollAmount>,
)

internal data class PayrollSettings(
    val companyName: String?,
    val currency: String,
    val payDay: Int?,
    val payWeekendRule: String?,
    val calcMode: String?,
    val workingDaysBasis: String?,
    val dailyHours: Double?,
    val requiredMonthlyHours: Double?,
    val contactName: String?,
    val contactEmail: String?,
    val dualApproval: Boolean?,
    val attendanceSource: String?,
    val canManage: Boolean,
)

internal data class PayslipAdminRow(
    val id: String,
    val name: String,
    val net: Double?,
    val delivery: PayrollDelivery,
    val emailedAt: String?,
)

internal data class PayslipAdminPage(
    val runs: List<Pair<String, String>>,
    val currency: String,
    val runId: String?,
    val runStatus: PayrollRunStatus?,
    val rows: List<PayslipAdminRow>,
    val canManage: Boolean,
)

internal data class PayrollHistoryPage(val rows: List<PayrollRunSummary>, val page: Int, val hasMore: Boolean)

/* ─── parsing ────────────────────────────────────────────────────────────────────────────────────
 * Strict about identity (the org id must be the workplace the session selected) and about the two
 * fields every screen draws from (period, status). Tolerant about everything optional: a null is a
 * fact the screen draws as "—", never a zero it invents.
 */

private fun payrollOrgOf(json: JSONObject): String = json.optString("orgId")

private fun payrollText(row: JSONObject, key: String): String? =
    if (!row.has(key) || row.isNull(key)) null else row.optString(key).takeIf { it.isNotBlank() }

private fun payrollNum(row: JSONObject, key: String): Double? =
    if (!row.has(key) || row.isNull(key)) null else row.optDouble(key).takeIf { it.isFinite() }

private fun blockList(rows: JSONArray?): List<PayrollBlock> {
    if (rows == null) return emptyList()
    require(rows.length() <= 200)
    return (0 until rows.length()).mapNotNull { index ->
        val row = rows.optJSONObject(index) ?: return@mapNotNull null
        val title = payrollText(row, "title") ?: return@mapNotNull null
        val affected = row.optJSONArray("affectedEmployeeIds")?.let { ids ->
            (0 until ids.length()).mapNotNull { ids.optString(it).takeIf(String::isNotBlank) }
        } ?: emptyList()
        PayrollBlock(
            id = payrollText(row, "id") ?: title.take(60),
            step = PayrollStep.parse(payrollText(row, "step")) ?: PayrollStep.Earnings,
            blocking = payrollText(row, "severity") != "warning",
            title = title.take(160),
            description = payrollText(row, "description")?.take(400),
            fix = PayrollFixKind.parse(payrollText(row, "fix")),
            affected = affected.take(200),
            acknowledgement = row.optBoolean("requiresAcknowledgement", false),
        )
    }
}

private fun itemList(rows: JSONArray?): List<PayrollItem> {
    if (rows == null) return emptyList()
    require(rows.length() <= 2000)
    return (0 until rows.length()).mapNotNull { index ->
        val row = rows.optJSONObject(index) ?: return@mapNotNull null
        PayrollItem(
            id = payrollText(row, "id") ?: return@mapNotNull null,
            employeeId = payrollText(row, "employeeId"),
            name = payrollText(row, "name") ?: "",
            net = payrollNum(row, "net"),
            delivery = PayrollDelivery.parse(payrollText(row, "delivery")),
            emailedAt = payrollText(row, "emailedAt"),
            payMethod = payrollText(row, "payMethod"),
            hasBankAccount = row.optBoolean("hasBankAccount", false),
        )
    }
}

private fun summary(row: JSONObject, fallbackCurrency: String): PayrollRunSummary? {
    val id = payrollText(row, "id") ?: return null
    val period = payrollText(row, "period") ?: return null
    val status = PayrollRunStatus.parse(payrollText(row, "status")) ?: return null
    return PayrollRunSummary(
        id = id,
        companyName = payrollText(row, "companyName"),
        period = period,
        status = status,
        itemCount = row.optInt("itemCount", 0).coerceAtLeast(0),
        headcount = row.optInt("headcount", 0).coerceAtLeast(0),
        net = payrollNum(row, "net"),
        currency = payrollText(row, "currency") ?: fallbackCurrency,
        paidAt = payrollText(row, "paidAt"),
        delivery = PayrollDeliveryCounts.parse(row.optJSONObject("delivery")),
    )
}

internal object PayrollLaneJson {

    fun home(body: String, workplace: String): PayrollHome {
        val json = JSONObject(body)
        require(payrollOrgOf(json) == workplace) { "payroll_org_mismatch" }
        val period = payrollText(json, "period") ?: error("payroll_period_missing")
        require(mobileMonthPattern.matches(period))
        val currency = payrollText(json, "currency") ?: ""
        val company = json.optJSONObject("company")
        val kpis = json.optJSONObject("kpis")
        val next = json.optJSONObject("nextRun")
        val nextRun = next?.let { summary(it, currency) }
        val nextBlocks = blockList(next?.optJSONArray("blocks"))
        val recent = json.optJSONArray("recentRuns")?.let { rows ->
            require(rows.length() <= 24)
            (0 until rows.length()).mapNotNull { rows.optJSONObject(it)?.let { row -> summary(row, currency) } }
        } ?: emptyList()
        return PayrollHome(
            period = period,
            currency = currency,
            companyName = company?.let { payrollText(it, "name") },
            payDay = company?.let { row -> row.optInt("payDay", 0).takeIf { it in 1..31 } },
            payDate = company?.let { payrollText(it, "nextPayDate") },
            canManage = json.optBoolean("canManage", false),
            employees = kpis?.let { row -> row.optInt("employees", -1).takeIf { it >= 0 } },
            netThisMonth = kpis?.let { payrollNum(it, "netThisMonth") },
            paidRunsThisMonth = kpis?.let { row -> row.optInt("paidRunsThisMonth", -1).takeIf { it >= 0 } },
            nextRun = nextRun,
            nextRunBlocks = nextBlocks,
            nextRunChecked = next?.optBoolean("checked", false) ?: false,
            recentRuns = recent,
        )
    }

    fun run(body: String, workplace: String, expectedId: String): PayrollRunDetail {
        val json = JSONObject(body)
        require(payrollOrgOf(json) == workplace) { "payroll_org_mismatch" }
        val run = json.optJSONObject("run") ?: error("payroll_run_missing")
        val id = payrollText(run, "id") ?: error("payroll_run_missing")
        require(id == expectedId) { "payroll_run_mismatch" }
        val period = payrollText(run, "period") ?: error("payroll_period_missing")
        require(mobileMonthPattern.matches(period))
        val status = PayrollRunStatus.parse(payrollText(run, "status")) ?: error("payroll_status_missing")
        val itemCount = run.optInt("itemCount", 0).coerceAtLeast(0)
        val steps = LinkedHashMap<PayrollStep, String>()
        json.optJSONArray("steps")?.let { rows ->
            for (index in 0 until rows.length()) {
                val row = rows.optJSONObject(index) ?: continue
                val step = PayrollStep.parse(payrollText(row, "key")) ?: continue
                steps[step] = payrollText(row, "state") ?: "todo"
            }
        }
        val current = PayrollStep.parse(payrollText(json, "current")) ?: payrollStepOf(status, itemCount)
        return PayrollRunDetail(
            id = id,
            companyId = payrollText(run, "companyId"),
            companyName = payrollText(run, "companyName"),
            period = period,
            status = status,
            itemCount = itemCount,
            headcount = run.optInt("headcount", -1).takeIf { it >= 0 },
            gross = payrollNum(run, "gross"),
            net = payrollNum(run, "net"),
            employerCost = payrollNum(run, "employerCost"),
            currency = payrollText(run, "currency") ?: payrollText(json, "currency") ?: "",
            paidAt = payrollText(run, "paidAt"),
            current = current,
            steps = steps,
            checked = json.optBoolean("checked", false),
            canProceed = json.optBoolean("canProceed", false),
            complete = json.optBoolean("complete", status == PayrollRunStatus.Paid),
            selfApprovalUnchecked = json.optBoolean("selfApprovalUnchecked", false),
            canManage = json.optBoolean("canManage", false),
            blocks = blockList(json.optJSONArray("blocks")),
            items = itemList(json.optJSONArray("items")),
            delivery = PayrollDeliveryCounts.parse(run.optJSONObject("delivery")),
            calculationNote = payrollText(json, "calculationNote"),
        )
    }

    fun history(body: String, workplace: String): PayrollHistoryPage {
        val json = JSONObject(body)
        require(payrollOrgOf(json) == workplace) { "payroll_org_mismatch" }
        val currency = payrollText(json, "currency") ?: ""
        val rows = json.optJSONArray("rows")?.let { list ->
            require(list.length() <= 100)
            (0 until list.length()).mapNotNull { list.optJSONObject(it)?.let { row -> summary(row, currency) } }
        } ?: emptyList()
        return PayrollHistoryPage(rows, json.optInt("page", 1).coerceAtLeast(1), json.optBoolean("hasMore", false))
    }

    fun employees(body: String, workplace: String): PayrollEmployeePage {
        val json = JSONObject(body)
        require(payrollOrgOf(json) == workplace) { "payroll_org_mismatch" }
        val rows = json.optJSONArray("rows")?.let { list ->
            require(list.length() <= 200)
            (0 until list.length()).mapNotNull { index ->
                val row = list.optJSONObject(index) ?: return@mapNotNull null
                val id = payrollText(row, "id") ?: return@mapNotNull null
                PayrollEmployeeRow(
                    id = id,
                    name = payrollText(row, "name") ?: "",
                    jobTitle = payrollText(row, "jobTitle"),
                    branch = payrollText(row, "branch"),
                    basicSalary = payrollNum(row, "basicSalary"),
                    currency = payrollText(row, "currency"),
                    payMethod = payrollText(row, "payMethod"),
                    hasBankAccount = row.optBoolean("hasBankAccount", false),
                    active = row.optBoolean("active", true),
                )
            }
        } ?: emptyList()
        return PayrollEmployeePage(rows, json.optInt("page", 1).coerceAtLeast(1), json.optBoolean("hasMore", false))
    }

    fun employee(body: String, workplace: String, expectedId: String): PayrollEmployeeProfile {
        val json = JSONObject(body)
        require(payrollOrgOf(json) == workplace) { "payroll_org_mismatch" }
        val person = json.optJSONObject("employee") ?: json
        val id = payrollText(person, "id") ?: error("payroll_employee_missing")
        require(id == expectedId) { "payroll_employee_mismatch" }
        fun amounts(key: String): List<PayrollAmount> = person.optJSONArray(key)?.let { list ->
            require(list.length() <= 40)
            (0 until list.length()).mapNotNull { index ->
                val row = list.optJSONObject(index) ?: return@mapNotNull null
                val label = payrollText(row, "label") ?: return@mapNotNull null
                PayrollAmount(label.take(60), payrollNum(row, "amount"), row.optBoolean("taxable", false))
            }
        } ?: emptyList()
        return PayrollEmployeeProfile(
            id = id,
            name = payrollText(person, "name") ?: "",
            jobTitle = payrollText(person, "jobTitle"),
            branch = payrollText(person, "branch"),
            basicSalary = payrollNum(person, "basicSalary"),
            currency = payrollText(person, "currency"),
            calcMethod = payrollText(person, "calcMethod"),
            payMethod = payrollText(person, "payMethod"),
            bankName = payrollText(person, "bankName"),
            bankAccount = payrollText(person, "bankAccount"),
            insuranceNo = payrollText(person, "insuranceNo"),
            nationalId = payrollText(person, "nationalId"),
            active = person.optBoolean("active", true),
            earnings = amounts("earnings"),
            deductions = amounts("deductions"),
        )
    }


    fun release(body: String, workplace: String, expectedRunId: String): PayrollRelease {
        val json = JSONObject(body)
        require(payrollOrgOf(json) == workplace) { "payroll_org_mismatch" }
        val id = payrollText(json, "runId") ?: error("payroll_run_missing")
        require(id == expectedRunId) { "payroll_run_mismatch" }
        val plan = json.optJSONObject("plan")
        val offered = json.optJSONArray("choices")?.let { list ->
            (0 until list.length()).mapNotNull { list.optString(it).takeIf(String::isNotBlank) }
        }
        val recipients = json.optJSONArray("recipients")?.let { list ->
            require(list.length() <= 2000)
            (0 until list.length()).mapNotNull { index ->
                val row = list.optJSONObject(index) ?: return@mapNotNull null
                val itemId = payrollText(row, "itemId") ?: return@mapNotNull null
                val email = payrollText(row, "email")
                PayrollReleaseRecipient(
                    itemId = itemId,
                    employeeId = payrollText(row, "employeeId"),
                    name = payrollText(row, "name") ?: "",
                    email = email,
                    delivery = PayrollDelivery.parse(payrollText(row, "emailStatus")),
                    hasAddress = row.optBoolean("hasAddress", !email.isNullOrBlank()),
                )
            }
        } ?: emptyList()
        return PayrollRelease(
            runId = id,
            status = PayrollRunStatus.parse(payrollText(json, "status")) ?: PayrollRunStatus.Reviewed,
            choices = PayrollReleaseChoice.offered(offered),
            scheduleAccess = json.optBoolean("scheduleAccess", false),
            choice = plan?.let { PayrollReleaseChoice.parse(payrollText(it, "choice")) },
            planState = plan?.let { payrollText(it, "state") },
            dueAt = plan?.let { payrollText(it, "dueAt") },
            releasedAt = plan?.let { payrollText(it, "releasedAt") },
            recipients = recipients,
        )
    }

    fun settings(body: String, workplace: String): PayrollSettings {
        val json = JSONObject(body)
        require(payrollOrgOf(json) == workplace) { "payroll_org_mismatch" }
        val company = json.optJSONObject("company")
        val workspace = json.optJSONObject("workspace")
        return PayrollSettings(
            companyName = company?.let { payrollText(it, "name") },
            currency = payrollText(json, "currency") ?: "",
            payDay = company?.let { row -> row.optInt("payDay", 0).takeIf { it in 1..31 } },
            payWeekendRule = company?.let { payrollText(it, "payWeekendRule") },
            calcMode = company?.let { payrollText(it, "calcMode") },
            workingDaysBasis = company?.let { payrollText(it, "workingDaysBasis") },
            dailyHours = company?.let { payrollNum(it, "dailyHours") },
            requiredMonthlyHours = company?.let { payrollNum(it, "requiredMonthlyHours") },
            contactName = company?.let { payrollText(it, "contactName") },
            contactEmail = company?.let { payrollText(it, "contactEmail") },
            dualApproval = workspace?.let { it.has("dualApproval") && !it.isNull("dualApproval") }
                ?.let { workspace.optBoolean("dualApproval", false) },
            attendanceSource = company?.let { payrollText(it, "attendanceSource") },
            canManage = json.optBoolean("canManage", false),
        )
    }

    fun payslips(body: String, workplace: String): PayslipAdminPage {
        val json = JSONObject(body)
        require(payrollOrgOf(json) == workplace) { "payroll_org_mismatch" }
        val runs = json.optJSONArray("runs")?.let { list ->
            require(list.length() <= 24)
            (0 until list.length()).mapNotNull { index ->
                val row = list.optJSONObject(index) ?: return@mapNotNull null
                val id = payrollText(row, "id") ?: return@mapNotNull null
                val period = payrollText(row, "period") ?: return@mapNotNull null
                id to period
            }
        } ?: emptyList()
        val run = json.optJSONObject("run")
        val rows = json.optJSONArray("rows")?.let { list ->
            require(list.length() <= 2000)
            (0 until list.length()).mapNotNull { index ->
                val row = list.optJSONObject(index) ?: return@mapNotNull null
                val id = payrollText(row, "id") ?: return@mapNotNull null
                PayslipAdminRow(
                    id = id,
                    name = payrollText(row, "name") ?: "",
                    net = payrollNum(row, "net"),
                    delivery = PayrollDelivery.parse(payrollText(row, "delivery")),
                    emailedAt = payrollText(row, "emailedAt"),
                )
            }
        } ?: emptyList()
        return PayslipAdminPage(
            runs = runs,
            currency = payrollText(json, "currency") ?: "",
            runId = run?.let { payrollText(it, "id") },
            runStatus = run?.let { PayrollRunStatus.parse(payrollText(it, "status")) },
            rows = rows,
            canManage = json.optBoolean("canManage", false),
        )
    }
}


/* ─── the release step before an approval ───────────────────────────────────────────────────────
 * Approving a run is not only "yes": the web asks when the payslips go out, and who receives them.
 * The phone asks the same question in the same order, and sends the answer with the approval, so a
 * run is never approved on the phone with the release left to chance.
 */

internal enum class PayrollReleaseChoice(val wire: String) {
    Now("now"), Scheduled("scheduled"), Remind("remind");

    companion object {
        fun parse(raw: String?): PayrollReleaseChoice? = when (raw) {
            "now" -> Now
            "scheduled" -> Scheduled
            "remind" -> Remind
            else -> null
        }
        /** Only the choices the server offered, in the order it offered them. A choice the route did
         *  not return is never drawn, because the route is what would refuse it. */
        fun offered(raw: List<String>?): List<PayrollReleaseChoice> =
            raw.orEmpty().mapNotNull { parse(it) }.distinct().ifEmpty { listOf(Now, Remind) }
    }
}

internal data class PayrollReleaseRecipient(
    val itemId: String,
    val employeeId: String?,
    val name: String,
    val email: String?,
    val delivery: PayrollDelivery,
    val hasAddress: Boolean,
)

internal data class PayrollRelease(
    val runId: String,
    val status: PayrollRunStatus,
    val choices: List<PayrollReleaseChoice>,
    val scheduleAccess: Boolean,
    val choice: PayrollReleaseChoice?,
    val planState: String?,
    val dueAt: String?,
    val releasedAt: String?,
    val recipients: List<PayrollReleaseRecipient>,
) {
    /** The people the email actually reaches. A payslip with no address is not one of them, and the
     *  screen says so instead of quietly dropping the row. */
    val emailing: List<PayrollReleaseRecipient>
        get() = recipients.filter { it.hasAddress && !it.email.isNullOrBlank() }
    val missing: List<PayrollReleaseRecipient>
        get() = recipients.filterNot { it.hasAddress && !it.email.isNullOrBlank() }

    /** THE ONE ADDRESS A RESEND MAY NAME for a payslip: the address the server listed for that item,
     *  and only when it is one. Null means there is nothing to send to, and the screen says that
     *  instead of sending. Nothing else is ever a source for a resend's recipient. */
    fun addressFor(itemId: String): String? =
        recipients.firstOrNull { it.itemId == itemId && it.hasAddress }
            ?.email?.takeIf { it.isNotBlank() }
}

/** What a resend sends: the address the screen drew, and nothing else.
 *
 *  The server refuses a resend whose list is empty or names an address it did not hand out, which is
 *  what stops a payslip going to an address nobody reviewed. So the list is built from the one
 *  recipient the screen actually showed, and a blank address throws here rather than sending a list
 *  the route will reject for a reason the person could have been told first. */
internal fun resendBody(itemId: String, email: String): String {
    require(itemId.isNotBlank()) { "payroll_item_id_invalid" }
    require(email.isNotBlank() && email.length <= 320) { "payroll_resend_email_invalid" }
    val people = JSONArray()
    people.put(JSONObject().put("itemId", itemId).put("email", email))
    return JSONObject().put("recipients", people).toString()
}

/** What the approval sends: the checks acknowledged, the release choice, the day when scheduled, and
 *  exactly who was shown as receiving it. The server refuses an empty list, which is what stops an
 *  approval that never showed the person who gets the email. */
internal fun approveBody(acknowledged: List<String>, choice: PayrollReleaseChoice,
    dueAt: String?, recipients: List<PayrollReleaseRecipient>): String {
    val json = JSONObject()
    val ack = JSONArray()
    acknowledged.forEach { ack.put(it) }
    json.put("acknowledged", ack)
    json.put("choice", choice.wire)
    if (choice == PayrollReleaseChoice.Scheduled && dueAt != null) json.put("dueAt", dueAt)
    val people = JSONArray()
    recipients.filter { !it.email.isNullOrBlank() }.forEach { person ->
        people.put(JSONObject().put("itemId", person.itemId).put("email", person.email))
    }
    json.put("recipients", people)
    return json.toString()
}

/* ─── the settings form, as the server takes it ──────────────────────────────────────────────── */

/** A settings edit that has been checked here, so the phone never sends a value the server will
 *  refuse for a reason the person could have been told before pressing save. */
internal data class PayrollSettingsDraft(
    val payDay: String,
    val weekendRule: String,
    val calcMode: String,
    val workingDaysBasis: String,
    val dailyHours: String,
    val requiredMonthlyHours: String,
    val contactName: String,
    val contactEmail: String,
) {
    val payDayValue: Int? get() = payDay.trim().toIntOrNull()?.takeIf { it in 1..31 }
    val dailyHoursValue: Double? get() = dailyHours.trim().toDoubleOrNull()?.takeIf { it > 0 && it <= 24 }
    val requiredHoursValue: Double? get() = requiredMonthlyHours.trim().takeIf { it.isNotEmpty() }
        ?.toDoubleOrNull()?.takeIf { it > 0 && it <= 400 }
    val emailValid: Boolean get() = contactEmail.isBlank() || contactEmailPattern.matches(contactEmail.trim())

    /** Null when every field is acceptable; otherwise the field that is not. */
    val problem: String?
        get() = when {
            payDay.trim().isNotEmpty() && payDayValue == null -> "pay_day"
            dailyHoursValue == null -> "daily_hours"
            requiredMonthlyHours.trim().isNotEmpty() && requiredHoursValue == null -> "required_hours"
            !emailValid -> "contact_email"
            calcMode !in setOf("simple", "statutory") -> "calc_mode"
            workingDaysBasis !in setOf("26", "30", "actual") -> "working_days"
            weekendRule !in setOf("exact", "previous", "next") -> "weekend_rule"
            else -> null
        }

    fun toJson(): String {
        val body = JSONObject()
        payDayValue?.let { body.put("payDay", it) }
        body.put("payWeekendRule", weekendRule)
        body.put("calcMode", calcMode)
        body.put("workingDaysBasis", workingDaysBasis)
        body.put("dailyHours", dailyHoursValue ?: 8.0)
        requiredHoursValue?.let { body.put("requiredMonthlyHours", it) }
        body.put("contactName", contactName.trim().take(200))
        body.put("contactEmail", contactEmail.trim().take(320))
        return body.toString()
    }

    companion object {
        fun of(settings: PayrollSettings): PayrollSettingsDraft = PayrollSettingsDraft(
            payDay = settings.payDay?.toString() ?: "",
            weekendRule = settings.payWeekendRule ?: "previous",
            calcMode = settings.calcMode ?: "simple",
            workingDaysBasis = settings.workingDaysBasis ?: "30",
            dailyHours = settings.dailyHours?.let { trimNumber(it) } ?: "8",
            requiredMonthlyHours = settings.requiredMonthlyHours?.let { trimNumber(it) } ?: "",
            contactName = settings.contactName ?: "",
            contactEmail = settings.contactEmail ?: "",
        )
    }
}

internal val contactEmailPattern = Regex("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")

internal fun trimNumber(value: Double): String =
    if (value == Math.floor(value) && value.isFinite()) value.toLong().toString() else value.toString()

/** The words a weekend rule means, for the settings screen and the summary line. */
internal fun payWeekendRuleKey(rule: String?): String = when (rule) {
    "exact" -> "exact"
    "next" -> "next"
    else -> "previous"
}

/**
 * A payroll write that answered 200 can still have refused, and the body says why. A locked or
 * idle-ended screen is refused that way, with the server's own sentence - "Unlock your session and
 * try again." - so the screen must show it rather than report the action as done.
 */
internal fun payrollWriteRefusal(body: String): String? = runCatching {
    val json = org.json.JSONObject(body)
    if (json.optBoolean("ok", true)) null else json.optString("error").takeIf { it.isNotBlank() }
}.getOrNull()
