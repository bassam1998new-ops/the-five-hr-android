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

internal data class Lane6HomeToday(val status: String, val checkedInAt: String?, val checkedOutAt: String?)

/** The whole Home page the web draws, read in one call. */
internal data class Lane6HomeDashboard(
    val kpis: List<Pair<String, String>>,
    val attention: List<Lane6Attention>,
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
                today = today,
            )
        }
    }
}

/**
 * Home as the web draws it, in its order: what today is, the numbers, what needs attention,
 * the numbers and who is waiting on something. The four tiles the phone used to show were the middle
 * of this page without the rest of it; the per-request rows are gone because the web's Home has no
 * such list - it shows counts, and the approvals screen owns the rows.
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
    }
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
