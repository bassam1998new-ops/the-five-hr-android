package space.thefive.hr.feature.hiring

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.thefive.hr.R
import space.thefive.hr.core.network.HiringCandidateItem
import space.thefive.hr.core.network.HiringInterviewItem
import space.thefive.hr.core.network.HiringRoleItem
import space.thefive.hr.core.network.HiringStageItem
import space.thefive.hr.core.network.isSafeHiringLinkUrl
import space.thefive.hr.ui.components.FiveHrAvatar
import space.thefive.hr.ui.components.FiveHrBottomSheet
import space.thefive.hr.ui.components.FiveProtoButtonVariant
import space.thefive.hr.ui.components.FiveProtoPillButton
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/**
 * Prototype v13 Single Role Detail bottom sheet (`hiring.js` `role`):
 * 3 tabs: `People` (role candidates + Compare 2 CTA), `The job` (metadata + apply link), `Numbers` (funnel bars).
 */
@Composable
fun HiringRoleDetailSheet(
    role: HiringRoleItem,
    candidates: List<HiringCandidateItem>,
    stages: List<HiringStageItem>,
    isArabic: Boolean,
    onSelectCandidate: (HiringCandidateItem) -> Unit,
    onCompareCandidates: (HiringCandidateItem, HiringCandidateItem) -> Unit,
    onOpenApplyUrl: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val textStyles = FiveHrTheme.textStyles
    var activeTab by remember(role.id) { mutableStateOf("people") }
    val roleCandidates = remember(role.id, role.title, candidates) {
        candidates.filter { c ->
            !c.archived && (
                c.roleId.equals(role.id, ignoreCase = true) ||
                    c.roleTitle.equals(role.title, ignoreCase = true)
                )
        }
    }

    FiveHrBottomSheet(
        title = role.title.ifBlank { role.id },
        onDismiss = onDismiss,
        modifier = Modifier.testTag("hir_role_detail_sheet"),
        footer = {
            FiveProtoPillButton(
                label = stringResource(R.string.hir_close),
                onClick = onDismiss,
                variant = FiveProtoButtonVariant.MutedGrey,
                modifier = Modifier.fillMaxWidth(),
            )
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 3-tab switcher: People | The job | Numbers
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hir_role_tabs"),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    "people" to R.string.v13_hir_role_tab_people,
                    "job" to R.string.v13_hir_role_tab_job,
                    "numbers" to R.string.v13_hir_role_tab_numbers,
                ).forEach { (key, labelRes) ->
                    val selected = activeTab == key
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(role = Role.Tab) { activeTab = key }
                            .testTag("hir_role_tab_$key"),
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) FiveHrPalette.Brand else FiveHrPalette.ProtoMutedSurface,
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                            Text(
                                text = stringResource(labelRes),
                                style = textStyles.smallBold,
                                color = if (selected) FiveHrPalette.Surface else FiveHrPalette.Ink,
                            )
                        }
                    }
                }
            }

            when (activeTab) {
                "people" -> {
                    if (roleCandidates.size >= 2) {
                        FiveProtoPillButton(
                            label = stringResource(R.string.v13_hir_compare_cta),
                            onClick = { onCompareCandidates(roleCandidates[0], roleCandidates[1]) },
                            variant = FiveProtoButtonVariant.BrandBlue,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("hir_role_compare_cta"),
                        )
                    }
                    if (roleCandidates.isEmpty()) {
                        Text(
                            text = stringResource(R.string.v13_hir_role_people_empty),
                            style = textStyles.body,
                            color = FiveHrPalette.TextQuiet,
                        )
                    } else {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = FiveHrPalette.Surface,
                            border = BorderStroke(1.dp, FiveHrPalette.Line),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                roleCandidates.forEachIndexed { idx, cand ->
                                    if (idx > 0) HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                                    val stageName = stages.firstOrNull { it.key == cand.stageKey }?.let {
                                        if (isArabic && !it.labelAr.isNullOrBlank()) it.labelAr else it.label
                                    } ?: cand.stageKey.orEmpty()
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                onDismiss()
                                                onSelectCandidate(cand)
                                            }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        FiveHrAvatar(name = cand.name, size = 36.dp)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = cand.name,
                                                style = textStyles.itemTitle,
                                                color = FiveHrPalette.Ink,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = stageName,
                                                style = textStyles.small,
                                                color = FiveHrPalette.Brand,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                "job" -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = FiveHrPalette.ProtoMutedSurface,
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            listOfNotNull(
                                role.department?.takeIf { it.isNotBlank() },
                                role.city?.takeIf { it.isNotBlank() },
                                role.seniority?.takeIf { it.isNotBlank() },
                            ).takeIf { it.isNotEmpty() }?.let {
                                Text(
                                    text = it.joinToString(" • "),
                                    style = textStyles.itemTitle,
                                    color = FiveHrPalette.Ink,
                                )
                            }
                            role.deadline?.takeIf { it.isNotBlank() }?.let { d ->
                                Text(
                                    text = stringResource(R.string.hir_role_deadline, d),
                                    style = textStyles.small,
                                    color = FiveHrPalette.TextQuiet,
                                )
                            }
                        }
                    }
                    val applyUrl = role.publicApplyUrl
                    if (isSafeHiringLinkUrl(applyUrl) && applyUrl != null) {
                        FiveProtoPillButton(
                            label = stringResource(R.string.hir_role_open_apply),
                            onClick = { onOpenApplyUrl(applyUrl) },
                            variant = FiveProtoButtonVariant.PrimaryBlack,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                "numbers" -> {
                    val maxVal = maxOf(role.applicantsCount, role.inOfferCount, role.filledCount, role.vacancies, 1)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hir_role_numbers_panel"),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FunnelMetricBar(stringResource(R.string.hir_role_applicants, role.applicantsCount), role.applicantsCount, maxVal)
                        FunnelMetricBar(stringResource(R.string.hir_role_offers, role.inOfferCount), role.inOfferCount, maxVal)
                        FunnelMetricBar(stringResource(R.string.hir_role_filled, role.filledCount), role.filledCount, maxVal)
                        FunnelMetricBar(stringResource(R.string.hir_role_vacancies, role.vacancies), role.vacancies, maxVal)
                    }
                }
            }
        }
    }
}

