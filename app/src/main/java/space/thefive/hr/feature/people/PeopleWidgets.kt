package space.thefive.hr.feature.people

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.thefive.hr.R
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme
import java.util.Locale

/**
 * Prototype v13 People Directory filter & sort strip (`Working`, `On leave`, `Left`, `A–Z`/`Z–A`).
 */
@Composable
fun PeopleFilterSortBar(
    selectedStatus: String,
    sortDescending: Boolean,
    selectedLetter: String?,
    availableLetters: List<String>,
    onSelectStatus: (String) -> Unit,
    onToggleSort: () -> Unit,
    onSelectLetter: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val textStyles = FiveHrTheme.textStyles

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ppl_filter_sort_bar"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(
                "all" to R.string.v13_ppl_filter_all,
                "active" to R.string.v13_ppl_filter_active,
                "on_leave" to R.string.v13_ppl_filter_leave,
                "inactive" to R.string.v13_ppl_filter_inactive,
            ).forEach { (key, labelRes) ->
                val selected = selectedStatus.equals(key, ignoreCase = true)
                Surface(
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(role = Role.Tab) { onSelectStatus(key) }
                        .testTag("ppl_status_filter_$key"),
                    shape = RoundedCornerShape(999.dp),
                    color = if (selected) FiveHrPalette.Brand else FiveHrPalette.Surface,
                    border = BorderStroke(
                        1.dp,
                        if (selected) FiveHrPalette.Brand else FiveHrPalette.Line,
                    ),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(labelRes),
                            style = textStyles.smallBold,
                            color = if (selected) FiveHrPalette.Surface else FiveHrPalette.Ink,
                            maxLines = 1,
                        )
                    }
                }
            }

            Surface(
                modifier = Modifier
                    .heightIn(min = 36.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(role = Role.Button, onClick = onToggleSort)
                    .testTag("ppl_sort_toggle"),
                shape = RoundedCornerShape(999.dp),
                color = FiveHrPalette.ProtoMutedSurface,
                border = BorderStroke(1.dp, FiveHrPalette.Line),
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(
                            if (sortDescending) R.string.v13_ppl_sort_za else R.string.v13_ppl_sort_az,
                        ),
                        style = textStyles.smallBold,
                        color = FiveHrPalette.Brand,
                    )
                }
            }
        }

        // Compact A-Z index bar when directory has 6+ people
        if (availableLetters.size >= 3) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .testTag("ppl_az_index_bar"),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val allSelected = selectedLetter == null
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(if (allSelected) FiveHrPalette.Brand else FiveHrPalette.ProtoMutedSurface)
                        .clickable { onSelectLetter(null) }
                        .testTag("ppl_az_all"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "•",
                        style = textStyles.smallBold,
                        color = if (allSelected) FiveHrPalette.Surface else FiveHrPalette.Ink,
                    )
                }
                availableLetters.forEach { ch ->
                    val on = selectedLetter.equals(ch, ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(if (on) FiveHrPalette.Brand else FiveHrPalette.Surface)
                            .clickable { onSelectLetter(if (on) null else ch) }
                            .testTag("ppl_az_$ch"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = ch.uppercase(Locale.US),
                            style = textStyles.small.copy(fontWeight = FontWeight.Bold),
                            color = if (on) FiveHrPalette.Surface else FiveHrPalette.Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Clip,
                        )
                    }
                }
            }
        }
    }
}
