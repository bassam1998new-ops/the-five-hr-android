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

/** One step of an automation, in the order the studio shows it. */
internal data class Lane6AutomationStep(val id: String, val kind: String, val title: String, val enabled: Boolean) {
    companion object {
        fun parse(row: JSONObject): Lane6AutomationStep {
            val id = row.getString("id")
            require(mobilePunchKey.matches(id))
            return Lane6AutomationStep(id, row.optString("kind", "action"), row.getString("title"),
                row.optBoolean("enabled", true))
        }
    }
}

internal data class Lane6AutomationDetail(
    val automation: Lane6Automation,
    val steps: List<Lane6AutomationStep>,
    val canEdit: Boolean,
) {
    companion object {
        fun parse(body: String, workplace: String, expected: String): Lane6AutomationDetail {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace)
            val automation = Lane6Automation.parse(json.getJSONObject("automation"))
            require(automation.id == expected)
            val rows = json.getJSONArray("steps")
            require(rows.length() <= 40)
            return Lane6AutomationDetail(automation,
                (0 until rows.length()).map { Lane6AutomationStep.parse(rows.getJSONObject(it)) },
                json.optBoolean("canEdit", false))
        }
    }
}

/** A document Dina learns from. `status` says whether it still matches what the company runs. */
internal data class Lane6KnowledgeItem(val id: String, val title: String, val kind: String,
    val status: String, val updatedAt: String?, val owner: String?) {
    companion object {
        fun parse(row: JSONObject): Lane6KnowledgeItem {
            val id = row.getString("id")
            require(mobilePeopleId.matches(id))
            val status = row.optString("status", "fresh")
            require(status in setOf("fresh", "stale", "processing"))
            return Lane6KnowledgeItem(id, row.getString("title"), row.optString("kind", "document"), status,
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

/** What Dina did, in order, with how it ended. */
internal data class Lane6DaybookEntry(val id: String, val at: String?, val kind: String, val title: String,
    val body: String?, val outcome: String) {
    companion object {
        fun parse(row: JSONObject): Lane6DaybookEntry {
            val id = row.getString("id")
            require(mobilePunchKey.matches(id))
            val outcome = row.optString("outcome", "done")
            require(outcome in setOf("done", "waiting", "failed", "skipped"))
            return Lane6DaybookEntry(id, if (row.isNull("at")) null else row.getString("at"),
                row.optString("kind", "action"), row.getString("title"),
                if (row.isNull("body")) null else row.getString("body"), outcome)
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
    val activeAutomations: Int,
    val automationsNeedAttention: Int,
    val knowledgeItems: Int,
    val knowledgeStale: Int,
    val files: Int,
    val daybookToday: Int,
    val canManage: Boolean,
) {
    companion object {
        fun parse(body: String, workplace: String): Lane6DinaSummary {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace)
            val automations = json.getJSONObject("automations")
            val knowledge = json.getJSONObject("knowledge")
            val files = json.getJSONObject("files")
            val daybook = json.getJSONObject("daybook")
            return Lane6DinaSummary(
                activeAutomations = automations.optInt("active", 0).coerceAtLeast(0),
                automationsNeedAttention = automations.optInt("needsAttention", 0).coerceAtLeast(0),
                knowledgeItems = knowledge.optInt("items", 0).coerceAtLeast(0),
                knowledgeStale = knowledge.optInt("stale", 0).coerceAtLeast(0),
                files = files.optInt("count", 0).coerceAtLeast(0),
                daybookToday = daybook.optInt("today", 0).coerceAtLeast(0),
                canManage = json.optBoolean("canManage", false),
            )
        }
    }
}

/** A step the studio can add, offered by the server so the phone never invents one. */
internal data class Lane6StepCatalog(val steps: List<String>) {
    companion object {
        fun parse(body: String, workplace: String): Lane6StepCatalog {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace)
            val rows: JSONArray = json.getJSONArray("steps")
            require(rows.length() <= 40)
            return Lane6StepCatalog((0 until rows.length()).map { rows.getString(it) }.filter { it.isNotBlank() })
        }
    }
}

internal fun lane6OutcomeLabel(outcome: String): Int = when (outcome) {
    "done" -> space.thefive.hr.R.string.lane6_dina_outcome_done
    "waiting" -> space.thefive.hr.R.string.lane6_dina_outcome_waiting
    "failed" -> space.thefive.hr.R.string.lane6_dina_outcome_failed
    else -> space.thefive.hr.R.string.lane6_dina_outcome_skipped
}
