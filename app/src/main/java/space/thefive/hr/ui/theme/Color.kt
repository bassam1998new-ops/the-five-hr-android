package space.thefive.hr.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * The Five HR — Design System V2 Colour Tokens.
 *
 * Source of truth:
 * - DESIGN.md (Settings V85 visual authority, light-only product palette)
 * - app/styles/design-system-v2.css (--ds-* canonical tokens)
 * - app/styles/feedback-system.css (--fb-* interaction tokens)
 * - app/globals.css (--g-*, --n-*, and extended semantic tokens)
 *
 * Policy: The Five HR is strictly LIGHT-ONLY ("No black or navy screens; camera steps stay white."
 * — DESIGN.md & architecture/UI_CONSTITUTION.json). Do NOT invent a dark theme or enable
 * Material You dynamicColor without explicit owner approval.
 */
object FiveHrPalette {
    // ---- Canonical V2 Brand (--ds-brand*) ----
    val Brand = Color(0xFF0011A8)          // --ds-brand, --brand
    val BrandPress = Color(0xFF000D80)     // --ds-brand-press, --ds-brand-hover, --brand-press
    val BrandInk = Color(0xFF0B1566)       // --brand-ink
    val BrandTint = Color(0xFFEEF0FC)      // --ds-brand-tint, --g-50

    // ---- Brand Blue Ramp (--g-50 .. --g-900) ----
    val Blue50 = Color(0xFFEEF0FC)         // --g-50
    val Blue100 = Color(0xFFDDE1F9)        // --g-100
    val Blue200 = Color(0xFFBDC6F3)        // --g-200
    val Blue300 = Color(0xFF8F9DEB)        // --g-300
    val Blue400 = Color(0xFF5A6EE2)        // --g-400
    val Blue500 = Color(0xFF3147D6)        // --g-500
    val Blue600 = Color(0xFF2334BF)        // --g-600
    val Blue700 = Color(0xFF16259C)        // --g-700
    val Blue800 = Color(0xFF111D7E)        // --g-800
    val Blue900 = Color(0xFF0D1660)        // --g-900

    // ---- Canonical V2 Text & Surfaces (--ds-*) ----
    val Ink = Color(0xFF0F1733)            // --ds-ink (titles, strong ink, shadow base)
    val Text = Color(0xFF2B3350)           // --ds-text (body copy)
    val TextQuiet = Color(0xFF5B6480)      // --ds-text-quiet (subtitles, metadata)
    val Page = Color(0xFFF3F6FC)           // --ds-page (screen canvas)
    val CanvasLegacy = Color(0xFFF2F4FB)   // --canvas (app/globals.css)
    val Surface = Color(0xFFFFFFFF)        // --ds-surface, --surface (cards, rows, sheets)
    val Group = Color(0xFFF2F2F7)          // --ds-group (grouped-list container background)
    val Line = Color(0xFFE4E8F2)           // --ds-line (card hairline, dividers)
    val LineRow = Color(0xFFEEF0F4)        // --ds-line-row (in-group row dividers)
    val LineStrong = Color(0xFFD7DEF0)     // --line-2 (control/input borders)
    val FeedbackLine = Color(0xFFE3E8F5)   // --fb-line (segmented pill inset border)

    // ---- Canonical V2 Status (--ds-done / --ds-attention / --ds-failed) ----
    val Done = Color(0xFF1F9D55)           // --ds-done
    val DoneTint = Color(0xFFE7F6EE)       // --ds-done-tint
    val Attention = Color(0xFFFF9F0A)      // --ds-attention
    val AttentionInk = Color(0xFF8A5A00)   // --ds-attention-ink
    val AttentionTint = Color(0xFFFFF4E0)  // --ds-attention-tint
    val Failed = Color(0xFFD93A3A)         // --ds-failed, --fb-failed
    val FailedTint = Color(0xFFFDECEC)     // --ds-failed-tint

