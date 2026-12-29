package space.thefive.hr.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import space.thefive.hr.R
import space.thefive.hr.core.network.ActivityItem
import space.thefive.hr.core.network.ApprovalQueueItem
import space.thefive.hr.core.network.WeekSummary
import space.thefive.hr.feature.shell.FiveHrRole
import space.thefive.hr.ui.components.FiveGlyph
import space.thefive.hr.ui.components.FiveHrAvatar
import space.thefive.hr.ui.components.FiveHrBottomSheet
import space.thefive.hr.ui.components.FiveHrProgressRing
import space.thefive.hr.ui.components.FiveProtoButtonVariant
import space.thefive.hr.ui.components.FiveProtoField
import space.thefive.hr.ui.components.FiveProtoPillButton
import space.thefive.hr.ui.components.FiveTextRules
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Local-only personal reminder displayed in Prototype v13's `The next days` strip.
 * Stored purely in local device DataStore (`YYYY-MM-DD|HH:mm|text`) — never fakes a server write.
 */
data class HomePersonalReminder(
    val isoDate: String,
    val time: String,
    val title: String,
) {
    fun encode(): String = "$isoDate|${time.replace("|", "")}|${title.replace("|", " ").trim()}"

    companion object {
        fun decode(raw: String): HomePersonalReminder? {
            val parts = raw.split("|", limit = 3)
            if (parts.size < 3 || parts[2].isBlank()) return null
            return HomePersonalReminder(
                isoDate = parts[0],
                time = parts[1].ifBlank { "09:00" },
                title = parts[2],
            )
        }
    }
}

/**
 * Role-aware shortcut option for Prototype v13 customizable 4-shortcut bar (`home.js` `scuts()`).
 */
data class HomeShortcutSpec(
    val id: String,
    val glyph: String,
    val labelRes: Int,
    val allowedRoles: Set<FiveHrRole>,
)

object HomeShortcutCatalog {
    val all: List<HomeShortcutSpec> = listOf(
        HomeShortcutSpec("people", "people", R.string.v13_tab_people, setOf(FiveHrRole.OWNER, FiveHrRole.HR, FiveHrRole.FINANCE, FiveHrRole.MANAGER)),
        HomeShortcutSpec("leave", "palmtree", R.string.v13_tab_leave, FiveHrRole.entries.toSet()),
        HomeShortcutSpec("attendance", "clock", R.string.home_tab_attendance, FiveHrRole.entries.toSet()),
        HomeShortcutSpec("hiring", "briefcase", R.string.v13_tab_hiring, setOf(FiveHrRole.OWNER, FiveHrRole.HR, FiveHrRole.RECRUITER)),
        HomeShortcutSpec("payroll", "payroll", R.string.v13_tab_payroll, setOf(FiveHrRole.OWNER, FiveHrRole.HR, FiveHrRole.FINANCE)),
        HomeShortcutSpec("payslips", "payroll", R.string.v13_tab_pay, FiveHrRole.entries.toSet()),
        HomeShortcutSpec("approvals", "check", R.string.home_tab_requests, FiveHrRole.entries.toSet()),
        HomeShortcutSpec("reports", "chart", R.string.v13_tab_reports, setOf(FiveHrRole.OWNER, FiveHrRole.HR, FiveHrRole.FINANCE, FiveHrRole.MANAGER)),
        HomeShortcutSpec("dina", "bell_ring", R.string.dina_more_row, FiveHrRole.entries.toSet()),
        HomeShortcutSpec("documents", "file", R.string.v13_me_documents, FiveHrRole.entries.toSet()),
        HomeShortcutSpec("profile", "user", R.string.home_more_profile, FiveHrRole.entries.toSet()),
    )

    fun defaultIdsFor(role: FiveHrRole): List<String> = when (role) {
        FiveHrRole.OWNER, FiveHrRole.HR -> listOf("people", "leave", "hiring", "payroll")
        FiveHrRole.FINANCE -> listOf("payroll", "people", "reports", "approvals")
        FiveHrRole.RECRUITER -> listOf("hiring", "approvals", "leave", "dina")
        FiveHrRole.MANAGER -> listOf("people", "leave", "payslips", "approvals")
        FiveHrRole.EMPLOYEE -> listOf("leave", "attendance", "approvals", "payslips")
    }

