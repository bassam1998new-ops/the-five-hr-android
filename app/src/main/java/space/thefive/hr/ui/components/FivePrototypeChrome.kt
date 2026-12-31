package space.thefive.hr.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.thefive.hr.R
import space.thefive.hr.feature.shell.FiveAppProduct
import space.thefive.hr.feature.shell.FiveAppSpaceLogic
import space.thefive.hr.feature.shell.FiveRootTab
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * Prototype v13 Home Top Bar (`home.js` / `switch.js` / `parts.js` `topb()`):
 * - Left: Blue `HR v` (or cream `My space v`) App Switcher pill when role has >1 space;
 *   otherwise user avatar for single-space roles (`Employee` / `Manager`).
 * - Right: Blue Dina star mark (zero portrait photo), Alerts bell with numeric badge,
 *   and User avatar when switcher is on the left. Zero search box in the top bar.
 */
@Composable
fun FiveHrPrototypeTopBar(
    activeSpace: FiveAppProduct,
    showSwitcher: Boolean,
    viewerName: String,
    unreadAlertsCount: Int,
    onOpenSwitcher: () -> Unit,
    onOpenDina: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenProfile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = spacing.MinTouchTarget),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        if (showSwitcher) {
            FiveAppSwitcherPill(
                activeSpace = activeSpace,
                onClick = onOpenSwitcher,
            )
        } else {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = stringResource(R.string.home_more_profile),
                        onClick = onOpenProfile,
                    )
                    .testTag("home_profile_button"),
                contentAlignment = Alignment.Center,
            ) {
                FiveHrAvatar(name = viewerName.ifBlank { "HR" }, size = 36.dp)
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.Space1),
        ) {
            // Dina blue star button (zero woman portrait photo)
            val dinaInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .fivePressScale(dinaInteraction)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = dinaInteraction,
                        indication = null,
                        role = Role.Button,
                        onClickLabel = stringResource(R.string.dina_more_row),
                        onClick = onOpenDina,
                    )
                    .semantics { contentDescription = "Dina" }
                    .testTag("home_dina_button"),
                contentAlignment = Alignment.Center,
            ) {
                FiveHrDinaMark(size = 40.dp)
            }

            // Alerts bell icon button with compact numeric badge (sibling overlay so both tags stay discoverable)
            val alertsLabel = stringResource(R.string.notif_open_notifications)
            val bellInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .fivePressScale(bellInteraction)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = bellInteraction,
                            indication = null,
                            role = Role.Button,
                            onClickLabel = alertsLabel,
                            onClick = onOpenAlerts,
                        )
                        .semantics {
                            contentDescription = if (unreadAlertsCount > 0) {
                                "$alertsLabel ($unreadAlertsCount)"
                            } else {
                                alertsLabel
                            }
                        }
                        .testTag("home_notifications_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(FiveHrPalette.Surface)
                            .border(1.dp, FiveHrPalette.Line, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        FiveGlyph(
                            name = "bell",
                            modifier = Modifier.size(20.dp),
                            tint = FiveHrPalette.ProtoBlack,
                        )
                    }
                }
                if (unreadAlertsCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = (-1).dp, y = 1.dp)
                            .widthIn(min = 19.dp)
                            .height(19.dp)
                            .clip(CircleShape)
                            .background(FiveHrPalette.Brand)
                            .border(1.5.dp, FiveHrPalette.Page, CircleShape)
                            .padding(horizontal = 4.dp)
                            .testTag("home_unread_badge"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (unreadAlertsCount > 99) "99+" else unreadAlertsCount.toString(),
                            style = FiveHrTheme.textStyles.smallBold.copy(
                                fontSize = 10.sp,
                                lineHeight = 12.sp,
                            ),
                            color = FiveHrPalette.Surface,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            // Profile avatar on right when switcher pill occupies the left slot
            if (showSwitcher) {
                val profileLabel = stringResource(R.string.home_more_profile)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = profileLabel,
                            onClick = onOpenProfile,
                        )
                        .semantics { contentDescription = profileLabel }
                        .testTag("home_profile_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    FiveHrAvatar(name = viewerName.ifBlank { "HR" }, size = 42.dp)
                }
            }
        }
    }
}

