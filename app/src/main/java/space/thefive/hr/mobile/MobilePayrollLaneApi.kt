package space.thefive.hr.mobile

/* The payroll lane's door to the server.
 *
 * The shared client gained one generic route hook — `MobileSession.call(path, method, body)` and
 * `callBytes(path)` — so a screen can reach its own endpoints without a new method on the transport
 * for each one. This file is the only place the lane names a path, which is what makes the contract
 * in the lane's report checkable against the code.
 *
 * Nothing about the session is held here: refresh, rotation and a 401 are the session's business,
 * and a copy of a token in a second object is a token that can go stale.
 */

internal class PayrollHttp(val status: Int, val body: String)
internal class PayrollBytes(val status: Int, val bytes: ByteArray)

/** Every read and write this lane makes. One method per endpoint, so a screen depends on the data it
 *  needs and nothing else. */
internal interface PayrollGateway {
    suspend fun home(): PayrollHttp
    suspend fun run(runId: String): PayrollHttp
    suspend fun history(page: Int): PayrollHttp
    suspend fun employees(page: Int): PayrollHttp
    suspend fun employee(id: String): PayrollHttp
    suspend fun release(runId: String): PayrollHttp
    suspend fun settings(): PayrollHttp
    suspend fun saveSettings(body: String, idempotencyKey: String): PayrollHttp
    suspend fun payslips(runId: String?): PayrollHttp
    suspend fun resendPayslip(itemId: String, email: String, idempotencyKey: String): PayrollHttp
    suspend fun act(runId: String, action: String, body: String, idempotencyKey: String): PayrollHttp
    suspend fun export(kind: String, runId: String): PayrollBytes
}

/** The run transitions the phone may ask for. The server decides whether each is permitted; this is
 *  only the vocabulary, so a screen cannot spell an action nobody implements. */
internal enum class PayrollRunAction(val wire: String) {
    Recalculate("recalculate"),
    Review("review"),
    Approve("approve"),
    Pay("pay"),
    Reopen("reopen"),
}

/** Approve and pay carry the checks a person acknowledged. The server compares exactly these ids
 *  against the checks it found, so an empty list is sent when nothing was ticked rather than
 *  everything. */
internal fun PayrollRunAction.body(acknowledged: List<String>): String {
    val json = org.json.JSONObject()
    if (acknowledged.isNotEmpty()) {
        val array = org.json.JSONArray()
        acknowledged.forEach { array.put(it) }
        json.put("acknowledged", array)
    }
    return json.toString()
}

/** The files a manager can take off a run. */
internal enum class PayrollExport(val wire: String, val extension: String, val mime: String) {
    BankFile("bank", "csv", "text/csv"),
    EtaFile("eta", "csv", "text/csv"),
    Sheet("xlsx", "xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
}

internal class SessionPayrollGateway(private val session: MobileSession) : PayrollGateway {

    override suspend fun home(): PayrollHttp = get("/api/mobile/v1/payroll/home")

    override suspend fun run(runId: String): PayrollHttp {
        require(mobilePunchKey.matches(runId)) { "payroll_run_id_invalid" }
        return get("/api/mobile/v1/payroll/runs/" + runId)
    }

    override suspend fun history(page: Int): PayrollHttp {
        require(page in 1..9999) { "payroll_page_invalid" }
        return get("/api/mobile/v1/payroll/runs?page=" + page)
    }

    override suspend fun employees(page: Int): PayrollHttp {
        require(page in 1..9999) { "payroll_page_invalid" }
        return get("/api/mobile/v1/payroll/employees?page=" + page)
    }

    override suspend fun employee(id: String): PayrollHttp {
        require(mobilePunchKey.matches(id)) { "payroll_employee_id_invalid" }
        return get("/api/mobile/v1/payroll/employees/" + id)
    }

    override suspend fun release(runId: String): PayrollHttp {
        require(mobilePunchKey.matches(runId)) { "payroll_run_id_invalid" }
        return get("/api/mobile/v1/payroll/runs/" + runId + "/release")
    }

    override suspend fun settings(): PayrollHttp = get("/api/mobile/v1/payroll/settings")

    override suspend fun saveSettings(body: String, idempotencyKey: String): PayrollHttp {
        require(mobilePunchKey.matches(idempotencyKey)) { "payroll_key_invalid" }
        require(body.isNotBlank() && body.length <= 4000) { "payroll_body_invalid" }
        // The key travels in the body: the shared hook has one shape for every route, and a write
        // that can be retried says so in the thing it writes.
        return post("/api/mobile/v1/payroll/settings", withKey(body, idempotencyKey))
    }

    override suspend fun payslips(runId: String?): PayrollHttp {
        if (runId != null) require(mobilePunchKey.matches(runId)) { "payroll_run_id_invalid" }
        return get("/api/mobile/v1/payroll/payslips" + (runId?.let { "?run=" + it } ?: ""))
    }

    override suspend fun resendPayslip(itemId: String, email: String, idempotencyKey: String): PayrollHttp {
        require(mobilePunchKey.matches(itemId)) { "payroll_item_id_invalid" }
        require(mobilePunchKey.matches(idempotencyKey)) { "payroll_key_invalid" }
        // The recipient list travels with the key: the route refuses a resend that does not name the
        // address it showed the person, so the screen's one address is the body's one address.
        return post("/api/mobile/v1/payroll/payslips/" + itemId + "/resend",
            withKey(resendBody(itemId, email), idempotencyKey))
    }

    override suspend fun act(runId: String, action: String, body: String, idempotencyKey: String): PayrollHttp {
        require(mobilePunchKey.matches(runId)) { "payroll_run_id_invalid" }
        require(PayrollRunAction.entries.any { it.wire == action }) { "payroll_action_invalid" }
        require(mobilePunchKey.matches(idempotencyKey)) { "payroll_key_invalid" }
        require(body.length <= 4000) { "payroll_body_invalid" }
        return post("/api/mobile/v1/payroll/runs/" + runId + "/" + action, withKey(body, idempotencyKey))
    }

    override suspend fun export(kind: String, runId: String): PayrollBytes {
        require(PayrollExport.entries.any { it.wire == kind }) { "payroll_export_invalid" }
        require(mobilePunchKey.matches(runId)) { "payroll_run_id_invalid" }
        val result = session.callBytes("/api/mobile/v1/payroll/runs/" + runId + "/exports/" + kind)
        return PayrollBytes(result.status, result.bytes)
    }

    private suspend fun get(path: String): PayrollHttp {
        val result = session.call(path, "GET")
        return PayrollHttp(result.status, result.body)
    }

    private suspend fun post(path: String, body: String): PayrollHttp {
        val result = session.call(path, "POST", body)
        return PayrollHttp(result.status, result.body)
    }

    private fun withKey(body: String, key: String): String {
        val json = if (body.isBlank()) org.json.JSONObject() else org.json.JSONObject(body)
        json.put("requestKey", key)
        return json.toString()
    }
}
