package space.thefive.hr.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/** One thing that wants a person: a leave request, a missing document, a punch to verify. */
internal data class Lane6Attention(val id: String, val title: String, val detail: String?, val target: String) {
    companion object {
        fun parse(row: JSONObject): Lane6Attention {
            val id = row.getString("id")
            require(id.isNotBlank() && id.length <= 64 && id.none { it.isWhitespace() })
            val target = row.optString("target", "")
            require(target in setOf("leaves", "approvals", "documents", "attendance", "payroll", "people", "teams", "dina", ""))
            return Lane6Attention(id, row.getString("title"),
                if (row.isNull("detail")) null else row.getString("detail"), target)
        }
    }
}

/** A request in flight, shown as the web's preview shows it. */
internal data class Lane6RequestPreview(val id: String, val kind: String, val title: String,
    val who: String?, val status: String, val at: String?) {
    companion object {
        fun parse(row: JSONObject): Lane6RequestPreview {
            val id = row.getString("id")
            require(id.isNotBlank() && id.length <= 64 && id.none { it.isWhitespace() })
            return Lane6RequestPreview(id, row.optString("kind", "leave"), row.getString("title"),
                if (row.isNull("who")) null else row.getString("who"),
                row.optString("status", "pending"),
                if (row.isNull("at")) null else row.getString("at"))
        }
    }
}

internal data class Lane6DinaPulse(val summary: String?, val items: List<Pair<String, String?>>) {
    companion object {
        fun parse(json: JSONObject?): Lane6DinaPulse {
            if (json == null) return Lane6DinaPulse(null, emptyList())
            val rows = json.optJSONArray("items") ?: org.json.JSONArray()
            require(rows.length() <= 6)
            return Lane6DinaPulse(if (json.isNull("summary")) null else json.optString("summary"),
                (0 until rows.length()).map { index ->
                    val row = rows.getJSONObject(index)
                    row.getString("title") to (if (row.isNull("detail")) null else row.getString("detail"))
                })
        }
    }
}

internal data class Lane6HomeToday(val status: String, val checkedInAt: String?, val checkedOutAt: String?)

/** The whole Home page the web draws, read in one call. */
internal data class Lane6HomeDashboard(
    val kpis: List<Pair<String, String>>,
    val attention: List<Lane6Attention>,
    val requests: List<Lane6RequestPreview>,
    val dina: Lane6DinaPulse,
    val shortcuts: List<Pair<String, String>>,
    val today: Lane6HomeToday?,
) {
    companion object {
        fun parse(body: String, workplace: String): Lane6HomeDashboard {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace)
            val kpiRows = json.optJSONArray("kpis") ?: org.json.JSONArray()
            require(kpiRows.length() in 0..4)
            val kpis = (0 until kpiRows.length()).map { index ->
                val row = kpiRows.getJSONObject(index)
                row.getString("label") to row.getString("value")
            }
            val attentionRows = json.optJSONArray("attention") ?: org.json.JSONArray()
            require(attentionRows.length() <= 20)
            val requestRows = json.optJSONArray("requests") ?: org.json.JSONArray()
            require(requestRows.length() <= 10)
            val shortcutRows = json.optJSONArray("shortcuts") ?: org.json.JSONArray()
            require(shortcutRows.length() <= 8)
            val today = json.optJSONObject("today")?.let {
                val status = it.optString("status", "not_started")
                require(status in setOf("not_started", "checked_in", "checked_out", "pending"))
                Lane6HomeToday(status,
                    if (it.isNull("checkedInAt")) null else it.getString("checkedInAt"),
                    if (it.isNull("checkedOutAt")) null else it.getString("checkedOutAt"))
            }
            return Lane6HomeDashboard(
                kpis = kpis,
                attention = (0 until attentionRows.length()).map { Lane6Attention.parse(attentionRows.getJSONObject(it)) },
                requests = (0 until requestRows.length()).map { Lane6RequestPreview.parse(requestRows.getJSONObject(it)) },
                dina = Lane6DinaPulse.parse(json.optJSONObject("dina")),
                shortcuts = (0 until shortcutRows.length()).map { index ->
                    val row = shortcutRows.getJSONObject(index)
                    row.getString("label") to row.getString("section")
                },
                today = today,
            )
        }
    }
}

/**
 * Home as the web draws it, in its order: what today is, the numbers, what needs attention,
 * what is waiting, what Dina is doing, and the ways in. The four tiles the phone used to show
 * were the middle of this page without the rest of it.
 */
