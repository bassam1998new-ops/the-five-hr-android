package space.thefive.hr.feature.attendance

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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import space.thefive.hr.R
import space.thefive.hr.core.network.AttendanceDayItem
import space.thefive.hr.core.network.AttendanceTeamDayPerson
import space.thefive.hr.ui.components.FiveGlyph
import space.thefive.hr.ui.components.FiveHrAvatar
import space.thefive.hr.ui.components.FiveHrBottomSheet
import space.thefive.hr.ui.components.FiveProtoButtonVariant
import space.thefive.hr.ui.components.FiveProtoField
import space.thefive.hr.ui.components.FiveProtoPillButton
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/**
 * Computes previous/next `YYYY-MM` string safely from [currentMonth].
 */
fun shiftYearMonth(currentMonth: String, deltaMonths: Long): String {
    val parsed = runCatching { YearMonth.parse(currentMonth) }.getOrElse { YearMonth.now() }
    return parsed.plusMonths(deltaMonths).toString()
}

/**
 * Localized weekday header labels starting Sunday -> Saturday for Egypt workweek.
 */
fun localizedSundayFirstWeekdays(isArabic: Boolean): List<String> {
    val loc = if (isArabic) Locale.forLanguageTag("ar") else Locale.US
    val order = listOf(
        DayOfWeek.SUNDAY,
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY,
        DayOfWeek.SATURDAY,
    )
    return order.map { it.getDisplayName(TextStyle.NARROW_STANDALONE, loc) }
}

/**
 * Localized day pill for Setup workweek row (`sun`..`sat`).
 */
fun localizedWorkweekDayLabel(dayKey: String, isArabic: Boolean): String {
    val loc = if (isArabic) Locale.forLanguageTag("ar") else Locale.US
    val dow = when (dayKey.lowercase(Locale.US)) {
        "sun" -> DayOfWeek.SUNDAY
        "mon" -> DayOfWeek.MONDAY
        "tue" -> DayOfWeek.TUESDAY
        "wed" -> DayOfWeek.WEDNESDAY
        "thu" -> DayOfWeek.THURSDAY
        "fri" -> DayOfWeek.FRIDAY
        "sat" -> DayOfWeek.SATURDAY
        else -> return dayKey
    }
    return dow.getDisplayName(TextStyle.SHORT, loc).take(3)
}

/**
 * Interactive colour-coded Month Calendar grid matching Prototype v13 (`time.js` `myatt`).
 * Shows Present (green), Late (amber), Absent (red), Off/Weekend (grey), and Today (blue ring).
 */
