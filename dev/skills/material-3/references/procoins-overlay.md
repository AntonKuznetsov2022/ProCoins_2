# Project overlay — ProCoins 2

Project-specific binding for the `material-3` skill. The generic MD3 guidance stays useful for
*what* a Material surface should be; this file records *what this app already decided*.

**Precedence:** `AGENTS.md` §5–§6 and `Theme.kt` / `dimens.xml` / `Type.kt` → this overlay →
the skill. A number in this file that disagrees with those is obsolete; do not "fix" the app
back to it. When the skill recommends something the overlay contradicts, the skill is wrong
for this project.

## Identity and stack

`ru.procoins.reborn` · modules `:app` and `:baselineprofile` · 12 screens · Compose BOM 2026.09.00 ·
minSdk 26 / targetSdk 37 · JDK 17 · manual `AppContainer` DI · Room is the source of truth ·
UI shape is MVI (`UiState` / `UiEvent` / `UiEffect`). Palette is «Пульс», not the retired teal seeds.

## What this project deliberately does NOT take from the skill

| Skill guidance | What ProCoins 2 does instead | Why |
|---|---|---|
| Dynamic color — `dynamicLightColorScheme` / `dynamicDarkColorScheme` on API 31+ | Static «Пульс» in `Theme.kt`: primary and neutrals Fidelity from `#FF692D`; secondary from `#FFD7C4` (chroma 16); tertiary from `#00A2C7` (chroma 24); error from `#CE2C31` (chroma 84). Teal seeds `#005C55` / `#005F29` / `#FCFCFF` are retired | AGENTS.md §6. Hex is never hand-tuned. Dynamic color would wipe the income/expense roles |
| `MaterialTheme.typography` in screens | `AppType` slots only | AGENTS.md §6; `MaterialTheme.typography` has **0** usages in `ui/` |
| 15-role MD3 type scale, 3 sizes per role | 6 sizes in 8 slots (BRD-05), absorbed slots repeat the winner | AGENTS.md §6, `Type.kt` KDoc |
| 8dp spacing system from I/O 2026 | `dimens.xml` (D3′): gutter 16, card 20, row/field/button 14, button 52, top bar 56, progress 5, toolbar corner 32, FAB corner 20 | AGENTS.md §6 — geometry follows the agreed «Пульс» prototype, not the spec grid |
| Non-linear font scaling up to 200% | `fontScale = 1f` forced in `MainActivity.attachBaseContext` | AGENTS.md §5 and §11.8 — screens are validated at the token scale, not at 130% |
| M3 Expressive as a full re-skin — XS–XL buttons, shape morphing, floating toolbars | Adopted as **core only**: `MaterialExpressiveTheme` + `MotionScheme.expressive()`, `LoadingIndicator`, connected `ToggleButton` row for the kind switch | Variant B (2026-11-06): springs and the components that beat our own, while the 40 dp rhythm and the 6-size type scale stay |
| Foldables, watches, XR, large-window max-width, navigation rail | Phone-only layouts, docked toolbar at the bottom | The product is a phone client; rail/tablet layouts are out of scope |
| Flutter and `@material/web` sections | Out of scope | Compose is the only stack (§1, §5) |

## Color roles

All 48 `ColorScheme` roles are set in `ui/theme/Theme.kt`; an unset role silently falls back to
the purple baseline. Consume roles, never `Color(0x…)` outside `Theme.kt`.

| MD3 role | Rule in this project |
|---|---|
| `primary` | thin graphics (progress, rings, bars); text links and accent icons on light. Not income |
| `primaryContainer` / `onPrimaryContainer` | brand fills: CTA, FAB, selected chips. Not text or a small icon on a light surface, and not white text on the container |
| `AppColors.success` | income amounts and the lock-success animation (D1′) |
| `error` / `errorContainer` | expense, overspend, errors, deletion |
| `tertiary` | cyan decoration only (D2). Never for money |
| `secondary` / `secondaryContainer` | recessive accents only |
| `surface` | screen and `Scaffold` background |
| `surfaceContainerLowest` | `AppCard` fill — not the M3 default `surfaceContainerHighest` |
| `surfaceContainerLow` | field fill (`AppFieldBox`), unselected filter chip |
| `surfaceContainer` / `surfaceContainerHigh` | disabled field / date-picker surface |
| `onSurfaceVariant` | secondary text (subtitles, meta, empty states) |
| `outline` / `outlineVariant` | field border (`field_border_width`) / dividers |
| `inverseSurface` / `inverseOnSurface` | snackbars and inverse chrome |

