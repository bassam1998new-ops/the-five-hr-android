package space.thefive.hr.feature.leave

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.thefive.hr.R
import space.thefive.hr.core.network.LeaveRequestItem
import space.thefive.hr.core.network.LeaveTeamBalanceRow
import space.thefive.hr.feature.attendance.localizedSundayFirstWeekdays
import space.thefive.hr.ui.components.FiveGlyph
import space.thefive.hr.ui.components.FiveHrAvatar
import space.thefive.hr.ui.components.FiveHrProgressRing
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Interactive Prototype v13 inline range calendar inside Leave Request form (`time.js` `lvnew`).
 * Tap start date, then tap end date to fill `fromDate` and `toDate` with live visual range highlight.
 */
@Composable
fun LeaveRangeCalendarPicker(
    fromDateIso: String,
    toDateIso: String,
    isArabic: Boolean,
    onRangeSelected: (fromIso: String, toIso: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val startParsed = remember(fromDateIso) { runCatching { LocalDate.parse(fromDateIso) }.getOrNull() }
    val endParsed = remember(toDateIso) { runCatching { LocalDate.parse(toDateIso) }.getOrNull() }
    var visibleMonth by remember { mutableStateOf(startParsed?.let { YearMonth.from(it) } ?: YearMonth.now()) }
    val headers = remember(isArabic) { localizedSundayFirstWeekdays(isArabic) }
    val loc = if (isArabic) Locale.forLanguageTag("ar") else Locale.US
    val monthTitle = remember(visibleMonth, isArabic) {
        visibleMonth.atDay(1).format(DateTimeFormatter.ofPattern("MMMM yyyy", loc))
    }

    val firstDay = visibleMonth.atDay(1)
    val startOffset = firstDay.dayOfWeek.value % 7
    val totalDays = visibleMonth.lengthOfMonth()
    val cells: List<LocalDate?> = buildList {
        repeat(startOffset) { add(null) }
        for (d in 1..totalDays) add(visibleMonth.atDay(d))
        while (size % 7 != 0) add(null)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("lv_range_calendar"),
        shape = RoundedCornerShape(14.dp),
        color = FiveHrPalette.ProtoMutedSurface,
        border = BorderStroke(1.dp, FiveHrPalette.Line),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .clickable { visibleMonth = visibleMonth.minusMonths(1) }
                        .testTag("lv_cal_prev_month"),
                    contentAlignment = Alignment.Center,
                ) {
                    FiveGlyph("back", Modifier.size(16.dp), FiveHrPalette.Ink)
                }
                Text(
                    text = monthTitle,
                    style = FiveHrTheme.textStyles.smallBold,
                    color = FiveHrPalette.Ink,
                )
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .clickable { visibleMonth = visibleMonth.plusMonths(1) }
                        .testTag("lv_cal_next_month"),
                    contentAlignment = Alignment.Center,
                ) {
                    FiveGlyph("chevron", Modifier.size(16.dp), FiveHrPalette.Ink)
                }
            }

            Text(
                text = stringResource(R.string.v13_lv_calendar_pick_hint),
                style = FiveHrTheme.textStyles.small,
                color = FiveHrPalette.TextQuiet,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(modifier = Modifier.fillMaxWidth()) {
                headers.forEach { h ->
                    Text(
                        text = h,
                        style = FiveHrTheme.textStyles.smallBold,
                        color = FiveHrPalette.TextQuiet,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            cells.chunked(7).forEach { week ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    week.forEach { date ->
                        if (date == null) {
                            Spacer(modifier = Modifier.weight(1f).height(32.dp))
                        } else {
                            val isEdge = date == startParsed || date == endParsed
                            val inRange = startParsed != null && endParsed != null &&
                                !date.isBefore(startParsed) && !date.isAfter(endParsed)
                            val isWeekend = date.dayOfWeek == DayOfWeek.FRIDAY || date.dayOfWeek == DayOfWeek.SATURDAY
                            val bg = when {
                                isEdge -> FiveHrPalette.Brand
                                inRange -> FiveHrPalette.BrandTint
                                isWeekend -> FiveHrPalette.Surface.copy(alpha = 0.55f)
                                else -> FiveHrPalette.Surface
                            }
                            val fg = when {
                                isEdge -> Color.White
                                inRange -> FiveHrPalette.Brand
                                isWeekend -> FiveHrPalette.TextQuiet
                                else -> FiveHrPalette.Ink
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(32.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(bg)
                                    .clickable(role = Role.Button) {
                                        val s = startParsed
                                        val e = endParsed
                                        if (s == null || (e != null && s != e)) {
                                            onRangeSelected(date.toString(), date.toString())
                                        } else if (date.isBefore(s)) {
                                            onRangeSelected(date.toString(), s.toString())
                                        } else {
                                            onRangeSelected(s.toString(), date.toString())
                                        }
                                    }
                                    .testTag("lv_cal_day_${date.dayOfMonth}"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = date.dayOfMonth.toString(),
                                    style = FiveHrTheme.textStyles.small.copy(
                                        fontWeight = if (isEdge) FontWeight.Bold else FontWeight.Normal,
                                    ),
                                    color = fg,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Prototype v13 3-step Leave progress tracker (`stp3`: You asked -> Review -> Decision).
 */
@Composable
fun LeaveThreeStepTracker(
    status: String,
    modifier: Modifier = Modifier,
) {
    val norm = status.trim().lowercase(Locale.US)
    val step2Done = norm in setOf("approved", "rejected", "cancelled")
    val step3Done = norm in setOf("approved", "rejected", "cancelled")
    val step3Failed = norm == "rejected" || norm == "cancelled"

    val steps = listOf(
        Triple(stringResource(R.string.v13_lv_step_asked), true, false),
        Triple(stringResource(R.string.v13_lv_step_review), step2Done || norm == "pending" || norm == "more_info", false),
        Triple(stringResource(R.string.v13_lv_step_answer), step3Done, step3Failed),
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .testTag("lv_three_step_tracker"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        steps.forEachIndexed { idx, (label, done, isErr) ->
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                isErr -> FiveHrPalette.Failed
                                done -> FiveHrPalette.Brand
                                else -> FiveHrPalette.ProtoMutedSurface
                            },
                        )
                        .border(
                            1.dp,
                            when {
                                isErr -> FiveHrPalette.Failed
                                done -> FiveHrPalette.Brand
                                else -> FiveHrPalette.Line
                            },
                            CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (done) {
                        FiveGlyph(
                            name = if (isErr) "close" else "check",
                            modifier = Modifier.size(14.dp),
                            tint = Color.White,
                        )
                    } else {
                        Text(
                            text = (idx + 1).toString(),
                            style = FiveHrTheme.textStyles.smallBold,
                            color = FiveHrPalette.TextQuiet,
                        )
                    }
                }
                Text(
                    text = label,
                    style = FiveHrTheme.textStyles.small,
                    color = if (done) FiveHrPalette.Ink else FiveHrPalette.TextQuiet,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Prototype v13 2-week `"Who is away"` Gantt chart built strictly from real team leave requests.
 */
@Composable
fun LeaveWhoIsAwayGanttCard(
    requests: List<LeaveRequestItem>,
    onRequestClick: (LeaveRequestItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val today = remember { LocalDate.now() }
    val windowDays = remember(today) { (0L..13L).map { today.plusDays(it) } }
    val windowEnd = windowDays.last()

    val overlapping = remember(requests, today, windowEnd) {
        requests.filter { req ->
            val st = req.status.lowercase(Locale.US)
            if (st !in setOf("approved", "pending", "more_info")) return@filter false
            val from = runCatching { LocalDate.parse(req.fromDate) }.getOrNull() ?: return@filter false
            val to = runCatching { LocalDate.parse(req.toDate) }.getOrNull() ?: return@filter false
            !to.isBefore(today) && !from.isAfter(windowEnd)
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("lv_who_is_away_gantt"),
        shape = RoundedCornerShape(16.dp),
        color = FiveHrPalette.Surface,
        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
        shadowElevation = FiveHrTheme.elevation.Card,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.v13_lv_gantt_title),
                style = FiveHrTheme.textStyles.itemTitle,
                color = FiveHrPalette.Ink,
            )

            if (overlapping.isEmpty()) {
                Text(
                    text = stringResource(R.string.v13_lv_gantt_empty),
                    style = FiveHrTheme.textStyles.body,
                    color = FiveHrPalette.TextQuiet,
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Date column header row
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Spacer(modifier = Modifier.width(104.dp))
                        windowDays.forEach { d ->
                            val isWe = d.dayOfWeek == DayOfWeek.FRIDAY || d.dayOfWeek == DayOfWeek.SATURDAY
                            Text(
                                text = d.dayOfMonth.toString(),
                                style = FiveHrTheme.textStyles.smallBold,
                                color = if (isWe) FiveHrPalette.TextQuiet else FiveHrPalette.Ink,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.width(24.dp),
                            )
                        }
                    }

                    overlapping.forEach { req ->
                        val from = runCatching { LocalDate.parse(req.fromDate) }.getOrNull()
                        val to = runCatching { LocalDate.parse(req.toDate) }.getOrNull()
                        val isApproved = req.status.equals("approved", ignoreCase = true)
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onRequestClick(req) }
                                .padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier.width(104.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                FiveHrAvatar(
                                    name = req.employeeName?.takeIf { it.isNotBlank() } ?: req.leaveTypeName,
                                    size = 24.dp,
                                )
                                Text(
                                    text = (req.employeeName ?: req.leaveTypeName).substringBefore(" "),
                                    style = FiveHrTheme.textStyles.smallBold,
                                    color = FiveHrPalette.Ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            windowDays.forEach { d ->
                                val active = from != null && to != null && !d.isBefore(from) && !d.isAfter(to)
                                Box(
                                    modifier = Modifier
                                        .width(24.dp)
                                        .height(18.dp)
                                        .padding(horizontal = 1.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(
                                            when {
                                                active && isApproved -> FiveHrPalette.Brand
                                                active -> FiveHrPalette.Attention
                                                d.dayOfWeek == DayOfWeek.FRIDAY || d.dayOfWeek == DayOfWeek.SATURDAY -> FiveHrPalette.ProtoMutedSurface
                                                else -> FiveHrPalette.Page
                                            },
                                        ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Prototype v13 HR `"Days left"` team balance rings card (`GET /v1/leave/team-balances`).
 */
@Composable
fun LeaveTeamBalancesRingsCard(
    people: List<LeaveTeamBalanceRow>,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("lv_team_balances_card"),
        shape = RoundedCornerShape(16.dp),
        color = FiveHrPalette.Surface,
        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
        shadowElevation = FiveHrTheme.elevation.Card,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (people.isEmpty()) {
                Text(
                    text = stringResource(R.string.v13_lv_team_balances_empty),
                    style = FiveHrTheme.textStyles.body,
                    color = FiveHrPalette.TextQuiet,
                )
            } else {
                people.forEach { person ->
                    val primary = person.balances.firstOrNull()
                    val remaining = primary?.remainingDays ?: 0.0
                    val total = (primary?.entitledDays ?: 21.0).coerceAtLeast(1.0)
                    val progress = (remaining / total).toFloat().coerceIn(0f, 1f)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        FiveHrAvatar(name = person.employeeName, size = 38.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = person.employeeName,
                                style = FiveHrTheme.textStyles.itemTitle,
                                color = FiveHrPalette.Ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = primary?.leaveTypeName.orEmpty(),
                                style = FiveHrTheme.textStyles.small,
                                color = FiveHrPalette.TextQuiet,
                                maxLines = 1,
                            )
                        }
                        FiveHrProgressRing(
                            progress = progress,
                            centerText = remaining.toInt().toString(),
                            size = 44.dp,
                        )
                    }
                }
            }
        }
    }
}
