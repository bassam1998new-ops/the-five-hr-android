package space.thefive.hr.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.provider.Settings
import android.view.Window
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

/**
 * Spacing & measured layout constants from DESIGN.md & `app/styles/design-system-v2.css`.
 *
 * Canonical V2 spacing ladder: 4 · 8 · 12 · 16 · 20 · 24 · 32 dp.
 * Android adaptation: interactive touch target floor is raised from 44px (web `--ds-touch`) to
 * 48.dp to satisfy Android Material / Accessibility guidelines without changing visual density.
 */
object FiveHrSpacing {
    // ---- Canonical V2 Spacing Scale (--ds-space-*) ----
    val Space1: Dp = 4.dp    // --ds-space-1, --sp-xs
    val Space2: Dp = 8.dp    // --ds-space-2, --sp-sm
    val Space3: Dp = 12.dp   // --ds-space-3, --sp-md
    val Space4: Dp = 16.dp   // --ds-space-4, --sp-lg
    val Space5: Dp = 20.dp   // --ds-space-5
    val Space6: Dp = 24.dp   // --ds-space-6, --sp-xl
    val Space8: Dp = 32.dp   // --ds-space-8, --sp-section
    val PageLegacy: Dp = 40.dp // --sp-page (app/globals.css)

    // ---- Measured Layout & Component Geometry (DESIGN.md) ----
    val CardPadding: Dp = 20.dp
    val CardGapPhone: Dp = 16.dp
    val CardGapTablet: Dp = 24.dp
    val PageEdgePhone: Dp = 16.dp
    val PageEdgeTablet: Dp = 32.dp
    val SectionGap: Dp = 32.dp
    val TitleToText: Dp = 12.dp
    val TextToButton: Dp = 16.dp

    // ---- Rows & Grouped Lists ----
    val RowMinHeight: Dp = 56.dp           // 56–60dp rows
    val RowPaddingHorizontal: Dp = 16.dp
    val RowPaddingVertical: Dp = 8.dp
    val IconToText: Dp = 12.dp
    val GroupPadding: Dp = 12.dp

    // ---- Controls & Touch Targets ----
    /** Android touch-target floor (adapted from web 44px `--ds-touch`). */
    val MinTouchTarget: Dp = 48.dp
    val ButtonHeightPhone: Dp = 52.dp      // Primary / largest action on phone
    val ButtonHeightForm: Dp = 48.dp       // Form actions (44px web -> 48dp Android target)
    val ButtonHeightDenseVisual: Dp = 36.dp // Visual height in dense rows; pad touch area to 48dp
    val ButtonPaddingHorizontal: Dp = 20.dp
    val IconToLabel: Dp = 8.dp
    val ButtonGapStacked: Dp = 10.dp
    val ButtonGapInline: Dp = 8.dp
    val FieldHeight: Dp = 48.dp            // DESIGN.md: 48 high, one column

    // ---- Icons & Solid Colour Tiles ----
    val IconInline: Dp = 16.dp
    val IconRow: Dp = 20.dp
    val IconTab: Dp = 24.dp
    val IconTileSize: Dp = 30.dp           // 30dp solid tile, 8dp corners, white glyph

    // ---- Settings V85 Switch (52 x 32, knob 24, travel 20) ----
    val SwitchWidth: Dp = 52.dp
    val SwitchHeight: Dp = 32.dp
    val SwitchKnobSize: Dp = 24.dp
    val SwitchTrackPadding: Dp = 4.dp

    // ---- Dina Portrait Sizes (DESIGN.md) ----
    val DinaMenu: Dp = 30.dp
    val DinaChat: Dp = 32.dp
    val DinaHero: Dp = 64.dp
    val DinaWelcome: Dp = 84.dp

    // ---- Android Shell Chrome ----
    val TopBarHeight: Dp = 64.dp           // Adapts web 60–68px top bar (excluding status bar inset)
    val BottomNavHeight: Dp = 64.dp        // Adapts web 58px mobile bar (excluding nav bar inset)
    val SheetGripWidth: Dp = 38.dp
    val SheetGripHeight: Dp = 4.dp
}