    // ---- Extended Semantic Status (app/globals.css) ----
    val OkLegacy = Color(0xFF3F8C4D)       // --ok
    val OkBgLegacy = Color(0xFFE9F4EA)     // --ok-bg
    val OkInk = Color(0xFF205A2B)          // --ok-ink
    val WarnLegacy = Color(0xFFB9821A)     // --warn
    val WarnBgLegacy = Color(0xFFFBF2DF)   // --warn-bg
    val WarnInkLegacy = Color(0xFF7D5808)  // --warn-ink
    val DangerLegacy = Color(0xFFBF4034)   // --danger
    val DangerBgLegacy = Color(0xFFFBEAE7) // --danger-bg
    val DangerInk = Color(0xFF86281E)      // --danger-ink
    val Info = Color(0xFF2F6CB5)           // --info
    val InfoTint = Color(0xFFE9F1FB)       // --info-bg
    val InfoInk = Color(0xFF1D4980)        // --info-ink
    val Plum = Color(0xFF6D5AE6)           // --plum
    val PlumTint = Color(0xFFEFECFC)       // --plum-bg

    // ---- Charts (DESIGN.md: #0011A8 -> #4354E9 -> #C7CDF8) ----
    val Chart1 = Color(0xFF0011A8)         // --ds-brand
    val Chart2 = Color(0xFF4354E9)         // --ds-chart-2
    val Chart3 = Color(0xFFC7CDF8)         // --ds-chart-3

    // ---- AI Shimmer / Dina Accent (brand-native, app/globals.css) ----
    val AiFrom = Color(0xFF2F43D4)         // --ai-from
    val AiTo = Color(0xFF6A7CE8)           // --ai-to
    val AiGlow = Color(0x470011A8)         // --ai-glow rgba(0, 17, 168, 0.28)

    // ---- Interactive States (--ds-* & --fb-*) ----
    val TintHover = Color(0xFFE2E6FA)      // --ds-tint-hover
    val TintPress = Color(0xFFD6DCF8)      // --ds-tint-press
    val RowHover = Color(0xFFF6F7FE)       // --ds-row-hover
    val IconHover = Color(0xFFF2F2F7)      // --ds-icon-hover
    val UtilityHover = Color(0x12000000)   // --ds-utility-hover rgb(0 0 0 / 7%)
    val OffFill = Color(0xFFEEF1F7)        // --ds-off-fill (disabled / unavailable fill)
    val OffText = Color(0xFF6B7390)        // --ds-off-text (disabled / unavailable text)
    val FieldFocusGlow = Color(0x240011A8) // --ds-field-focus rgb(0 17 168 / 14%)
    val FocusRingGlow = Color(0x2E0011A8)  // --ring rgba(0, 17, 168, 0.18)
    val SwitchOffTrack = Color(0xFFCFD5E6) // --fb-switch-off
    val Scrim = Color(0xB8EEF1F8)          // --fb-scrim rgb(238 241 248 / 72%)
    val OverlayBackdrop = Color(0x73141D19)// .v-overlay::backdrop rgba(20, 29, 25, 0.45)

    // ---- Prototype v13 Surface, Accent & Switcher Tokens (hr-android-proto/app/assets/app.css + switch.js) ----
    val ProtoPage = Color(0xFFF9F9F9)      // --bg
    val ProtoBlack = Color(0xFF0D0D0D)     // --ink, --k (primary pills & dark accents)
    val ProtoMuted = Color(0xFF5D5D5D)     // --mut
    val ProtoMutedSurface = Color(0xFFF0F1F4) // --gy
    val ProtoBorder = Color(0xFFE8E8E8)    // --ln
    val ProtoBrandTint = Color(0xFFE9EBFA) // --bt
    val ProtoOrange = Color(0xFFF47B20)    // --or (late / action-needed only)
    val ProtoOrangeInk = Color(0xFFA84A00) // --ort
    val ProtoGreen = Color(0xFF1F8A4C)     // --gr
    val ProtoRed = Color(0xFFD93A3F)       // --rd

