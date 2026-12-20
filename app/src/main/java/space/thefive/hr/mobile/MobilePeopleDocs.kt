package space.thefive.hr.mobile

import java.time.LocalDate
import org.json.JSONObject
import space.thefive.hr.R

/**
 * People and Documents on the phone: one person's record and its tabs, the edit form's rules, the
 * end-employment form's rules, one document's file, and the document requests an HR sends or a
 * person answers.
 *
 * WHAT IS SHARED AND WHAT IS NOT. The transport, the session and the navigation graph belong to the
 * integrator; this file owns only the calls these screens need and the pure rules behind them. Every
 * call below is unbound until the integrator binds it, and an unbound call throws the same way a
 * failed request does, so a screen built on a route that is not live yet shows its ordinary
 * "unavailable" state instead of pretending it worked.
 */
internal class PeopleDocsApi(
    /** GET /api/mobile/v1/people/{id}/record */
    val personRecord: suspend (String) -> MobileHttpResult = { error("person_record_unavailable") },
    /** GET /api/mobile/v1/people/{id}/documents */
    val personDocuments: suspend (String) -> MobileHttpResult = { error("person_documents_unavailable") },
    /** GET /api/mobile/v1/people/{id}/payroll */
    val personPayroll: suspend (String) -> MobileHttpResult = { error("person_payroll_unavailable") },
    /** GET /api/mobile/v1/people/{id}/attendance?month=YYYY-MM */
    val personAttendance: suspend (String, String) -> MobileHttpResult =
        { _, _ -> error("person_attendance_unavailable") },
    /** GET /api/mobile/v1/people/{id}/leave */
    val personLeave: suspend (String) -> MobileHttpResult = { error("person_leave_unavailable") },
    /** GET /api/mobile/v1/documents/{id}/file — a short-lived signed URL for the stored file. */
    val documentFile: suspend (String) -> MobileHttpResult = { error("document_file_unavailable") },
    /** POST the same route with the reason the owner asks for before an ID document opens. */
    val documentFileWithReason: suspend (String, String) -> MobileHttpResult =
        { _, _ -> error("document_file_reason_unavailable") },
    /** PATCH /api/mobile/v1/people/{id} */
    val updatePerson: suspend (String, String) -> MobileHttpResult =
        { _, _ -> error("person_write_unavailable") },
    /** POST /api/mobile/v1/documents/{id}/archive, with an Idempotency-Key. */
    val archiveDocument: suspend (String, String) -> MobileHttpResult =
        { _, _ -> error("document_archive_unavailable") },
    /** GET /api/mobile/v1/people/options — the departments and branches this workspace already uses. */
    val fieldOptions: suspend () -> MobileHttpResult = { error("person_options_unavailable") },
    /** GET /api/mobile/v1/people?page=N — the directory, for choosing who a request is for. */
    val people: suspend (Int) -> MobileHttpResult = { error("people_unavailable") },
)

/**
 * The same calls, bound to the session's own route hook. A route the server does not serve yet
 * answers 404 and the screen shows its ordinary failure; nothing here invents a shape.
 *
 * The record read falls back to the directory's own detail route, which the phone already has, so a
 * record opened before the richer route lands still shows the person's name, role, department,
 * branch, status and start date instead of an empty screen.
 */
internal fun peopleDocsApi(session: MobileSession): PeopleDocsApi = PeopleDocsApi(
    personRecord = { id ->
        val full = session.call("/api/mobile/v1/people/" + id + "/record", "GET")
        if (full.status == 404) session.call("/api/mobile/v1/people/" + id, "GET") else full
    },
    personDocuments = { id -> session.call("/api/mobile/v1/people/" + id + "/documents", "GET") },
    personPayroll = { id -> session.call("/api/mobile/v1/people/" + id + "/payroll", "GET") },
    personAttendance = { id, month ->
        session.call("/api/mobile/v1/people/" + id + "/attendance?month=" + month, "GET")
    },
    personLeave = { id -> session.call("/api/mobile/v1/people/" + id + "/leave", "GET") },
    documentFile = { id -> session.call("/api/mobile/v1/documents/" + id + "/file", "GET") },
    documentFileWithReason = { id, reason ->
        session.call("/api/mobile/v1/documents/" + id + "/file", "POST",
            JSONObject().put("reason", reason).toString())
    },
    updatePerson = { id, body -> session.call("/api/mobile/v1/people/" + id, "PATCH", body) },
    archiveDocument = { id, key ->
        session.call("/api/mobile/v1/documents/" + id + "/archive", "POST", withRequestKey("{}", key))
    },
    fieldOptions = { session.call("/api/mobile/v1/people/options", "GET") },
    people = { page -> session.call("/api/mobile/v1/people?page=" + page, "GET") },
)