/**
 * Four Depth Levels from DESIGN.md & `app/styles/design-system-v2.css`.
 *
 * Shadows always use soft #0F1733 (`FiveHrPalette.Ink`) at low alpha, never grey or coloured;
 * no inner shadows or glows. Hairline border (`1.dp`, `#E4E8F2`) pairs with Level 1 cards.
 */
object FiveHrElevation {
    /** Level 0 — Flat (rows inside a grouped list). */
    val Flat: Dp = 0.dp
    /** Level 1 — Card (`0 2 6` at 5% #0F1733 + 1dp `#E4E8F2` hairline). */
    val Card: Dp = 2.dp
    /** Level 2 — Lifted (`0 8 24` at 10% #0F1733 — active/lifted cards, toasts). */
    val Lifted: Dp = 8.dp
    /** Level 3 — Floating (`0 20 50` at 20% #0F1733 — alerts, menus, modal sheets). */
    val Floating: Dp = 20.dp

    const val CardShadowAlpha: Float = 0.05f
    const val LiftedShadowAlpha: Float = 0.10f
    const val FloatingShadowAlpha: Float = 0.20f

    val Hairline: Dp = 1.dp
    val SegmentedBorderWidth: Dp = 1.5.dp
    val FieldFocusBorderWidth: Dp = 2.dp
    val FocusRingWidth: Dp = 3.dp
    val FocusRingGap: Dp = 3.dp
}

/**
 * Motion tokens from DESIGN.md, `app/styles/design-system-v2.css`, and `app/styles/feedback-system.css`.
 *
 * When Android's system animator scale is 0 (`Settings.Global.ANIMATOR_DURATION_SCALE == 0f`),
 * [FiveHrReducedMotion] collapses durations to 1ms and disables stagger/pulse/overshoot while
 * preserving state and colour transitions.
 */
@Immutable
data class FiveHrMotion(
    val quickMs: Int,
    val flowMs: Int,
    val panelMs: Int,
    val stepStaggerMs: Int,
    val switchToggleMs: Int,
    val segmentedGlideMs: Int,
    val buttonShakeMs: Int,
    val skeletonPulseMs: Int,
    val toastDurationMs: Long,
    val riseOffsetDp: Dp,
    val pressScale: Float,
    val buttonPressScale: Float,
    val easeStandard: Easing,
    val easeSpring: Easing,
    val easePulse: Easing,
    val easeSwitch: Easing,
    val easeShake: Easing,
    val isReducedMotion: Boolean,
)

val FiveHrDefaultMotion = FiveHrMotion(
    quickMs = 180,                                           // --ds-quick
    flowMs = 510,                                            // --ds-flow
    panelMs = 600,                                           // --ds-panel
    stepStaggerMs = 85,                                      // --ds-step
    switchToggleMs = 200,                                    // .v-switch
    segmentedGlideMs = 460,                                  // .v-seg-thumb
    buttonShakeMs = 360,                                     // .v-btn[data-status="failed"]
    skeletonPulseMs = 2000,                                  // .v-skeleton 2s pulse
    toastDurationMs = 4000L,                                 // DESIGN.md: 4s toast
    riseOffsetDp = 8.dp,                                     // DESIGN.md: rises 8px and fades
    pressScale = 0.97f,                                      // --ds-press-scale
    buttonPressScale = 0.95f,                                // .v-btn:active
    easeStandard = CubicBezierEasing(0.22f, 1f, 0.36f, 1f),  // --ds-ease, --fb-ease
    easeSpring = CubicBezierEasing(0.3f, 1.25f, 0.5f, 1f),   // --fb-spring (slight overshoot)
    easePulse = CubicBezierEasing(0.4f, 0f, 0.6f, 1f),       // .v-skeleton
    easeSwitch = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f),    // .v-switch-knob
    easeShake = CubicBezierEasing(0.36f, 0.07f, 0.19f, 0.97f), // fb-shake
    isReducedMotion = false,
)

