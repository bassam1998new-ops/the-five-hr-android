# The Five HR - Android Design Tokens (Jetpack Compose / Material 3)

**Source of truth:** `DESIGN.md` (Settings V85 visual authority), `app/styles/design-system-v2.css`, `app/styles/feedback-system.css`, `app/globals.css`, `app/fonts.ts`, and `architecture/UI_CONSTITUTION.json`.

**Compose implementation:**
- `android/app/src/main/java/space/thefive/hr/ui/theme/Color.kt`
- `android/app/src/main/java/space/thefive/hr/ui/theme/Type.kt`
- `android/app/src/main/java/space/thefive/hr/ui/theme/Shape.kt`
- `android/app/src/main/java/space/thefive/hr/ui/theme/Theme.kt`

---

## 1. Visual Mode and Android System Adaptation

| Policy | Web Rule | Android / Compose Mapping |
|---|---|---|
| Theme polarity | Strictly **light-only** (`DESIGN.md`: no dark mode locally; no black/navy screens; camera steps stay white) | `FiveHrLightColorScheme` only. Do **not** enable Material You `dynamicColor` or invent a dark scheme without owner approval. |
| Surface tint | Cards and sheets stay pure `#FFFFFF` | `surfaceTint = Color.Transparent` in `FiveHrLightColorScheme`. |
| System bars | Light page `#F3F6FC` and white chrome `#FFFFFF` | Edge-to-edge in `MainActivity` with `SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)` (dark icons). Respect `WindowInsets.safeDrawing`, `ime`, `navigationBars`. |
| Touch target floor | `44px` (`--ds-touch`, `--tap`) | Raised to **`48.dp`** (`FiveHrSpacing.MinTouchTarget`) for Android accessibility without altering visual density. |
| Dynamic text size | `16px` minimum input text; 400% zoom reflow | All type sizes use **`sp`** (`FiveHrTextStyles`), never `dp`. Layouts wrap/grow vertically when `fontScale > 1.0f`. |
| RTL mirroring | `[dir=rtl]` logical CSS, Cairo face, Latin digits `0-9` | `LocalLayoutDirection` drives start/end mirroring, Cairo font selection, and logical `RoundedCornerShape`. Digits stay `0-9` via `tnum, lnum`. Arrows/chevrons mirror; ticks, numbers, logo do not. |

---

## 2. Colour Tokens

### 2.1 Canonical Design System V2 (`--ds-*`)

| Web Token | Hex / Value | `FiveHrPalette` | `FiveHrTheme.colors` | M3 `ColorScheme` Slot | Usage |
|---|---|---|---|---|---|
| `--ds-brand` / `--brand` | `#0011A8` | `Brand` | `brand` | `primary` | Primary buttons, links, selected tab, progress, ticks |
| `--ds-brand-press` / `-hover` | `#000D80` | `BrandPress` | `brandPress` | - | Pressed/hover primary button |
| `--brand-ink` | `#0B1566` | `BrandInk` | `brandInk` | `onPrimaryContainer` | Deep brand ink on tint surfaces |
| `--ds-brand-tint` / `--g-50` | `#EEF0FC` | `BrandTint` / `Blue50` | `brandTint` | `primaryContainer`, `secondary`, `secondaryContainer` | Secondary buttons, icon circles, selected rows, skeleton pulse |
| `--ds-ink` | `#0F1733` | `Ink` | `ink`, `shadowBase` | `onBackground`, `onSurface`, `inverseSurface` | Titles, strong text, shadow base |
| `--ds-text` | `#2B3350` | `Text` | `text` | - | Body copy |
| `--ds-text-quiet` | `#5B6480` | `TextQuiet` | `textQuiet` | `onSurfaceVariant` | Subtitles, hints, metadata, secondary icons |
| `--ds-page` | `#F3F6FC` | `Page` | `page` | `background`, `surfaceContainerLow` | Screen canvas |
| `--canvas` (legacy) | `#F2F4FB` | `CanvasLegacy` | - | - | Legacy globals canvas |
| `--ds-surface` / `--surface` | `#FFFFFF` | `Surface` | `surface` | `surface`, `onPrimary`, `surfaceContainer` | Cards, rows, sheets, bars, camera steps |
| `--ds-group` | `#F2F2F7` | `Group` | `groupSurface` | `surfaceVariant`, `surfaceContainerHigh` | Grouped-list outer container |
| `--ds-line` / `--line` | `#E4E8F2` | `Line` | `line` | `outlineVariant` | Card hairlines, section/bar dividers |
| `--ds-line-row` | `#EEF0F4` | `LineRow` | `lineRow` | - | In-group row dividers |
| `--line-2` | `#D7DEF0` | `LineStrong` | `lineStrong` | `outline` | Control and input resting borders |
| `--fb-line` | `#E3E8F5` | `FeedbackLine` | `feedbackLine` | - | Segmented pill inset border (`1.5.dp`) |