/**
 * Blue `HR v` (or cream `My space v`) pill matching `.sxp` in `switch.css`.
 */
@Composable
fun FiveAppSwitcherPill(
    activeSpace: FiveAppProduct,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (bg, fg) = spaceColors(activeSpace)
    val label = stringResource(activeSpace.labelRes)
    val switchLabel = stringResource(R.string.v13_switch_app_cd, label)
    val interactionSource = remember { MutableInteractionSource() }

    // Signature Prototype v13 double-ring HR switcher pill (`.sxp` in an.jpg):
    // crisp 1.5dp outer ring + 3dp page-gap + solid inner brand pill
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .fivePressScale(interactionSource, pressedScale = 0.94f)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = switchLabel }
            .testTag("home_space_switcher"),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .border(1.5.dp, bg, CircleShape)
                .padding(3.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .height(38.dp)
                    .clip(CircleShape)
                    .background(bg)
                    .padding(start = 15.dp, end = 11.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = label,
                        style = FiveHrTheme.textStyles.buttonLabelDense.copy(
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = fg,
                        maxLines = 1,
                        softWrap = false,
                    )
                    FiveGlyph(
                        name = "chevrons_up_down",
                        modifier = Modifier.size(15.dp),
                        tint = fg.copy(alpha = 0.9f),
                    )
                }
            }
        }
    }
}

