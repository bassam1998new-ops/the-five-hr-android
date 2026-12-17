# The Five HR - Android Component Map (Jetpack Compose / Material 3)

**Source of truth:** `DESIGN.md`, `components/ui/v2/*`, `components/ui/the-five/*`, `components/ui/product/*`, `components/access/request-access.tsx`, and `android/design/TOKENS.md`.
**Target package:** `space.thefive.hr.ui.components` (reads `FiveHrTheme.*` tokens exclusively).

**Global Android rules:**
- **No new looks:** Match Settings V85 / Design System V2 surfaces, colours, radii, and copy verbatim. Strictly light-only (`#F3F6FC` page, `#FFFFFF` cards/sheets, `#F2F2F7` grouped lists, `#0011A8` brand).
- **48dp touch targets:** Every interactive control guarantees `minWidth = 48.dp, minHeight = 48.dp`.
- **Dynamic text size:** All text uses `sp`; rows/buttons wrap and grow vertically up to `fontScale = 2.0f`.
- **RTL mirroring:** Logical start/end modifiers throughout. Mirror directional icons ONLY (`arrowLeft`, `arrowRight`, `chevLeft`, `chevRight`, `logout`, `panelLeftClose`, `panelLeftOpen`, `cornerDownRight`, `hrBack`). Never mirror ticks, numbers, avatars, or logo. Digits always `0-9`.
- **Reduced motion:** Honour `FiveHrTheme.motion.isReducedMotion` (1ms transitions; no pulse/overshoot/shake).

---

## 1. Navigation & App Shell Chrome

### 1.1 `FiveHrTopBar` (Web: `components/shell/topbar`, `PageHeader`)
- **Params:** `title: String`, `subtitle: String? = null`, `navigationIcon: (@Composable () -> Unit)? = null`, `actions: @Composable RowScope.() -> Unit = {}`
- **Visuals:** `#FFFFFF` surface, `1.dp` bottom `line` hairline, `64.dp` height + `WindowInsets.statusBars`. Utility icons rest transparent (`48.dp` tap box). No M3 scroll tonal tint.
- **States & RTL:** Back icon (`hrBack`/`arrowLeft`) mirrors in RTL and hooks into Android predictive back. Actions sit on trailing edge.

### 1.2 `FiveHrBottomBar` (Web: `.v-mobile-bar` + More sheet)
- **Params:** `destinations: List<NavDestination>`, `currentRoute: String`, `onSelect: (NavDestination) -> Unit`, `badgeCounts: Map<String, Int> = emptyMap()`
- **Visuals:** `#FFFFFF` surface, `1.dp` top `line` hairline, `64.dp` height + `WindowInsets.navigationBars`. `24.dp` line icons, `12sp` bold labels. Selected: `brand` (`#0011A8`) + `brandTint` pill; unselected: `textQuiet` (`#5B6480`).
- **Role-aware tabs:** Employee (**Home, Attendance, Payslips, Leave, Me**); HR/Owner (**Home, People, Attendance, Payroll, More** -> opens `FiveHrBottomSheet`).
- **RTL:** Tabs flow start-to-end automatically via `LocalLayoutDirection`.

### 1.3 `FiveHrScreenScaffold` (Web: `ProductPage`, `mobile-hardening.css`)
- **Params:** `topBar`, `bottomBar`, `toastHostState`, `containerColor = FiveHrTheme.colors.page`, `content`
- **Android rules:** Applies `WindowInsets.safeDrawing` and `Modifier.imePadding()` on scroll/chat regions. Single vertical scroller; wide tables scroll horizontally only inside their card.

---

## 2. Actions & Buttons

### 2.1 `FiveHrButton` (Web: `Button`, `ButtonLink`, `FeedbackActionButton`)
- **Params:** `text: String`, `onClick: () -> Unit`, `variant: Primary | Secondary | Danger | Ghost`, `size: Phone(52dp) | Form(48dp) | Dense(36dp visual / 48dp hit)`, `leadingIcon: ImageVector? = null`, `enabled: Boolean = true`, `disabledReason: String? = null`, `status: Idle | Busy | Done | Failed`
- **Visuals:** `12.dp` radius (`Control`), `20.dp` horizontal pad, `8.dp` icon gap. Sentence-case action verbs (`Approve payroll`, never `OK`/`Submit`). Max ONE `Primary` (`brand`) per screen; `Secondary` (`brandTint` or white + `1.dp` `lineStrong`); `Danger` (`failed`).
- **States:** Pressed scales `0.95f` (`180ms`). `Busy` fades label to alpha 0 (kept in semantics) with centred `18.dp` spinner and fixed width. `Done` pops check icon only after confirmed server write. `Failed` turns `failed` + `360ms` shake. `Disabled` uses `disabledFill`/`disabledText` + mandatory `disabledReason` line underneath.
- **RTL:** Leading icon at start; directional icons mirror.