/** The idempotency key travels in the body: the route hook sends JSON and sets no headers. */
internal fun withRequestKey(body: String, key: String): String =
    JSONObject(body).put("requestKey", key).toString()

internal const val PERSON_NAME_MAX = 120
internal const val PERSON_EMAIL_MAX = 160
internal const val PERSON_CODE_MAX = 40
internal const val PERSON_ACCOUNT_MAX = 34
/** The web's own bounds for a document access reason (lib/settings/sensitive-access.ts). */
internal const val DOCUMENT_REASON_MIN = 2
internal const val DOCUMENT_REASON_MAX = 300

internal val personPaymentMethods = listOf("bank", "cash", "wallet", "visa")
internal val personDocumentTypes = listOf("national_id", "passport", "visa", "certificate", "other")
/** The day words the record's attendance tab accepts. `pending` is a punch waiting on review
 * and `identity_review` a punch whose face identity is unresolved: both are their own state,
 * never folded into present or absent, which would say something false about the day. */
internal val personAttendanceDayStates = setOf(
    // The web's day states, verbatim: present, absent, pending, identity_review, and the eligibility
    // half (expected, not_scheduled, not_started, left, not_applicable, configuration_needed,
    // on_leave, future). "leave" stays as an alias for on_leave so nothing already working breaks,
    // and late, holiday and rest stay where the schedule summary still sends them.
    "present", "absent", "pending", "identity_review", "expected", "not_started", "left", "on_leave",
    "not_scheduled", "not_applicable", "configuration_needed", "future",
    "late", "leave", "holiday", "rest")
internal val leaveRequestStates = setOf("pending", "approved", "declined", "cancelled")

private val personEmail = Regex("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")
private val personPhoneChars = Regex("[+()\\-.\\s\\d]+")
private val personCode = Regex("[A-Za-z0-9._-]+")
private val personNationalIdDigits = Regex("\\d{14}")

private fun optionalText(row: JSONObject, key: String): String? =
    if (!row.has(key) || row.isNull(key)) null else (row.get(key) as String).takeIf { it.isNotBlank() }

/** One person as the record screen draws them. Absent means absent, never an empty string. */
internal data class PersonRecord(
    val id: String,
    val name: String,
    val position: String?,
    val department: String?,
    val branch: String?,
    val status: String,
    val email: String?,
    val phone: String?,
    val nationalId: String?,
    val code: String?,
    val managerId: String?,
    val managerName: String?,
    val startDate: LocalDate?,
    /** Absent when the record read does not carry it; the edit form then leaves the field alone. */
    val birthDate: LocalDate?,
    val endDate: LocalDate?,
    val paymentMethod: String?,
    val account: String?,
    val canEdit: Boolean,
    val canEndEmployment: Boolean,
) {
    companion object {
        /**
         * The directory's own detail route: identity and employment, and nothing this screen would
         * have to invent. Everything it does not carry stays absent, and both write flags are false
         * because that route never offers a write.
         */
        fun parseLegacy(body: String, workplace: String, expectedId: String): PersonRecord {
            val json = JSONObject(body)
            require(json.get("orgId") == workplace)
            val row = json.getJSONObject("item")
            val id = row.get("id") as String
            require(mobilePeopleId.matches(id) && id == expectedId)
            val name = (row.get("name") as String).trim()
            require(name.isNotEmpty() && name.length <= PERSON_NAME_MAX)
            val status = row.get("status") as String
            require(status in setOf("active", "on_leave"))
            return PersonRecord(id, name, optionalText(row, "position"), optionalText(row, "department"),
                optionalText(row, "branch"), status, null, null, null, null, null, null,
                optionalText(row, "startDate")?.let { LocalDate.parse(it) }, null, null, null, null,
                canEdit = false, canEndEmployment = false)
        }

        private val keys = setOf("id", "name", "position", "department", "branch", "status", "email", "phone",
            "nationalId", "code", "managerId", "managerName", "startDate", "endDate", "paymentMethod",
            "account", "canEdit", "canEndEmployment")

        /** The birth date is the one field a record may add or leave out: the deployed read does not
         * carry it yet, and a record that does must not break the screen. */
        private val optionalKeys = setOf("birthDate")

        fun parse(body: String, workplace: String, expectedId: String): PersonRecord {
            val json = JSONObject(body)
            require(json.keys().asSequence().toSet() == setOf("orgId", "item"))
            require(json.get("orgId") == workplace)
            val row = json.getJSONObject("item")
            // Only the fields this screen knows: an unexpected key means the server and the app
            // disagree, and drawing it could put a field we never meant to show on the screen.
            val present = row.keys().asSequence().toSet()
            require(present == keys || present == keys + optionalKeys)
            val id = row.get("id") as String
            require(mobilePeopleId.matches(id) && id == expectedId)
            val name = (row.get("name") as String).trim()
            require(name.isNotEmpty() && name.length <= PERSON_NAME_MAX)
            val status = row.get("status") as String
            require(status in setOf("active", "on_leave", "offboarded"))
            val method = optionalText(row, "paymentMethod")
            require(method == null || method in personPaymentMethods)
            return PersonRecord(id, name, optionalText(row, "position"), optionalText(row, "department"),
                optionalText(row, "branch"), status, optionalText(row, "email"), optionalText(row, "phone"),
                optionalText(row, "nationalId"), optionalText(row, "code"), optionalText(row, "managerId"),
                optionalText(row, "managerName"),
                optionalText(row, "startDate")?.let { LocalDate.parse(it) },
                optionalText(row, "birthDate")?.let { LocalDate.parse(it) },
                optionalText(row, "endDate")?.let { LocalDate.parse(it) },
                method, optionalText(row, "account"),
                row.get("canEdit") as Boolean, row.get("canEndEmployment") as Boolean)
        }
    }
}