    fun availableFor(role: FiveHrRole): List<HomeShortcutSpec> =
        all.filter { role in it.allowedRoles }

    fun resolveIds(role: FiveHrRole, savedCsv: String?): List<String> {
        val allowed = availableFor(role).map { it.id }.toSet()
        val parsed = savedCsv
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it in allowed }
            ?.distinct()
            ?.take(4)
            .orEmpty()
        return if (parsed.size >= 2) parsed else defaultIdsFor(role)
    }
}

/**
 * Prototype v13 interactive Slide-to-Check-In / Slide-to-Check-Out bar (`me.js` `shift()`).
 * Supports both smooth horizontal thumb drag (past 70% triggers with haptic feedback) AND direct
 * click so keyboard/TalkBack/UI tests remain 100% accessible.
 */
@Composable
fun SlideToCheckInBar(
    isCheckedIn: Boolean,
    onTriggered: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val label = stringResource(
        if (isCheckedIn) R.string.v13_home_slide_check_out else R.string.v13_home_slide_check_in,
    )
    var dragOffsetPx by remember(isCheckedIn) { mutableFloatStateOf(0f) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(27.dp))
            .background(Color.White.copy(alpha = 0.18f))
            .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(27.dp))
            .clickable(role = Role.Button, onClick = onTriggered)
            .testTag("home_slide_checkin_bar"),
        contentAlignment = Alignment.CenterStart,
    ) {
        val thumbSizeDp = 46.dp
        val paddingPx = with(density) { 4.dp.toPx() }
        val maxOffsetPx = with(density) { (maxWidth - thumbSizeDp - 8.dp).toPx().coerceAtLeast(1f) }
        val progress = (dragOffsetPx / maxOffsetPx).coerceIn(0f, 1f)

        Text(
            text = label,
            style = FiveHrTheme.textStyles.buttonLabelDense,
            color = Color.White.copy(alpha = (1f - progress * 0.7f).coerceIn(0.25f, 1f)),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 56.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Box(
            modifier = Modifier
                .offset { IntOffset((paddingPx + dragOffsetPx).roundToInt(), 0) }
                .size(thumbSizeDp)
                .clip(CircleShape)
                .background(FiveHrPalette.Surface)
                .pointerInput(isCheckedIn, maxOffsetPx) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (dragOffsetPx >= maxOffsetPx * 0.68f) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                dragOffsetPx = 0f
                                onTriggered()
                            } else {
                                dragOffsetPx = 0f
                            }
                        },
                        onDragCancel = { dragOffsetPx = 0f },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            dragOffsetPx = (dragOffsetPx + dragAmount).coerceIn(0f, maxOffsetPx)
                        },
                    )
                }
                .testTag("home_slide_checkin_thumb"),
            contentAlignment = Alignment.Center,
        ) {
            FiveGlyph(
                name = if (isCheckedIn) "check" else "arrow_right",
                modifier = Modifier.size(20.dp),
                tint = FiveHrPalette.Brand,
            )
        }
    }
}

/**
 * Prototype v13 `inStrip()` live attendance ring + recent active people horizontal strip.
 * Uses strictly live `weekSummary` and `recentActivity` actors — never invents fake teammates.
 */