### 2.2 `FiveHrIconButton` (Web: `IconButton`)
- **Params:** `icon`, `contentDescription`, `onClick`, `utility = true`, `selected = false`, `mirrorInRtl = false`, `badgeCount = 0`
- **Visuals:** `48.dp` circular touch target, transparent at rest when `utility = true`, `brandTint` circle + `brand` icon when selected.

### 2.3 `FiveHrButtonRow` (Web: `ButtonRow`, `MobileActions`)
- **Params:** `primary`, `secondary?`, `stackedOnPhone = true`
- **Visuals:** Stacked `10.dp` gap (`ButtonGapStacked`) on narrow phone; inline `8.dp` gap (`ButtonGapInline`) when compact.

---

## 3. Design System V2 Core Surfaces & Lists

### 3.1 `FiveHrCard` (Web: `Card` in `primitives.tsx`)
- **Params:** `modifier`, `onClick: (() -> Unit)? = null`, `padding: Dp = 20.dp`, `elevation: Dp = FiveHrElevation.Card`, `content: @Composable ColumnScope.() -> Unit`
- **Visuals:** `#FFFFFF` surface, `20.dp` radius (`Card`), `1.dp` `line` (`#E4E8F2`) hairline, Level 1 shadow (`2.dp`, #0F1733 5%). Never wrap clickable divs without semantic button/card role.

### 3.2 `FiveHrGroupedList` & `FiveHrGroupRow` (Web: `GroupedList`, `GroupRow` in `v2/grouped-list.tsx`)
- **GroupedList params:** `title: String? = null`, `contentDescription: String? = null`, `content`
- **GroupRow params:** `title`, `subtitle?`, `icon?`, `tileTone: Brand | Done | Attention | Failed | Quiet`, `endContent?`, `actionContent?`, `selected = false`, `unavailableReason?`, `showChevron = false`, `onClick?`
- **Visuals:** Outer container `groupSurface` (`#F2F2F7`), `20.dp` radius, `12.dp` padding. Inner `#FFFFFF` card (`12.dp` radius) with `1.dp` `lineRow` (`#EEF0F4`) dividers. Row min height `56.dp`, `16.dp` side pad, `12.dp` icon gap. Icon sits in a `30.dp` solid colour tile (`8.dp` radius, white `17.dp` glyph).
- **States:** `selected` = `brandTint` fill + `brand` title. `unavailableReason` = non-clickable, `disabledText` title, `disabledFill` tile, reason replaces subtitle. `actionContent` (switch or `FiveHrInlineConfirm`) sits as a sibling beside the clickable row, never nested inside.
- **RTL:** Tile at start, text start-aligned, `endContent` + mirrored `chevRight` at end.

### 3.3 `FiveHrStatusMark` (Web: `StatusMark` in `v2/status-mark.tsx`)
- **Params:** `state: Done | Working | Todo | Attention`, `contentDescription: String`
- **Visuals:** `Done` = `brandTint` circle + `brand` check (pops in `510ms`, never mirrors); `Working` = `brand` spinner; `Todo` = `22.dp` circle with `2.dp` `lineStrong` border; `Attention` = amber `attention` `8.dp` tile + white alert glyph.

### 3.4 `FiveHrNumberTiles` (Web: `NumberTiles` in `v2/number-tiles.tsx`, `StatCard`)
- **Params:** `tiles: List<NumberTileData>` (2 to 4 items), `contentDescription?`
- **Visuals:** Single white `FiveHrCard` with `1.dp` `line` dividers (no nested boxes; 4 tiles wrap 2x2 on narrow phones). `14sp` `textQuiet` label + `26sp` bold tabular `metricNumber` (`0-9`) + optional `24.dp` `brand` icon.

### 3.5 `FiveHrMessage` & `FiveHrActionMessage` (Web: `Message`, `ActionMessage` in `v2/`)
- **Params:** `tone: Info | Attention | Failed`, `title`, `body?`, `icon?`, `onWhiteSurface = false`, `actionLabel?`, `onAction?`
- **Visuals:** `20.dp` radius row (`#FFFFFF` on page, `#F2F2F7` when `onWhiteSurface`), `30.dp` solid icon tile (`brand`/`attention`/`failed`), `16sp` bold `ink` title, `14sp` `textQuiet` body. Never used for success. `Failed` announces assertively.

---

## 4. Controls, Forms & Selection

### 4.1 `FiveHrTextField`, `FiveHrTextareaField`, `FiveHrSearchField` (Web: `product/form.tsx`, `SearchField`)
- **Params:** `label`, `value`, `onValueChange`, `placeholder?`, `hint?`, `error?`, `leadingIcon?`, `trailingContent?`, `enabled = true`, `singleLine = true`, `keyboardOptions`, `keyboardActions`
- **Visuals:** Label above (`14sp` bold `text`), `48.dp` min height field (`12.dp` radius, `#FFFFFF` fill, `1.dp` `lineStrong` border, `>= 16sp` input text), hint under (`14sp` `textQuiet`), error under in `failed` with `16.dp` alert icon after blur/submit. **One focus outline only:** `2.dp` `brand` border (`failed` when invalid); grouped inputs (Search, Dina composer) draw focus on the outer wrapper, never the inner editor.
- **Android & RTL:** Uses `Modifier.imePadding()`, never forces blur or custom keyboard-height math. Start-aligned label and cursor follow `LocalLayoutDirection`.

### 4.2 `FiveHrSelectField` & `FiveHrCombobox` (Web: `SelectField`, `Combobox` in `product/`)
- **Params:** `label`, `selectedOption`, `options`, `onSelect`, `searchable = false`, `hint?`, `error?`, `enabled = true`
- **Android adaptation:** Renders as a `48.dp` outlined field with trailing chevron; tapping opens a native `FiveHrBottomSheet` with searchable `LazyColumn` (48dp rows, selected row tinted `brandTint` + check mark) rather than a cramped web dropdown.

### 4.3 `FiveHrSwitch` (Web: `Toggle` in `primitives.tsx`, Settings V85)
- **Params:** `checked: Boolean`, `onCheckedChange: (Boolean) -> Unit`, `enabled = true`, `contentDescription?`
- **Visuals:** Exact Settings V85 geometry: `52.dp x 32.dp` pill track (`switchOffTrack` `#CFD5E6` OFF, `brand` `#0011A8` ON), `24.dp` white knob with `4.dp` track padding and `20.dp` travel (`200ms` `easeSwitch`). Padded vertically to `48.dp` touch target. Applies immediately (no Save button).
- **RTL:** Knob travels toward start edge when ON in RTL (mirrors automatically).

### 4.4 `FiveHrSegmentedControl` (Web: `Segmented`, `Segment`, `SlidingPills`)
- **Params:** `options: List<SegmentOption<T>>`, `selected: T`, `onSelect: (T) -> Unit`, `scrollable = false`
- **Visuals:** White pill track (`CircleShape`) with `1.5.dp` `feedbackLine` (`#E3E8F5`) inset border and `5.dp` padding. Active `brand` pill thumb glides to selected option over `460ms` with `easeSpring` overshoot (disabled in reduced motion). Active text white, inactive `ink` (`14sp` bold). Each segment `>= 48.dp` touch height.
- **RTL:** Thumb slides smoothly across logical RTL coordinates.

### 4.5 `FiveHrTabs` & `FiveHrPillTabs` (Web: `Tabs`, `PillTabs`)
- **Params:** `tabs: List<TabItem>` (`id`, `label`, `badgeCount?`, `disabledReason?`), `selectedId`, `onSelect`
- **Visuals:** Horizontal scrollable strip, `48.dp` tab height, `1.dp` bottom `line` border. Selected tab: `brand` label + `2.dp` `brand` underline + `Blue100`/`Blue700` badge pill. Disabled tabs remain focusable and display `disabledReason` below the strip.

### 4.6 `FiveHrFilterChip` & `FiveHrStatusDot` (Web: `AIChip`, `Badge`, `.v-ppl-chip`)
- **Filter/Suggestion Chip:** `CircleShape`, `48.dp` touch target (`36.dp` visual height), `1.dp` `lineStrong` border, white surface. Selected: `brand` fill + white text (or `brandTint` + `brand` for Dina suggestion chips). Used ONLY for filters, live checks, and chat suggested replies.
- **Status Dot + Word:** `8.dp` circle (`done`/`attention`/`failed`/`textQuiet`) + `14sp` bold word. Used for statuses in lists (never pills for row statuses).

---

## 5. Overlays, Sheets & Confirmations

### 5.1 `FiveHrBottomSheet` (Web: `Overlay` / `Sheet` / `Drawer` in `overlay.tsx`)
- **Params:** `onDismissRequest`, `sheetState`, `title`, `subtitle?`, `pending = false`, `footer: (@Composable RowScope.() -> Unit)? = null`, `content`
- **Android mapping:** Replaces web `Drawer` and `Sheet` on phones using Material 3 `ModalBottomSheet`. White `#FFFFFF` surface (`surfaceTint = Transparent`), `28.dp` top corners (`bottomSheet`), `38.dp x 4.dp` `Neutral200` drag handle, `scrimOverlay` backdrop, `WindowInsets.navigationBars` + `imePadding()`. While `pending = true`, displays a `3.dp` `brand` pulsing bar at the top and blocks swipe/back dismiss.

### 5.2 `FiveHrInlineConfirm` (Web: `InlineConfirm` in `v2/inline-confirm.tsx`)
- **Params:** `triggerLabel`, `question`, `confirmLabel`, `cancelLabel`, `onConfirm: suspend () -> Unit`, `disabled = false`
- **Visuals:** For everyday single-item actions (cancel leave, remove from run, delete doc). Trigger is red text on `failedTint`. Tapping expands inline beneath the row with the one-sentence question and red `confirmLabel` + safe `cancelLabel` side-by-side (`48.dp` height). Focus moves to safe button. Never covers the page.

### 5.3 `FiveHrAlertDialog` & `FiveHrCriticalConfirm` (Web: `ConfirmDialog`, `CriticalConfirm`)
- **Params:** `title`, `question`, `confirmLabel`, `cancelLabel`, `destructive = false`, `requireTypedPhrase: String? = null`, `pending = false`, `onConfirm`, `onDismiss`
- **Visuals:** For rare, big, permanent actions (approve & pay payroll, send payslips to all, remove access, delete company). Centred Apple-style card (`28.dp` radius, Level 3 shadow, `scrimLight` backdrop), one-line question, two text buttons (safe + action). `CriticalConfirm` adds explicit confirmation gate so permanent actions never fire on one tap.

### 5.4 `FiveHrOverflowMenu` (Web: `more-menu.tsx`)
- **Params:** `items: List<MenuActionItem>` (`label`, `icon?`, `destructive = false`, `disabledReason?`, `onClick`)
- **Android mapping:** `DropdownMenu` (Level 3 shadow, `12.dp` radius, white surface, `48.dp` row height) or `FiveHrBottomSheet` for 4+ actions on phone. Destructive items always red and placed LAST.

---

## 6. Feedback, Toasts & Progress

### 6.1 `FiveHrToastHost` (Web: `ToastHost` in `toast.tsx`, `shared-toasts.css`)
- **Params:** `hostState: FiveHrToastHostState` (`title`, `body?`, `tone: Default | Danger`, `actionLabel?`, `onAction?`, `undoDurationMs = 4000L`)
- **Visuals:** Single white rounded card (`20.dp` radius, `1.dp` `line` border, Level 2 shadow, min height `60.dp`) anchored bottom-centre ABOVE `FiveHrBottomBar` + `navigationBars`. `32.dp` circular icon (`brand` or `failed`), `14sp` bold title, optional `12.5sp` body, max ONE action/Undo button (`48.dp` tap box). Undo toasts show a `2.dp` draining `brand` progress bar at the bottom edge (mirrors origin in RTL). Never use toasts for persistent errors — keep errors beside the affected field/record.

### 6.2 `FiveHrWizardStepper` & `FiveHrFillBar` (Web: `WizardStepper`, `Stepper`, `Bar`)
- **WizardStepper params:** `steps: List<WizardStep>` (`label`, `state: Done | Current | Todo | Blocked`, `reason?`), `caption: String` (`Step 2 of 4`)
- **Visuals:** `6.dp` pill progress track (`Neutral75`) with `brand` fill (scales from start edge in LTR/RTL) + numbered/checked step dots (`Done` green `#1F9D55`, `Current` `brand` with `Blue100` ring, `Blocked` `attentionTint` + `attentionInk`). `FillBar` shows `3 of 5` only for real measured work.

### 6.3 `FiveHrSkeleton` (Web: `Skeleton` in `primitives.tsx`)
- **Visuals:** `brandTint` (`#EEF0FC`) rounded shapes matching the real layout geometry, pulsing opacity `1.0f <-> 0.5f` over `2000ms` (`easePulse`). No shimmer sweep. Static `brandTint` under reduced motion.

---

## 7. Required State Panels & Access Control

### 7.1 `FiveHrStatePanel` (Web: `LoadingState`, `EmptyState`, `ZeroState`, `PartialState`, `ErrorState`, `DeniedState` in `states.tsx`)
- **Never collapse these six states:**
  - `Loading`: real-layout `FiveHrSkeleton` + polite announcement.
  - `Empty`: neutral `Neutral75` `48.dp` rounded-square icon (`12.dp` radius), what is missing + ONE primary button.
  - `Zero`: neutral icon (a real zero is an answer, not an error).
  - `Partial`: horizontal white banner above loaded rows with `1.dp` `attentionTint` border, `34.dp` `attentionTint`/`attentionInk` icon, and trailing retry button.
  - `Failed`: `failedTint`/`failedInk` icon, calm words (no error codes/blame) + copyable `monoSmall` detail if helpful + `Try again` button.
  - `Denied`: neutral `Neutral75` icon (permission boundaries are never painted red) + embeds `FiveHrRequestAccess`.

### 7.2 `FiveHrRequestAccess` (Web: `components/access/request-access.tsx`)
- **Params:** `sectionKey: String`, `grantors: List<AccessGrantor>`, `pendingRequest: AccessRequest?`, `onSubmitRequest: suspend (reason: String?) -> Unit`
- **Rules:** The ONE shared access-request control across the entire app. Names ONLY the real grantors returned by the server (for HR member: Owner; for employee: Owner + permitted HR). Shows one `Request access` button -> opens `FiveHrAlertDialog` / `FiveHrBottomSheet` with optional one-line reason -> shows a calm pending sentence once submitted. Renders nothing if `grantors` is empty. Never draw a second ask.

---

## 8. People, Search & Dina Components

### 8.1 `FiveHrAvatar` (Web: `Avatar` in `primitives.tsx`)
- **Params:** `name: String`, `photoUrl: String? = null`, `size: Dp = 40.dp`
- **Visuals:** Circular photo or deterministic initials on soft name-derived tint (`avTint`). Never mirrored in RTL.

### 8.2 `FiveHrDinaPortrait` (Web: `public/onboarding/dina-guide.webp`)
- **Params:** `size: Dp` (`DinaMenu = 30.dp`, `DinaChat = 32.dp`, `DinaHero = 64.dp`, `DinaWelcome = 84.dp`)
- **Visuals:** Circular portrait with `2.dp` white border. Never substitute a letter, emoji, or robot icon. Half-body poses appear at most once on welcome/empty/progress/done screens on a soft lavender panel — never on payroll errors, deletions, money confirmations, tables, alerts, or forms.

### 8.3 `FiveHrCommandSearch` (Web: `CommandPalette` in `command-palette.tsx`)
- **Android mapping:** Full-screen modal sheet / search overlay triggered from TopBar search icon (`48.dp`), pinned `52.dp` search field at top, `LazyColumn` of grouped results (`52.dp` rows, `32.dp` `Neutral75` icon tile, mirrored end chevron), `imePadding()` so keyboard never hides results.

### 8.4 `FiveHrDataSurface` (Web: `DataSurface` / `DataTable` in `product/data-surface.tsx`)
- **Android mapping:** On phones, tables become `FiveHrGroupedList` cards (DESIGN.md: `On phone a table becomes a grouped list`). Only genuinely 2D grids (e.g. payroll worksheet breakdown) scroll horizontally inside a `FiveHrCard` with sticky start column, start-aligned labels, and end-aligned tabular numbers.