val FiveHrReducedMotion = FiveHrDefaultMotion.copy(
    quickMs = 1,
    flowMs = 1,
    panelMs = 1,
    stepStaggerMs = 0,
    switchToggleMs = 1,
    segmentedGlideMs = 1,
    buttonShakeMs = 1,
    skeletonPulseMs = 0,
    riseOffsetDp = 0.dp,
    pressScale = 1f,
    buttonPressScale = 1f,
    isReducedMotion = true,
)

val LocalFiveHrMotion = staticCompositionLocalOf { FiveHrDefaultMotion }

/**
 * Checks whether Android system animations are disabled (Remove animations / animator scale = 0).
 */
fun isSystemReducedMotion(context: Context): Boolean {
    return try {
        val scale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        )
        scale == 0f
    } catch (_: Throwable) {
        false
    }
}

/**
 * Convenience accessor for The Five HR extended design tokens.
 */
object FiveHrTheme {
    val colors: FiveHrColors
        @Composable
        @ReadOnlyComposable
        get() = LocalFiveHrColors.current

    val textStyles: FiveHrTextStyles
        @Composable
        @ReadOnlyComposable
        get() = LocalFiveHrTextStyles.current

    val shapes: FiveHrExtendedShapes
        @Composable
        @ReadOnlyComposable
        get() = LocalFiveHrShapes.current

    val motion: FiveHrMotion
        @Composable
        @ReadOnlyComposable
        get() = LocalFiveHrMotion.current

    val spacing: FiveHrSpacing = FiveHrSpacing
    val elevation: FiveHrElevation = FiveHrElevation
}

/**
 * Root Compose theme for The Five HR Android app.
 *
 * - Strictly **light-only** (`FiveHrLightColorScheme`, no Material You dynamic colour override),
 *   matching `DESIGN.md` and `architecture/UI_CONSTITUTION.json`.
 * - Automatically adapts typography for English LTR (Poppins + Mulish) vs Arabic RTL (Cairo)
 *   using [LocalLayoutDirection], while keeping tabular Latin digits (0–9) and Spline Sans Mono.
 * - Automatically respects Android reduced motion (`ANIMATOR_DURATION_SCALE == 0f`).
 * - System bars: configure edge-to-edge in `MainActivity` with light status & navigation bars
 *   (`SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)` so icons stay dark on `#F3F6FC`
 *   and `#FFFFFF`).
 */
@Composable
fun TheFiveHrTheme(
    fonts: FiveHrFontFamilies = FiveHrFontFamilies.Default,
    isRtlOverride: Boolean? = null,
    reduceMotionOverride: Boolean? = null,
    content: @Composable () -> Unit,
) {
    val layoutDirection = LocalLayoutDirection.current
    val isRtl = isRtlOverride ?: (layoutDirection == LayoutDirection.Rtl)
    val context = LocalContext.current
    val reduceMotion = reduceMotionOverride ?: remember(context) { isSystemReducedMotion(context) }

    val textStyles = remember(isRtl, fonts) {
        fiveHrTextStyles(isRtl = isRtl, fonts = fonts)
    }
    val typography = remember(isRtl, fonts) {
        fiveHrTypography(isRtl = isRtl, fonts = fonts)
    }
    val motion = if (reduceMotion) FiveHrReducedMotion else FiveHrDefaultMotion
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivityWindow()
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = true
                    isAppearanceLightNavigationBars = true
                }
            }
        }
    }

    CompositionLocalProvider(
        LocalFiveHrColors provides FiveHrLightExtendedColors,
        LocalFiveHrTextStyles provides textStyles,
        LocalFiveHrShapes provides FiveHrDefaultExtendedShapes,
        LocalFiveHrMotion provides motion,
    ) {
        MaterialTheme(
            colorScheme = FiveHrLightColorScheme,
            typography = typography,
            shapes = FiveHrShapes,
            content = content,
        )
    }
}

private tailrec fun Context.findActivityWindow(): Window? = when (this) {
    is Activity -> window
    is ContextWrapper -> baseContext.findActivityWindow()
    else -> null
}
