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
    /**
     * The writes this row offers, by op id. Empty on a row the caller may not change - the server
     * names an action only where its own permission check would allow it, so the phone never draws
     * a button that the write would then refuse.
     */
    val actions: List<String> = emptyList(),
    /**
     * The row's own raw version, for a write the web fences on it (a project's updated_at). The
     * phone sends it back untouched; it is never displayed and never built from a clock.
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
                version = (if (row.isNull("version")) null else row.optString("version"))
                    ?.trim()?.take(64)?.ifBlank { null },
                actions = (row.optJSONArray("actions")?.let { list ->
                    (0 until minOf(list.length(), 8)).mapNotNull { index ->
                        list.optString(index).trim().take(64).ifBlank { null }
                    }
                } ?: emptyList()),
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
    /** What this area accepts when it can be written. Empty on a read-only area. */
    val writes: List<Lane6AdminWrite> = emptyList(),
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
                writes = (json.optJSONArray("writes")?.let { list ->
                    (0 until minOf(list.length(), 12)).mapNotNull { index ->
                        runCatching { Lane6AdminWrite.parse(list.getJSONObject(index)) }.getOrNull()
                    }
                } ?: emptyList()),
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
 * One write an admin area accepts: the op the phone posts back, what it is called, whether it is
 * offered on the page or on a row, and the fields it takes. The phone renders the fields it is
 * given rather than knowing an area's shape, so an area that grows a write does not need a new
 * screen - and an op the phone has no string for still draws the server's English label.
 */
internal data class Lane6AdminWrite(
    val id: String,
    val label: String,
    val target: String,
    val fields: List<Lane6AdminWriteField>,
) {
    val onRow: Boolean get() = target == "row"

    companion object {
        fun parse(json: JSONObject): Lane6AdminWrite {
            val id = json.getString("id")
            require(id.isNotBlank() && id.length <= 64 && id.none { it.isWhitespace() })
            val fields = json.optJSONArray("fields")?.let { list ->
                (0 until minOf(list.length(), 12)).map { Lane6AdminWriteField.parse(list.getJSONObject(it)) }
            } ?: emptyList()
            return Lane6AdminWrite(
                id = id,
                label = json.optString("label", id),
                target = json.optString("target", "page"),
                fields = fields,
            )
        }
    }
}

/** One field of a write. `type` is text, longtext, date or choice; a choice carries its options. */
internal data class Lane6AdminWriteField(
    val name: String,
    val label: String,
    val type: String,
    val required: Boolean,
    val max: Int,
    val options: List<Lane6AdminWriteOption>,
) {
    companion object {
        fun parse(json: JSONObject): Lane6AdminWriteField {
            val name = json.getString("name")
            require(name.isNotBlank() && name.length <= 40 && name.none { it.isWhitespace() })
            val options = json.optJSONArray("options")?.let { list ->
                (0 until minOf(list.length(), 40)).map { index ->
                    val option = list.getJSONObject(index)
                    Lane6AdminWriteOption(option.getString("value").take(64), option.optString("label"))
                }
            } ?: emptyList()
            return Lane6AdminWriteField(
                name = name,
                label = json.optString("label", name),
                type = json.optString("type", "text"),
                required = json.optBoolean("required", false),
                max = json.optInt("max", 5000).coerceIn(1, 5000),
                options = options,
            )
        }
    }
}

internal data class Lane6AdminWriteOption(val value: String, val label: String)
