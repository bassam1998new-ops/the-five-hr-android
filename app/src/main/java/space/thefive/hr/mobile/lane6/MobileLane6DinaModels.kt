package space.thefive.hr.mobile

import org.json.JSONArray
import org.json.JSONObject

/** What Dina is doing without being asked, and what still needs a person. */
internal data class Lane6Automation(
    val id: String,
    val name: String,
    val trigger: String,
    val status: String,
    val lastRunAt: String?,
    val runs: Int,
    val needsAttention: Boolean,
) {
    val isActive: Boolean get() = status == "active"
    companion object {
        fun parse(row: JSONObject): Lane6Automation {
            val id = row.getString("id")
            require(mobilePunchKey.matches(id))
            val status = row.optString("status", "paused")
            require(status in setOf("active", "paused", "draft"))
            return Lane6Automation(id, row.getString("name"), row.optString("trigger", ""), status,
                if (row.isNull("lastRunAt")) null else row.getString("lastRunAt"),
                row.optInt("runs", 0).coerceAtLeast(0), row.optBoolean("needsAttention", false))
        }
    }
}

internal data class Lane6Automations(val items: List<Lane6Automation>, val canManage: Boolean) {
    companion object {
        fun parse(body: String, workplace: String): Lane6Automations {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace)
            val rows = json.getJSONArray("automations")
            require(rows.length() <= 50)
            val items = (0 until rows.length()).map { Lane6Automation.parse(rows.getJSONObject(it)) }
            require(items.map { it.id }.distinct().size == items.size)
            return Lane6Automations(items, json.optBoolean("canManage", false))
        }
    }
}

/** A document Dina learns from. `status` says whether it still matches what the company runs. */
/** One automation opened: the same record, and whether this person may change it.
 * The web's automation is a trigger and a version, so there is no steps key to read here. */
internal data class Lane6AutomationDetail(
    val automation: Lane6Automation,
    val canEdit: Boolean,
) {
    companion object {
        fun parse(body: String, workplace: String, expected: String): Lane6AutomationDetail {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace)
            val automation = Lane6Automation.parse(json.getJSONObject("automation"))
            require(automation.id == expected)
            return Lane6AutomationDetail(automation, json.optBoolean("canEdit", false))
        }
    }
}

internal data class Lane6KnowledgeItem(val id: String, val title: String, val kind: String,
    val updatedAt: String?, val owner: String?) {
    companion object {
        fun parse(row: JSONObject): Lane6KnowledgeItem {
            val id = row.getString("id")
            require(mobilePeopleId.matches(id))
            // No status key is read: the web's documents carry status, version and visibility, and
            // "stale" there is a refusal code for a document that changed under you, not a state.
            return Lane6KnowledgeItem(id, row.getString("title"), row.optString("kind", "document"),
                if (row.isNull("updatedAt")) null else row.getString("updatedAt"),
                if (row.isNull("owner")) null else row.getString("owner"))
        }
    }
}

internal data class Lane6Knowledge(val items: List<Lane6KnowledgeItem>) {
    companion object {
        fun parse(body: String, workplace: String): Lane6Knowledge {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace)
            val rows = json.getJSONArray("items")
            require(rows.length() <= 100)
            return Lane6Knowledge((0 until rows.length()).map { Lane6KnowledgeItem.parse(rows.getJSONObject(it)) })
        }
    }
}

/** A file Dina made or read. */
internal data class Lane6DinaFile(val id: String, val name: String, val kind: String, val size: Long?,
    val createdAt: String?, val source: String?) {
    companion object {
        fun parse(row: JSONObject): Lane6DinaFile {
            val id = row.getString("id")
            require(mobilePeopleId.matches(id))
            return Lane6DinaFile(id, row.getString("name"), row.optString("kind", "file"),
                if (row.isNull("size")) null else row.optLong("size"),
                if (row.isNull("createdAt")) null else row.getString("createdAt"),
                if (row.isNull("source")) null else row.getString("source"))
        }
    }
}

internal data class Lane6DinaFiles(val items: List<Lane6DinaFile>) {
    companion object {
        fun parse(body: String, workplace: String): Lane6DinaFiles {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace)
            val rows = json.getJSONArray("files")
            require(rows.length() <= 100)
            return Lane6DinaFiles((0 until rows.length()).map { Lane6DinaFile.parse(rows.getJSONObject(it)) })
        }
    }
}

/** What Dina did, in order. The web's daybook case carries no timestamp of its own and no
 * outcome, so neither does this record: a null `at` simply draws no time line. */
internal data class Lane6DaybookEntry(val id: String, val at: String?, val kind: String, val title: String,
    val body: String?) {
    companion object {
        fun parse(row: JSONObject): Lane6DaybookEntry {
            val id = row.getString("id")
            require(mobilePunchKey.matches(id))
            return Lane6DaybookEntry(id, if (row.isNull("at")) null else row.getString("at"),
                row.optString("kind", "action"), row.getString("title"),
                if (row.isNull("body")) null else row.getString("body"))
        }
    }
}

internal data class Lane6Daybook(val items: List<Lane6DaybookEntry>) {
    companion object {
        fun parse(body: String, workplace: String): Lane6Daybook {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace)
            val rows = json.getJSONArray("entries")
            require(rows.length() <= 100)
            return Lane6Daybook((0 until rows.length()).map { Lane6DaybookEntry.parse(rows.getJSONObject(it)) })
        }
    }
}

/** The Dina home: what is running, what it knows, what it made and what it did today. */
internal data class Lane6DinaSummary(
    val activeAutomations: Int?,
    val automationsNeedAttention: Int?,
    val knowledgeItems: Int?,
    val files: Int?,
    val daybookToday: Int?,
    val canManage: Boolean,
) {
    companion object {
        fun parse(body: String, workplace: String): Lane6DinaSummary {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace)
            // A block the server does not send is a number nobody measured: it stays absent here
            // instead of becoming a zero, and the screen draws nothing for it. A block sent with a
            // zero is a real zero and draws.
            fun count(block: JSONObject?, key: String): Int? =
                if (block != null && block.has(key) && !block.isNull(key))
                    block.optInt(key).coerceAtLeast(0) else null
            val automations = json.optJSONObject("automations")
            val knowledge = json.optJSONObject("knowledge")
            val files = json.optJSONObject("files")
            val daybook = json.optJSONObject("daybook")
            return Lane6DinaSummary(
                activeAutomations = count(automations, "active"),
                automationsNeedAttention = count(automations, "needsAttention"),
                knowledgeItems = count(knowledge, "items"),
                files = count(files, "count"),
                daybookToday = count(daybook, "today"),
                canManage = json.optBoolean("canManage", false),
            )
        }
    }
}