@Composable
fun HomeAttendanceStrip(
    weekSummary: WeekSummary?,
    recentActivity: List<ActivityItem>,
    onOpenAttendance: () -> Unit,
    onSelectActor: (ActivityItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val textStyles = FiveHrTheme.textStyles
    val present = weekSummary?.daysPresent ?: 0
    val expected = (weekSummary?.daysExpected ?: 5).coerceAtLeast(1)
    val actors = remember(recentActivity) {
        recentActivity
            .filter { !it.actorName.isNullOrBlank() }
            .distinctBy { it.actorName!!.trim().lowercase(Locale.US) }
            .take(8)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .testTag("home_attendance_strip"),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Progress ring tile (`ringn`)
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .clickable(role = Role.Button, onClick = onOpenAttendance)
                .padding(horizontal = 4.dp, vertical = 4.dp)
                .testTag("home_attendance_ring_tile"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            FiveHrProgressRing(
                progress = (present.toFloat() / expected.toFloat()).coerceIn(0f, 1f),
                centerText = present.toString(),
                size = 56.dp,
            )
            Text(
                text = stringResource(R.string.v13_home_who_is_in_title),
                style = textStyles.smallBold,
                color = FiveHrPalette.Ink,
                maxLines = 1,
            )
            Text(
                text = stringResource(R.string.v13_home_who_is_in_of, expected),
                style = textStyles.small,
                color = FiveHrPalette.TextQuiet,
                maxLines = 1,
            )
        }

        actors.forEach { item ->
            val actor = item.actorName.orEmpty()
            val firstName = actor.trim().substringBefore(" ")
            Column(
                modifier = Modifier
                    .width(66.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(role = Role.Button) { onSelectActor(item) }
                    .padding(vertical = 4.dp)
                    .testTag("home_actor_${item.id}"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FiveHrAvatar(name = actor, size = 48.dp)
                Text(
                    text = firstName,
                    style = textStyles.smallBold,
                    color = FiveHrPalette.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.status?.replaceFirstChar { it.uppercase() } ?: "",
                    style = textStyles.small,
                    color = FiveHrPalette.TextQuiet,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Prototype v13 horizontal snapping Waiting-for-You card deck (`home.js` `deck()`).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeWaitingDeck(
    pendingCount: Int,
    waitingItems: List<ApprovalQueueItem>,
    onOpenRequests: () -> Unit,
    onOpenItem: (ApprovalQueueItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val topItems = remember(waitingItems) { waitingItems.take(5) }
    val hasOverflow = waitingItems.size > 5
    val pageCount = if (topItems.isNotEmpty()) topItems.size + if (hasOverflow) 1 else 0 else 0

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_waiting_deck"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onOpenRequests)
                .then(if (pageCount > 0) Modifier.testTag("home_waiting_card") else Modifier),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.v13_home_waiting_card_title),
                    style = textStyles.sectionTitle,
                    color = FiveHrPalette.Ink,
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(FiveHrPalette.AttentionTint)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = pendingCount.toString(),
                        style = textStyles.smallBold,
                        color = FiveHrPalette.AttentionInk,
                    )
                }
            }
            TextButton(
                onClick = onOpenRequests,
                modifier = Modifier.testTag("home_waiting_see_all"),
            ) {
                Text(
                    text = stringResource(R.string.v13_home_waiting_see_all),
                    style = textStyles.smallBold,
                    color = FiveHrPalette.Brand,
                )
            }
        }

        if (pageCount > 0) {
            val pagerState = rememberPagerState(pageCount = { pageCount })
            HorizontalPager(
                state = pagerState,
                pageSpacing = 10.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_waiting_deck_pager"),
            ) { page ->
                if (page < topItems.size) {
                    val item = topItems[page]
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .clickable(role = Role.Button) { onOpenItem(item) }
                            .testTag("home_deck_item_${item.id}"),
                        shape = RoundedCornerShape(20.dp),
                        color = FiveHrPalette.Surface,
                        border = BorderStroke(1.dp, FiveHrPalette.Line),
                        shadowElevation = FiveHrTheme.elevation.Card,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                FiveHrAvatar(
                                    name = item.requesterName?.takeIf { it.isNotBlank() } ?: item.title,
                                    size = 44.dp,
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = item.title,
                                        style = textStyles.itemTitle,
                                        color = FiveHrPalette.Ink,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val sub = listOfNotNull(
                                        item.requesterName?.takeIf { it.isNotBlank() },
                                        FiveTextRules.formatShortWhen(item.raisedAt).takeIf { it.isNotBlank() },
                                    ).joinToString(" • ")
                                    if (sub.isNotBlank()) {
                                        Text(
                                            text = sub,
                                            style = textStyles.small,
                                            color = FiveHrPalette.TextQuiet,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(FiveHrPalette.BrandTint)
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                ) {
                                    Text(
                                        text = item.kind.uppercase(Locale.US),
                                        style = textStyles.smallBold,
                                        color = FiveHrPalette.Brand,
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                Button(
                                    onClick = { onOpenItem(item) },
                                    shape = RoundedCornerShape(20.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = FiveHrPalette.ProtoBlack,
                                        contentColor = FiveHrPalette.Surface,
                                    ),
                                    modifier = Modifier.testTag("home_deck_open_${item.id}"),
                                ) {
                                    Text(
                                        text = stringResource(R.string.v13_home_waiting_open),
                                        style = textStyles.buttonLabelDense,
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .clickable(role = Role.Button, onClick = onOpenRequests)
                            .testTag("home_deck_more_card"),
                        shape = RoundedCornerShape(20.dp),
                        color = FiveHrPalette.ProtoMutedSurface,
                        border = BorderStroke(1.dp, FiveHrPalette.Line),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp)
                                .padding(20.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.v13_home_waiting_more, waitingItems.size - 5),
                                style = textStyles.sectionTitle,
                                color = FiveHrPalette.Brand,
                            )
                        }
                    }
                }
            }
            if (pageCount > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                ) {
                    repeat(pageCount) { idx ->
                        val active = idx == pagerState.currentPage
                        Box(
                            modifier = Modifier
                                .height(6.dp)
                                .width(if (active) 18.dp else 6.dp)
                                .clip(CircleShape)
                                .background(if (active) FiveHrPalette.Brand else FiveHrPalette.Line),
                        )
                    }
                }
            }
        } else {
            // Fallback single summary card when approvals queue hasn't loaded yet
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onOpenRequests)
                    .testTag("home_waiting_card"),
                shape = RoundedCornerShape(18.dp),
                color = FiveHrPalette.Surface,
                border = BorderStroke(1.dp, FiveHrPalette.Line),
                shadowElevation = FiveHrTheme.elevation.Card,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.CardPadding, vertical = spacing.Space4),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.v13_home_waiting_card_title),
                            style = textStyles.sectionTitle,
                            color = FiveHrPalette.Ink,
                        )
                        Text(
                            text = stringResource(R.string.home_pending_approvals_label),
                            style = textStyles.small,
                            color = FiveHrPalette.TextQuiet,
                        )
                    }
                    Button(
                        onClick = onOpenRequests,
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FiveHrPalette.ProtoBlack,
                            contentColor = FiveHrPalette.Surface,
                        ),
                    ) {
                        Text(
                            text = stringResource(R.string.v13_home_review_cta, pendingCount),
                            style = textStyles.buttonLabelDense,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Prototype v13 customizable 4-shortcut grid (`home.js` `scuts()`).
 * Hold any shortcut or tap Edit to pick up to 4 role-appropriate shortcuts.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeCustomizableShortcuts(
    role: FiveHrRole,
    activeIds: List<String>,
    onInvokeShortcut: (String) -> Unit,
    onOpenCustomize: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val haptic = LocalHapticFeedback.current
    val specs = remember(role, activeIds) {
        val byId = HomeShortcutCatalog.availableFor(role).associateBy { it.id }
        activeIds.mapNotNull { byId[it] }.take(4)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home_quick_actions"),
            horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
        ) {
            specs.forEach { spec ->
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .combinedClickable(
                            onClick = { onInvokeShortcut(spec.id) },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onOpenCustomize()
                            },
                        )
                        .padding(vertical = 8.dp)
                        .testTag("home_shortcut_${spec.id}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(FiveHrPalette.Surface)
                            .border(1.dp, FiveHrPalette.Line, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        FiveGlyph(spec.glyph, Modifier.size(20.dp), FiveHrPalette.Brand)
                    }
                    Text(
                        text = stringResource(spec.labelRes),
                        style = textStyles.small,
                        color = FiveHrPalette.Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.v13_home_shortcuts_hint),
                style = textStyles.small,
                color = FiveHrPalette.TextQuiet,
            )
            Text(
                text = stringResource(R.string.v13_home_shortcuts_edit),
                style = textStyles.smallBold,
                color = FiveHrPalette.Brand,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClick = onOpenCustomize)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .testTag("home_shortcuts_edit_button"),
            )
        }
    }
}

/**
 * Prototype v13 `"Your shortcuts"` picker bottom sheet (`home.js` `scedit`).
 */
@Composable
fun HomeShortcutPickerSheet(
    role: FiveHrRole,
    selectedIds: List<String>,
    onToggleShortcut: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val available = remember(role) { HomeShortcutCatalog.availableFor(role) }
    val textStyles = FiveHrTheme.textStyles

    FiveHrBottomSheet(
        title = "${stringResource(R.string.v13_home_shortcuts_title)} (${stringResource(R.string.v13_home_shortcuts_count, selectedIds.size)})",
        onDismiss = onDismiss,
        modifier = Modifier.testTag("home_shortcut_picker_sheet"),
        footer = {
            FiveProtoPillButton(
                label = stringResource(R.string.v13_home_shortcuts_done),
                onClick = onDismiss,
                variant = FiveProtoButtonVariant.PrimaryBlack,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_shortcut_picker_done"),
            )
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            available.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    pair.forEach { spec ->
                        val isSelected = spec.id in selectedIds
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(role = Role.Checkbox) { onToggleShortcut(spec.id) }
                                .testTag("shortcut_pick_${spec.id}"),
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) FiveHrPalette.BrandTint else FiveHrPalette.ProtoMutedSurface,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) FiveHrPalette.Brand else FiveHrPalette.Line,
                            ),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FiveGlyph(
                                    name = spec.glyph,
                                    modifier = Modifier.size(18.dp),
                                    tint = if (isSelected) FiveHrPalette.Brand else FiveHrPalette.Ink,
                                )
                                Text(
                                    text = stringResource(spec.labelRes),
                                    style = textStyles.smallBold,
                                    color = if (isSelected) FiveHrPalette.Brand else FiveHrPalette.Ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (isSelected) {
                                    FiveGlyph("check", Modifier.size(16.dp), FiveHrPalette.Brand)
                                }
                            }
                        }
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/**
 * Prototype v13 `"The next days"` 7-day interactive calendar strip + local personal reminders.
 */
@Composable
fun HomeNextDaysCard(
    isArabic: Boolean,
    reminders: List<HomePersonalReminder>,
    onOpenAddReminder: (LocalDate) -> Unit,
    onDeleteReminder: (HomePersonalReminder) -> Unit,
    modifier: Modifier = Modifier,
) {
    val textStyles = FiveHrTheme.textStyles
    val today = remember { LocalDate.now() }
    val days = remember(today) { (0L..6L).map { today.plusDays(it) } }
    var selectedDate by remember(today) { mutableStateOf(today) }
    val locale = if (isArabic) Locale.forLanguageTag("ar") else Locale.US

    val selectedIso = selectedDate.toString()
    val dayReminders = remember(reminders, selectedIso) {
        reminders.filter { it.isoDate == selectedIso }.sortedBy { it.time }
    }
    val isWeekend = selectedDate.dayOfWeek == DayOfWeek.FRIDAY || selectedDate.dayOfWeek == DayOfWeek.SATURDAY

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_next_days_card"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.v13_home_next_days_title),
                style = textStyles.sectionTitle,
                color = FiveHrPalette.Ink,
            )
            Surface(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { onOpenAddReminder(selectedDate) }
                    .testTag("home_add_reminder_button"),
                shape = CircleShape,
                color = FiveHrPalette.Surface,
                border = BorderStroke(1.dp, FiveHrPalette.Line),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    FiveGlyph("plus", Modifier.size(18.dp), FiveHrPalette.Brand)
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            days.forEach { date ->
                val isSelected = date == selectedDate
                val dateWeekend = date.dayOfWeek == DayOfWeek.FRIDAY || date.dayOfWeek == DayOfWeek.SATURDAY
                val count = reminders.count { it.isoDate == date.toString() }
                val weekdayLabel = date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)

                Surface(
                    modifier = Modifier
                        .width(58.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(role = Role.Tab) { selectedDate = date }
                        .testTag("home_next_day_${date.dayOfMonth}"),
                    shape = RoundedCornerShape(16.dp),
                    color = when {
                        isSelected -> FiveHrPalette.Brand
                        dateWeekend -> FiveHrPalette.ProtoMutedSurface
                        else -> FiveHrPalette.Surface
                    },
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) FiveHrPalette.Brand else FiveHrPalette.Line,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = weekdayLabel,
                            style = textStyles.small,
                            color = if (isSelected) Color.White.copy(alpha = 0.85f) else FiveHrPalette.TextQuiet,
                            maxLines = 1,
                        )
                        Text(
                            text = date.dayOfMonth.toString(),
                            style = textStyles.itemTitle.copy(fontWeight = FontWeight.Bold),
                            color = if (isSelected) Color.White else FiveHrPalette.Ink,
                        )
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        count > 0 && isSelected -> Color.White
                                        count > 0 -> FiveHrPalette.Brand
                                        else -> Color.Transparent
                                    },
                                ),
                        )
                    }
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = FiveHrPalette.Surface,
            border = BorderStroke(1.dp, FiveHrPalette.Line),
        ) {
            if (dayReminders.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Text(
                        text = stringResource(
                            if (isWeekend) R.string.v13_home_next_days_day_off else R.string.v13_home_next_days_empty,
                        ),
                        style = textStyles.body,
                        color = FiveHrPalette.TextQuiet,
                    )
                }
            } else {
                Column(modifier = Modifier.fillMaxWidth()) {
                    dayReminders.forEachIndexed { idx, rem ->
                        if (idx > 0) {
                            HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .testTag("home_reminder_row_$idx"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(FiveHrPalette.BrandTint)
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = rem.time,
                                    style = textStyles.smallBold,
                                    color = FiveHrPalette.Brand,
                                )
                            }
                            Text(
                                text = rem.title,
                                style = textStyles.itemTitle,
                                color = FiveHrPalette.Ink,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button) { onDeleteReminder(rem) }
                                    .testTag("home_reminder_delete_$idx"),
                                contentAlignment = Alignment.Center,
                            ) {
                                FiveGlyph("close", Modifier.size(16.dp), FiveHrPalette.TextQuiet)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Prototype v13 Add Personal Reminder sheet (`home.js` `reminder`).
 */
@Composable
fun AddPersonalReminderSheet(
    targetDate: LocalDate,
    onSave: (HomePersonalReminder) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var time by remember { mutableStateOf("09:00") }

    FiveHrBottomSheet(
        title = stringResource(R.string.v13_home_reminder_title),
        onDismiss = onDismiss,
        modifier = Modifier.testTag("home_reminder_sheet"),
        footer = {
            FiveProtoPillButton(
                label = stringResource(R.string.v13_home_reminder_save),
                onClick = {
                    val trimmed = title.trim()
                    if (trimmed.isNotEmpty()) {
                        onSave(
                            HomePersonalReminder(
                                isoDate = targetDate.toString(),
                                time = time.trim().ifBlank { "09:00" },
                                title = trimmed,
                            ),
                        )
                    }
                },
                enabled = title.trim().isNotEmpty(),
                variant = FiveProtoButtonVariant.PrimaryBlack,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_reminder_save_button"),
            )
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "${targetDate} • ${stringResource(R.string.v13_home_reminder_local_note)}",
                style = FiveHrTheme.textStyles.small,
                color = FiveHrPalette.TextQuiet,
            )
            FiveProtoField(
                value = title,
                onValueChange = { title = it.take(120) },
                label = stringResource(R.string.v13_home_reminder_what),
                placeholder = stringResource(R.string.v13_home_reminder_what_hint),
                inputTestTag = "home_reminder_title_input",
            )
            FiveProtoField(
                value = time,
                onValueChange = { time = it.take(10) },
                label = stringResource(R.string.v13_home_reminder_time),
                placeholder = "09:00",
                inputTestTag = "home_reminder_time_input",
            )
        }
    }
}

/**
 * Prototype v13 Day-One 5-step onboarding checklist (`FHOME`) when workspace has no activity yet.
 */
@Composable
fun HomeDayOneChecklistCard(
    onOpenProfile: () -> Unit,
    onOpenAttendance: () -> Unit,
    onOpenLeave: () -> Unit,
    onOpenPayslips: () -> Unit,
    onOpenDina: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val textStyles = FiveHrTheme.textStyles
    val steps = listOf(
        Triple("user", R.string.v13_home_day_one_step1, onOpenProfile),
        Triple("clock", R.string.v13_home_day_one_step2, onOpenAttendance),
        Triple("palmtree", R.string.v13_home_day_one_step3, onOpenLeave),
        Triple("payroll", R.string.v13_home_day_one_step4, onOpenPayslips),
        Triple("bell_ring", R.string.v13_home_day_one_step5, onOpenDina),
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_day_one_checklist"),
        shape = RoundedCornerShape(20.dp),
        color = FiveHrPalette.Surface,
        border = BorderStroke(1.dp, FiveHrPalette.Line),
        shadowElevation = FiveHrTheme.elevation.Card,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.v13_home_day_one_title),
                style = textStyles.sectionTitle,
                color = FiveHrPalette.Ink,
            )
            Text(
                text = stringResource(R.string.v13_home_day_one_subtitle),
                style = textStyles.small,
                color = FiveHrPalette.TextQuiet,
            )
            Spacer(modifier = Modifier.height(4.dp))
            steps.forEachIndexed { idx, (glyph, titleRes, action) ->
                if (idx > 0) {
                    HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button, onClick = action)
                        .padding(vertical = 8.dp, horizontal = 4.dp)
                        .testTag("home_day_one_step_${idx + 1}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(FiveHrPalette.BrandTint),
                        contentAlignment = Alignment.Center,
                    ) {
                        FiveGlyph(glyph, Modifier.size(16.dp), FiveHrPalette.Brand)
                    }
                    Text(
                        text = stringResource(titleRes),
                        style = textStyles.itemTitle,
                        color = FiveHrPalette.Ink,
                        modifier = Modifier.weight(1f),
                    )
                    FiveGlyph("chevron", Modifier.size(16.dp), FiveHrPalette.TextQuiet)
                }
            }
        }
    }
}