    // App Switcher cards (switch.js SWC)
    val SwitchHrBg = Color(0xFF0011A8)
    val SwitchHrFg = Color(0xFFFFFFFF)
    val SwitchMySpaceBg = Color(0xFFFCE6B6)
    val SwitchMySpaceFg = Color(0xFF4A2F00)
    val SwitchWorkplaceBg = Color(0xFF0D0D0D)
    val SwitchWorkplaceFg = Color(0xFFFFFFFF)
    val SwitchFinanceBg = Color(0xFFD2EE4F)
    val SwitchFinanceFg = Color(0xFF0D0D0D)
    val SwitchSalesBg = Color(0xFFE9E1FB)
    val SwitchSalesFg = Color(0xFF3F1D9B)

    // ---- Warm-Green Neutral Ramp (--n-0 .. --n-900, app/globals.css) ----
    val Neutral0 = Color(0xFFFFFFFF)       // --n-0
    val Neutral25 = Color(0xFFFBFCFB)      // --n-25
    val Neutral50 = Color(0xFFF5F8F6)      // --n-50, --surface-2, --surface-soft
    val Neutral75 = Color(0xFFEEF2F0)      // --n-75
    val Neutral100 = Color(0xFFE7ECE9)     // --n-100
    val Neutral200 = Color(0xFFDBE2DE)     // --n-200
    val Neutral300 = Color(0xFFC6CFCA)     // --n-300
    val Neutral400 = Color(0xFF9AA6A0)     // --n-400
    val Neutral500 = Color(0xFF73807A)     // --n-500, --text-faint
    val Neutral600 = Color(0xFF566159)     // --n-600, --text-muted
    val Neutral700 = Color(0xFF3C4640)     // --n-700
    val Neutral800 = Color(0xFF27302B)     // --n-800, --text
    val Neutral900 = Color(0xFF161D19)     // --n-900, --text-strong
}

/**
 * Extended semantic colour tokens not covered by Material 3 [ColorScheme].
 * Access via [FiveHrTheme.colors] or [LocalFiveHrColors.current].
 */
@Immutable
data class FiveHrColors(
    val brand: Color,
    val brandPress: Color,
    val brandInk: Color,
    val brandTint: Color,
    val ink: Color,
    val text: Color,
    val textQuiet: Color,
    val textFaint: Color,
    val page: Color,
    val surface: Color,
    val surfaceSoft: Color,
    val groupSurface: Color,
    val line: Color,
    val lineRow: Color,
    val lineStrong: Color,
    val feedbackLine: Color,
    val done: Color,
    val doneTint: Color,
    val doneInk: Color,
    val attention: Color,
    val attentionInk: Color,
    val attentionTint: Color,
    val failed: Color,
    val failedTint: Color,
    val failedInk: Color,
    val info: Color,
    val infoTint: Color,
    val infoInk: Color,
    val plum: Color,
    val plumTint: Color,
    val chart1: Color,
    val chart2: Color,
    val chart3: Color,
    val aiFrom: Color,
    val aiTo: Color,
    val aiGlow: Color,
    val tintHover: Color,
    val tintPress: Color,
    val rowHover: Color,
    val iconHover: Color,
    val utilityHover: Color,
    val disabledFill: Color,
    val disabledText: Color,
    val fieldFocusGlow: Color,
    val switchOffTrack: Color,
    val scrimLight: Color,
    val scrimOverlay: Color,
    val shadowBase: Color,
)