### 2.2 Status, Chart, AI and Interactive State Tokens

| Web Token | Hex / Value | `FiveHrPalette` | `FiveHrTheme.colors` | M3 Slot | Usage |
|---|---|---|---|---|---|
| `--ds-done` / `-tint` / `--ok-ink` | `#1F9D55` / `#E7F6EE` / `#205A2B` | `Done` / `DoneTint` / `OkInk` | `done` / `doneTint` / `doneInk` | `tertiary` / `tertiaryContainer` / `onTertiaryContainer` | Done dot, icon tile, badge |
| `--ds-attention` / `-ink` / `-tint` | `#FF9F0A` / `#8A5A00` / `#FFF4E0` | `Attention` / `AttentionInk` / `AttentionTint` | `attention` / `attentionInk` / `attentionTint` | - | Attention tile, warning dot/banner |
| `--ds-failed` / `-tint` / `--danger-ink` | `#D93A3A` / `#FDECEC` / `#86281E` | `Failed` / `FailedTint` / `DangerInk` | `failed` / `failedTint` / `failedInk` | `error` / `errorContainer` / `onErrorContainer` | Destructive buttons, errors, failed status |
| `--info` / `-bg` / `-ink` | `#2F6CB5` / `#E9F1FB` / `#1D4980` | `Info` / `InfoTint` / `InfoInk` | `info` / `infoTint` / `infoInk` | - | Info and redaction notices |
| `--plum` / `--plum-bg` | `#6D5AE6` / `#EFECFC` | `Plum` / `PlumTint` | `plum` / `plumTint` | - | Soft lavender panel / secondary tag |
| `--ds-brand` / `--ds-chart-2` / `-3` | `#0011A8` / `#4354E9` / `#C7CDF8` | `Chart1` / `Chart2` / `Chart3` | `chart1` / `chart2` / `chart3` | - | Bar/line/split-bar charts (no pies, no 3D) |
| `--ai-from` / `-to` / `-glow` | `#2F43D4` / `#6A7CE8` / `rgba(0,17,168,.28)` | `AiFrom` / `AiTo` / `AiGlow` | `aiFrom` / `aiTo` / `aiGlow` | - | Dina AI brand-native shimmer/hero |
| `--ds-tint-hover` / `-press` | `#E2E6FA` / `#D6DCF8` | `TintHover` / `TintPress` | `tintHover` / `tintPress` | - | Secondary button hover/press |
| `--ds-row-hover` / `-icon-hover` / `-utility-hover` | `#F6F7FE` / `#F2F2F7` / `rgb(0 0 0 / 7%)` | `RowHover` / `IconHover` / `UtilityHover` | `rowHover` / `iconHover` / `utilityHover` | - | Row, icon and toolbar utility hover |
| `--ds-off-fill` / `--ds-off-text` | `#EEF1F7` / `#6B7390` | `OffFill` / `OffText` | `disabledFill` / `disabledText` | - | Disabled/unavailable fill and text (always paired with reason) |
| `--ds-field-focus` / `--fb-switch-off` | `rgb(0 17 168 / 14%)` / `#CFD5E6` | `FieldFocusGlow` / `SwitchOffTrack` | `fieldFocusGlow` / `switchOffTrack` | - | Input focus halo; Settings V85 switch OFF track |
| `--fb-scrim` / `.v-overlay::backdrop` | `rgb(238 241 248 / 72%)` / `rgba(20,29,25,.45)` | `Scrim` / `OverlayBackdrop` | `scrimLight` / `scrimOverlay` | `scrim` | Confirmation scrim; modal sheet backdrop |
| `--g-50`..`--g-900` / `--n-0`..`--n-900` | Brand blue and warm-green neutral ramps | `Blue50..900` / `Neutral0..900` | `surfaceSoft` (`Neutral50`), `textFaint` (`Neutral500`) | - | Extended ramps from `app/globals.css` |