Two deliberate departures from M3 defaults, both documented in KDoc — do not "fix" them:

- `AppCard` uses `surfaceContainerLowest`, `elevation = 0`, no border. M3's
  `surfaceContainerHighest` + tonal elevation reads as a dirty plate on this cold surface.
- Bottom navigation is a **floating toolbar**: `HorizontalFloatingToolbar` (M3 Expressive)
  with icon-only destinations and a `secondaryContainer` pill on the active one, plus a plain
  `FloatingActionButton` beside it that opens the transaction form. The shell owns both and
  centers the pair; the toolbar's height and 8 dp corner mirror the FAB, so the two read as one
  cluster. A 12 dp shadow plus a hairline border keep the pill legible over the text that
  scrolls underneath it; in dark theme the container lifts to `surfaceContainerHigh` and the
  border uses `outline` instead of `outlineVariant`, because a shadow alone disappears on a dark
  background. The FAB is present on every tab. Screens no longer pass `floatingActionButton`.
  There is deliberately no FAB menu: M3 forbids pairing a FAB menu with a toolbar/navigation
  rail, and the form already carries the receipt scan plus the income/expense/transfer switch.
  `NavigationBar`, `DockedToolbar` and the old expanding FAB menu are gone.

## Type: MD3 slot → `AppType`

`Type.kt` is the only place with `fontSize`, `FontWeight`, `FontFamily`. Screens take a slot from
`AppType`; `copy(weight = …)` in a screen is the same violation.

| MD3 slot (size) | `AppType` slot | Used for |
|---|---|---|
| `displayLarge` 40 | — (no slot exposed) | not used by any screen |
| `displaySmall` 24 | `amountPrimary` | hero balance, period total |
| `headlineMedium` 20 | `amountField` | amount inside the form field |
| `titleLarge` 16 Bold | `amountEmphasis`, `dialogTitle`, `dialogButton` | accent figure, dialog title and its buttons |
| `titleLarge` 16 Medium | — (no plain slot; every exposed slot takes the Bold copy) | — |
| `bodyLarge` 14 | `body`, `cardHeader`, `field`, `bodyEmphasis` (Medium), `amountRow` (Medium) | body text, field value, row amount |
| `bodySmall` 12 | `supporting` | second line under a title |
| `labelLarge` 12 Bold | `cta` | button and text-action label (caps at render) |
| `labelMedium` 12 Medium + 0.2 | `sectionHeader`, `meta`, `metaNumeric`, `fieldLabel` (lineHeight 12) | section headers, meta labels, chrome numbers, field labels |

Caps are applied at render, not baked into the style; `tnum` (tabular numbers) is already in the
relevant styles — do not re-apply `fontFeatureSettings` per screen.

## Shape and elevation

| MD3 corner | Project value |
|---|---|
| `full` (pill) | chips only — `chip_corner` 16, stock `FilterChip` at its spec height 32 |
| `medium` 12 | cards — `card_corner` |
| `small` 8 | row, field, button — `radius_md` (`row_corner`, `field_corner`, `button_corner`) |
| `extra-large` 28 | dialogs and sheets — M3 default `shapes.extraLarge`, no `dimens` entry |

Buttons are **not** stadium-shaped: `AppButton` is 40 high with corner 8. Elevation is 0 across
the app; depth is expressed by surface colour, never by shadow or tonal overlay.

## Components: MD3 need → project component

Reach for these before any raw M3 widget; a third copy of the same layout is forbidden (§9).

