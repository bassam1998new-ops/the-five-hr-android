package space.thefive.hr.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import space.thefive.hr.ui.theme.FiveHrTheme

@Composable
fun FiveHrSegmentedControl(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    require(options.isNotEmpty() && selected in options.indices)
    val colors = FiveHrTheme.colors
    val motion = FiveHrTheme.motion
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val segmentWidth = maxOf(104.dp, (maxWidth - 10.dp) / options.size)
        val width = segmentWidth * options.size + 10.dp
        val position by animateDpAsState(segmentWidth * selected,
            tween(motion.segmentedGlideMs, easing = motion.easeSpring), label = "segment thumb")
        Box(Modifier.horizontalScroll(rememberScrollState())) {
            Box(Modifier.width(width).clip(CircleShape).background(colors.surface)
                .border(1.5.dp, colors.feedbackLine, CircleShape).padding(5.dp)) {
                Box(Modifier.matchParentSize()) {
                    Box(Modifier.offset(x = position.coerceIn(0.dp, segmentWidth * (options.size - 1)))
                        .width(segmentWidth).fillMaxHeight().background(colors.brand, CircleShape))
                }
                Row(Modifier.selectableGroup()) {
                    options.forEachIndexed { index, label ->
                        Box(Modifier.width(segmentWidth).heightIn(min = 48.dp)
                            .selectable(selected = index == selected, role = Role.Tab, onClick = { onSelect(index) })
                            .padding(horizontal = 8.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                            Text(label, color = if (index == selected) colors.surface else colors.ink,
                                style = FiveHrTheme.textStyles.smallBold, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}