val FiveHrLightExtendedColors = FiveHrColors(
    brand = FiveHrPalette.Brand,
    brandPress = FiveHrPalette.BrandPress,
    brandInk = FiveHrPalette.BrandInk,
    brandTint = FiveHrPalette.BrandTint,
    ink = FiveHrPalette.Ink,
    text = FiveHrPalette.Text,
    textQuiet = FiveHrPalette.TextQuiet,
    textFaint = FiveHrPalette.Neutral500,
    page = FiveHrPalette.Page,
    surface = FiveHrPalette.Surface,
    surfaceSoft = FiveHrPalette.Neutral50,
    groupSurface = FiveHrPalette.Group,
    line = FiveHrPalette.Line,
    lineRow = FiveHrPalette.LineRow,
    lineStrong = FiveHrPalette.LineStrong,
    feedbackLine = FiveHrPalette.FeedbackLine,
    done = FiveHrPalette.Done,
    doneTint = FiveHrPalette.DoneTint,
    doneInk = FiveHrPalette.OkInk,
    attention = FiveHrPalette.Attention,
    attentionInk = FiveHrPalette.AttentionInk,
    attentionTint = FiveHrPalette.AttentionTint,
    failed = FiveHrPalette.Failed,
    failedTint = FiveHrPalette.FailedTint,
    failedInk = FiveHrPalette.DangerInk,
    info = FiveHrPalette.Info,
    infoTint = FiveHrPalette.InfoTint,
    infoInk = FiveHrPalette.InfoInk,
    plum = FiveHrPalette.Plum,
    plumTint = FiveHrPalette.PlumTint,
    chart1 = FiveHrPalette.Chart1,
    chart2 = FiveHrPalette.Chart2,
    chart3 = FiveHrPalette.Chart3,
    aiFrom = FiveHrPalette.AiFrom,
    aiTo = FiveHrPalette.AiTo,
    aiGlow = FiveHrPalette.AiGlow,
    tintHover = FiveHrPalette.TintHover,
    tintPress = FiveHrPalette.TintPress,
    rowHover = FiveHrPalette.RowHover,
    iconHover = FiveHrPalette.IconHover,
    utilityHover = FiveHrPalette.UtilityHover,
    disabledFill = FiveHrPalette.OffFill,
    disabledText = FiveHrPalette.OffText,
    fieldFocusGlow = FiveHrPalette.FieldFocusGlow,
    switchOffTrack = FiveHrPalette.SwitchOffTrack,
    scrimLight = FiveHrPalette.Scrim,
    scrimOverlay = FiveHrPalette.OverlayBackdrop,
    shadowBase = FiveHrPalette.Ink,
)

/**
 * Canonical Material 3 light ColorScheme mapped from The Five HR Design System V2.
 * Note: surfaceTint is set to Color.Transparent so Material 3 elevated cards/sheets remain pure
 * #FFFFFF instead of receiving an automatic Material tonal tint.
 */
val FiveHrLightColorScheme: ColorScheme = lightColorScheme(
    primary = FiveHrPalette.Brand,
    onPrimary = FiveHrPalette.Surface,
    primaryContainer = FiveHrPalette.BrandTint,
    onPrimaryContainer = FiveHrPalette.BrandInk,
    inversePrimary = FiveHrPalette.Blue300,
    secondary = FiveHrPalette.BrandTint,
    onSecondary = FiveHrPalette.Brand,
    secondaryContainer = FiveHrPalette.BrandTint,
    onSecondaryContainer = FiveHrPalette.Brand,
    tertiary = FiveHrPalette.Done,
    onTertiary = FiveHrPalette.Surface,
    tertiaryContainer = FiveHrPalette.DoneTint,
    onTertiaryContainer = FiveHrPalette.OkInk,
    background = FiveHrPalette.Page,
    onBackground = FiveHrPalette.Ink,
    surface = FiveHrPalette.Surface,
    onSurface = FiveHrPalette.Ink,
    surfaceVariant = FiveHrPalette.Group,
    onSurfaceVariant = FiveHrPalette.TextQuiet,
    surfaceTint = Color.Transparent,
    inverseSurface = FiveHrPalette.Ink,
    inverseOnSurface = FiveHrPalette.Surface,
    error = FiveHrPalette.Failed,
    onError = FiveHrPalette.Surface,
    errorContainer = FiveHrPalette.FailedTint,
    onErrorContainer = FiveHrPalette.DangerInk,
    outline = FiveHrPalette.LineStrong,
    outlineVariant = FiveHrPalette.Line,
    scrim = FiveHrPalette.OverlayBackdrop,
    surfaceBright = FiveHrPalette.Surface,
    surfaceContainer = FiveHrPalette.Surface,
    surfaceContainerHigh = FiveHrPalette.Group,
    surfaceContainerHighest = FiveHrPalette.OffFill,
    surfaceContainerLow = FiveHrPalette.Page,
    surfaceContainerLowest = FiveHrPalette.Surface,
    surfaceDim = FiveHrPalette.Group,
)

val LocalFiveHrColors = staticCompositionLocalOf { FiveHrLightExtendedColors }