/** One row of a person's documents. `daysUntil` is the server's own arithmetic, never ours. */
internal data class PersonDocument(
    val id: String,
    val name: String,
    val docType: String,
    val expiresAt: LocalDate?,
    val status: String,
    val daysUntil: Int?,
    val createdAt: LocalDate?,
) {
    companion object {
        private val keys = setOf("id", "name", "docType", "expiresAt", "status", "daysUntil", "createdAt")

        fun parse(body: String, workplace: String): List<PersonDocument> {
            val json = JSONObject(body)
            require(json.keys().asSequence().toSet() == setOf("orgId", "items"))
            require(json.get("orgId") == workplace)
            val rows = json.getJSONArray("items")
            require(rows.length() <= 200)
            val items = (0 until rows.length()).map { index ->
                val row = rows.getJSONObject(index)
                require(row.keys().asSequence().toSet() == keys)
                val id = row.get("id") as String
                require(mobilePeopleId.matches(id))
                val status = row.get("status") as String
                require(status in setOf("none", "valid", "expiring", "expired"))
                PersonDocument(id, (row.get("name") as String).trim().also { require(it.isNotEmpty()) },
                    row.get("docType") as String,
                    optionalText(row, "expiresAt")?.let { LocalDate.parse(it) }, status,
                    if (row.isNull("daysUntil")) null else row.getInt("daysUntil"),
                    optionalText(row, "createdAt")?.take(10)?.let { LocalDate.parse(it) })
            }
            require(items.map { it.id }.distinct().size == items.size)
            return items
        }
    }
}

/** What payroll knows about this person, and whether this viewer may see the money. */
internal data class PersonPayrollRow(
    val company: String, val baseSalary: Double?, val latestNet: Double?, val currency: String,
)
internal data class PersonPayroll(val canSeeMoney: Boolean, val rows: List<PersonPayrollRow>) {
    companion object {
        fun parse(body: String, workplace: String): PersonPayroll {
            val json = JSONObject(body)
            require(json.keys().asSequence().toSet() == setOf("orgId", "canSeeMoney", "items"))
            require(json.get("orgId") == workplace)
            val rows = json.getJSONArray("items")
            require(rows.length() <= 50)
            val items = (0 until rows.length()).map { index ->
                val row = rows.getJSONObject(index)
                PersonPayrollRow((row.get("company") as String).trim().also { require(it.isNotEmpty()) },
                    if (row.isNull("baseSalary")) null else row.getDouble("baseSalary"),
                    if (row.isNull("latestNet")) null else row.getDouble("latestNet"),
                    row.optString("currency", "EGP").take(8))
            }
            return PersonPayroll(json.get("canSeeMoney") as Boolean, items)
        }
    }
}

