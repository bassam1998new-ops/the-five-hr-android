package space.thefive.hr.mobile

import org.json.JSONObject
import space.thefive.hr.R

/** One row of an admin page: a report, an audit line, a key, a project, a ticket. */
internal data class Lane6AdminRow(
    val id: String,
    val title: String,
    val subtitle: String?,
    val value: String?,
    val status: String?,
    val glyph: String?,
    /**
     * A second line the web shows under the row's own line: a task's notes, a ticket's first
     * words. Absent on most rows, and then the row looks exactly as it did before. It exists
     * because the phone has no detail page to open, so a field the web can reach and the phone
     * cannot would be information lost for good.
     */
    val detail: String?,
    /**
     * A stable slug for a row whose title is a field label rather than content - legal_name,
     * tax_id. The phone draws its own translated label for a slug it knows and falls back to
     * the server's English label for one it does not, so an area nobody has localized yet reads
     * in English instead of showing a raw key. Null on rows whose title is the content itself.
     */
    val fieldKey: String? = null,
) {
    companion object {
        fun parse(row: JSONObject): Lane6AdminRow {
            val id = row.getString("id")
            require(id.isNotBlank() && id.length <= 64 && id.none { it.isWhitespace() })
            return Lane6AdminRow(
                id = id,
                title = row.getString("title"),
                subtitle = if (row.isNull("subtitle")) null else row.getString("subtitle"),
                value = if (row.isNull("value")) null else row.getString("value"),
                status = if (row.isNull("status")) null else row.getString("status"),
                glyph = if (row.isNull("glyph")) null else row.getString("glyph"),
                detail = if (row.isNull("detail")) null
                    else row.getString("detail").trim().take(400).ifBlank { null },
                fieldKey = (if (row.isNull("key")) null else row.optString("key"))
                    ?: (if (row.isNull("fieldKey")) null else row.optString("fieldKey"))
                    ?.trim()?.take(64)?.ifBlank { null },
            )
        }
    }
}

internal data class Lane6AdminFilter(val id: String, val label: String, val count: Int) {
    companion object {
        fun parse(row: JSONObject): Lane6AdminFilter {
            val id = row.getString("id")
            require(id.isNotBlank() && id.length <= 32 && id.none { it.isWhitespace() })
            return Lane6AdminFilter(id, row.getString("label"), row.optInt("count", 0).coerceAtLeast(0))
        }
    }
}

/**
 * One admin area, read whole: a title, an optional note that says what the page is, the filters
 * the server offers, and the rows. The phone renders what it is given rather than guessing an
 * area's shape, so an area that grows on the web does not need a new phone screen.
 */
internal data class Lane6AdminArea(
    val title: String,
    val note: String?,
    val filters: List<Lane6AdminFilter>,
    val rows: List<Lane6AdminRow>,
    val searchable: Boolean,
    val canWrite: Boolean,
    /** The company form as the write takes it; null on every other area and on a read-only one. */
    val form: Lane6CompanyForm? = null,
) {
    companion object {
        fun parse(body: String, workplace: String): Lane6AdminArea {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace)
            val filterRows = json.optJSONArray("filters") ?: org.json.JSONArray()
            require(filterRows.length() <= 12)
            val rows = json.getJSONArray("rows")
            require(rows.length() <= 100)
            val items = (0 until rows.length()).map { Lane6AdminRow.parse(rows.getJSONObject(it)) }
            require(items.map { it.id }.distinct().size == items.size)
            return Lane6AdminArea(
                title = json.optString("title", ""),
                note = if (json.isNull("note")) null else json.getString("note"),
                filters = (0 until filterRows.length()).map { Lane6AdminFilter.parse(filterRows.getJSONObject(it)) },
                rows = items,
                searchable = json.optBoolean("searchable", false),
                canWrite = json.optBoolean("canWrite", false),
                form = Lane6CompanyForm.parse(if (json.isNull("form")) null else json.optJSONObject("form")),
            )
        }
    }
}

