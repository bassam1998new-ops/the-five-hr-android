package space.thefive.hr.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import space.thefive.hr.R
import space.thefive.hr.ui.theme.FiveHrTheme
import space.thefive.hr.ui.theme.FiveHrSpacing

@Composable
fun FiveGlyph(name: String, modifier: Modifier = Modifier.size(20.dp),
    tint: Color = FiveHrTheme.colors.ink) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier) {
        val u = size.minDimension / 24f
        fun point(x: Float, y: Float) = Offset(x*u,y*u)
        fun lines(vararg xy: Float) {
            for(i in 0 until xy.size-2 step 2) drawLine(tint,point(xy[i],xy[i+1]),
                point(xy[i+2],xy[i+3]),1.8f*u,StrokeCap.Round)
        }
        scale(if (rtl && name in listOf("back","chevron","arrow_right")) -1f else 1f,1f) {
            when(name) {
                "back" -> { lines(19f,12f,5f,12f); lines(12f,5f,5f,12f,12f,19f) }
                "arrow_right" -> { lines(5f,12f,19f,12f); lines(12f,5f,19f,12f,12f,19f) }
                "chevron" -> lines(9f,6f,15f,12f,9f,18f)
                "chevrons_up_down" -> { lines(8f,9f,12f,5f,16f,9f); lines(8f,15f,12f,19f,16f,15f) }
                "check" -> lines(5f,12f,10f,17f,19f,7f)
                "plus" -> { lines(12f,5f,12f,19f); lines(5f,12f,19f,12f) }
                "close" -> { lines(6f,6f,18f,18f); lines(18f,6f,6f,18f) }
                "refresh" -> {
                    drawArc(tint, -45f, 290f, false, topLeft = point(4f, 4f), size = Size(16f*u, 16f*u), style = Stroke(1.8f*u, cap = StrokeCap.Round))
                    lines(16f, 4f, 20f, 4f, 20f, 8f)
                }
                "search" -> { drawCircle(tint,6f*u,point(10f,10f),style=Stroke(1.8f*u)); lines(15f,15f,21f,21f) }
                "bell" -> { lines(4f,18f,6f,15f,6f,9f,8f,5f,12f,3f,16f,5f,18f,9f,18f,15f,20f,18f,4f,18f); lines(10f,21f,14f,21f) }
                "bell_ring" -> {
                    lines(5f,17f,7f,14f,7f,9f,9f,6f,12f,4f,15f,6f,17f,9f,17f,14f,19f,17f,5f,17f)
                    lines(10f,20f,14f,20f); lines(3f,8f,4f,6f); lines(21f,8f,20f,6f)
                }
                "settings" -> {
                    drawCircle(tint,3.5f*u,point(12f,12f),style=Stroke(1.8f*u))
                    drawCircle(tint,8f*u,point(12f,12f),style=Stroke(1.8f*u))
                    lines(12f,1f,12f,4f); lines(12f,20f,12f,23f)
                    lines(1f,12f,4f,12f); lines(20f,12f,23f,12f)
                    lines(4f,4f,6f,6f); lines(18f,18f,20f,20f)
                    lines(4f,20f,6f,18f); lines(18f,6f,20f,4f)
                }
                "edit" -> {
                    lines(4f,16f,15f,5f,19f,9f,8f,20f,3f,21f,4f,16f)
                    lines(13f,7f,17f,11f); lines(15f,5f,17f,3f,21f,7f,19f,9f)
                }
                "document", "file" -> { lines(5f,3f,15f,3f,20f,8f,20f,21f,5f,21f,5f,3f); lines(15f,3f,15f,8f,20f,8f); lines(8f,12f,17f,12f); lines(8f,16f,17f,16f) }
                "calendar" -> { lines(3f,5f,21f,5f,21f,21f,3f,21f,3f,5f); lines(3f,10f,21f,10f); lines(8f,3f,8f,7f); lines(16f,3f,16f,7f) }
                "camera" -> {
                    lines(3f,7f,8f,7f,10f,4f,14f,4f,16f,7f,21f,7f,21f,20f,3f,20f,3f,7f)
                    drawCircle(tint,4f*u,point(12f,13f),style=Stroke(1.8f*u))
                }
                "home" -> { lines(3f,11f,12f,3f,21f,11f); lines(6f,9f,6f,21f,18f,21f,18f,9f); lines(10f,21f,10f,15f,14f,15f,14f,21f) }
                "people", "users" -> { drawCircle(tint,3.5f*u,point(12f,7f),style=Stroke(1.8f*u)); lines(4f,21f,4f,18f,7f,14f,17f,14f,20f,18f,20f,21f) }
                "inbox" -> {
                    lines(4f,5f,20f,5f,21f,13f,21f,19f,3f,19f,3f,13f,4f,5f)
                    lines(3f,13f,8f,13f,10f,16f,14f,16f,16f,13f,21f,13f)
                }
                "network" -> {
                    drawCircle(tint,2.5f*u,point(12f,5.5f),style=Stroke(1.8f*u))
                    drawCircle(tint,2.5f*u,point(6f,18.5f),style=Stroke(1.8f*u))
                    drawCircle(tint,2.5f*u,point(18f,18.5f),style=Stroke(1.8f*u))
                    lines(12f,8f,12f,12f); lines(6f,16f,6f,12f,18f,12f,18f,16f)
                }
                "moves" -> {
                    lines(4f,9f,20f,9f); lines(16f,5f,20f,9f,16f,13f)
                    lines(20f,16f,4f,16f); lines(8f,12f,4f,16f,8f,20f)
                }
                "list" -> {
                    lines(8f,6f,20f,6f); lines(8f,12f,20f,12f); lines(8f,18f,20f,18f)
                    drawCircle(tint,1.1f*u,point(4.5f,6f))
                    drawCircle(tint,1.1f*u,point(4.5f,12f))
                    drawCircle(tint,1.1f*u,point(4.5f,18f))
                }
                "briefcase" -> {
                    lines(3f,8f,21f,8f,21f,20f,3f,20f,3f,8f)
                    lines(9f,8f,9f,5f,15f,5f,15f,8f)
                    lines(3f,13f,21f,13f)
                }
                "grid" -> {
                    lines(4f,4f,10f,4f,10f,10f,4f,10f,4f,4f)
                    lines(14f,4f,20f,4f,20f,10f,14f,10f,14f,4f)
                    lines(4f,14f,10f,14f,10f,20f,4f,20f,4f,14f)
                    lines(14f,14f,20f,14f,20f,20f,14f,20f,14f,14f)
                }
                "user" -> {
                    drawCircle(tint,9f*u,point(12f,12f),style=Stroke(1.8f*u))
                    drawCircle(tint,3f*u,point(12f,9.5f),style=Stroke(1.8f*u))
                    lines(7.5f,18f,9.5f,15.5f,14.5f,15.5f,16.5f,18f)
                }
                "contact" -> {
                    lines(5f,3f,19f,3f,19f,21f,5f,21f,5f,3f)
                    drawCircle(tint,2.5f*u,point(12f,9.5f),style=Stroke(1.8f*u))
                    lines(8.5f,17f,10f,14.5f,14f,14.5f,15.5f,17f)
                }
                "chart" -> { lines(4f,20f,20f,20f); lines(7f,20f,7f,13f); lines(12f,20f,12f,7f); lines(17f,20f,17f,10f) }
                "palmtree" -> {
                    lines(12f,21f,12f,10f)
                    lines(12f,10f,6f,8f,4f,11f)
                    lines(12f,10f,18f,8f,20f,11f)
                    lines(12f,10f,8f,5f); lines(12f,10f,16f,5f)
                }
                "thermometer" -> {
                    lines(10f,5f,10f,14f); lines(14f,5f,14f,14f)
                    drawCircle(tint,3.2f*u,point(12f,17f),style=Stroke(1.8f*u))
                    lines(12f,10f,12f,16f)
                }
                "mic" -> {
                    lines(9f,5f,15f,5f,15f,12f,9f,12f,9f,5f)
                    drawArc(tint, 0f, 180f, false, topLeft = point(6f, 8f), size = Size(12f*u, 9f*u), style = Stroke(1.8f*u, cap = StrokeCap.Round))
                    lines(12f,17f,12f,21f); lines(9f,21f,15f,21f)
                }
                "clock" -> { drawCircle(tint,9f*u,point(12f,12f),style=Stroke(1.8f*u)); lines(12f,6f,12f,12f,16f,14f) }
                "payroll", "wallet" -> {
                    // Clean Lucide wallet glyph matching Prototype v13 bottom tab & payroll card
                    lines(4f,7f,19f,7f,20f,8f,20f,18f,19f,19f,4f,19f,3f,18f,3f,6f,4f,5f,17f,5f)
                    lines(15f,12f,20f,12f,20f,15f,15f,15f,15f,12f)
                }
                "more" -> listOf(5f,12f,19f).forEach { drawCircle(tint,1.5f*u,point(it,12f)) }
                "eye","eye-off" -> { lines(2f,12f,7f,7f,12f,5f,17f,7f,22f,12f,17f,17f,12f,19f,7f,17f,2f,12f); drawCircle(tint,3f*u,point(12f,12f),style=Stroke(1.8f*u)); if(name=="eye-off") lines(3f,3f,21f,21f) }
                "office" -> {
                    lines(4f,3f,20f,3f,20f,21f,4f,21f,4f,3f)
                    lines(10f,21f,10f,14f,14f,14f,14f,21f)
                    lines(7f,7f,9f,7f); lines(15f,7f,17f,7f); lines(7f,11f,9f,11f); lines(15f,11f,17f,11f)
                }
                "empty" -> { lines(3f,7f,21f,7f,21f,20f,3f,20f,3f,7f); lines(6f,4f,18f,4f) }
                "mail" -> {
                    lines(3f,6f,21f,6f,21f,18f,3f,18f,3f,6f)
                    lines(3f,7f,12f,13f,21f,7f)
                }
                "lock" -> { lines(5f,11f,19f,11f,19f,21f,5f,21f,5f,11f); lines(8f,11f,8f,7f,10f,4f,14f,4f,16f,7f,16f,11f) }
                "alert" -> { drawCircle(tint,9f*u,point(12f,12f),style=Stroke(1.8f*u)); lines(12f,6f,12f,13f); drawCircle(tint,1f*u,point(12f,17f)) }
                else -> { drawCircle(tint,9f*u,point(12f,12f),style=Stroke(1.8f*u)); lines(12f,6f,12f,13f); drawCircle(tint,1f*u,point(12f,17f)) }
            }
        }
    }
}