---

## 3. Typography Tokens

### 3.1 Font Families

| Role | English (LTR) | Arabic (RTL) | Weights | Notes |
|---|---|---|---|---|
| Display / Headings (`display`) | **Poppins** | **Cairo** | 400, 600, 700, 800 | Sentence case. `-0.01em` tracking in EN; `0em` in AR. |
| UI / Body / Numbers (`ui`) | **Mulish** | **Cairo** | 400, 600, 700, 800 | Tabular lining Latin digits (`0-9`) in both EN and AR (`fontFeatureSettings = tnum, lnum`). |
| Identifiers / Codes (`mono`) | **Spline Sans Mono** | **Spline Sans Mono** | 400, 600, 700 | Never switched to Cairo; keeps column alignment for payroll and IDs. |

> **Bundling note for Android builder:** `FiveHrFontFamilies.Default` uses platform sans-serif/monospace so the theme compiles before TTF assets are added. Bundle the OFL-licensed TTFs from `assets/fonts/README.md` into `android/app/src/main/res/font/` and pass a populated `FiveHrFontFamilies` into `TheFiveHrTheme(fonts = ...)`.

### 3.2 Canonical Type Scale (Six Sizes + Data Utilities)

| Web Token | Size / Weight | Line Height | `FiveHrTheme.textStyles` | M3 `Typography` Slot | Usage |
|---|---|---|---|---|---|
| `--ds-size-screen` | `32sp` Bold | `38sp` | `screenTitle` | `displayLarge/Medium/Small`, `headlineLarge` | Screen titles (Poppins / Cairo) |
| `--ds-size-section` | `22sp` Bold | `28sp` | `sectionTitle` | `headlineSmall`, `titleLarge` | Section headings (Poppins / Cairo) |
| `--ds-size-item` | `16sp` Bold | `21sp` | `itemTitle` | `titleMedium` | Card and grouped-row titles |
| `--ds-size-body` | `16sp` Regular | `24sp` | `body` | `bodyLarge`, `bodyMedium` | Body copy, input fields (>= 16sp mobile typing rule) |
| `--ds-size-small` | `14sp` Regular | `20sp` | `small` | `bodySmall` | Subtitles, hints, metadata, timestamps |
| `--ds-size-small` (bold) | `14sp` Bold | `20sp` | `smallBold` | `titleSmall` | Group headers, toast titles, badges |
| `--ds-size-number` | `26sp` Bold Tabular | `30sp` | `metricNumber` | `headlineMedium` | KPI and payroll decision numbers (`tnum, lnum`) |
| Button label | `16sp` Bold | `20sp` | `buttonLabel` | `labelLarge` | Primary / secondary buttons (sentence case) |
| Dense button / chip | `14sp` Bold | `18sp` | `buttonLabelDense` | `labelMedium` | Dense row actions and filter chips |
| Mono data | `14sp` SemiBold | `20sp` | `monoData` | - | Employee IDs, payroll run codes, tokens |
| Mono small | `12sp` SemiBold | `17sp` | `monoSmall` | - | Copyable error/support details |
| Table / stat eyebrow | `12sp` ExtraBold | `16sp` | `tableHeader` | `labelSmall` | Compact column headers and stat labels |

---

## 4. Shape and Corner Radius Tokens

