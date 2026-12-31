package space.thefive.hr.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import space.thefive.hr.R

/**
 * Font families for The Five HR Android app.
 *
 * Source of truth: DESIGN.md §Typography, app/fonts.ts, assets/fonts/README.md.
 * - Display / Headings (EN): Poppins (400, 600, 700, 800)
 * - UI / Body / Numbers (EN): Mulish (400, 600, 700, 800)
 * - Arabic headings & UI (AR): Cairo (400, 600, 700, 800) — same sizes as EN; digits stay 0–9
 * - Identifiers & compact data (EN + AR): Spline Sans Mono (400, 600, 700)
 *
 * Bundled, OFL-licensed static fonts are the default for every theme instance.
 * The license notices live in assets/licenses.
 */
@Immutable
data class FiveHrFontFamilies(
    val display: FontFamily = FontFamily.SansSerif,
    val ui: FontFamily = FontFamily.SansSerif,
    val arabic: FontFamily = FontFamily.SansSerif,
    val mono: FontFamily = FontFamily.Monospace,
) {
    companion object {
        val Default = FiveHrFontFamilies(
            display = FontFamily(Font(R.font.poppins_400, FontWeight.Normal), Font(R.font.poppins_600, FontWeight.SemiBold),
                Font(R.font.poppins_700, FontWeight.Bold), Font(R.font.poppins_800, FontWeight.ExtraBold)),
            ui = FontFamily(Font(R.font.mulish_400, FontWeight.Normal), Font(R.font.mulish_600, FontWeight.SemiBold),
                Font(R.font.mulish_700, FontWeight.Bold), Font(R.font.mulish_800, FontWeight.ExtraBold)),
            arabic = FontFamily(Font(R.font.cairo_400, FontWeight.Normal), Font(R.font.cairo_600, FontWeight.SemiBold),
                Font(R.font.cairo_700, FontWeight.Bold), Font(R.font.cairo_800, FontWeight.ExtraBold)),
            mono = FontFamily(Font(R.font.spline_sans_mono_400, FontWeight.Normal),
                Font(R.font.spline_sans_mono_600, FontWeight.SemiBold), Font(R.font.spline_sans_mono_700, FontWeight.Bold)),
        )
    }
}

/**
 * The Six Canonical V2 Type Sizes + utility styles for HR/Payroll data.
 *
 * All sizes use `sp` so Android Dynamic Text Size (system fontScale 1.0x–2.0x) scales naturally.
 * `tnum, lnum` enforces tabular lining Latin digits (0–9) in both English and Arabic.
 */
@Immutable
data class FiveHrTextStyles(
    /** 32sp bold — Screen titles (Poppins / Cairo). Maps to `--ds-size-screen`. */
    val screenTitle: TextStyle,
    /** 22sp bold — Section titles (Poppins / Cairo). Maps to `--ds-size-section`. */
    val sectionTitle: TextStyle,
    /** 16sp bold — Card, row, and item titles (Mulish / Cairo). Maps to `--ds-size-item`. */
    val itemTitle: TextStyle,
    /** 16sp regular — Primary body copy and inputs (Mulish / Cairo). Maps to `--ds-size-body`. */
    val body: TextStyle,
    /** 14sp regular — Subtitles, hints, timestamps, metadata (Mulish / Cairo). Maps to `--ds-size-small`. */
    val small: TextStyle,
    /** 14sp bold — Group headers, toast titles, status badges (Mulish / Cairo). */
    val smallBold: TextStyle,
    /** 26sp bold tabular — KPI and payroll decision numbers (Mulish / Cairo). Maps to `--ds-size-number`. */
    val metricNumber: TextStyle,
    /** 16sp bold — Primary & secondary button labels (sentence case). */
    val buttonLabel: TextStyle,
    /** 14sp bold — Dense row button & filter chip labels (sentence case). */
    val buttonLabelDense: TextStyle,
    /** 14sp semibold mono tabular — Employee IDs, payroll codes, tokens (Spline Sans Mono). */
    val monoData: TextStyle,
    /** 12sp semibold mono tabular — Copyable support details, compact tags (Spline Sans Mono). */
    val monoSmall: TextStyle,
    /** 12sp extrabold — Compact table/summary eyebrows (Mulish / Cairo). */
    val tableHeader: TextStyle,
)

private const val TabularLiningFeatures = "tnum, lnum"

