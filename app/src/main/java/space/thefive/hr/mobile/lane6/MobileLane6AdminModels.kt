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
    /** The write ops the server will accept for this row; empty means the row is not editable. */
    val actions: List<String> = emptyList(),
    /** A row op's starting values, when the server sends them with the row. */
    val values: Map<String, String> = emptyMap(),
    /**
     * The row's own raw version, for a write the web fences on it (a project's updated_at). The
     * phone sends it back untouched; it is never displayed and never built from a clock. A row
     * read without one cannot be version-fenced, so the write that needs it is refused.
     */
    val version: String? = null,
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
                actions = lane6Strings(row.optJSONArray("actions")),
                values = lane6StringMap(row.optJSONObject("values")),
                version = (if (row.isNull("version")) null else row.optString("version"))
                    ?.trim()?.take(64)?.ifBlank { null },
            )
        }
    }
}

/** The op ids a row accepts, whether the server sends bare ids or objects carrying them. */
internal fun lane6Strings(json: org.json.JSONArray?): List<String> {
    if (json == null) return emptyList()
    return (0 until json.length()).mapNotNull { index ->
        val value = json.opt(index)
        when (value) {
            is String -> value.ifBlank { null }
            is JSONObject -> value.optString("id").ifBlank { null }
            else -> null
        }
    }
}

/** A value the page or a row sends as a set of string fields. */
internal fun lane6StringMap(json: JSONObject?): Map<String, String> {
    if (json == null) return emptyMap()
    val out = LinkedHashMap<String, String>()
    json.keys().forEach { key -> if (!json.isNull(key)) out[key] = json.optString(key) }
    return out
}

/**
 * The write ops a page declares. The declaration is the contract: the server refuses an unknown
 * op, an unknown field, a missing required field, an over-length value or a choice outside its
 * options before any handler runs, so the sheet builds itself from this rather than from a
 * screen's own idea of a form.
 */
internal data class Lane6WriteOp(
    val id: String,
    val label: String,
    /** "page" or "row". */
    val target: String,
    val fields: List<Lane6WriteField>,
) {
    companion object {
        fun parse(row: JSONObject): Lane6WriteOp {
            val id = row.getString("id")
            require(id.isNotBlank() && id.length <= 64)
            val fields = row.optJSONArray("fields") ?: org.json.JSONArray()
            require(fields.length() <= 40)
            return Lane6WriteOp(
                id = id,
                label = row.optString("label", id),
                target = row.optString("target", "row"),
                fields = (0 until fields.length()).map { Lane6WriteField.parse(fields.getJSONObject(it)) },
            )
        }
    }
}

/** One field of an op. `present` means the key must be in the body even when empty. */
internal data class Lane6WriteField(
    val name: String,
    val label: String,
    val type: String,
    val required: Boolean,
    val present: Boolean,
    val max: Int?,
    val options: List<String>,
    /**
     * The write needs this value but nobody edits it here - the web's currency concurrency check
     * is the first one. It is carried back exactly as read and never drawn. Absent means an
     * ordinary field, so a declaration that does not carry the flag behaves as it always did.
     */
    val carried: Boolean = false,
) {
    val isChoice: Boolean get() = type == "choice"
    val isLong: Boolean get() = type == "longtext"

    companion object {
        fun parse(row: JSONObject): Lane6WriteField {
            val name = row.getString("name")
            require(name.isNotBlank() && name.length <= 64)
            val options = row.optJSONArray("options")
            return Lane6WriteField(
                name = name,
                label = row.optString("label", name),
                type = row.optString("type", "text"),
                required = row.optBoolean("required", false),
                present = row.optBoolean("present", false),
                max = if (row.isNull("max")) null else row.optInt("max", 0).takeIf { it > 0 },
                options = if (options == null) emptyList()
                else (0 until options.length()).mapNotNull { options.optString(it).ifBlank { null } },
                carried = row.optBoolean("carried", false),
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
    /** The ops the server accepts on this page. Empty means the page is read only. */
    val writes: List<Lane6WriteOp> = emptyList(),
    /** A page op's starting values, when the server sends them with the page. */
    val form: Map<String, String> = emptyMap(),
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
                writes = (json.optJSONArray("writes") ?: org.json.JSONArray()).let { array ->
                    (0 until array.length()).map { Lane6WriteOp.parse(array.getJSONObject(it)) }
                },
                form = lane6StringMap(json.optJSONObject("form")),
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