| Web Token | Value | `FiveHrRadius` | `FiveHrTheme.shapes` | M3 `Shapes` | Usage |
|---|---|---|---|---|---|
| `--ds-radius-tile` | `8dp` | `Tile` | `tile` | `extraSmall` | 30dp solid icon tiles, compact menus |
| `--ds-radius-control` / `--r-md` | `12dp` | `Control` | `control` | `small` | Buttons, text fields, inner grouped-row list |
| `--r-lg` / `--rounded-xl` | `16dp` | `Lg` | - | `medium` | Legacy/compact panels and dialogs |
| `--ds-radius-card` | `20dp` | `Card` | `card` | `large` | Cards, messages, toasts, grouped-list outer box |
| `--r-xl` / `--rounded-panel` | `22dp` | `Panel` | `bottomSheetLegacy` | - | Legacy drawer/sheet top corners |
| `--ds-radius-alert` | `28dp` | `Alert` | `alert`, `bottomSheet` | `extraLarge` | Apple-style confirmation alerts, V2 modal bottom sheets |
| `--ds-radius-round` / `--r-pill` | `999dp` | - | `pill`, `circle` (`CircleShape`) | - | Avatars, icon circles, ticks, switches, segmented pills, chips |
| `.ai-bubble-u` / `.ai-bubble-a` | `14/14/4/14dp` | - | `chatUserBubble` / `chatAssistantBubble` | - | Logical start/end corners mirror automatically in RTL |

---

## 5. Spacing and Layout Geometry Tokens (`FiveHrSpacing`)

### 5.1 Canonical Spacing Scale

| Web Token | Value | Compose Constant |
|---|---|---|
| `--ds-space-1` / `--sp-xs` | `4.dp` | `Space1` |
| `--ds-space-2` / `--sp-sm` | `8.dp` | `Space2` |
| `--ds-space-3` / `--sp-md` | `12.dp` | `Space3` |
| `--ds-space-4` / `--sp-lg` | `16.dp` | `Space4` |
| `--ds-space-5` | `20.dp` | `Space5` |
| `--ds-space-6` / `--sp-xl` | `24.dp` | `Space6` |
| `--ds-space-8` / `--sp-section` | `32.dp` | `Space8` |

### 5.2 Measured Component Geometry

| Element | Web Spec (`DESIGN.md`) | Android Compose (`FiveHrSpacing`) |
|---|---|---|
| Page edge padding | `16px` phone / `32px` desktop | `PageEdgePhone = 16.dp` / `PageEdgeTablet = 32.dp` |
| Card padding / gap | `20px` padding; `16px` phone / `24px` desktop gap | `CardPadding = 20.dp`; `CardGapPhone = 16.dp` / `CardGapTablet = 24.dp` |
| Section / content gaps | `32px` section; `12px` title-to-text; `16px` text-to-button | `SectionGap = 32.dp`; `TitleToText = 12.dp`; `TextToButton = 16.dp` |
| Grouped list row | `56-60px` height, `16px` side pad, `12px` icon gap, `12px` group pad | `RowMinHeight = 56.dp`, `RowPaddingHorizontal = 16.dp`, `IconToText = 12.dp`, `GroupPadding = 12.dp` |
| Touch target floor | `44 x 44px` | `MinTouchTarget = 48.dp` |
| Buttons | `52px` phone / `44px` form / `36px` dense; `20px` pad; `8px` icon gap; `10px` stacked / `8px` inline | `ButtonHeightPhone = 52.dp`, `ButtonHeightForm = 48.dp`, `ButtonHeightDenseVisual = 36.dp` (48dp hit box), `ButtonPaddingHorizontal = 20.dp`, `IconToLabel = 8.dp`, `ButtonGapStacked = 10.dp`, `ButtonGapInline = 8.dp` |
| Input field height | `48px`, single column | `FieldHeight = 48.dp` |
| Icons and icon tile | `16px` inline, `20px` row/btn, `24px` tabs; `30px` tile (`8px` radius) | `IconInline = 16.dp`, `IconRow = 20.dp`, `IconTab = 24.dp`, `IconTileSize = 30.dp` |
| Settings V85 Switch | `52 x 32px`, knob `24px`, pad `4px` | `SwitchWidth = 52.dp`, `SwitchHeight = 32.dp`, `SwitchKnobSize = 24.dp`, `SwitchTrackPadding = 4.dp` |
| Dina portrait sizes | `30` menu, `32` chat, `64` hero, `84` welcome | `DinaMenu = 30.dp`, `DinaChat = 32.dp`, `DinaHero = 64.dp`, `DinaWelcome = 84.dp` |
| Android bars | `60-68px` top bar, `58px` mobile bottom bar | `TopBarHeight = 64.dp`, `BottomNavHeight = 64.dp` (plus system bar insets) |