@Composable
fun FiveHrIconButton(glyph: String, description: String, onClick: () -> Unit) =
    FiveHrIconButton(glyph, description, onClick, enabled = true)

@Composable
fun FiveHrIconButton(glyph: String, description: String, onClick: () -> Unit,
    enabled: Boolean, modifier: Modifier = Modifier) {
    IconButton(onClick, enabled = enabled,
        modifier = modifier.size(48.dp).semantics { contentDescription = description }) {
        Box(Modifier.size(24.dp), contentAlignment=Alignment.Center) {
            FiveGlyph(glyph,Modifier.size(24.dp),tint=if(enabled) FiveHrTheme.colors.ink else FiveHrTheme.colors.disabledText)
        }
    }
}

@Composable
fun FiveHrTopBarAction(label: String, onClick: () -> Unit, enabled: Boolean = true) {
    TextButton(onClick = onClick, enabled = enabled,
        modifier = Modifier.widthIn(max = 144.dp).heightIn(min = 48.dp),
        shape = FiveHrTheme.shapes.control,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)) {
        Text(label, style = FiveHrTheme.textStyles.smallBold,
            color = if(enabled) FiveHrTheme.colors.brand else FiveHrTheme.colors.disabledText)
    }
}

@Composable
fun FiveHrDinaPortrait(onClick: () -> Unit) {
    IconButton(onClick, modifier = Modifier.size(48.dp)) {
        FiveHrDinaMark(size = 34.dp, description = "Dina")
    }
}