| MD3 need | Project component | File |
|---|---|---|
| `Scaffold` + top app bar + snackbar + FAB + insets | `AppScreenScaffold` | `ui/components/AppScreenScaffold.kt` |
| Bottom navigation | `MainScaffold` → `HorizontalFloatingToolbar` + add FAB | `ui/navigation/AppNav.kt` |
| Card (filled / outlined / elevated) | `AppCard` | `ui/components/AppComponents.kt` |
| Filled / outlined / text button | `AppButton` / `AppOutlinedButton` / `AppTextButton` | `ui/components/AppButtons.kt` |
| Text field (filled / outlined) | `AppTextField` + `AppFieldBox` + `FieldLabel` | `ui/components/AppFields.kt` |
| Exposed dropdown | `AppSelectField` | `ui/components/AppFields.kt` |
| Search field (expressive pill) | `AppSearchField` | `ui/components/AppSearchField.kt` |
| Switch row | `AppSwitchRow` | `ui/components/AppComponents.kt` |
| Dialog | `AppConfirmDialog` | `ui/components/AppConfirmDialog.kt` |
| Snackbar | `snackbarHostState` passed into `AppScreenScaffold` | — |
| FAB / FAB menu | `AddTransactionFabMenu` (item 56, close icon 20) | `ui/components/AddTransactionFabMenu.kt` |
| Section header / month switcher | `SectionHeader` / `MonthSwitcher` | `ui/components/AppComponents.kt` |
| Key–value row, avatar, colour dot | `KeyValueRow`, `TransactionAvatar`, `CategoryColorDot` | `ui/components/AppComponents.kt` |
| Divider | `AppDivider` | `ui/components/AppComponents.kt` |
| Swipe actions on a row | `SwipeActionRow` | `ui/components/SwipeActionRow.kt` |
| Tag picker | `TagPickerField` | `ui/components/TagPickerField.kt` |
| Empty / error / loading | `EmptyState` / `ErrorState` / `LoadingState` | `ui/components/` |
| PIN keypad and lock layout | `PinKeypad`, `PinDots`, `PinScreenLayout` | `ui/components/` |

Stock M3 widgets are used directly only where the spec value is the answer and no project
wrapper exists — keep them token-overridden from `dimens.xml`:

- `FilterChip` (kind filter in transactions, theme choice in settings, period in analytics) — spec
  height 32, only the pill corner is overridden; unselected `surfaceContainerLow` /
  `onSurfaceVariant`, selected `primary` / `onPrimary`.
- `DatePicker` inside `CompactDatePickerDialog` — `usePlatformDefaultWidth = false`, surface
  `surfaceContainerHigh`, width `date_picker_width` 360; the stock ~320 dialog clips the Sunday
  column.
- `SingleChoiceSegmentedButtonRow` / `SegmentedButton` — kind switch in the transaction form.
- `Snackbar`, `TopAppBar`, `NavigationBar`, `Card`, `Button` primitives — always behind the `App*`
  wrappers in a screen.

## Geometry

`dimens.xml` is the only source of sizes; inline `.dp` in a screen is forbidden except `0.dp`.

| Role | Value |
|---|---|
| `screen_padding_horizontal` / `_top` / `_bottom` / `_bottom_fab` | 13 / 8 / 24 / 80 |
| `space_xs…space_2xl` | 4, 8, 12, 16, 20, 24 |
| `card_corner` / `card_padding_horizontal` / `_vertical` | 12 / 14 / 12 |
| `row_corner` / `row_padding_horizontal` / `_vertical` | 8 / 12 / 9 |
| `field_height` / `field_corner` / `field_border_width` / `field_padding_horizontal` / `field_label_gap` | 40 / 8 / 1 / 12 / 4 |
| `button_height` / `button_corner` | 40 / 8 |
| `chip_corner` / `date_picker_width` / `fab_menu_item_height` | 16 / 360 / 56 |

The field label sits **above** the border with a 4 gap — this is not the M3 floating label, and the
40dp field does not grow when it is focused.

## Behaviour and accessibility

- Touch targets ≥ 48×48. One recorded exception: `AppButton` / `AppOutlinedButton` / `AppTextButton`
  remove M3's `minimumInteractiveComponentSize` halo and set 40 explicitly, so the form rhythm
  counts real 40s — deliberate KDoc'd behaviour, not a bug. Everything that is *only* an icon uses
  `touch_target` (48): the password-visibility toggle is a 48×40 box around a 20 icon, because a
  48×48 `IconButton` would grow the 40-high field.
- Every icon button carries `contentDescription`; an error is shown as text, never by colour alone;
  progress is duplicated by a caption.
