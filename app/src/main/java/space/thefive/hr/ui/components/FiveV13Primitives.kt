package space.thefive.hr.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * Attendance ring state for prototype v13 status-ring avatars (`TEXTS.md` rule 4).
 *
 * - [In]: solid brand blue ring
 * - [Late]: solid orange ring
 * - [NotIn]: dashed muted ring (no "Not in" label underneath)
 * - [OnLeave] / [Sick] / [Reminded]: subtle ring + corner icon badge
 */
enum class AvatarPresenceStatus {
    Neutral,
    In,
    Late,
    NotIn,
    OnLeave,
    Sick,
    Reminded,
}

/**
 * Prototype v13 Dina four-point blue star mark (`parts.js` `dn()`).
 * Replaces all woman-portrait (`dina_guide`) images per owner decision (27 Dec 2026).
 */
@Composable
fun FiveHrDinaMark(
    size: Dp = 40.dp,
    modifier: Modifier = Modifier,
    containerColor: Color = FiveHrPalette.ProtoBrandTint,
    starColor: Color = FiveHrPalette.Brand,
    description: String? = null,
) {
    val semanticsModifier = if (description != null) {
        modifier.semantics { contentDescription = description }
    } else {
        modifier
    }
    Box(
        modifier = semanticsModifier
            .size(size)
            .clip(CircleShape)
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size * 0.56f)) {
            val w = this.size.width
            val h = this.size.height
            fun px(v: Float) = v / 24f * w
            fun py(v: Float) = v / 24f * h
            val path = Path().apply {
                moveTo(px(12f), py(2.5f))
                lineTo(px(14.5f), py(9.5f))
                lineTo(px(21.5f), py(12f))
                lineTo(px(14.5f), py(14.5f))
                lineTo(px(12f), py(21.5f))
                lineTo(px(9.5f), py(14.5f))
                lineTo(px(2.5f), py(12f))
                lineTo(px(9.5f), py(9.5f))
                close()
            }
            drawPath(path = path, color = starColor)
        }
    }
}

/**
 * Standardized 48dp RTL-aware icon back button used across all sub-screens.
 */
@Composable
fun FiveHrIconBackButton(
    onClick: () -> Unit,
    description: String,
    modifier: Modifier = Modifier,
) {
    FiveHrIconButton(
        glyph = "back",
        description = description,
        onClick = onClick,
        enabled = true,
        modifier = modifier,
    )
}

/**
 * Prototype v13 avatar with semantic status ring and optional corner icon sign (`TEXTS.md` rule 4).
 */
@Composable
fun FiveHrStatusRingAvatar(
    name: String,
    status: AvatarPresenceStatus = AvatarPresenceStatus.Neutral,
    size: Dp = 44.dp,
    statusDescription: String? = null,
    modifier: Modifier = Modifier,
) {
    val ringColor = when (status) {
        AvatarPresenceStatus.In -> FiveHrPalette.Brand
        AvatarPresenceStatus.Late -> FiveHrPalette.ProtoOrange
        AvatarPresenceStatus.NotIn -> FiveHrPalette.TextQuiet.copy(alpha = 0.55f)
        AvatarPresenceStatus.OnLeave,
        AvatarPresenceStatus.Sick,
        AvatarPresenceStatus.Reminded,
        AvatarPresenceStatus.Neutral,
        -> Color.Transparent
    }
    val cornerGlyph = when (status) {
        AvatarPresenceStatus.OnLeave -> "palmtree"
        AvatarPresenceStatus.Sick -> "thermometer"
        AvatarPresenceStatus.Reminded -> "bell_ring"
        else -> null
    }
    val cornerTint = when (status) {
        AvatarPresenceStatus.Reminded -> FiveHrPalette.Brand
        else -> FiveHrPalette.ProtoBlack
    }

    Box(
        modifier = modifier
            .size(size + 6.dp)
            .semantics {
                if (!statusDescription.isNullOrBlank()) {
                    contentDescription = "$name, $statusDescription"
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (ringColor != Color.Transparent) {
            Canvas(modifier = Modifier.size(size + 6.dp)) {
                val strokePx = 2.4.dp.toPx()
                val effect = if (status == AvatarPresenceStatus.NotIn) {
                    PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()), 0f)
                } else {
                    null
                }
                drawCircle(
                    color = ringColor,
                    radius = (this.size.minDimension - strokePx) / 2f,
                    style = Stroke(width = strokePx, pathEffect = effect),
                )
            }
        }
        FiveHrAvatar(name = name, size = size)
        if (cornerGlyph != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(FiveHrPalette.Surface)
                    .border(1.dp, FiveHrPalette.ProtoBorder, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                FiveGlyph(
                    name = cornerGlyph,
                    modifier = Modifier.size(11.dp),
                    tint = cornerTint,
                )
            }
        }
    }
}