@Composable
fun AttendanceMonthCalendarCard(
    month: String,
    days: List<AttendanceDayItem>,
    isArabic: Boolean,
    onDayClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ym = remember(month) { runCatching { YearMonth.parse(month) }.getOrElse { YearMonth.now() } }
    val today = remember { LocalDate.now() }
    val statusByDate = remember(days) { days.associateBy { it.date } }
    val headers = remember(isArabic) { localizedSundayFirstWeekdays(isArabic) }
    val textStyles = FiveHrTheme.textStyles

    // Offset so Sunday is column 0
    val firstDayOfMonth = ym.atDay(1)
    val startOffset = firstDayOfMonth.dayOfWeek.value % 7
    val totalDays = ym.lengthOfMonth()
    val cells: List<LocalDate?> = buildList {
        repeat(startOffset) { add(null) }
        for (d in 1..totalDays) add(ym.atDay(d))
        while (size % 7 != 0) add(null)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("att_month_calendar"),
        shape = RoundedCornerShape(16.dp),
        color = FiveHrPalette.Surface,
        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
        shadowElevation = FiveHrTheme.elevation.Card,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.v13_att_calendar_title),
                    style = textStyles.smallBold,
                    color = FiveHrPalette.Ink,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CalendarLegendDot(FiveHrPalette.Done, stringResource(R.string.v13_att_legend_present))
                    CalendarLegendDot(FiveHrPalette.Attention, stringResource(R.string.v13_att_legend_late))
                    CalendarLegendDot(FiveHrPalette.Failed, stringResource(R.string.v13_att_legend_absent))
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                headers.forEach { h ->
                    Text(
                        text = h,
                        style = textStyles.smallBold,
                        color = FiveHrPalette.TextQuiet,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            cells.chunked(7).forEach { week ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    week.forEach { date ->
                        if (date == null) {
                            Spacer(modifier = Modifier.weight(1f).height(34.dp))
                        } else {
                            val iso = date.toString()
                            val item = statusByDate[iso]
                            val norm = item?.status?.trim()?.lowercase(Locale.US).orEmpty()
                            val isToday = date == today
                            val isWeekend = date.dayOfWeek == DayOfWeek.FRIDAY || date.dayOfWeek == DayOfWeek.SATURDAY
                            val (bg, fg) = when {
                                norm == "present" || norm == "on_time" || norm == "checked_in" -> FiveHrPalette.DoneTint to FiveHrPalette.Done
                                norm == "late" -> FiveHrPalette.AttentionTint to FiveHrPalette.AttentionInk
                                norm == "absent" || norm == "missed" -> FiveHrPalette.FailedTint to FiveHrPalette.Failed
                                norm == "leave" || norm == "off" || isWeekend -> FiveHrPalette.ProtoMutedSurface to FiveHrPalette.TextQuiet
                                else -> FiveHrPalette.Surface to FiveHrPalette.Ink
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(bg)
                                    .then(
                                        if (isToday) {
                                            Modifier.border(1.5.dp, FiveHrPalette.Brand, RoundedCornerShape(10.dp))
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .clickable(role = Role.Button) { onDayClick(iso) }
                                    .testTag("att_cal_day_${date.dayOfMonth}"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = date.dayOfMonth.toString(),
                                    style = textStyles.small.copy(
                                        fontWeight = if (isToday || item != null) FontWeight.Bold else FontWeight.Normal,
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

@Composable
private fun CalendarLegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = FiveHrTheme.textStyles.small,
            color = FiveHrPalette.TextQuiet,
        )
    }
}

/**
 * Prototype v13 Check-In error recovery guide covering all check-in failure reasons
 * (geofence, GPS/location, QR, face liveness, network) with direct recovery actions.
 */
@Composable
fun CheckinRecoveryGuideCard(
    errorCode: String?,
    locationError: LocationErrorKind?,
    geofenceBlocked: Boolean,
    onRetryGps: () -> Unit,
    onScanQr: () -> Unit,
    onOpenSettings: () -> Unit,
    onAskHrCorrection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val norm = errorCode?.trim()?.lowercase(Locale.US).orEmpty()
    val (titleRes, bodyRes) = when {
        geofenceBlocked || norm.contains("geofence") || norm.contains("outside") ->
            R.string.v13_att_recovery_geofence_title to R.string.v13_att_recovery_geofence_body
        locationError != null || norm.contains("location") || norm.contains("gps") || norm.contains("spoof") ->
            R.string.v13_att_recovery_gps_title to R.string.v13_att_recovery_gps_body
        norm.contains("qr") ->
            R.string.v13_att_recovery_qr_title to R.string.v13_att_recovery_qr_body
        norm.contains("liveness") || norm.contains("face") || norm.contains("camera") ->
            R.string.v13_att_recovery_face_title to R.string.v13_att_recovery_face_body
        norm.contains("network") || norm.contains("offline") ->
            R.string.v13_att_recovery_network_title to R.string.v13_att_recovery_network_body
        else -> return
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("att_recovery_guide_card"),
        shape = RoundedCornerShape(14.dp),
        color = FiveHrPalette.AttentionTint,
        border = BorderStroke(1.dp, FiveHrPalette.AttentionInk.copy(alpha = 0.25f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(titleRes),
                style = FiveHrTheme.textStyles.smallBold,
                color = FiveHrPalette.AttentionInk,
            )
            Text(
                text = stringResource(bodyRes),
                style = FiveHrTheme.textStyles.small,
                color = FiveHrPalette.AttentionInk,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FiveProtoPillButton(
                    label = stringResource(R.string.att_retry),
                    onClick = if (locationError == LocationErrorKind.PermissionDenied) onOpenSettings else onRetryGps,
                    variant = FiveProtoButtonVariant.PrimaryBlack,
                    modifier = Modifier.weight(1f),
                )
                FiveProtoPillButton(
                    label = stringResource(R.string.v13_att_not_working_ask_hr),
                    onClick = onAskHrCorrection,
                    variant = FiveProtoButtonVariant.MutedGrey,
                    modifier = Modifier.weight(1f),
                )
            }
            if (geofenceBlocked || norm.contains("geofence") || norm.contains("qr")) {
                FiveProtoPillButton(
                    label = stringResource(R.string.att_hw_scan_office_qr),
                    onClick = onScanQr,
                    variant = FiveProtoButtonVariant.BrandBlue,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * Prototype v13 `"It does not work?"` manual troubleshooting sheet (`time.js`).
 */
@Composable
fun CheckinNotWorkingSheet(
    onScanQr: () -> Unit,
    onAskHrCorrection: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    FiveHrBottomSheet(
        title = stringResource(R.string.v13_att_not_working_title),
        onDismiss = onDismiss,
        modifier = Modifier.testTag("att_not_working_sheet"),
        footer = {
            FiveProtoPillButton(
                label = stringResource(R.string.v13_att_not_working_ask_hr),
                onClick = {
                    onDismiss()
                    onAskHrCorrection()
                },
                variant = FiveProtoButtonVariant.PrimaryBlack,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("att_not_working_ask_hr_cta"),
            )
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.v13_att_not_working_body),
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FiveProtoPillButton(
                    label = stringResource(R.string.att_hw_scan_office_qr),
                    onClick = {
                        onDismiss()
                        onScanQr()
                    },
                    variant = FiveProtoButtonVariant.BrandBlue,
                    modifier = Modifier.weight(1f),
                )
                FiveProtoPillButton(
                    label = stringResource(R.string.att_hw_open_settings),
                    onClick = {
                        onDismiss()
                        onOpenSettings()
                    },
                    variant = FiveProtoButtonVariant.MutedGrey,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * Prototype v13 Check-Out confirmation sheet (`me.js` `shift` check-out review).
 */
@Composable
fun CheckOutConfirmSheet(
    onConfirmCheckOut: () -> Unit,
    onDismiss: () -> Unit,
) {
    var endNote by remember { mutableStateOf("") }
    FiveHrBottomSheet(
        title = stringResource(R.string.v13_att_checkout_confirm_title),
        onDismiss = onDismiss,
        modifier = Modifier.testTag("att_checkout_confirm_sheet"),
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FiveProtoPillButton(
                    label = stringResource(R.string.att_cancel),
                    onClick = onDismiss,
                    variant = FiveProtoButtonVariant.MutedGrey,
                    modifier = Modifier.weight(1f),
                )
                FiveProtoPillButton(
                    label = stringResource(R.string.v13_att_checkout_confirm_cta),
                    onClick = {
                        onDismiss()
                        onConfirmCheckOut()
                    },
                    variant = FiveProtoButtonVariant.PrimaryBlack,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("att_checkout_confirm_cta"),
                )
            }
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.v13_att_checkout_confirm_body),
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
            FiveProtoField(
                value = endNote,
                onValueChange = { endNote = it.take(180) },
                label = stringResource(R.string.v13_att_checkout_note_label),
                singleLine = false,
                inputTestTag = "att_checkout_note_input",
            )
        }
    }
}

/**
 * Prototype v13 horizontal `"Who is in today"` avatar face wall inside `Team day`.
 */
@Composable
fun TeamWhoIsInWall(
    rows: List<AttendanceTeamDayPerson>,
    onOpenPerson: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeRows = remember(rows) {
        rows.filter {
            val st = it.state.lowercase(Locale.US)
            st == "in" || st == "present" || st == "late"
        }.take(12)
    }
    if (activeRows.isEmpty()) return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("att_who_is_in_wall"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.v13_att_who_is_in_wall),
            style = FiveHrTheme.textStyles.smallBold,
            color = FiveHrPalette.TextQuiet,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            activeRows.forEach { row ->
                val isLate = row.state.equals("late", ignoreCase = true)
                Column(
                    modifier = Modifier
                        .width(64.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button) { onOpenPerson(row.employeeId) }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .border(
                                2.dp,
                                if (isLate) FiveHrPalette.Attention else FiveHrPalette.Done,
                                CircleShape,
                            )
                            .padding(2.dp),
                    ) {
                        FiveHrAvatar(name = row.name, size = 44.dp)
                    }
                    Text(
                        text = row.name.substringBefore(" "),
                        style = FiveHrTheme.textStyles.smallBold,
                        color = FiveHrPalette.Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = row.firstIn ?: "",
                        style = FiveHrTheme.textStyles.small,
                        color = if (isLate) FiveHrPalette.AttentionInk else FiveHrPalette.TextQuiet,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