@Composable
internal fun Lane6HomeDashboardScreen(api: Lane6Api, reloadKey: Int, onSessionRejected: () -> Unit,
    onSection: (String) -> Unit, onCheckin: (PunchKind) -> Unit) {
    Lane6Load(key = "home-dashboard", reload = reloadKey, onSessionRejected = onSessionRejected,
        fetch = { api.read("/api/mobile/v1/home/dashboard") },
        parse = { Lane6HomeDashboard.parse(it, api.workplace) }) { home ->
        home.today?.let { today ->
            FiveCard {
                Text(stringResource(R.string.lane6_home_today), style = FiveHrTheme.textStyles.smallBold,
                    color = FiveHrTheme.colors.textQuiet)
                Text(when (today.status) {
                    "checked_in" -> stringResource(R.string.lane6_home_in_at, today.checkedInAt ?: "")
                    "checked_out" -> stringResource(R.string.lane6_home_out_at, today.checkedOutAt ?: "")
                    "pending" -> stringResource(R.string.lane6_home_pending)
                    else -> stringResource(R.string.lane6_home_not_in)
                }, style = FiveHrTheme.textStyles.itemTitle)
                when (today.status) {
                    "not_started" -> FivePrimaryButton(
                        stringResource(R.string.mobile_attendance_check_in), { onCheckin(PunchKind.In) })
                    "checked_in" -> FiveSecondaryButton(
                        stringResource(R.string.mobile_attendance_check_out), { onCheckin(PunchKind.Out) }, tinted = true)
                    else -> Lane6Caption(stringResource(R.string.lane6_home_done_today))
                }
            }
        }
        if (home.kpis.size >= 2) FiveHrNumberTiles(home.kpis)
        if (home.attention.isNotEmpty()) {
            Lane6Section(stringResource(R.string.lane6_home_attention)) {
                home.attention.forEach { item ->
                    FiveHrGroupRow(item.title, item.detail, onClick = { onSection(item.target) },
                        start = { Lane6GlyphTile("bell", Lane6Tone.Attention) },
                        modifier = Modifier.testTag("lane6-attention-" + item.id))
                }
            }
        }
        if (home.requests.isNotEmpty()) {
            Lane6Section(stringResource(R.string.lane6_home_requests)) {
                home.requests.forEach { request ->
                    FiveHrGroupRow(request.title,
                        listOfNotNull(request.who, lane6Stamp(request.at)).joinToString(" · ")
                            .ifBlank { null },
                        onClick = { onSection("leaves") },
                        start = { Lane6GlyphTile("clock") },
                        end = { Lane6Chip(stringResource(lane6RequestStatus(request.status))) })
                }
            }
        }
        if (home.dina.summary != null || home.dina.items.isNotEmpty()) {
            FiveCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FiveHrDinaRowPortrait()
                    Text(stringResource(R.string.lane6_home_dina), Modifier.weight(1f),
                        style = FiveHrTheme.textStyles.itemTitle)
                    Lane6TextAction(stringResource(R.string.lane6_home_ask), { onSection("dina") })
                }
                home.dina.summary?.let {
                    Text(it, style = FiveHrTheme.textStyles.body, color = FiveHrTheme.colors.text)
                }
                home.dina.items.forEach { (title, detail) ->
                    Column(Modifier.fillMaxWidth().clip(FiveHrTheme.shapes.control)
                        .background(FiveHrTheme.colors.brandTint).padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(title, style = FiveHrTheme.textStyles.smallBold)
                        if (detail != null) Lane6Caption(detail)
                    }
                }
            }
        }
        if (home.shortcuts.isNotEmpty()) {
            Lane6Section(stringResource(R.string.lane6_home_shortcuts)) {
                home.shortcuts.forEach { (label, section) ->
                    FiveHrGroupRow(label, null, onClick = { onSection(section) },
                        start = { Lane6GlyphTile(lane6SectionGlyph(section)) })
                }
            }
        }
    }
}

internal fun lane6RequestStatus(status: String): Int = when (status) {
    "approved" -> R.string.lane6_home_status_approved
    "declined", "rejected" -> R.string.lane6_home_status_declined
    "cancelled" -> R.string.lane6_home_status_cancelled
    else -> R.string.lane6_home_status_pending
}

internal fun lane6SectionGlyph(section: String): String = when (section) {
    "leaves" -> "clock"
    "approvals" -> "check"
    "documents" -> "document"
    "attendance" -> "clock"
    "payroll" -> "payroll"
    "people" -> "people"
    "teams" -> "people"
    "dina" -> "more"
    "office" -> "office"
    else -> "home"
}