/**
 * Prototype v13 concentric blue-ring medallion for Empty, Offline, Failed, and No-Access panels
 * (`START-HERE.md` v6: "Empty, did-not-load and no-access pages all use the big blue icon with rings").
 */
@Composable
fun FiveHrBlueRingMedallion(
    glyph: String,
    isError: Boolean = false,
    size: Dp = 88.dp,
    modifier: Modifier = Modifier,
) {
    val outerColor = if (isError) FiveHrPalette.FailedTint else FiveHrPalette.ProtoBrandTint
    val innerColor = if (isError) FiveHrPalette.ProtoRed else FiveHrPalette.Brand
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(outerColor.copy(alpha = 0.55f)),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(size * 0.76f)
                .clip(CircleShape)
                .background(outerColor),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(size * 0.54f)
                    .clip(CircleShape)
                    .background(innerColor),
                contentAlignment = Alignment.Center,
            ) {
                FiveGlyph(
                    name = glyph,
                    modifier = Modifier.size(size * 0.27f),
                    tint = FiveHrPalette.Surface,
                )
            }
        }
    }
}

/**
 * Centered prototype v13 empty / error / denied state panel with concentric blue-ring medallion.
 */
@Composable
fun FiveHrBlueRingEmptyState(
    glyph: String,
    title: String,
    subtitle: String? = null,
    isError: Boolean = false,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FiveHrBlueRingMedallion(glyph = glyph, isError = isError)
        Text(
            text = title,
            style = FiveHrTheme.textStyles.sectionTitle,
            color = FiveHrPalette.Ink,
            textAlign = TextAlign.Center,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
                textAlign = TextAlign.Center,
            )
        }
        if (action != null) {
            action()
        }
    }
}

/**
 * Tactile prototype press-scale modifier (`--ds-press-scale`), automatically disabled when
 * Android reduced motion is active (`FiveHrTheme.motion.isReducedMotion`).
 */
fun Modifier.fivePressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float? = null,
): Modifier = composed {
    val motion = FiveHrTheme.motion
    val isPressed by interactionSource.collectIsPressedAsState()
    val targetScale = if (isPressed && !motion.isReducedMotion) {
        pressedScale ?: motion.pressScale
    } else {
        1f
    }
    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = tween(durationMillis = motion.quickMs, easing = motion.easeStandard),
        label = "five_press_scale",
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Prototype v13 circular progress ring (`ringn` / Leave balance / Attendance 3 rings).
 */
@Composable
fun FiveHrProgressRing(
    progress: Float,
    centerText: String,
    size: Dp = 72.dp,
    activeColor: Color = FiveHrPalette.Brand,
    trackColor: Color = FiveHrPalette.Line,
    modifier: Modifier = Modifier,
) {
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val strokePx = 6.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = androidx.compose.ui.geometry.Size(
                this.size.width - strokePx,
                this.size.height - strokePx,
            )
            val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
            if (clamped > 0f) {
                drawArc(
                    color = activeColor,
                    startAngle = -90f,
                    sweepAngle = 360f * clamped,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }
        Text(
            text = centerText,
            style = FiveHrTheme.textStyles.itemTitle,
            color = FiveHrPalette.Ink,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

/**
 * Prototype v13 segmented completeness / attendance dial ring (`dial` / `sgr`).
 */
@Composable
fun FiveHrSegmentedRing(
    segments: List<Boolean>,
    size: Dp = 72.dp,
    centerText: String = "",
    activeColor: Color = FiveHrPalette.Brand,
    inactiveColor: Color = FiveHrPalette.Line,
    modifier: Modifier = Modifier,
) {
    val count = segments.size.coerceAtLeast(1)
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val strokePx = 6.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = androidx.compose.ui.geometry.Size(
                this.size.width - strokePx,
                this.size.height - strokePx,
            )
            val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
            val gapDeg = if (count == 1) 0f else 8f
            val sweep = ((360f - gapDeg * count) / count).coerceAtLeast(4f)
            segments.forEachIndexed { idx, ok ->
                val startAngle = -90f + idx * (sweep + gapDeg)
                drawArc(
                    color = if (ok) activeColor else inactiveColor,
                    startAngle = startAngle,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }
        if (centerText.isNotBlank()) {
            Text(
                text = centerText,
                style = FiveHrTheme.textStyles.smallBold,
                color = FiveHrPalette.Ink,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}
