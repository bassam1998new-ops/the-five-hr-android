package space.thefive.hr.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

/**
 * Corner radius tokens mapped from `app/styles/design-system-v2.css` and `app/globals.css`.
 *
 * Canonical V2 ladder (`--ds-radius-*`):
 * - Tile = 8dp (30dp solid icon tiles inside grouped rows & messages)
 * - Control = 12dp (buttons, text fields, grouped-row inner containers)
 * - Card = 20dp (cards, messages, toasts, grouped-list outer containers)
 * - Alert = 28dp (Apple-style confirmation alerts, modal bottom sheets)
 * - Round = CircleShape (avatars, icon circles, ticks, switches, segmented pills, chips)
 */
object FiveHrRadius {
    // ---- Canonical radii (matched to Prototype v13 app.css) ----
    val Tile = 8.dp        // icon tiles
    val Control = 16.dp    // controls, fields (.bx = 18px)
    val Card = 26.dp       // cards (.c = 26px)
    val Alert = 30.dp      // modal sheets & alerts (.sheet = 34px)

    // ---- Legacy / Extended ladder ----
    val Xs = 5.dp
    val Sm = 7.dp
    val Base = 12.dp
    val Lg = 20.dp
    val Panel = 26.dp
}

/**
 * Extended shape tokens for components that need asymmetric or semantic shapes.
 * RoundedCornerShape uses logical `topStart`/`topEnd`/`bottomStart`/`bottomEnd`, so all asymmetric
 * shapes (such as chat bubbles) mirror automatically in Arabic RTL.
 */
@Immutable
data class FiveHrExtendedShapes(
    val tile: CornerBasedShape = RoundedCornerShape(FiveHrRadius.Tile),
    val control: CornerBasedShape = RoundedCornerShape(FiveHrRadius.Control),
    val card: CornerBasedShape = RoundedCornerShape(FiveHrRadius.Card),
    val alert: CornerBasedShape = RoundedCornerShape(FiveHrRadius.Alert),
    val bottomSheet: CornerBasedShape = RoundedCornerShape(
        topStart = FiveHrRadius.Alert,
        topEnd = FiveHrRadius.Alert,
        bottomStart = 0.dp,
        bottomEnd = 0.dp,
    ),
    val bottomSheetLegacy: CornerBasedShape = RoundedCornerShape(
        topStart = FiveHrRadius.Panel,
        topEnd = FiveHrRadius.Panel,
        bottomStart = 0.dp,
        bottomEnd = 0.dp,
    ),
    val pill: CornerBasedShape = CircleShape,
    val circle: CornerBasedShape = CircleShape,
    /** User message bubble in Dina chat: 14dp on three corners, 4dp on bottom-end (mirrors in RTL). */
    val chatUserBubble: CornerBasedShape = RoundedCornerShape(
        topStart = 14.dp,
        topEnd = 14.dp,
        bottomEnd = 4.dp,
        bottomStart = 14.dp,
    ),
    /** Assistant card bubble when framed: 14dp on three corners, 4dp on bottom-start (mirrors in RTL). */
    val chatAssistantBubble: CornerBasedShape = RoundedCornerShape(
        topStart = 14.dp,
        topEnd = 14.dp,
        bottomEnd = 14.dp,
        bottomStart = 4.dp,
    ),
)

val FiveHrDefaultExtendedShapes = FiveHrExtendedShapes()

/**
 * Material 3 [Shapes] mapped from Design System V2 radii.
 */
val FiveHrShapes = Shapes(
    extraSmall = RoundedCornerShape(FiveHrRadius.Tile),    // 8dp  — icon tiles, menus
    small = RoundedCornerShape(FiveHrRadius.Control),      // 12dp — buttons, fields
    medium = RoundedCornerShape(FiveHrRadius.Lg),          // 16dp — compact cards / panels
    large = RoundedCornerShape(FiveHrRadius.Card),         // 20dp — V2 cards, messages, toasts
    extraLarge = RoundedCornerShape(FiveHrRadius.Alert),   // 28dp — alerts, modal sheets
)

val LocalFiveHrShapes = staticCompositionLocalOf { FiveHrDefaultExtendedShapes }