- Edge-to-edge is mandatory: `enableEdgeToEdge` plus
  `window.isNavigationBarContrastEnforced = false` (API 29+), bottom inset from `dimens.xml`.
- `AppScreenScaffold` excludes the IME from `contentWindowInsets`; screens with input apply
  `Modifier.imePadding()` on the scroll themselves, otherwise Scaffold and the modifier sum into an
  empty gap the height of the keyboard.

## Text and state

- All user-visible text lives in `strings.xml` and is read with `stringResource`; literals in
  `Text("…")` are forbidden except separators (`·`, `›`).
- Text that comes from a ViewModel is `UiText` (`Res` / `Str`); server text is never shown.
- MVI is the UI shape: one sealed `UiState` per screen, one `handleEvent`, effects through
  `UiEffect` + `CollectUiEffects`; `CancellationException` is rethrown; `MutableStateFlow` stays
  private.

## Accepted exceptions (recorded, not defects)

An MD3 audit will keep flagging these; they are decisions, and re-flagging them is noise.

| Where | What deviates | Why it stays |
|---|---|---|
| `ui/components/QrScanDialog.kt` | `Color.Black` scrim and `Color.White` controls on the camera preview | The preview is not a themed surface: M3 has no `onScrim` role, and the overlay is always dark regardless of theme (it wraps the content in `ProCoinsTheme(darkTheme = true)`). Tokenising it would invent roles the theme does not own |
| `TransactionFormScreen.kt` `KindSwitcher` | `SegmentedButton(icon = {})` — no checkmark on the selected segment | The check stole width from the label and shifted it off-centre; selection is carried by the fill and by the component's own `selected` semantics |
| `AddTransactionFabMenu.kt`, `QrScanDialog.kt`, `AppNav.kt` | Hard-coded durations (200 ms menu, 2200 ms scan line, tab fade) instead of `MotionScheme` specs | The theme itself is expressive (`MotionScheme.expressive()`); these three are bespoke choreography — the FAB menu is a hand-built overlay, the scan line is a camera artefact |
| `ui/screens/*` | Single-column layout, no window size classes, no navigation rail | Phone-only product scope (AGENTS.md §1). Adding adaptivity is a separate feature, not a token fix |
| `QrScanDialog.kt` `ScannerTopBar` | Raw `TopAppBar` outside `AppScreenScaffold`, accent `primaryFixed` | The scanner is a dark camera overlay, not a themed screen surface; the shell scaffold's insets and colours do not apply there |
| `LoginScreen.kt` Google-accounts dialog | Raw `TextButton` per account, `AppType.body`, no caps | `AppTextButton` is a CTA (caps, `cta` slot); an email list is body content, not a call to action |
| `AppButtons.kt` | 40 dp visual height instead of 48 | See the touch-target note above: the form rhythm is built on 40s, and the halo removal is documented in the KDoc |

## Running an MD3 audit here

The skill's audit procedure, localized:

1. `Color(0x` appears in `ui/theme/Theme.kt` only — anywhere else is a critical finding.
2. `MaterialTheme.typography` in `ui/screens` or `ui/components` — must be zero.
3. Inline `.dp` outside `dimens.xml` — only `0.dp` is allowed.
4. Literals in `Text("…")` — only separators.
5. Stock M3 widgets outside the allowed list above — replace with the `App*` component or justify.
6. Finish with the project gates, not with the skill's 0–100 score:
   `./gradlew checkRules` или `dev/tools/check-rules.sh` (0 violations),
   на Windows — `.\dev\tools\check-rules.ps1`,
   then `:app:assembleDebug`, `:app:testDebugUnitTest`, `:app:lintDebug`.

## Traps

- Do not turn on dynamic color "as the spec says" — it breaks §6 and the D1 semantics.
- Do not replace elevation 0 with tonal elevation, or `surfaceContainerLowest` with
  `surfaceContainerHighest`.
- Do not change the button corner from 8 to a pill, and do not re-apply the 48dp halo.
- Do not "repair" `fontScale = 1`.
- Do not copy the skill's web or Flutter recipes into this repo, and do not pull Expressive APIs
  without a separate version-upgrade task.

Coding and architecture rules live in the sibling skill `dev/skills/android-kotlin` — this file
answers *what the UI should look like*, that skill answers *how the code is written*.