internal data class PersonAttendanceDay(val date: LocalDate, val state: String)
internal data class PersonAttendance(
    val month: String, val present: Int, val late: Int, val absent: Int, val days: List<PersonAttendanceDay>,
) {
    companion object {
        fun parse(body: String, workplace: String, expectedMonth: String): PersonAttendance {
            val json = JSONObject(body)
            require(json.keys().asSequence().toSet() == setOf("orgId", "month", "present", "late", "absent", "days"))
            require(json.get("orgId") == workplace)
            require(json.get("month") == expectedMonth && mobileMonthPattern.matches(expectedMonth))
            val rows = json.getJSONArray("days")
            require(rows.length() <= 31)
            val days = (0 until rows.length()).map { index ->
                val row = rows.getJSONObject(index)
                val state = row.get("state") as String
                require(state in personAttendanceDayStates)
                PersonAttendanceDay(LocalDate.parse(row.get("date") as String), state)
            }
            require(days.map { it.date }.distinct().size == days.size)
            return PersonAttendance(expectedMonth, json.getInt("present"), json.getInt("late"),
                json.getInt("absent"), days)
        }
    }
}

internal data class PersonLeaveRow(
    val id: String, val type: String, val start: LocalDate, val end: LocalDate, val days: Int, val status: String,
) {
    companion object {
        fun parse(body: String, workplace: String): List<PersonLeaveRow> {
            val json = JSONObject(body)
            require(json.keys().asSequence().toSet() == setOf("orgId", "items"))
            require(json.get("orgId") == workplace)
            val rows = json.getJSONArray("items")
            require(rows.length() <= 100)
            val items = (0 until rows.length()).map { index ->
                val row = rows.getJSONObject(index)
                val status = row.get("status") as String
                require(status in leaveRequestStates)
                PersonLeaveRow(row.get("id") as String, (row.get("type") as String).trim(),
                    LocalDate.parse(row.get("startDate") as String),
                    LocalDate.parse(row.get("endDate") as String), row.getInt("days"), status)
            }
            return items
        }
    }
}

/** One file as the phone read it, ready to be sent. */
internal class DocumentFile(val name: String, val mime: String, val bytes: ByteArray) {
    fun isSendable(): Boolean = name.isNotBlank() && bytes.isNotEmpty() && bytes.size <= 20 * 1024 * 1024
}

/** The departments and branches the workspace already uses, offered as choices and never as limits. */
internal data class PersonFieldOptions(val departments: List<String>, val branches: List<String>) {
    companion object {
        fun parse(body: String): PersonFieldOptions {
            val json = JSONObject(body)
            require(json.keys().asSequence().toSet() == setOf("departments", "branches"))
            fun list(key: String): List<String> {
                val rows = json.getJSONArray(key)
                require(rows.length() <= 200)
                return (0 until rows.length()).map { (rows.get(it) as String).trim() }
                    .also { values -> require(values.all { it.isNotEmpty() && it.length <= 80 }) }
            }
            return PersonFieldOptions(list("departments"), list("branches"))
        }
    }
}

