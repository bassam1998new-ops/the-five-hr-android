package space.thefive.hr.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import space.thefive.hr.ui.theme.FiveHrTheme

enum class MessageTone { Info, Attention }
@Composable
fun FiveHrMessage(message: String, tone: MessageTone = MessageTone.Info, onWhiteSurface: Boolean = false) {
    val c = FiveHrTheme.colors
    val ink = if (tone == MessageTone.Attention) c.attentionInk else c.brand
    Row(Modifier.fillMaxWidth().background(
        if (onWhiteSurface) c.surface else if (tone == MessageTone.Attention) c.attentionTint else c.brandTint,
        FiveHrTheme.shapes.control).padding(12.dp).semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        FiveGlyph("alert", Modifier.size(20.dp), ink)
        Text(message, Modifier.weight(1f), color = ink, style = FiveHrTheme.textStyles.small)
    }
}

@Composable
fun FiveHrTextareaField(label: String, value: String, onChange: (String) -> Unit, maxLines: Int = 5) {
    val c = FiveHrTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = FiveHrTheme.textStyles.smallBold)
        OutlinedTextField(value, onChange, Modifier.fillMaxWidth().heightIn(min = 88.dp)
            .semantics { contentDescription = label }, minLines = 2, maxLines = maxLines,
            shape = FiveHrTheme.shapes.control, textStyle = FiveHrTheme.textStyles.body,
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.brand,
                unfocusedBorderColor = c.lineStrong, focusedContainerColor = c.surface,
                unfocusedContainerColor = c.surface))
    }
}

@Composable
fun FiveHrWizardStepper(steps: List<String>, current: Int, blocked: Boolean, caption: String) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(caption, style = FiveHrTheme.textStyles.smallBold)
        steps.forEachIndexed { index, step ->
            val ink = if (index == current && blocked) FiveHrTheme.colors.attentionInk
                else if (index == current) FiveHrTheme.colors.brand else FiveHrTheme.colors.textQuiet
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(28.dp).background(if(index == current && blocked) FiveHrTheme.colors.attentionTint
                    else FiveHrTheme.colors.brandTint, FiveHrTheme.shapes.circle), contentAlignment = Alignment.Center) {
                    Text((index + 1).toString(), color = ink)
                }
                Text(step, color = ink, style = FiveHrTheme.textStyles.smallBold)
            }
        }
    }
}

@Composable
fun FiveHrUnreadDot(label: String) {
    Box(Modifier.size(8.dp).background(FiveHrTheme.colors.brand, FiveHrTheme.shapes.circle)
        .semantics { contentDescription = label })
}

/** Picker timestamps are UTC calendar days, not instants in the device time zone. */
fun formatPickerDate(millis: Long, locale: java.util.Locale, includeYear: Boolean = false): String =
    java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneOffset.UTC).toLocalDate()
        .format(java.time.format.DateTimeFormatter.ofPattern(if(includeYear) "d MMM uuuu" else "d MMM", locale)
            .withDecimalStyle(java.time.format.DecimalStyle.STANDARD))

@Composable
fun fiveHrDateLocale(): java.util.Locale =
    (LocalFiveHrResources.current ?: androidx.compose.ui.platform.LocalContext.current.resources)
        .configuration.locales[0]