/** Decorative Dina star mark in a row that already owns its single click action. */
@Composable
fun FiveHrDinaRowPortrait() {
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        FiveHrDinaMark(size = 34.dp)
    }
}

@Composable
fun FiveHrTopBar(title: String, onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}) {
    Column(Modifier.fillMaxWidth().background(FiveHrTheme.colors.surface)) {
        Row(Modifier.fillMaxWidth().heightIn(min=FiveHrSpacing.TopBarHeight).padding(horizontal=8.dp),
            verticalAlignment=Alignment.CenterVertically) {
            if(onBack!=null) FiveHrIconButton("back", fiveHrStringResource(R.string.people_back),onBack)
            Text(title,Modifier.weight(1f).padding(start=8.dp),style=FiveHrTheme.textStyles.itemTitle,
                maxLines=2, overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            actions()
        }
        HorizontalDivider(color=FiveHrTheme.colors.line)
    }
}

/** [shortLabel] is what the bottom bar draws: a destination name that fits a fifth of a narrow
 *  phone without ellipsising at the first larger system text size. */
data class NavDestination(val id: String, val label: String, val glyph: String,
    val shortLabel: String = label)

@Composable
fun FiveHrBottomBar(destinations: List<NavDestination>, selected: String, onSelect: (String)->Unit) {
    Column(Modifier.background(FiveHrTheme.colors.surface)) {
        HorizontalDivider(color=FiveHrTheme.colors.line)
        Row(Modifier.fillMaxWidth().navigationBarsPadding().heightIn(min=FiveHrSpacing.BottomNavHeight)) {
            // At most five share the bar; each takes an equal share and its label
            // ellipsises instead of running into the next one on a narrow phone.
            destinations.take(5).forEach { item ->
                NavigationBarItem(selected=item.id==selected,onClick={onSelect(item.id)},
                    modifier=Modifier.weight(1f),
                    icon={FiveGlyph(item.glyph,Modifier.size(24.dp),if(item.id==selected) FiveHrTheme.colors.brand else FiveHrTheme.colors.textQuiet)},
                    label={Text(item.shortLabel,style=FiveHrTheme.textStyles.smallBold,maxLines=1,
                        overflow=TextOverflow.Ellipsis,textAlign=TextAlign.Center,
                        modifier=Modifier.fillMaxWidth())},
                    colors=NavigationBarItemDefaults.colors(indicatorColor=FiveHrTheme.colors.brandTint,
                        selectedTextColor=FiveHrTheme.colors.brand,unselectedTextColor=FiveHrTheme.colors.textQuiet))
            }
        }
    }
}

@Composable
fun FiveHrToastHost(state: SnackbarHostState) {
    SnackbarHost(state) { data ->
        FiveCard(Modifier.padding(horizontal=16.dp,vertical=8.dp)) {
            Text(data.visuals.message,style=FiveHrTheme.textStyles.smallBold)
        }
    }
}

@Composable
fun FiveHrScreenScaffold(topBar: @Composable ()->Unit, bottomBar: @Composable ()->Unit,
    toastHostState: SnackbarHostState, content: @Composable (PaddingValues)->Unit) {
    val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    Scaffold(topBar={Box(Modifier.fillMaxWidth().background(FiveHrTheme.colors.surface).statusBarsPadding()){topBar()}},
        bottomBar={if (!keyboardVisible) bottomBar()},
        snackbarHost={FiveHrToastHost(toastHostState)},containerColor=FiveHrTheme.colors.page,
        contentWindowInsets=WindowInsets.safeDrawing) { padding ->
        Box(Modifier.fillMaxSize().consumeWindowInsets(padding)) { content(padding) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FiveHrBottomSheet(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    canDismiss: () -> Boolean = { true },
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val dismissGuard = rememberUpdatedState(canDismiss)
    ModalBottomSheet(onDismissRequest=onDismiss,
        sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true,
            confirmValueChange = { value -> value != SheetValue.Hidden || dismissGuard.value() }),
        containerColor=FiveHrTheme.colors.surface,
        shape=FiveHrTheme.shapes.bottomSheet,scrimColor=FiveHrTheme.colors.scrimOverlay) {
        FiveHrModalContent {
            Column(modifier.fillMaxWidth().imePadding().padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement=Arrangement.spacedBy(12.dp)) {
                Text(title,style=FiveHrTheme.textStyles.sectionTitle)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    content()
                }
                if (footer != null) {
                    footer()
                }
            }
        }
    }
}