@Composable
private fun FunnelMetricBar(label: String, value: Int, maxVal: Int) {
    val fraction = (value.toFloat() / maxVal.toFloat()).coerceIn(0.06f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = FiveHrTheme.textStyles.smallBold,
            color = FiveHrPalette.Ink,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(FiveHrPalette.ProtoMutedSurface),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(FiveHrPalette.Brand),
            )
        }
    }
}

/**
 * Prototype v13 `"Compare 2 Candidates"` bottom sheet with Blind Review toggle (`hiring.js` `compare`).
 */
@Composable
fun HiringCompareCandidatesSheet(
    first: HiringCandidateItem,
    second: HiringCandidateItem,
    stages: List<HiringStageItem>,
    isArabic: Boolean,
    onDismiss: () -> Unit,
) {
    val textStyles = FiveHrTheme.textStyles
    var blindMode by remember { mutableStateOf(false) }

    val nameA = if (blindMode) stringResource(R.string.v13_hir_compare_cand_a) else first.name
    val nameB = if (blindMode) stringResource(R.string.v13_hir_compare_cand_b) else second.name
    val stageA = stages.firstOrNull { it.key == first.stageKey }?.let { if (isArabic && !it.labelAr.isNullOrBlank()) it.labelAr else it.label } ?: first.stageKey.orEmpty()
    val stageB = stages.firstOrNull { it.key == second.stageKey }?.let { if (isArabic && !it.labelAr.isNullOrBlank()) it.labelAr else it.label } ?: second.stageKey.orEmpty()

    FiveHrBottomSheet(
        title = stringResource(R.string.v13_hir_compare_title),
        onDismiss = onDismiss,
        modifier = Modifier.testTag("hir_compare_sheet"),
        footer = {
            FiveProtoPillButton(
                label = stringResource(R.string.hir_close),
                onClick = onDismiss,
                variant = FiveProtoButtonVariant.MutedGrey,
                modifier = Modifier.fillMaxWidth(),
            )
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.v13_hir_compare_blind),
                    style = textStyles.smallBold,
                    color = FiveHrPalette.Ink,
                )
                Switch(
                    checked = blindMode,
                    onCheckedChange = { blindMode = it },
                    colors = SwitchDefaults.colors(checkedTrackColor = FiveHrPalette.Brand),
                    modifier = Modifier.testTag("hir_compare_blind_switch"),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CompareColumnCard(
                    displayName = nameA,
                    stage = stageA,
                    role = first.roleTitle,
                    headline = first.headline,
                    source = first.source,
                    notes = first.notes,
                    contact = if (blindMode) null else (first.email ?: first.phone),
                    modifier = Modifier.weight(1f).testTag("hir_compare_col_a"),
                )
                CompareColumnCard(
                    displayName = nameB,
                    stage = stageB,
                    role = second.roleTitle,
                    headline = second.headline,
                    source = second.source,
                    notes = second.notes,
                    contact = if (blindMode) null else (second.email ?: second.phone),
                    modifier = Modifier.weight(1f).testTag("hir_compare_col_b"),
                )
            }
        }
    }
}

