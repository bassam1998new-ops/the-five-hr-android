package space.thefive.hr.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.thefive.hr.ui.theme.FiveHrTheme
import space.thefive.hr.ui.theme.FiveHrSpacing

@Composable
fun FiveHrNumberTiles(tiles: List<Pair<String,String>>) {
    // The count comes from the server: a workspace may have one leave type, or seven. The grid
    // takes whatever arrives instead of asserting a range and crashing the screen.
    if (tiles.isEmpty()) return
    FiveCard {
        tiles.chunked(2).forEachIndexed { index, group ->
            if(index>0) HorizontalDivider(color=FiveHrTheme.colors.line)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                group.forEach { (label,value) ->
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                        Text(label,style=FiveHrTheme.textStyles.small,color=FiveHrTheme.colors.textQuiet)
                        // A figure is never broken across lines. A two-column tile on a narrow
                        // phone is too tight for "17,000.00 EGP" at the full size, so the number
                        // steps down until it fits on one line instead of wrapping inside itself.
                        BoxWithConstraints(Modifier.fillMaxWidth()) {
                            val room = maxWidth.value
                            val size = remember(value, room) {
                                var step = 26
                                while (step > 12 && value.length * (step * 0.62f) > room) step -= 2
                                step
                            }
                            Text(value,style=FiveHrTheme.textStyles.metricNumber.copy(
                                fontSize=size.sp,lineHeight=(size+4).sp),maxLines=1,softWrap=false)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FiveHrGroupedList(title: String? = null, content: @Composable ColumnScope.()->Unit) {
    Column(Modifier.fillMaxWidth().background(FiveHrTheme.colors.groupSurface,FiveHrTheme.shapes.card)
        .padding(FiveHrSpacing.GroupPadding),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        if(title!=null) Text(title,style=FiveHrTheme.textStyles.smallBold)
        Column(Modifier.fillMaxWidth().clip(FiveHrTheme.shapes.control)
            .background(FiveHrTheme.colors.surface),content=content)
    }
}

@Composable
fun FiveHrGroupRow(title:String,subtitle:String?=null,onClick:(()->Unit)?=null,
    start:(@Composable ()->Unit)?=null,end:(@Composable ()->Unit)?=null, modifier: Modifier = Modifier, emphasized: Boolean = false, metadata: String? = null,
    subtitleDirection: androidx.compose.ui.text.style.TextDirection = androidx.compose.ui.text.style.TextDirection.Unspecified) {
    Row(modifier.fillMaxWidth().heightIn(min=FiveHrSpacing.RowMinHeight)
        .then(if(onClick!=null) Modifier.clickable(role=Role.Button,onClick=onClick) else Modifier)
        .padding(horizontal=16.dp,vertical=8.dp),
        horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically) {
        start?.invoke()
        // A row is a row, not a column of single words: with an end badge eating the right of a
        // narrow phone, a title that wraps freely turns into one word per line. Two lines at most,
        // one for the line under it, and the rest is an ellipsis.
        Column(Modifier.weight(1f)) {
            Text(title,maxLines=2,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                style=if(emphasized) FiveHrTheme.textStyles.itemTitle.copy(fontWeight=androidx.compose.ui.text.font.FontWeight.Bold) else FiveHrTheme.textStyles.itemTitle.copy(fontWeight=androidx.compose.ui.text.font.FontWeight.Normal))
            if(subtitle!=null) Text(subtitle,maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                style=FiveHrTheme.textStyles.small.copy(textDirection=subtitleDirection),color=FiveHrTheme.colors.textQuiet)
            if(metadata!=null) Text(metadata,maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis,style=FiveHrTheme.textStyles.small.copy(
                textDirection=androidx.compose.ui.text.style.TextDirection.Content),color=FiveHrTheme.colors.textQuiet)
        }
        end?.invoke()
        if(onClick!=null) FiveGlyph("chevron",tint=FiveHrTheme.colors.textQuiet)
    }
    HorizontalDivider(color=FiveHrTheme.colors.lineRow)
}

private val PrototypeAvatarPalettes = listOf(
    Color(0xFFE9EBFA) to Color(0xFF0011A8), // Brand Blue tint
    Color(0xFFFCE8D5) to Color(0xFF9A4600), // Warm Apricot
    Color(0xFFE3F5EB) to Color(0xFF146B3A), // Mint Green
    Color(0xFFF1E8FC) to Color(0xFF5A2EA6), // Soft Plum
    Color(0xFFFBE7EA) to Color(0xFFA82032), // Soft Rose
    Color(0xFFE4F2FA) to Color(0xFF16578A), // Sky Blue
)

@Composable
fun FiveHrAvatar(name: String, size: Dp = 40.dp) {
    val clean = name.trim()
    val initials = clean.split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.take(1).uppercase() }
        .ifEmpty { "HR" }
    val idx = (clean.lowercase().hashCode() and 0x7fffffff) % PrototypeAvatarPalettes.size
    val (bg, fg) = PrototypeAvatarPalettes[idx]
    val textSp = (size.value * 0.36f).coerceIn(11f, 26f).sp
    Box(
        modifier = Modifier
            .size(size)
            .background(bg, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials,
            style = FiveHrTheme.textStyles.itemTitle.copy(fontSize = textSp, lineHeight = textSp),
            color = fg,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
fun FiveHrStatusDot(label:String,color:Color=FiveHrTheme.colors.done) {
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(8.dp).background(color,CircleShape))
        Text(label,style=FiveHrTheme.textStyles.smallBold)
    }
}

@Composable
fun FiveHrStatusMark(done:Boolean) {
    Box(Modifier.size(24.dp).background(if(done) FiveHrTheme.colors.brandTint else FiveHrTheme.colors.attentionTint,
        CircleShape),contentAlignment=Alignment.Center) {
        FiveGlyph(if(done) "check" else "alert",Modifier.size(16.dp),
            if(done) FiveHrTheme.colors.brand else FiveHrTheme.colors.attentionInk)
    }
}

@Composable
fun FiveHrFilterStrip(options:List<String>,selected:Int,onSelect:(Int)->Unit) =
    FiveHrFilterStrip(options, selected, emptyList(), onSelect)

@Composable
fun FiveHrFilterStrip(options:List<String>,selected:Int,tags:List<String>,onSelect:(Int)->Unit) {
    require(tags.isEmpty() || tags.size == options.size)
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i,label ->
            FilterChip(selected==i,{onSelect(i)},label={Text(label)},modifier=Modifier.heightIn(min=48.dp)
                .then(tags.getOrNull(i)?.let { Modifier.testTag(it) } ?: Modifier),
                shape=CircleShape,colors=FilterChipDefaults.filterChipColors(
                    selectedContainerColor=FiveHrTheme.colors.brand,
                    selectedLabelColor=FiveHrTheme.colors.surface,
                    containerColor=FiveHrTheme.colors.surface))
        }
    }
}

@Composable
fun FiveHrTabs(options:List<String>,selected:Int,onSelect:(Int)->Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        options.forEachIndexed { i,label ->
            Column(Modifier.heightIn(min=48.dp).clickable(role=Role.Tab){onSelect(i)},
                horizontalAlignment=Alignment.CenterHorizontally) {
                Text(label,Modifier.padding(12.dp),style=FiveHrTheme.textStyles.smallBold,
                    color=if(selected==i) FiveHrTheme.colors.brand else FiveHrTheme.colors.textQuiet)
                HorizontalDivider(thickness=2.dp,color=if(selected==i) FiveHrTheme.colors.brand else FiveHrTheme.colors.line)
            }
        }
    }
}

@Composable
fun FiveHrSelectField(label:String,options:List<String>,selected:Int,onSelect:(Int)->Unit) {
    var open by remember { mutableStateOf(false) }
    Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Text(label,style=FiveHrTheme.textStyles.smallBold)
        FiveSecondaryButton(options[selected],{open=true})
    }
    if(open) FiveHrBottomSheet(label,{open=false}) {
        options.forEachIndexed { i,item ->
            FiveHrGroupRow(item,onClick={onSelect(i);open=false},
                end=if(i==selected) {{ FiveGlyph("check",tint=FiveHrTheme.colors.brand) }} else null)
        }
    }
}

@Composable
fun FiveHrSkeleton() {
    val reduced=FiveHrTheme.motion.isReducedMotion
    val alpha=if(reduced) 1f else {
        val transition=rememberInfiniteTransition(label="skeleton")
        val pulse by transition.animateFloat(1f,0.5f,infiniteRepeatable(
            tween(FiveHrTheme.motion.skeletonPulseMs/2,easing=FiveHrTheme.motion.easePulse),
            RepeatMode.Reverse),label="pulse")
        pulse
    }
    Column(Modifier.fillMaxWidth().alpha(alpha),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Box(Modifier.fillMaxWidth().height(72.dp).background(FiveHrTheme.colors.brandTint,FiveHrTheme.shapes.card))
        repeat(3) {
            Box(Modifier.fillMaxWidth().height(56.dp).background(FiveHrTheme.colors.brandTint,FiveHrTheme.shapes.control))
        }
    }
}

@Composable
fun FiveHrToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp)
        .toggleable(value=checked, role=Role.Switch, onValueChange=onChange)
        .padding(horizontal=16.dp,vertical=8.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Text(label,Modifier.weight(1f),style=FiveHrTheme.textStyles.itemTitle)
        Switch(checked=checked,onCheckedChange=null)
    }
    HorizontalDivider(color=FiveHrTheme.colors.lineRow)
}