/** The edit form's fields and the rules the web enforces, in the same order and with the same words. */
internal data class PersonEdit(
    val name: String,
    val position: String,
    val department: String,
    val branch: String,
    val managerId: String?,
    val email: String,
    val phone: String,
    val nationalId: String,
    val code: String,
    val startDate: LocalDate?,
    val birthDate: LocalDate?,
    val paymentMethod: String,
    val account: String,
) {
    fun errors(today: LocalDate): PersonEditErrors = PersonEditErrors(
        name = when {
            name.isBlank() -> R.string.mobile_people_error_name
            name.trim().length > PERSON_NAME_MAX -> R.string.mobile_people_error_name_long
            else -> 0
        },
        email = when {
            email.isBlank() -> 0
            email.trim().length > PERSON_EMAIL_MAX -> R.string.mobile_people_error_email_long
            !personEmail.matches(email.trim()) -> R.string.mobile_people_error_email
            else -> 0
        },
        phone = phoneProblem(phone.trim()),
        nationalId = when {
            nationalId.isBlank() -> 0
            !nationalId.trim().all { it.isDigit() } -> R.string.mobile_people_error_national_id_digits
            !personNationalIdDigits.matches(nationalId.trim()) -> R.string.mobile_people_error_national_id_length
            else -> 0
        },
        code = when {
            code.isBlank() -> 0
            code.trim().length > PERSON_CODE_MAX -> R.string.mobile_people_error_code_long
            !personCode.matches(code.trim()) -> R.string.mobile_people_error_code_chars
            else -> 0
        },
        startDate = if (startDate != null && startDate.isAfter(today.plusYears(1)))
            R.string.mobile_people_error_start_date else 0,
        birthDate = if (birthDate != null && birthDate.isAfter(today))
            R.string.mobile_people_error_birth_date else 0,
        paymentMethod = if (paymentMethod.isNotBlank() && paymentMethod !in personPaymentMethods)
            R.string.mobile_people_error_payment_method else 0,
        account = when {
            account.isBlank() -> 0
            account.trim().length > PERSON_ACCOUNT_MAX -> R.string.mobile_people_error_account_long
            else -> 0
        },
    )

    /** Only a form with nothing wrong may be sent. */
    fun isValid(today: LocalDate): Boolean = errors(today).isEmpty

    /**
     * Every editable field travels on every save, with `null` for a field the person cleared: a
     * patch that omits a key cannot clear it, and "remove the old phone number" is an ordinary
     * edit. `managerId` is an id, so it is validated before it is sent.
     */
    fun toJson(): String = JSONObject().apply {
        for ((key, value) in normalised()) put(key, value ?: JSONObject.NULL)
    }.toString()

    /**
     * Only the fields this edit actually changed, the way the web's own form sends them
     * (`changedEmployeeFields`). A save that touched a phone number must not carry a birth date the
     * form never read, or every ordinary edit would write `null` over a stored one.
     */
    fun changes(original: PersonEdit): String {
        val before = original.normalised()
        val after = normalised()
        return JSONObject().apply {
            for ((key, value) in after) if (before[key] != value) put(key, value ?: JSONObject.NULL)
        }.toString()
    }

    /** The wire value of every field, so "unchanged" and "cleared" are one comparison. */
    private fun normalised(): Map<String, Any?> = linkedMapOf(
        "name" to name.trim(),
        "position" to position.trim().ifBlank { null },
        "department" to department.trim().ifBlank { null },
        "branch" to branch.trim().ifBlank { null },
        "managerId" to managerId?.takeIf { mobilePeopleId.matches(it) },
        "email" to email.trim().ifBlank { null },
        "phone" to phone.trim().ifBlank { null },
        "nationalId" to nationalId.trim().ifBlank { null },
        "code" to code.trim().ifBlank { null },
        "startDate" to startDate?.toString(),
        "birthDate" to birthDate?.toString(),
        "paymentMethod" to paymentMethod.trim().ifBlank { null },
        "account" to account.trim().ifBlank { null },
    )

    companion object {
        fun of(record: PersonRecord, paymentMethod: String? = record.paymentMethod, account: String? = record.account) =
            PersonEdit(record.name, record.position ?: "", record.department ?: "", record.branch ?: "",
                record.managerId, record.email ?: "", record.phone ?: "", record.nationalId ?: "",
                record.code ?: "", record.startDate, record.birthDate, paymentMethod ?: "", account ?: "")

        /** The same phone rule the web applies, including Egypt's mobile shape and nothing more. */
        fun phoneProblem(raw: String): Int {
            if (raw.isBlank()) return 0
            if (raw.length > 60 || !personPhoneChars.matches(raw)) return R.string.mobile_people_error_phone_chars
            val compact = raw.replace(Regex("[\\s\\-().]"), "")
            if (!Regex("\\+?\\d+").matches(compact)) return R.string.mobile_people_error_phone_chars
            val digits = compact.removePrefix("+")
            if (digits.length !in 7..15) return R.string.mobile_people_error_phone
            if (compact.startsWith("01") && !Regex("01[0125]\\d{8}").matches(compact))
                return R.string.mobile_people_error_phone_egypt
            if (compact.startsWith("+201") && !Regex("\\+201[0125]\\d{8}").matches(compact))
                return R.string.mobile_people_error_phone_egypt
            return 0
        }
    }
}

internal data class PersonEditErrors(
    val name: Int = 0, val email: Int = 0, val phone: Int = 0, val nationalId: Int = 0, val code: Int = 0,
    val startDate: Int = 0, val birthDate: Int = 0, val paymentMethod: Int = 0, val account: Int = 0,
) {
    val isEmpty: Boolean get() = name == 0 && email == 0 && phone == 0 && nationalId == 0 && code == 0 &&
        startDate == 0 && birthDate == 0 && paymentMethod == 0 && account == 0
}