/** The areas the phone offers, in the order Settings V85 groups them. */
internal enum class Lane6AdminAreaKey(val key: String, val label: Int, val glyph: String, val detail: Int) {
    Company("company", R.string.lane6_admin_company, "office", R.string.lane6_admin_company_detail),
    Billing("billing", R.string.lane6_admin_billing, "payroll", R.string.lane6_admin_billing_detail),
    Hiring("hiring", R.string.lane6_admin_hiring, "people", R.string.lane6_admin_hiring_detail),
    DinaLimits("dina-limits", R.string.lane6_admin_dina_limits, "more", R.string.lane6_admin_dina_limits_detail),
    Reports("reports", R.string.lane6_admin_reports, "document", R.string.lane6_admin_reports_detail),
    Audit("audit", R.string.lane6_admin_audit, "clock", R.string.lane6_admin_audit_detail),
    Developer("developer", R.string.lane6_admin_developer, "settings", R.string.lane6_admin_developer_detail),
    Finance("finance", R.string.lane6_admin_finance, "payroll", R.string.lane6_admin_finance_detail),
    Tasks("tasks", R.string.lane6_admin_tasks, "check", R.string.lane6_admin_tasks_detail),
    Calendar("calendar", R.string.lane6_admin_calendar, "calendar", R.string.lane6_admin_calendar_detail),
    Projects("projects", R.string.lane6_admin_projects, "people", R.string.lane6_admin_projects_detail),
    Assets("assets", R.string.lane6_admin_assets, "office", R.string.lane6_admin_assets_detail),
    Updates("updates", R.string.lane6_admin_updates, "bell", R.string.lane6_admin_updates_detail),
    Support("support", R.string.lane6_admin_support, "bell", R.string.lane6_admin_support_detail),
    Search("search", R.string.lane6_admin_search, "search", R.string.lane6_admin_search_detail),
}

/**
 * The company form as the web writes it: the whole thing every time, because its write action
 * writes every key unconditionally. Seven of these are required even when empty, and an empty
 * string is a person clearing a field while a missing key is refused - so the phone must send
 * all twelve, with the values it read and only the one the person changed replaced.
 *
 * The read names some of them differently from the write (reg_no, currency), which is why each
 * field carries both its read slug and its body key.
 */
internal data class Lane6CompanyForm(
    val name: String,
    val legalName: String,
    val taxId: String,
    val address: String,
    val phone: String,
    val email: String,
    val financialYearStart: String,
    val registrationNumber: String,
    val legalNameAr: String,
    val addressEn: String,
    val addressAr: String,
    val expectedCurrency: String,
) {
    /** The same form with one field changed, by the slug the row carried. */
    fun with(slug: String, value: String): Lane6CompanyForm = when (slug) {
        "name" -> copy(name = value)
        "legal_name" -> copy(legalName = value)
        "tax_id" -> copy(taxId = value)
        "address" -> copy(address = value)
        "phone" -> copy(phone = value)
        "email" -> copy(email = value)
        "financial_year_start" -> copy(financialYearStart = value)
        "reg_no" -> copy(registrationNumber = value)
        "legal_name_ar" -> copy(legalNameAr = value)
        "address_en" -> copy(addressEn = value)
        "address_ar" -> copy(addressAr = value)
        "currency" -> copy(expectedCurrency = value)
        else -> this
    }

    fun toJson(): JSONObject = JSONObject()
        .put("name", name)
        .put("legalName", legalName)
        .put("taxId", taxId)
        .put("address", address)
        .put("phone", phone)
        .put("email", email)
        .put("financialYearStart", financialYearStart)
        .put("registrationNumber", registrationNumber)
        .put("legalNameAr", legalNameAr)
        .put("addressEn", addressEn)
        .put("addressAr", addressAr)
        .put("expectedCurrency", expectedCurrency)

    companion object {
        /** Read slug -> body key, in the order the write action lists them. */
        val FIELDS: List<Pair<String, String>> = listOf(
            "name" to "name",
            "legal_name" to "legalName",
            "tax_id" to "taxId",
            "address" to "address",
            "phone" to "phone",
            "email" to "email",
            "financial_year_start" to "financialYearStart",
            "reg_no" to "registrationNumber",
            "legal_name_ar" to "legalNameAr",
            "address_en" to "addressEn",
            "address_ar" to "addressAr",
            "currency" to "expectedCurrency",
        )

        private val KEYS: List<String> = listOf(
            "name", "legalName", "taxId", "address", "phone", "email", "financialYearStart",
            "registrationNumber", "legalNameAr", "addressEn", "addressAr", "expectedCurrency",
        )

        /**
         * The page's own form, or null when it did not send one or sent it short. Null means the
         * page is not editable: the write takes every key unconditionally, so a body missing one
         * would clear a field nobody looked at, and the server cannot tell that from a person
         * clearing it on purpose.
         */
        fun parse(json: JSONObject?): Lane6CompanyForm? {
            if (json == null) return null
            if (KEYS.any { json.isNull(it) }) return null
            return Lane6CompanyForm(
                name = json.getString("name"),
                legalName = json.getString("legalName"),
                taxId = json.getString("taxId"),
                address = json.getString("address"),
                phone = json.getString("phone"),
                email = json.getString("email"),
                financialYearStart = json.getString("financialYearStart"),
                registrationNumber = json.getString("registrationNumber"),
                legalNameAr = json.getString("legalNameAr"),
                addressEn = json.getString("addressEn"),
                addressAr = json.getString("addressAr"),
                expectedCurrency = json.getString("expectedCurrency"),
            )
        }
    }
}
