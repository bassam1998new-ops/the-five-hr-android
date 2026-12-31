package space.thefive.hr.feature.notifications

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.LayoutDirection
import java.time.LocalDate
import space.thefive.hr.R
import space.thefive.hr.core.network.NotificationItem
import space.thefive.hr.ui.components.FiveHrBlueRingMedallion
import space.thefive.hr.ui.components.FiveHrIconBackButton
import space.thefive.hr.ui.components.FiveHrIconButton
import space.thefive.hr.ui.components.FiveTextRules
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme
import java.util.Locale

/**
 * Notifications inbox screen using Settings V85 light-only tokens.
 * Supports All/Unread filtering, unread count badge, mark-one-read on tap, and
 * mark-all-read with compensating Undo toast.
 */
@Composable
fun NotificationsScreen(
    state: NotificationsUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onSelectFilter: (NotificationsFilter) -> Unit,
    onNotificationClick: (NotificationItem) -> Unit,
    onMarkAllRead: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val canMarkAllRead = state.unreadCount > 0 || state.items.any { it.isUnread }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(FiveHrPalette.Page)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.PageEdgePhone, vertical = spacing.Space4),
            verticalArrangement = Arrangement.spacedBy(spacing.CardGapPhone),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = spacing.MinTouchTarget),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                FiveHrIconBackButton(
                    onClick = onBack,
                    description = stringResource(R.string.auth_back),
                    modifier = Modifier.testTag("notif_back"),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = stringResource(R.string.notif_title),
                        style = textStyles.sectionTitle,
                        color = FiveHrPalette.Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("notif_title"),
                    )
                    if (state.unreadCount > 0) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(FiveHrPalette.AttentionTint)
                                .padding(horizontal = spacing.Space2, vertical = spacing.Space1)
                                .testTag("notif_unread_badge"),
                        ) {
                            Text(
                                text = stringResource(R.string.notif_unread_badge, state.unreadCount),
                                style = textStyles.smallBold,
                                color = FiveHrPalette.AttentionInk,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
                FiveHrIconButton(
                    glyph = "refresh",
                    description = stringResource(R.string.gate_retry_button),
                    onClick = onRetry,
                    enabled = !state.isLoading && !state.isBusy,
                    modifier = Modifier.testTag("notif_refresh"),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.Space2)) {
                    FilterChipButton(
                        label = stringResource(R.string.notif_filter_all),
                        selected = state.filter == NotificationsFilter.ALL,
                        testTag = "notif_filter_all",
                        onClick = { onSelectFilter(NotificationsFilter.ALL) },
                    )
                    FilterChipButton(
                        label = stringResource(R.string.notif_filter_unread),
                        selected = state.filter == NotificationsFilter.UNREAD,
                        testTag = "notif_filter_unread",
                        onClick = { onSelectFilter(NotificationsFilter.UNREAD) },
                    )
                }

                if (canMarkAllRead) {
                    TextButton(
                        onClick = onMarkAllRead,
                        enabled = !state.isBusy,
                        modifier = Modifier
                            .heightIn(min = spacing.MinTouchTarget)
                            .testTag("notif_mark_all_read"),
                    ) {
                        Text(
                            text = stringResource(R.string.notif_mark_all_read),
                            style = textStyles.buttonLabelDense,
                            color = FiveHrPalette.Brand,
                        )
                    }
                }
            }

            if (state.errorMessage != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(FiveHrPalette.FailedTint)
                        .padding(spacing.Space3)
                        .testTag("notif_error"),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.Space2)) {
                        Text(
                            text = stringResource(R.string.notif_error_title),
                            style = textStyles.smallBold,
                            color = FiveHrPalette.Failed,
                        )
                        Text(
                            text = state.errorMessage,
                            style = textStyles.small,
                            color = FiveHrPalette.Failed,
                        )
                    }
                }
            }

            when {
                state.isLoading -> {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("notif_loading"),
                        shape = RoundedCornerShape(16.dp),
                        color = FiveHrPalette.Surface,
                        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(spacing.CardPadding),
                            horizontalArrangement = Arrangement.spacedBy(spacing.Space3, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = FiveHrPalette.Brand,
                            )
                            Text(
                                text = stringResource(R.string.home_loading),
                                style = textStyles.body,
                                color = FiveHrPalette.TextQuiet,
                            )
                        }
                    }
                }
                state.items.isEmpty() -> {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("notif_empty"),
                        shape = RoundedCornerShape(16.dp),
                        color = FiveHrPalette.Surface,
                        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = spacing.CardPadding, vertical = spacing.Space5),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(spacing.Space3),
                        ) {
                            Image(
                                painter = painterResource(R.drawable.proto_illu_caught_up),
                                contentDescription = null,
                                modifier = Modifier.size(116.dp),
                            )
                            Text(
                                text = if (state.filter == NotificationsFilter.UNREAD) {
                                    stringResource(R.string.notif_empty_unread)
                                } else {
                                    stringResource(R.string.notif_empty_all)
                                },
                                style = textStyles.body,
                                color = FiveHrPalette.TextQuiet,
                                textAlign = TextAlign.Center,
                            )
                            Button(
                                onClick = onRetry,
                                modifier = Modifier
                                    .heightIn(min = spacing.MinTouchTarget)
                                    .testTag("notif_empty_retry"),
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = FiveHrPalette.Brand,
                                    contentColor = FiveHrPalette.Surface,
                                ),
                            ) {
                                Text(
                                    text = stringResource(R.string.gate_retry_button),
                                    style = textStyles.buttonLabelDense,
                                )
                            }
                        }
                    }
                }
                else -> {
                    var peopleNotesExpanded by remember(state.items.size, state.filter) {
                        mutableStateOf(false)
                    }
                    val (peopleItems, otherItems) = state.items.partition { isPeopleNoteAlert(it) }
                    val hasGroupedPeople = peopleItems.size > 3

                    if (hasGroupedPeople) {
                        val visiblePeople = if (peopleNotesExpanded) {
                            peopleItems
                        } else {
                            peopleItems.take(3)
                        }
                        val hiddenCount = (peopleItems.size - 3).coerceAtLeast(0)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("notif_list"),
                            verticalArrangement = Arrangement.spacedBy(spacing.CardGapPhone),
                        ) {
                            Text(
                                text = stringResource(R.string.v13_alerts_people_heading),
                                style = textStyles.smallBold,
                                color = FiveHrPalette.TextQuiet,
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .testTag("notif_people_group_heading"),
                            )
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                color = FiveHrPalette.Surface,
                                shadowElevation = FiveHrTheme.elevation.Card,
                                border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    visiblePeople.forEachIndexed { index, item ->
                                        if (index > 0) {
                                            HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                                        }
                                        NotificationRow(
                                            item = item,
                                            enabled = !state.isBusy,
                                            onClick = { onNotificationClick(item) },
                                        )
                                    }
                                    if (!peopleNotesExpanded && hiddenCount > 0) {
                                        HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                                        TextButton(
                                            onClick = { peopleNotesExpanded = true },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = spacing.MinTouchTarget)
                                                .testTag("notif_people_more_cta"),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.v13_alerts_more_notes, hiddenCount),
                                                style = textStyles.buttonLabelDense,
                                                color = FiveHrPalette.Brand,
                                            )
                                        }
                                    }
                                }
                            }

                            if (otherItems.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.v13_alerts_other_heading),
                                    style = textStyles.smallBold,
                                    color = FiveHrPalette.TextQuiet,
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                )
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    color = FiveHrPalette.Surface,
                                    shadowElevation = FiveHrTheme.elevation.Card,
                                    border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        otherItems.forEachIndexed { index, item ->
                                            if (index > 0) {
                                                HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                                            }
                                            NotificationRow(
                                                item = item,
                                                enabled = !state.isBusy,
                                                onClick = { onNotificationClick(item) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("notif_list"),
                            shape = RoundedCornerShape(16.dp),
                            color = FiveHrPalette.Surface,
                            shadowElevation = FiveHrTheme.elevation.Card,
                            border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                state.items.forEachIndexed { index, item ->
                                    if (index > 0) {
                                        HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                                    }
                                    NotificationRow(
                                        item = item,
                                        enabled = !state.isBusy,
                                        onClick = { onNotificationClick(item) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterChipButton(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    Surface(
        modifier = Modifier
            .heightIn(min = spacing.MinTouchTarget)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(20.dp),
        color = if (selected) FiveHrPalette.BrandTint else FiveHrPalette.Surface,
        border = BorderStroke(
            FiveHrTheme.elevation.Hairline,
            if (selected) FiveHrPalette.Brand else FiveHrPalette.Line,
        ),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = spacing.Space4, vertical = spacing.Space2),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = FiveHrTheme.textStyles.smallBold,
                color = if (selected) FiveHrPalette.Brand else FiveHrPalette.TextQuiet,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotificationRow(
    item: NotificationItem,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl

    val rowContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = spacing.RowMinHeight)
                .background(if (item.isUnread) FiveHrPalette.BrandTint else FiveHrPalette.Surface)
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = spacing.RowPaddingHorizontal, vertical = spacing.Space3)
                .testTag("notif_row_${item.id}"),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(spacing.Space3),
        ) {
            Box(
                modifier = Modifier
                    .padding(top = spacing.Space2)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (item.isUnread) FiveHrPalette.Brand else FiveHrPalette.Line),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(spacing.Space1),
            ) {
                Text(
                    text = item.title.ifBlank { item.type },
                    style = textStyles.itemTitle,
                    color = FiveHrPalette.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.body.isNotBlank()) {
                    Text(
                        text = item.body,
                        style = textStyles.body,
                        color = FiveHrPalette.TextQuiet,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val formattedWhen = FiveTextRules.formatShortWhen(item.createdAt, isArabic = isArabic)
                if (formattedWhen.isNotBlank()) {
                    Text(
                        text = formattedWhen,
                        style = textStyles.small,
                        color = FiveHrPalette.TextQuiet,
                    )
                }
            }
        }
    }

    if (item.isUnread && enabled) {
        val dismissState = rememberSwipeToDismissBoxState(
            confirmValueChange = { value ->
                if (value == SwipeToDismissBoxValue.StartToEnd) {
                    onClick()
                }
                false
            },
        )
        SwipeToDismissBox(
            state = dismissState,
            enableDismissFromStartToEnd = true,
            enableDismissFromEndToStart = false,
            backgroundContent = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(FiveHrPalette.Brand)
                        .padding(horizontal = spacing.Space4),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        text = stringResource(R.string.v13_notif_swipe_mark_read),
                        style = textStyles.smallBold,
                        color = FiveHrPalette.Surface,
                    )
                }
            },
            content = { rowContent() },
        )
    } else {
        rowContent()
    }
}

internal fun isPeopleNoteAlert(item: NotificationItem): Boolean {
    val haystack = "${item.type} ${item.title}".lowercase(Locale.US)
    return haystack.contains("people") ||
        haystack.contains("profile") ||
        haystack.contains("details_change") ||
        haystack.contains("detail_change") ||
        haystack.contains("employee_update") ||
        haystack.contains("document")
}