/**
 * Prototype v13 icons-only 5-tab role-adaptive bottom navigation bar (`START-HERE.md` v4/v12).
 *
 * - Zero text labels underneath icons (TalkBack reads localized [contentDescription]).
 * - Numeric badges render ONLY on inactive tabs (`TEXTS.md` rule 7).
 * - Long-pressing `More` or `Me` opens Global Search from any tab.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FiveHrRoleBottomBar(
    tabs: List<FiveRootTab>,
    activeTab: FiveRootTab,
    badges: Map<FiveRootTab, Int> = emptyMap(),
    urgentBadgeTabs: Set<FiveRootTab> = emptySet(),
    onSelectTab: (FiveRootTab) -> Unit,
    onLongPressMoreOrMe: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Floating Prototype v13 bottom nav (`#nav` + frosted `.nvp` capsule from app.css):
    // fades cleanly into `#F9F9F9` with zero hard white bar or top divider line.
    val inactiveIconColor = Color(0xFF6B6F78)
    val glassPillBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xF5FFFFFF),
            Color(0xE0E2E5EC),
        ),
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0.0f to FiveHrPalette.Page.copy(alpha = 0f),
                    0.38f to FiveHrPalette.Page.copy(alpha = 0.94f),
                    1.0f to FiveHrPalette.Page,
                ),
            )
            .navigationBarsPadding()
            .padding(top = 12.dp, bottom = 6.dp, start = 14.dp, end = 14.dp)
            .testTag("home_bottom_bar"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.take(5).forEach { tab ->
                val isSelected = tab == activeTab
                val badgeCount = FiveAppSpaceLogic.visibleBadgeCount(
                    tab = tab,
                    activeTab = activeTab,
                    rawCount = badges[tab] ?: 0,
                )
                val label = stringResource(tab.labelRes)
                val interactionSource = remember { MutableInteractionSource() }
                val badgeColor = if (tab in urgentBadgeTabs) {
                    FiveHrPalette.ProtoOrange
                } else {
                    FiveHrPalette.Brand
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = FiveHrTheme.spacing.MinTouchTarget),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(min = 66.dp)
                            .height(46.dp)
                            .fivePressScale(interactionSource, pressedScale = 0.92f)
                            .then(
                                if (isSelected) {
                                    Modifier
                                        .shadow(
                                            elevation = 6.dp,
                                            shape = RoundedCornerShape(23.dp),
                                            ambientColor = FiveHrPalette.ProtoBlack.copy(alpha = 0.14f),
                                            spotColor = FiveHrPalette.ProtoBlack.copy(alpha = 0.14f),
                                        )
                                        .clip(RoundedCornerShape(23.dp))
                                        .background(glassPillBrush)
                                        .border(1.dp, Color.White.copy(alpha = 0.95f), RoundedCornerShape(23.dp))
                                } else {
                                    Modifier.clip(RoundedCornerShape(23.dp))
                                },
                            )
                            .combinedClickable(
                                interactionSource = interactionSource,
                                indication = null,
                                role = Role.Tab,
                                onClick = { onSelectTab(tab) },
                                onLongClick = if (tab.supportsLongPressSearch) onLongPressMoreOrMe else null,
                            )
                            .semantics {
                                selected = isSelected
                                contentDescription = if (badgeCount > 0) "$label ($badgeCount)" else label
                            }
                            .testTag(tab.testTag),
                        contentAlignment = Alignment.Center,
                    ) {
                        FiveGlyph(
                            name = tab.glyph,
                            modifier = Modifier.size(24.dp),
                            tint = if (isSelected) FiveHrPalette.ProtoBlack else inactiveIconColor,
                        )
                    }
                    if (badgeCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .offset(x = 13.dp, y = 2.dp)
                                .widthIn(min = 18.dp)
                                .height(18.dp)
                                .clip(CircleShape)
                                .background(badgeColor)
                                .border(1.5.dp, FiveHrPalette.Page, CircleShape)
                                .padding(horizontal = 4.dp)
                                .testTag("${tab.testTag}_badge"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                                style = FiveHrTheme.textStyles.smallBold.copy(
                                    fontSize = 10.sp,
                                    lineHeight = 12.sp,
                                ),
                                color = FiveHrPalette.Surface,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Prototype v13 App Switcher Sheet (`switch.js` / `switch.css`).
 * Active product spans full width at top; remaining products arrange in a 2-column grid.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FiveAppSwitcherSheet(
    companyName: String,
    activeSpace: FiveAppProduct,
    availableSpaces: List<FiveAppProduct>,
    waitingCount: Int,
    checkedInTime: String?,
    workplaceEnabled: Boolean,
    onSelectSpace: (FiveAppProduct) -> Unit,
    onDismiss: () -> Unit,
    persistedNotifiedSoon: Set<String> = emptySet(),
    onNotifySoon: (FiveAppProduct) -> Unit = {},
) {
    var flippedSoonCard by remember { mutableStateOf<FiveAppProduct?>(null) }
    var localNotifiedSoon by remember(persistedNotifiedSoon) {
        mutableStateOf(
            availableSpaces.filter { it.id in persistedNotifiedSoon }.toSet(),
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = FiveHrPalette.Surface,
        modifier = Modifier.testTag("app_switcher_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(FiveHrPalette.Brand),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = companyName.trim().take(1).uppercase().ifEmpty { "F" },
                        style = FiveHrTheme.textStyles.itemTitle,
                        color = FiveHrPalette.Surface,
                    )
                }
                Text(
                    text = companyName.ifBlank { stringResource(R.string.app_name) },
                    style = FiveHrTheme.textStyles.sectionTitle,
                    color = FiveHrPalette.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Active product card spans full width at top (matching switch.js `swCard(n, 0, 1)`)
            SwitchProductCard(
                product = activeSpace,
                isActive = true,
                wide = true,
                waitingCount = waitingCount,
                checkedInTime = checkedInTime,
                workplaceEnabled = workplaceEnabled,
                isFlipped = false,
                isNotified = false,
                onClick = onDismiss,
                onNotifyMe = {},
                onCloseFlip = {},
                modifier = Modifier.fillMaxWidth(),
            )

            // Remaining products in 2-column grid (first spans 2 columns if odd count)
            val rest = availableSpaces.filter { it != activeSpace }
            val hasOddLead = rest.size % 2 == 1
            if (hasOddLead) {
                val lead = rest.first()
                SwitchProductCard(
                    product = lead,
                    isActive = false,
                    wide = true,
                    waitingCount = waitingCount,
                    checkedInTime = checkedInTime,
                    workplaceEnabled = workplaceEnabled,
                    isFlipped = flippedSoonCard == lead,
                    isNotified = lead in localNotifiedSoon,
                    onClick = {
                        if (lead.isComingSoon) {
                            flippedSoonCard = lead
                        } else {
                            onSelectSpace(lead)
                            onDismiss()
                        }
                    },
                    onNotifyMe = {
                        localNotifiedSoon = localNotifiedSoon + lead
                        onNotifySoon(lead)
                    },
                    onCloseFlip = { flippedSoonCard = null },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            val gridItems = if (hasOddLead) rest.drop(1) else rest
            gridItems.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    pair.forEach { product ->
                        SwitchProductCard(
                            product = product,
                            isActive = false,
                            wide = false,
                            waitingCount = waitingCount,
                            checkedInTime = checkedInTime,
                            workplaceEnabled = workplaceEnabled,
                            isFlipped = flippedSoonCard == product,
                            isNotified = product in localNotifiedSoon,
                            onClick = {
                                if (product.isComingSoon) {
                                    flippedSoonCard = product
                                } else {
                                    onSelectSpace(product)
                                    onDismiss()
                                }
                            },
                            onNotifyMe = {
                                localNotifiedSoon = localNotifiedSoon + product
                                onNotifySoon(product)
                            },
                            onCloseFlip = { flippedSoonCard = null },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun SwitchProductCard(
    product: FiveAppProduct,
    isActive: Boolean,
    wide: Boolean,
    waitingCount: Int,
    checkedInTime: String?,
    workplaceEnabled: Boolean,
    isFlipped: Boolean,
    isNotified: Boolean,
    onClick: () -> Unit,
    onNotifyMe: () -> Unit,
    onCloseFlip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (bg, fg) = spaceColors(product)
    val interactionSource = remember { MutableInteractionSource() }
    val cardHeight = if (wide) 132.dp else 156.dp

    Surface(
        modifier = modifier
            .height(cardHeight)
            .fivePressScale(interactionSource, pressedScale = 0.97f)
            .clip(RoundedCornerShape(28.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = !isFlipped,
                role = Role.Button,
                onClick = onClick,
            )
            .testTag("switch_card_${product.id}"),
        shape = RoundedCornerShape(28.dp),
        color = if (isFlipped) bg.copy(alpha = 0.72f) else bg,
    ) {
        if (isFlipped) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(
                        text = if (isNotified) {
                            stringResource(R.string.v13_space_will_tell)
                        } else {
                            stringResource(R.string.v13_space_opens_spring)
                        },
                        style = FiveHrTheme.textStyles.itemTitle,
                        color = fg,
                        modifier = Modifier.weight(1f),
                    )
                    FiveHrIconButton(
                        glyph = "close",
                        description = stringResource(R.string.auth_back),
                        onClick = onCloseFlip,
                        enabled = true,
                        modifier = Modifier.size(36.dp),
                    )
                }
                if (isNotified) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(FiveHrPalette.ProtoBlack),
                        contentAlignment = Alignment.Center,
                    ) {
                        FiveGlyph("check", Modifier.size(20.dp), FiveHrPalette.Surface)
                    }
                } else {
                    Button(
                        onClick = onNotifyMe,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .testTag("switch_notify_${product.id}"),
                        shape = RoundedCornerShape(22.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FiveHrPalette.ProtoBlack,
                            contentColor = FiveHrPalette.Surface,
                        ),
                    ) {
                        Text(
                            text = stringResource(R.string.v13_space_tell_me),
                            style = FiveHrTheme.textStyles.buttonLabelDense,
                            maxLines = 1,
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.v13_space_brand_prefix),
                            style = FiveHrTheme.textStyles.small,
                            color = fg.copy(alpha = 0.78f),
                            maxLines = 1,
                        )
                        Text(
                            text = stringResource(product.labelRes),
                            style = FiveHrTheme.textStyles.sectionTitle.copy(fontSize = 20.sp),
                            color = fg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .height(30.dp)
                            .widthIn(min = 30.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .background(fg.copy(alpha = 0.16f))
                            .padding(horizontal = if (product.isComingSoon && !isNotified) 10.dp else 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            isActive -> FiveGlyph("check", Modifier.size(16.dp), fg)
                            product.isComingSoon && isNotified -> FiveGlyph("bell_ring", Modifier.size(16.dp), fg)
                            product.isComingSoon -> Text(
                                text = stringResource(R.string.v13_space_soon),
                                style = FiveHrTheme.textStyles.smallBold.copy(fontSize = 11.sp),
                                color = fg,
                                maxLines = 1,
                                softWrap = false,
                            )
                            product == FiveAppProduct.WORKPLACE && !workplaceEnabled ->
                                FiveGlyph("plus", Modifier.size(16.dp), fg)
                            else -> FiveGlyph("arrow_right", Modifier.size(16.dp), fg)
                        }
                    }
                }

                // Bottom metric / caption per product
                when (product) {
                    FiveAppProduct.HR -> Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = waitingCount.toString(),
                            style = FiveHrTheme.textStyles.metricNumber.copy(fontSize = 26.sp),
                            color = fg,
                        )
                        Text(
                            text = stringResource(R.string.v13_space_waiting_label),
                            style = FiveHrTheme.textStyles.smallBold,
                            color = fg.copy(alpha = 0.82f),
                            modifier = Modifier.padding(bottom = 3.dp),
                        )
                    }
                    FiveAppProduct.MY_SPACE -> Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = checkedInTime?.takeIf { it.isNotBlank() } ?: "—",
                            style = FiveHrTheme.textStyles.metricNumber.copy(fontSize = 24.sp),
                            color = fg,
                        )
                        if (!checkedInTime.isNullOrBlank()) {
                            Text(
                                text = stringResource(R.string.v13_space_in_since),
                                style = FiveHrTheme.textStyles.smallBold,
                                color = fg.copy(alpha = 0.82f),
                                modifier = Modifier.padding(bottom = 2.dp),
                            )
                        }
                    }
                    FiveAppProduct.WORKPLACE -> Text(
                        text = if (workplaceEnabled) {
                            stringResource(R.string.v13_space_workplace_open)
                        } else {
                            stringResource(R.string.v13_space_workplace_add)
                        },
                        style = FiveHrTheme.textStyles.smallBold,
                        color = fg.copy(alpha = 0.82f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    FiveAppProduct.FINANCE, FiveAppProduct.SALES -> Text(
                        text = stringResource(R.string.v13_space_opens_spring),
                        style = FiveHrTheme.textStyles.small,
                        color = fg.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

data class QuickSearchShortcut(
    val id: String,
    val label: String,
    val glyph: String,
    val onOpen: () -> Unit,
)

/**
 * Prototype v13 Global Search sheet opened from bottom of `More`/`Me` or by long-pressing
 * the `More`/`Me` bottom bar tab from any screen (`TEXTS.md`).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FiveGlobalSearchSheet(
    shortcuts: List<QuickSearchShortcut>,
    onOpenWorkspaceSearch: () -> Unit,
    onDismiss: () -> Unit,
    onOpenWorkspaceSearchWithQuery: ((String) -> Unit)? = null,
    onAskDinaWithQuery: ((String) -> Unit)? = null,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, shortcuts) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            shortcuts
        } else {
            shortcuts.filter { it.label.contains(trimmed, ignoreCase = true) }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = FiveHrPalette.Surface,
        modifier = Modifier.testTag("global_search_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                leadingIcon = {
                    FiveGlyph("search", Modifier.size(18.dp), FiveHrPalette.ProtoMuted)
                },
                placeholder = {
                    Text(
                        text = stringResource(R.string.v13_global_search_placeholder),
                        style = FiveHrTheme.textStyles.body,
                        color = FiveHrPalette.TextQuiet,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = FiveHrPalette.Brand,
                    unfocusedBorderColor = FiveHrPalette.LineStrong,
                    focusedContainerColor = FiveHrPalette.ProtoMutedSurface,
                    unfocusedContainerColor = FiveHrPalette.ProtoMutedSurface,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = FiveHrTheme.spacing.FieldHeight)
                    .testTag("global_search_input"),
            )

            Text(
                text = stringResource(R.string.v13_global_search_pages),
                style = FiveHrTheme.textStyles.smallBold,
                color = FiveHrPalette.TextQuiet,
            )

            // Compact horizontal page tiles matching prototype `hold More` (`ref/h.jpg`)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                filtered.forEach { shortcut ->
                    Surface(
                        modifier = Modifier
                            .widthIn(min = 96.dp)
                            .heightIn(min = 76.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable {
                                onDismiss()
                                shortcut.onOpen()
                            }
                            .testTag("global_search_item_${shortcut.id}"),
                        shape = RoundedCornerShape(18.dp),
                        color = FiveHrPalette.Page,
                        border = BorderStroke(1.dp, FiveHrPalette.Line),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            FiveGlyph(shortcut.glyph, Modifier.size(20.dp), FiveHrPalette.Brand)
                            Text(
                                text = shortcut.label,
                                style = FiveHrTheme.textStyles.smallBold,
                                color = FiveHrPalette.Ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            val trimmedQuery = query.trim()
            if (trimmedQuery.isNotEmpty() && onAskDinaWithQuery != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            onDismiss()
                            onAskDinaWithQuery(trimmedQuery)
                        }
                        .testTag("global_search_ask_dina"),
                    shape = RoundedCornerShape(16.dp),
                    color = FiveHrPalette.ProtoBrandTint,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FiveGlyph("bell_ring", Modifier.size(18.dp), FiveHrPalette.Brand)
                        Text(
                            text = stringResource(R.string.v13_search_ask_dina, trimmedQuery),
                            style = FiveHrTheme.textStyles.smallBold,
                            color = FiveHrPalette.Brand,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Button(
                onClick = {
                    onDismiss()
                    if (onOpenWorkspaceSearchWithQuery != null && trimmedQuery.isNotEmpty()) {
                        onOpenWorkspaceSearchWithQuery(trimmedQuery)
                    } else {
                        onOpenWorkspaceSearch()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = FiveHrTheme.spacing.ButtonHeightForm)
                    .testTag("global_search_open_workspace"),
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FiveHrPalette.ProtoBlack,
                    contentColor = FiveHrPalette.Surface,
                ),
            ) {
                Text(
                    text = stringResource(R.string.v13_global_search_workspace_cta),
                    style = FiveHrTheme.textStyles.buttonLabelDense,
                )
            }
        }
    }
}

private fun spaceColors(product: FiveAppProduct): Pair<Color, Color> = when (product) {
    FiveAppProduct.HR -> FiveHrPalette.SwitchHrBg to FiveHrPalette.SwitchHrFg
    FiveAppProduct.MY_SPACE -> FiveHrPalette.SwitchMySpaceBg to FiveHrPalette.SwitchMySpaceFg
    FiveAppProduct.WORKPLACE -> FiveHrPalette.SwitchWorkplaceBg to FiveHrPalette.SwitchWorkplaceFg
    FiveAppProduct.FINANCE -> FiveHrPalette.SwitchFinanceBg to FiveHrPalette.SwitchFinanceFg
    FiveAppProduct.SALES -> FiveHrPalette.SwitchSalesBg to FiveHrPalette.SwitchSalesFg
}