---

## 6. Elevation and Depth Tokens (`FiveHrElevation`)

Four depth levels only. Shadows use soft `#0F1733` (`FiveHrPalette.Ink`), never grey or coloured; no inner shadows or glows.

| Level | Web Token (`design-system-v2.css`) | Compose Elevation | Shadow Alpha (`#0F1733`) | Border | Usage |
|---|---|---|---|---|---|
| 0 - Flat | none | `Flat = 0.dp` | `0f` | `1.dp` `#EEF0F4` row divider | Rows inside a grouped list |
| 1 - Card | `0 2 6 rgb(15 23 51 / 5%)` | `Card = 2.dp` | `CardShadowAlpha = 0.05f` | `Hairline = 1.dp` `#E4E8F2` | Standard cards, messages |
| 2 - Lifted | `0 8 24 rgb(15 23 51 / 10%)` | `Lifted = 8.dp` | `LiftedShadowAlpha = 0.10f` | `Hairline = 1.dp` `#E4E8F2` | Active/lifted cards, floating toasts |
| 3 - Floating | `0 20 50 rgb(15 23 51 / 20%)` | `Floating = 20.dp` | `FloatingShadowAlpha = 0.20f` | - | Alerts, overflow menus, modal sheets |

Strokes: `SegmentedBorderWidth = 1.5.dp`, `FieldFocusBorderWidth = 2.dp`, `FocusRingWidth = 3.dp`, `FocusRingGap = 3.dp`.

---

## 7. Motion Tokens (`FiveHrMotion`)

`TheFiveHrTheme` reads `Settings.Global.ANIMATOR_DURATION_SCALE` and applies `FiveHrReducedMotion` when system animations are disabled (durations -> `1ms`, stagger/pulse -> `0`, scale -> `1f`).

| Web Token | Web Value | `FiveHrTheme.motion` | Reduced | Usage |
|---|---|---|---|---|
| `--ds-quick` | `180ms` | `quickMs = 180` | `1` | Press, toggle, toast enter |
| `--ds-flow` | `510ms` | `flowMs = 510` | `1` | New content rises `8.dp` (`riseOffsetDp`) and fades |
| `--ds-panel` | `600ms` | `panelMs = 600` | `1` | Sheets, drawers, step transitions |
| `--ds-step` | `85ms` | `stepStaggerMs = 85` | `0` | Stagger between consecutive steps |
| `.v-switch` | `200ms` | `switchToggleMs = 200` | `1` | Settings V85 switch track and knob travel |
| `.v-seg-thumb` | `460ms` | `segmentedGlideMs = 460` | `1` | Segmented pill blue thumb glide |
| `fb-shake` | `360ms` | `buttonShakeMs = 360` | `1` | Failed button horizontal shake |
| `.v-skeleton` | `2000ms` | `skeletonPulseMs = 2000` | `0` | Blue tint `#EEF0FC` slow opacity pulse (no shimmer) |
| Toast lifetime | `4000ms` | `toastDurationMs = 4000L` | `4000L` | Bottom notification card auto-dismiss |
| `--ds-press-scale` / `.v-btn:active` | `0.97` / `0.95` | `pressScale = 0.97f` / `buttonPressScale = 0.95f` | `1f` | Pressable / button press scale |
| `--ds-ease` / `--fb-ease` | `cubic-bezier(0.22, 1, 0.36, 1)` | `easeStandard` | - | Standard deceleration curve |
| `--fb-spring` | `cubic-bezier(0.3, 1.25, 0.5, 1)` | `easeSpring` | - | Segmented pill thumb overshoot |
| `.v-skeleton` / `.v-switch-knob` / `fb-shake` | `(.4,0,.6,1)` / `(.2,.8,.2,1)` / `(.36,.07,.19,.97)` | `easePulse` / `easeSwitch` / `easeShake` | - | Pulse, switch, error shake curves |