@Composable
private fun CompareColumnCard(
    displayName: String,
    stage: String,
    role: String?,
    headline: String?,
    source: String?,
    notes: String?,
    contact: String?,
    modifier: Modifier = Modifier,
) {
    val textStyles = FiveHrTheme.textStyles
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = FiveHrPalette.ProtoMutedSurface,
        border = BorderStroke(1.dp, FiveHrPalette.Line),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = displayName,
                style = textStyles.itemTitle.copy(fontWeight = FontWeight.Bold),
                color = FiveHrPalette.Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(FiveHrPalette.BrandTint)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = stage,
                    style = textStyles.smallBold,
                    color = FiveHrPalette.Brand,
                    maxLines = 1,
                )
            }
            role?.takeIf { it.isNotBlank() }?.let {
                Text(text = it, style = textStyles.smallBold, color = FiveHrPalette.Ink, maxLines = 2)
            }
            headline?.takeIf { it.isNotBlank() }?.let {
                Text(text = it, style = textStyles.small, color = FiveHrPalette.TextQuiet, maxLines = 3)
            }
            source?.takeIf { it.isNotBlank() }?.let {
                Text(text = it, style = textStyles.small, color = FiveHrPalette.TextQuiet, maxLines = 1)
            }
            contact?.takeIf { it.isNotBlank() }?.let {
                Text(text = it, style = textStyles.small, color = FiveHrPalette.Brand, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            notes?.takeIf { it.isNotBlank() }?.let {
                Text(text = it, style = textStyles.small, color = FiveHrPalette.Ink, maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * Prototype v13 9-day Interview filter strip (`hiring.js` `ints`).
 */
@Composable
fun HiringInterviewsDayStrip(
    interviews: List<HiringInterviewItem>,
    selectedIsoDate: String?,
    isArabic: Boolean,
    onSelectDate: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val today = remember { LocalDate.now() }
    val days = remember(today) { (0L..8L).map { today.plusDays(it) } }
    val locale = if (isArabic) Locale.forLanguageTag("ar") else Locale.US
    val textStyles = FiveHrTheme.textStyles

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .testTag("hir_interviews_day_strip"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val allSelected = selectedIsoDate == null
        Surface(
            modifier = Modifier
                .width(56.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable(role = Role.Tab) { onSelectDate(null) }
                .testTag("hir_int_day_all"),
            shape = RoundedCornerShape(14.dp),
            color = if (allSelected) FiveHrPalette.Brand else FiveHrPalette.Surface,
            border = BorderStroke(1.dp, if (allSelected) FiveHrPalette.Brand else FiveHrPalette.Line),
        ) {
            Column(
                modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.v13_hir_interviews_all_days),
                    style = textStyles.smallBold,
                    color = if (allSelected) FiveHrPalette.Surface else FiveHrPalette.Ink,
                )
                Text(
                    text = interviews.size.toString(),
                    style = textStyles.small,
                    color = if (allSelected) FiveHrPalette.Surface.copy(alpha = 0.85f) else FiveHrPalette.TextQuiet,
                )
            }
        }

        days.forEach { d ->
            val iso = d.toString()
            val count = interviews.count { it.scheduledAt.startsWith(iso) }
            val on = selectedIsoDate == iso
            Surface(
                modifier = Modifier
                    .width(54.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(role = Role.Tab) { onSelectDate(iso) }
                    .testTag("hir_int_day_${d.dayOfMonth}"),
                shape = RoundedCornerShape(14.dp),
                color = if (on) FiveHrPalette.Brand else FiveHrPalette.Surface,
                border = BorderStroke(1.dp, if (on) FiveHrPalette.Brand else FiveHrPalette.Line),
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = d.dayOfWeek.getDisplayName(TextStyle.SHORT, locale),
                        style = textStyles.small,
                        color = if (on) FiveHrPalette.Surface.copy(alpha = 0.85f) else FiveHrPalette.TextQuiet,
                        maxLines = 1,
                    )
                    Text(
                        text = d.dayOfMonth.toString(),
                        style = textStyles.itemTitle.copy(fontWeight = FontWeight.Bold),
                        color = if (on) FiveHrPalette.Surface else FiveHrPalette.Ink,
                    )
                    Spacer(modifier = Modifier.height(1.dp))
                    if (count > 0) {
                        Text(
                            text = count.toString(),
                            style = textStyles.smallBold,
                            color = if (on) FiveHrPalette.Surface else FiveHrPalette.Brand,
                        )
                    }
                }
            }
        }
    }
}