fun fiveHrTextStyles(
    isRtl: Boolean,
    fonts: FiveHrFontFamilies = FiveHrFontFamilies.Default,
): FiveHrTextStyles {
    val headingFamily = if (isRtl) fonts.arabic else fonts.display
    val uiFamily = if (isRtl) fonts.arabic else fonts.ui
    val screenTracking = if (isRtl) 0.em else (-0.03).em
    val headingTracking = if (isRtl) 0.em else (-0.025).em
    val headingWeight = if (isRtl) FontWeight.Bold else FontWeight.SemiBold
    // Cairo is taller than Poppins and Mulish, and Arabic carries marks above the line and
    // descenders below it. On the Latin line heights long Arabic paragraphs crowd and their marks
    // clip, so Arabic gets its own leading at the same sizes.
    fun leading(latin: Int, arabic: Int) = if (isRtl) arabic.sp else latin.sp

    return FiveHrTextStyles(
        screenTitle = TextStyle(
            fontFamily = headingFamily,
            fontWeight = headingWeight,
            fontSize = 28.sp,
            lineHeight = leading(33, 40),
            letterSpacing = screenTracking,
            fontFeatureSettings = TabularLiningFeatures,
        ),
        sectionTitle = TextStyle(
            fontFamily = headingFamily,
            fontWeight = headingWeight,
            fontSize = 19.sp,
            lineHeight = leading(24, 29),
            letterSpacing = headingTracking,
            fontFeatureSettings = TabularLiningFeatures,
        ),
        itemTitle = TextStyle(
            fontFamily = uiFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 15.5.sp,
            lineHeight = leading(20, 24),
            fontFeatureSettings = TabularLiningFeatures,
        ),
        body = TextStyle(
            fontFamily = uiFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 15.sp,
            lineHeight = leading(22, 26),
            fontFeatureSettings = TabularLiningFeatures,
        ),
        small = TextStyle(
            fontFamily = uiFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 13.5.sp,
            lineHeight = leading(19, 23),
            fontFeatureSettings = TabularLiningFeatures,
        ),
        smallBold = TextStyle(
            fontFamily = uiFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 13.5.sp,
            lineHeight = leading(19, 23),
            fontFeatureSettings = TabularLiningFeatures,
        ),
        metricNumber = TextStyle(
            fontFamily = headingFamily,
            fontWeight = headingWeight,
            fontSize = 28.sp,
            lineHeight = leading(32, 36),
            letterSpacing = headingTracking,
            fontFeatureSettings = TabularLiningFeatures,
        ),
        buttonLabel = TextStyle(
            fontFamily = uiFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            lineHeight = leading(20, 24),
        ),
        buttonLabelDense = TextStyle(
            fontFamily = uiFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            lineHeight = leading(18, 21),
        ),
        monoData = TextStyle(
            fontFamily = fonts.mono,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            fontFeatureSettings = TabularLiningFeatures,
        ),
        monoSmall = TextStyle(
            fontFamily = fonts.mono,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            fontFeatureSettings = TabularLiningFeatures,
        ),
        tableHeader = TextStyle(
            fontFamily = uiFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 12.sp,
            lineHeight = leading(16, 20),
            letterSpacing = if (isRtl) 0.em else 0.06.em,
        ),
    )
}

/**
 * Material 3 [Typography] backed by the six canonical V2 sizes.
 */
fun fiveHrTypography(
    isRtl: Boolean,
    fonts: FiveHrFontFamilies = FiveHrFontFamilies.Default,
): Typography {
    val styles = fiveHrTextStyles(isRtl = isRtl, fonts = fonts)
    return Typography(
        displayLarge = styles.screenTitle,
        displayMedium = styles.screenTitle,
        displaySmall = styles.screenTitle,
        headlineLarge = styles.screenTitle,
        headlineMedium = styles.metricNumber,
        headlineSmall = styles.sectionTitle,
        titleLarge = styles.sectionTitle,
        titleMedium = styles.itemTitle,
        titleSmall = styles.smallBold,
        bodyLarge = styles.body,
        bodyMedium = styles.body,
        bodySmall = styles.small,
        labelLarge = styles.buttonLabel,
        labelMedium = styles.buttonLabelDense,
        labelSmall = styles.tableHeader,
    )
}

val LocalFiveHrTextStyles = staticCompositionLocalOf {
    fiveHrTextStyles(isRtl = false, fonts = FiveHrFontFamilies.Default)
}