/**
 * Prototype v13 Weekend / Day-Off Hero Banner (`home.js` `HOME.off`).
 */
@Composable
fun HomeDayOffBanner(
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_day_off_banner"),
        shape = RoundedCornerShape(22.dp),
        color = FiveHrPalette.BrandTint,
        border = BorderStroke(1.dp, FiveHrPalette.Brand.copy(alpha = 0.22f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(FiveHrPalette.Brand),
                contentAlignment = Alignment.Center,
            ) {
                FiveGlyph("palmtree", Modifier.size(22.dp), Color.White)
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.v13_home_day_off_title),
                    style = FiveHrTheme.textStyles.sectionTitle,
                    color = FiveHrPalette.Ink,
                )
                Text(
                    text = stringResource(R.string.v13_home_day_off_subtitle),
                    style = FiveHrTheme.textStyles.small,
                    color = FiveHrPalette.TextQuiet,
                )
            }
        }
    }
}

/**
 * Quick action bottom sheet when tapping an actor avatar on the `HomeAttendanceStrip`.
 */
@Composable
fun HomeActorQuickSheet(
    item: ActivityItem,
    onOpenAttendance: () -> Unit,
    onOpenPeople: () -> Unit,
    onOpenNotifications: () -> Unit,
    onDismiss: () -> Unit,
) {
    val actorName = item.actorName?.takeIf { it.isNotBlank() } ?: item.title
    FiveHrBottomSheet(
        title = actorName,
        onDismiss = onDismiss,
        modifier = Modifier.testTag("home_actor_sheet"),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = listOfNotNull(item.title, item.subtitle).joinToString(" • "),
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FiveProtoPillButton(
                    label = stringResource(R.string.v13_home_actor_sheet_attendance),
                    onClick = {
                        onDismiss()
                        onOpenAttendance()
                    },
                    variant = FiveProtoButtonVariant.MutedGrey,
                    modifier = Modifier.weight(1f),
                )
                FiveProtoPillButton(
                    label = stringResource(R.string.v13_home_actor_sheet_people),
                    onClick = {
                        onDismiss()
                        onOpenPeople()
                    },
                    variant = FiveProtoButtonVariant.BrandBlue,
                    modifier = Modifier.weight(1f),
                )
            }
            FiveProtoPillButton(
                label = stringResource(R.string.v13_home_actor_sheet_alerts),
                onClick = {
                    onDismiss()
                    onOpenNotifications()
                },
                variant = FiveProtoButtonVariant.MutedGrey,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
