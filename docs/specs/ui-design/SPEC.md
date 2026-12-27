# App-wide UI design spec

Scope: the look, structure and wording of every user-facing surface of the haziaferi/syncthing-fork-fork build of Syncthing-Fork: app screens, dialogs, the notification, Quick Settings tiles, the home-screen widget and launcher shortcuts.

History: `SPEC-history.md`, one line per change. It is never a source of current rules.

Kinds: O owner rule · D decided · I inherited · A assumed · Q open.

## Rule index

| ID | Name | Section |
|---|---|---|
| D-R01 | Jobs and how often | 1. Purpose and jobs |
| D-R02 | Scope of the design pass | 1. Purpose and jobs |
| D-R03 | Purpose profile and registers | 1. Purpose and jobs |
| D-R04 | Colour source | 2. Tokens and theme |
| D-R05 | Brand palette | 2. Tokens and theme |
| D-R06 | Status shown by more than colour | 2. Tokens and theme |
| D-R07 | Typography | 2. Tokens and theme |
| D-R08 | Shape | 2. Tokens and theme |
| D-R09 | Density | 2. Tokens and theme |
| D-R10 | One token set for both stacks | 2. Tokens and theme |
| D-R11 | Icons | 2. Tokens and theme |
| D-R12 | Main navigation | 3. Navigation and structure |
| D-R13 | Top bars | 3. Navigation and structure |
| D-R14 | Dialogs | 3. Navigation and structure |
| D-R15 | Settings root order | 3. Navigation and structure |
| D-R16 | Per-folder and per-device run conditions | 3. Navigation and structure |
| D-R42 | Screen-by-screen allocation | 3. Navigation and structure |
| D-R44 | Asking again for a permission | 3. Navigation and structure |
| D-R41 | Fork-owned strings and themes | 4. Wording |
| D-R17 | Wording style | 4. Wording |
| D-R18 | Terms | 4. Wording |
| D-R19 | Paths and long values | 4. Wording |
| D-R20 | Run-state words | 4. Wording |
| D-R21 | Reasons | 4. Wording |
| D-R22 | Help for beginners | 4. Wording |
| D-R23 | Status destination | 5. Status and glance surfaces |
| D-R24 | Persistent notification | 5. Status and glance surfaces |
| D-R25 | State button | 5. Status and glance surfaces |
| D-R26 | Home-screen widget | 5. Status and glance surfaces |
| D-R27 | Launcher shortcuts | 5. Status and glance surfaces |
| D-R43 | Live state on the Run conditions screen | 5. Status and glance surfaces |
| D-R28 | Backup screen layout | 6. Backup and restore screen |
| D-R29 | Automatic backup status | 6. Backup and restore screen |
| D-R30 | Backup failure row | 6. Backup and restore screen |
| D-R31 | Restore list and dialogs | 6. Backup and restore screen |
| D-R32 | Manual export and import feedback | 6. Backup and restore screen |
| D-R33 | Backup password dialog | 6. Backup and restore screen |
| D-R34 | Backup on Status and in the notification | 6. Backup and restore screen |
| D-R35 | Changes to other specs | 6. Backup and restore screen |
| D-R36 | Floors and targets | 7. Accessibility and TV |
| D-R37 | TV parity | 7. Accessibility and TV |
| D-R38 | Test plan | 8. Test plan |
| D-R39 | Web GUI content | Out of scope |
| D-R40 | Restore during onboarding | Out of scope |

## Glossary

| Term | Meaning |
|---|---|
| glance surface | a surface read in seconds without opening the app: the persistent notification, the Quick Settings tiles, the widget and the launcher shortcuts |
| run state | what Syncthing is doing as the user sees it, one of the words in R20 |
| reason | one sentence from the run-decision explanation (run-conditions R10), in a short form for glance surfaces and a long form for Status |
| fault | a stop or failure the user did not choose and that needs an action, as opposed to a pause caused by the user's own run conditions |
| brand palette | the fitted colour roles in R05, the default scheme on every Android version |
| wallpaper colours | Material You colours built from the wallpaper's source colour (R04) |
| density | Standard or Compact row spacing (R09) |
| Status destination | the first item of the main navigation bar (R12), which shows the run state, its reasons and faults |
| backup screen | the Settings screen "Backup and restore" (R28), formerly "Import and Export" |
| direction file | `docs/specs/ui-design/direction.md`, the owner's design rulings and the palette record |
| purpose map | `docs/specs/ui-design/purpose-map.md`, the purpose profile and its axes |

## 1. Purpose and jobs

Before this spec the app had grown two visual systems: Compose screens on Material 3 with dynamic colour (or stock purple below Android 12), and older XML screens on AppCompat with a light blue and amber palette. Words, case and terms drifted between screens. The run decision was explained only on one tab. This spec gives the whole app one direction, built from the owner's rulings in the direction file and the purpose map, and fixes the layout and wording of the automatic-backup controls and of the widget and shortcuts.

### D-R01 · Jobs and how often

**Rule:** The design serves the jobs below, weighted by how often each is done. The glance surfaces lead; the app itself serves a check and a fix.

**Values:**

| Job | Surface | How often |
|---|---|---|
| As a user, I see whether Syncthing is syncing, and if not, why | notification, tiles, widget | several times a day |
| As a user, I make it run at once, pause it, or hand it back to my rules | widget, tiles, shortcuts, Status | a few times a week |
| As a user, I check folders and devices and fix a stuck one | Status, Folders, Devices | weekly or bi-monthly |
| As a user, I connect a device or share a folder | Folder and Device editors, QR scanner | once per device or folder |
| As a user, I set when Syncthing runs | Settings, Run conditions | rarely, then tuning |
| As a user, I keep a backup of my setup and restore it on a new phone | backup screen | set once; restore once per phone |
| As a user, I find out what went wrong | Log, Troubleshooting, Web GUI | rarely |

**Evidence:** The owner's answers, 2026-11-25: glance several times a day, app opened "weekly or bi-monthly", overrides a few times a week. Modules and their axes: purpose map.

**Acceptance:** none: the jobs are checked through the rules that serve them.

**Since:** 2026-11-25 · owner · agreed rewording

### D-R02 · Scope of the design pass

**Rule:** This spec settles direction, structure and wording for every user-facing surface. Implementation plans build it screen by screen. No screen is rebuilt for looks alone: an XML screen takes the bridge theme (R10) at once and its full layout when it is next reworked.

**Why:** The owner asked for one app-wide design rather than single-screen placements, and for no rewrite that only changes looks.

**Acceptance:** none: a scope and working-practice decision.

**Since:** 2026-11-25 · owner · agreed rewording

### D-R03 · Purpose profile and registers

**Rule:** Each surface takes the tone of its module in the purpose map. A pause caused by the user's own run conditions uses the calm register. A fault uses the triggered register: the error role, an icon and an action.

**Values:**

| Module | Tone (0 calm, 1 urgent) | Triggered state |
|---|---|---|
| Glance status | 0.25 | 0.7 on a fault |
| Run control | 0.4 | none |
| Folders and devices | 0.5 | 0.75 on a folder error |
| Safety net (backup) | 0.15 | 0.6 after 7 days without a good backup |
| First run | 0.2 | none |
| Setup, settings, diagnostics, capture | exempt | none |

**Evidence:** Purpose map, owner answers of 2026-11-25. The purpose-integrity check passed: the calm register reports the user's own rule and hides no fault.

**Acceptance:** On every glance surface and on Status, a pause by the user's rules shows no error or warning colour, and a fault shows the error role with an icon and an action.

**Since:** 2026-11-25 · owner · agreed rewording

## 2. Tokens and theme

### D-R04 · Colour source

**Rule:** The brand palette (R05), light or dark following the system theme, is the default on every Android version. On Android 12 and later, a "Use wallpaper colours" switch in User interface settings replaces it with wallpaper colours. The app builds that scheme itself from the wallpaper's source colour with Material Color Utilities at contrast level 0.5, or 1.0 when the system asks for high contrast.

**Why:** Wallpaper schemes at the standard level give muted text and primary only 4.5:1; at 0.5 they reach 7:1, the floor the brand palette meets.

**Values:**

| Role | Standard level (0) | Level 0.5 | Level 1.0 |
|---|---|---|---|
| onSurface | 7:1 | 11:1 | 21:1 |
| onSurfaceVariant | 4.5:1 | 7:1 | 11:1 |
| primary | 4.5:1 | 7:1 | 7:1 |
| error | 4.5:1 | 7:1 | 7:1 |
| outline | 3:1 | 4.5:1 | 7:1 |

**Evidence:** Contrast curves from `ColorSpec2021.java` and `ContrastCurve.java` in material-foundation/material-color-utilities (main), read 2026-11-25. `SchemeTonalSpot(Hct, boolean, double contrastLevel)` builds a scheme at a chosen level. The app carries its own copy of Material Color Utilities, vendored from commit 5519f65a77a56bc24de922504efa8e3dfa59d992 (`theme/mcu/README.md`), because no dependency provides it and the copy inside Material Components is internal.

**Acceptance:** A unit test builds the wallpaper scheme from three seeds at level 0.5 and finds onSurfaceVariant, primary and error at 7:1 or more against surface; with the switch off, every screen uses R05's values.

**Not:** Android's own dynamic scheme as default: it gives 4.5:1 for muted text. Stock purple below Android 12, as main had until 2026-11-27.

**Since:** 2026-11-25 · owner · agreed rewording

### D-R05 · Brand palette

**Rule:** The brand palette's roles hold the values below. The full Material 3 scheme (containers, outline) is generated from seed `#0f8ecc` at contrast level 0.5, with these roles and the surface steps pinned over it; the on-container labels and their containers then follow from R36's floors (`ContrastFloors`).

**Values:**

| Role | Light | Ratio | Dark | Ratio | Use |
|---|---|---|---|---|---|
| surface | `#f6fafd` | — | `#0f1416` | — | ground |
| text | `#0b2230` | 15.6:1 | `#dfe8ee` | 14.9:1 | body text |
| primary | `#004872` | 9.2:1 | `#68ccff` | 10.3:1 | buttons, links, the running state; its label 9.7:1 light, 10.3:1 dark; 7.9:1 light, 8.1:1 dark on dialog backgrounds |
| muted | `#3c4b54` | 8.6:1 | `#a8bdc9` | 9.5:1 | secondary text, the paused state |
| warning | `#a47b00` | 3.7:1 | `#ffc107` | 11.4:1 | icons only in light mode |
| error | `#970010` | 8.6:1 | `#ffa197` | 9.5:1 | fault icons and fault text |
| success | `#277c3e` | 4.95:1 | `#38863b` | 4.1:1 | icons only |
| brand mark | `#0f8ecc` | 3.5:1 | `#0f8ecc` | 5.1:1 | the logo only |

| Surface step | Light | Dark | Use |
|---|---|---|---|
| surfaceContainerLowest | `#ffffff` | `#05080b` | |
| surfaceContainerLow | `#f1f4f9` | `#1a1e22` | cards |
| surfaceContainer | `#eaedf2` | `#1f2327` | navigation, menus |
| surfaceContainerHigh | `#e5e8ed` | `#25292d` | dialogs |
| surfaceContainerHighest, surfaceVariant | `#e0e3e8` | `#2a2e32` | fields, chips; muted and error text 7.0:1 here |

**Evidence:** Source: `res/mipmap-xxxhdpi/ic_launcher.png` through `dk extract`, fitted with `dk fit --text-min 7`, checked with `dk fitness` and `dk palette` (fills) on 2026-11-25. Status roles apart under colour-vision simulation: worst CIEDE2000 10.5 light (error and success, deuteranopia), 13.6 dark; floor 10. Harmony: split-complementary, fit 0.80. Record: direction file. Primary moved on 2026-11-26 from `#005b86` / `#39a8e7` (same hue, CIELAB a* b* kept, L* shifted) because text buttons on dialog backgrounds (surfaceContainerHigh) measured 5.4:1 light and 4.8:1 dark on the phones. On 2026-12-02 muted, error, warning, success and the surface steps moved (lightness only, `dk fit`, hue and chroma kept) because muted and error text measured 4.8:1 on dialogs on the phones and 3.6:1 on surfaceVariant in dark: the steps sit closer to surface, so muted text stays apart from body text; was muted `#485861` / `#8ea2ae`, error `#b00014` / `#ff746a`, warning `#b78a00`, success `#247a3c` / `#2e7d32`, steps up to `#cfd2d7` / `#3a3e42`. The light container fills followed from the floor for their white labels: primaryContainer `#397299` → `#215e84`, secondaryContainer `#5e6f7d` → `#4b5b69`, tertiaryContainer `#74678b` → `#5f5376`, errorContainer `#cf2c27` → `#b11315`; in dark they moved less (primaryContainer `#5f96bf` → `#649bc4`, secondaryContainer `#8293a2` → `#8798a7`, tertiaryContainer `#988ab0` → `#9d8fb5`, errorContainer `#ff5449` → `#ff5f53`); dark surfaceVariant `#41474d` → `#2a2e32`.

**Acceptance:** A unit test reads the theme's colour tokens and finds every ratio in the table within 0.05 of the stated value against the surface of its mode, and primary at 7:1 or more on surfaceContainerHigh in both modes.

**Not:** The `#03A9F4` primary with amber accent the app had before: white text on it is 2.6:1.

**Since:** 2026-12-02 · owner · text and status colours and surface steps moved to reach R36 on every container

### D-R06 · Status shown by more than colour

**Rule:** Every state is shown by an icon, its word and a role colour together, and text in a state's colour is used only where that colour clears 7:1. Warning and success colour icons only. On a top bar filled with primary, until R13 replaces it, the icon takes the bar's icon colour instead of the role colour, and its word is its content description.

**Values:**

| State | Icon (`Icons.Outlined`) | Colour role |
|---|---|---|
| running, up to date | `Icons.Outlined.CheckCircle` | primary |
| syncing | `Icons.Outlined.SwapHorizontalCircle` | primary |
| paused by your rules | `Icons.Outlined.PauseCircle` | muted |
| running anyway | `Icons.Outlined.PlayCircle` | primary |
| paused by you | `Icons.Outlined.BackHand` | primary |
| needs attention (an action the user can take, no fault) | `Icons.Outlined.Info` | warning |
| fault | `Icons.Outlined.ErrorOutline` | error |
| starting | `Icons.Outlined.HourglassEmpty` | muted |

**Evidence:** WCAG 2.2 SC 1.4.1. On 2026-11-25 the toolbar dot carried state by colour alone, with no content description (`widget_toolbar.xml`).

**Acceptance:** On each glance surface and Status, every state carries its icon and word, and TalkBack reads the word.

**Not:** One hand for "running anyway" and "paused by you": where no word is drawn, opposite states look the same. `Sync` for syncing: on the Folders toolbar it is the "Rescan all" button in a mirror.

**Since:** 2026-12-26 · owner · an icon of its own for each state; icon colour and word on a bar filled with primary

### D-R07 · Typography

**Rule:** All text uses the system font and Material 3's type scale, in sp. No screen sets its own text size.

**Values:**

| Use | Type style | Size / line |
|---|---|---|
| screen title, large top bar | headlineMedium | 28 / 36 |
| screen title, small top bar | titleLarge | 22 / 28 |
| dialog title | headlineSmall | 24 / 32 |
| row title | bodyLarge | 16 / 24 |
| row summary, description | bodyMedium | 14 / 20 |
| section heading | labelLarge, primary colour | 14 / 20 |
| widget state word | titleSmall | 14 / 20 |
| widget reason | bodySmall | 12 / 16 |

**Evidence:** On 2026-11-25 onboarding overrode `labelLarge` to 18 and 20 sp (`OnboardingScaffold.kt`), and XML layouts used raw 11 to 18 sp.

**Acceptance:** A lint or grep in CI finds no `textSize` literal in layouts and no `fontSize =` override in Compose outside the theme.

**Since:** 2026-11-25 · owner · agreed rewording

### D-R08 · Shape

**Rule:** Shapes follow Material 3's defaults: pill buttons, 12 dp cards, 28 dp dialogs, and the system widget radius for the widget.

**Acceptance:** No component overrides its Material 3 shape outside the theme.

**Since:** 2026-11-25 · owner · agreed rewording

### D-R09 · Density

**Rule:** Lists and settings rows use the Standard density by default. A "Compact" option in User interface settings tightens them. Row height is the text plus the padding below, shared equally above and below.

**Values:**

| Element | Standard | Compact |
|---|---|---|
| row, 1 line of text | text + 24 dp (48 dp) | text + 12 dp (36 dp) |
| row, 2 lines | text + 26 dp (70 dp) | text + 12 dp (56 dp) |
| row, 3 lines | text + 28 dp | text + 14 dp |
| row, 6 lines or more | text + 32 dp | text + 16 dp |
| navigation drawer row (its 24 dp icon is the tallest part) | 24 + 24 dp (48 dp) | 24 + 12 dp (36 dp) |
| section heading, space above its text | 32 dp | 18 dp |
| section heading, space below its text | 16 dp | 8 dp |
| horizontal margin | 16 dp | 16 dp |

**Evidence:** The density rule of the design requirements (text + 24 / 28 / 32 dp, compact 12 / 14 / 16 / 18 dp). Measured on the backup screen mockups, 2026-11-25: heading gaps pass in both densities. The measurements are not in the repository.

**Acceptance:** A Compose test measures a one-line and a two-line settings row in each density and finds the heights in the table within 1 dp.

**Not:** Material 3's 56 dp one-line item as Standard: the owner asked that Standard not be airy.

**Since:** 2026-12-08 · owner · drawer rows follow the density

### D-R10 · One token set for both stacks

**Rule:** Compose and XML screens read the same colour, type and shape tokens. The XML theme extends `Theme.Material3.DayNight` and maps R05's roles, in a fork-owned file (R41); hardcoded colours are replaced by roles.

**Values:**

| Hardcoded on 2026-11-25 | Replaced by |
|---|---|
| status segmented button gradients (`fragment_status.xml:20-27`) | R23's state button |
| toolbar dots `#76ff03`, `#fff103`, `#ffae03` (`widget_toolbar.xml:29-49`) | R06's icons and roles |
| folder and device state text colours (`FoldersAdapter.java:166-232`, `DevicesAdapter.java:132-206`) | R06's roles |
| certificate check colours (`SettingsCustomCertificateScreen.kt`) | success and error roles |
| `@color/primary_dark` backgrounds on XML roots | surface |

**Evidence:** UI audit of 2026-11-25; its notes are not in the repository.

**Acceptance:** `dk audit` over `app/src/main` reports no colour literal outside the theme files.

**Since:** 2026-11-25 · owner · agreed rewording

### D-R11 · Icons

**Rule:** Icons are Material Icons, outlined, from `material-icons-extended`, as vectors; a control focused by D-pad may show its solid form. Emoji and symbol characters never carry meaning in the UI. PNG icons are replaced by vectors when their screen is reworked; the notification icon becomes a vector.

**Evidence:** On 2026-11-25, 148 PNGs beside 46 vectors under `res/drawable*`; emoji in `backup_password_*` strings (`strings.xml:638-642`).

**Acceptance:** A CI check finds no emoji code point in the fork-owned string files (R41), and no screen uses an upstream string that holds one.

**Not:** Material Symbols: adds assets the existing set already covers.

**Since:** 2026-12-26 · owner · solid form for a focused control

## 3. Navigation and structure

### D-R12 · Main navigation

**Rule:** The main screen has a Material 3 navigation bar with Status, Folders and Devices, in that order, Status first; on Android TV it is a navigation rail. The drawer is removed and its items move as the table says.

**Values:**

| Item | New place |
|---|---|
| Show device ID | QR icon in the top bar of every destination |
| Settings | gear icon in the top bar of every destination |
| Recent changes | icon in the Folders top bar |
| Web GUI, Restart, Exit | the top bar's overflow menu |
| Import and Export | Settings, "Backup and restore" (R28) |

**Evidence:** Until this rule is built: drawer over tabs Folders, Devices, Status (`activity_main.xml`, `DrawerFragment.kt`).

**Acceptance:** On a phone the bar shows three items with Status selected at launch; on TV the rail does, and every item is reachable by D-pad.

**Since:** 2026-11-25 · owner · agreed rewording

### D-R13 · Top bars

**Rule:** Each kind of screen uses the top bar the table gives; no top bar is filled with the primary colour. The back control is labelled "Navigate up".

**Why:** On 2026-11-25 three top-bar styles coexisted, and the XML back arrow was labelled "Main Menu" (`SyncthingActivity.java`).

**Values:**

| Screen | Top bar |
|---|---|
| main destinations (Status, Folders, Devices) | small, title and icons (R12) |
| Settings and its subscreens, Licenses, Recent changes | large, collapsing, title and description |
| editors and full-screen dialogs (Folder, Device, Restore a backup) | small, close icon, and a "Save" text button where something is saved |
| Web GUI host | small, back and title |

**Acceptance:** Every screen's bar matches its row; the XML `widget_toolbar` and its hidden status views are gone.

**Since:** 2026-11-25 · owner · agreed rewording

### D-R14 · Dialogs

**Rule:** Confirmations and short inputs are Material 3 dialogs, with any warning above the action it warns about. The confirm button names the action ("Restore", "Delete folder"), with "Cancel" before it. Dialogs implemented as activities (folder type, pull order, versioning) become dialogs or full-screen dialogs when their screen is reworked.

**Evidence:** Three dialog idioms on 2026-11-25: activities with `Theme.Syncthing.Dialog` (`FolderTypeDialogActivity`, `PullOrderDialogActivity`, `VersioningDialogActivity`), AppCompat and Compose dialogs.

**Acceptance:** No new dialog activity is added; every confirm button in `strings.xml` is a verb that names its action.

**Since:** 2026-11-25 · owner · agreed rewording

### D-R15 · Settings root order

**Rule:** The Settings root lists Run conditions, Backup and restore, User interface, Behaviour, Syncthing options, Troubleshooting, Experimental and About, in that order, each with a summary line.

**Why:** Ordered by how often each is opened. Before this rule only Run conditions and Syncthing options had summaries.

**Values:**

| Entry | Summary (`fork_settings_*_summary`) |
|---|---|
| Run conditions | "When Syncthing runs: networks, power and schedule" |
| Backup and restore | "Automatic backup, password and restore" |
| User interface | "Theme, density and colours" |
| Behaviour | "Start at boot, control by other apps, overwriting files" |
| Syncthing options | "Device name, connections and Web GUI"; while Syncthing is not running, "Available while Syncthing runs" (`fork_settings_needs_syncthing`) |
| Troubleshooting | "Log, issue report and database reset" |
| Experimental | "Tor and proxies" |
| About | "Versions, licences and privacy policy" |

**Acceptance:** The root shows the eight entries in this order, each with a summary.

**Not:** The earlier order, with Backup and restore fifth.

**Since:** 2026-12-01 · owner · summaries drafted in the backup-screen plan

### D-R16 · Per-folder and per-device run conditions

**Rule:** The per-folder and per-device run conditions screen names what it edits in its title ("Run conditions: Photos") and lists its items in the order of the app-wide Run conditions screen. The title reads "Run conditions: <name>", where the name is the folder label or device name, and falls back to the id (without its prefix) when no name can be read.

**Evidence:** On 2026-11-25 it never showed the name it reads (`SyncConditionsActivity.java`), and ordered Wi-Fi, selected networks, metered, where the app-wide screen orders Wi-Fi, metered, selected networks.

**Acceptance:** Opening it from a folder named "Photos" shows "Run conditions: Photos", with items in the app-wide order.

**Since:** 2026-12-02 · owner · title falls back to the id

### D-R42 · Screen-by-screen allocation

**Rule:** Before a screen's implementation plan, the screen is examined with visual-craft and design-critique, and every element on it is allocated or re-allocated against this spec. The result is written back here as rules. The allocations below are still open.

**Why:** The owner wants every screen's elements decided with the design skills, not placed one screen at a time without them.

**Values:**

| Screen or element | Open allocation |
|---|---|
| Folders and Devices destinations | where "Add folder", "Add device" and "Rescan all" go |
| Exit floating button (`activity_main.xml:32-44`) | removed or re-placed (Exit is in the overflow menu, R12) |
| Folder and Device editors, with their dialogs | layout, order of fields, destructive actions |
| onboarding pages | layout and button sizes inside R07 |
| Log, Share, QR scanner, folder picker, camera | layout and top bar inside R13 |

**Acceptance:** Each implementation plan cites the rules written for its screens, and no row above is still open when its screen is built.

**Since:** 2026-11-25 · owner · agreed rewording

### D-R44 · Asking again for a permission

**Rule:** For the runtime permissions the app requests on a user's tap (the QR scanner's camera, the camera screen's camera and, up to Android 10, its storage, location for "Run on specified Wi-Fi networks", up to Android 10 the storage behind "Allow storage access" after a failed backup, export or restore, and onboarding's location, notifications, local network access and, up to Android 10, storage), a refused permission is handled in two ways. While Android marks the permission as needing a reason, a dialog gives the reason before Android's prompt, except in onboarding, whose pages already give it, and after a failed backup, export or restore, whose message does. Once Android stops prompting (a denial with no reason, after an earlier recorded denial of that permission), a dialog offers the app's page in Android settings. Up to Android 10 no earlier denial is needed, for any of them: a denial with no reason is enough.

The Wi-Fi networks row asks for precise location first and then, from Android 10, for location all the time. The reason always comes before that second request, because Android answers it with a settings page that gives none. "Not now" or a first refusal still offers the networks. From Android 11 a denial of that request with no reason counts as blocked even when none is recorded: Android gives a reason for it until it stops asking.

Onboarding's location page asks in the same steps, without the reason in between, because the page has given it. The settings dialog names the step that is blocked: location, precise location or location all the time. Android 10 asks for both steps in one prompt: there, location only while the app is open is enough to go on to the next page until that second step is blocked. Location stays optional: "Continue" is always enabled.

Notifications and local network access are never a condition for opening the app. Their onboarding pages keep "Continue" enabled; continuing without the permission says once what won't work. That choice is remembered until the permission is granted, so neither the launcher icon nor a shortcut leads back to the page. Storage is a condition, because Syncthing cannot run without it: its onboarding page keeps "Continue" disabled until storage is granted.

**Why:** Asking again showed no reason, and once Android blocked the prompt the button did nothing. Found in a review on 2026-12-07; its report is not in the repository. From Android 11 a first denial needs no settings dialog: Android also shows no reason when its first prompt is closed without an answer, and it will still ask again. Up to Android 10 the prompt cannot be closed without an answer, so there a denial with no reason already means that Android stopped asking. That way the first press also helps someone who refused in an older version, which recorded nothing. Without location all the time, Android hides the Wi-Fi name once the app leaves the screen, and Syncthing pauses on the user's own network. Onboarding kept "Continue" disabled until both permissions were granted, so two refusals locked the user out of the app (audit of 2026-12-25, decisions 7 and 8). The storage page did the same up to Android 10 and named no way on. The button after a failed backup and the one on onboarding's location page went silent in the same way, though neither locked anyone out.

**Values:**

| Part | Words |
|---|---|
| explain title | "Allow camera access?", "Allow location access?", "Allow storage access?" |
| explain body, QR scanner | "Syncthing-Fork uses the camera only to read a device ID from a QR code." |
| explain body, camera screen | "Syncthing-Fork takes pictures with the camera into a synced folder." |
| explain body, location | "Android shows the Wi-Fi network's name only to apps with location access. Syncthing-Fork uses it only to decide whether to run on the networks you chose." |
| explain body, storage | "Syncthing-Fork needs storage access to read and write the folders it syncs." |
| explain buttons | "Not now", "Continue" (Continue shows Android's prompt) |
| blocked title | "Camera access is off", "Location access is off", "Storage access is off" |
| blocked body | "Turn on camera access for Syncthing-Fork in Android settings." (location and storage alike) |
| explain, Wi-Fi row with approximate location only | "Allow precise location?"; "Android shows the Wi-Fi network's name only to apps with precise location. Syncthing-Fork uses it only to decide whether to run on the networks you chose." |
| blocked, Wi-Fi row and onboarding with approximate location only | "Precise location is off"; "Syncthing-Fork has approximate location only, which doesn't show the Wi-Fi network's name. Turn on precise location for Syncthing-Fork in Android settings." |
| explain, Wi-Fi row without location all the time | "Allow location all the time?"; "With location allowed only while the app is open, Android hides the Wi-Fi network's name once you leave the app, and Syncthing pauses. To keep it running on the networks you chose, select "%1$s" next. Syncthing-Fork uses location only to read that name." (%1$s is Android's own name for the choice, else "Allow all the time") |
| blocked, Wi-Fi row without location all the time | "Location is allowed only while the app is open"; "Android hides the Wi-Fi network's name once you leave the app, and Syncthing pauses. In Android settings, set location for Syncthing-Fork to "%1$s"." |
| blocked, onboarding without location all the time | "Location is allowed only while the app is open"; "Android hides the Wi-Fi network's name once you leave the app. If you run Syncthing only on selected Wi-Fi networks, it then pauses. In Android settings, set location for Syncthing-Fork to "%1$s"." |
| onboarding, the notifications page | "Lets Syncthing-Fork tell you when a device wants to connect, a folder is shared with you or something goes wrong." |
| onboarding, continuing without notifications | "Continue without notifications?"; "Syncthing still runs, but Syncthing-Fork can't tell you when a device wants to connect, a folder is shared with you or something goes wrong. Connection and folder requests then show only in the Web GUI." |
| onboarding, continuing without local network access | "Continue without local network access?"; "Syncthing can't find or reach devices on your own network directly. It can still sync with them over the internet, which is usually slower." |
| onboarding, buttons of both | "Cancel", "Continue" |
| blocked, notifications | "Notifications are off"; "Turn on notifications for Syncthing-Fork in Android settings." |
| blocked, local network access | "Local network access is off"; "In Android settings, turn on "Nearby devices" for Syncthing-Fork. It includes access to the local network." |
| blocked buttons | "Cancel", "Open settings" (opens the app's info page) |

**Evidence:** Owner, 2026-12-09: chose the words for camera, location and storage and both dialogs, over the explain-only and settings-only options. The rows for location all the time and for onboarding are the builder's, 2026-12-26. The app is named as R18 names it.

**Acceptance:** A unit test maps granted, rationale shown and neither to "go", "explain" and "ask", and a denial without a rationale after an earlier denial to "blocked"; from Android 11 a first denial is never "blocked", except for location all the time; up to Android 10 a denial without a rationale always is. On a phone, closing the scanner's first camera prompt with Back shows no settings dialog, and denying the QR scanner's camera twice and opening the scanner again shows "Camera access is off", and "Open settings" opens the app's info page. Unit tests: onboarding continues without notifications and without local network access, says once what won't work, and stays out of the way afterwards; a second refusal there offers the settings; on Android 10, a storage refusal with "Don't ask again" offers the settings, and "Continue" stays disabled; on Android 10, a storage refusal with "Don't ask again" after a failed backup offers the settings; a refusal for good of each location step in onboarding offers the settings, and "Continue" still works; the Wi-Fi networks row asks for location all the time after its reason, from Android 10 only. On a phone, with the list set up that way, Syncthing keeps running on a listed Wi-Fi after the app leaves the screen.

**Not:** A reason dialog in onboarding: each page already explains its permission. The QR scanner and the camera screen keep their own layout (R42).

**Since:** 2026-12-26 · builder · onboarding never locks out; location all the time for the Wi-Fi list; settings offered on the storage and location pages and after a failed backup

## 4. Wording

### D-R41 · Fork-owned strings and themes

**Rule:** The fork's wording lives under new keys in fork-owned files (`values/strings_fork.xml`, with the theme in a fork-owned themes file); upstream's resource files stay unchanged. A screen switches to a fork key when it is built to this spec, and languages without a translation of a fork key show the English. Where only the capitals of upstream's English change, `values-v23/strings_fork.xml` may define the string again under upstream's name, so that its translations stay.

**Why:** Rewording upstream strings would conflict on every upstream sync, or leave the 38 translations saying the old thing.

**Acceptance:** The implementation plans' diffs leave `res/values*/strings.xml` and the upstream themes files unchanged, except for removals upstream also made.

**Not:** Editing upstream strings in place: each sync may conflict on `strings.xml`. Proposing the wording upstream first: slower, and upstream may decline.

**Since:** 2026-12-26 · owner · a change of capitals only keeps upstream's name

### D-R17 · Wording style

**Rule:** All UI text is in sentence case, British spelling, with no ALL CAPS, no emoji, no "please", and no exclamation marks. An error says what happened and offers the fix as an action; it never describes a menu path. Text never says "tap" or "click": an action is named by what it does, so it reads right on TV.

**Values:**

| Before | Becomes |
|---|---|
| "Export Configuration" | "Export configuration" |
| "FOLLOW RUN CONDITIONS" | "Follow rules" |
| "…failed. Go to Settings-Troubleshooting-Open log to see details." | "Export failed: no storage access", action "Allow storage access" |
| "Click for logs" | "Open log" |
| a warning emoji, then "Password not set." | "Not set · exports are not encrypted, so other apps can read the device key" |

**Evidence:** Owner rulings 7 and 8, 2026-11-25. Audit: Title Case, sentence case and ALL CAPS side by side; 6 emoji lines; menu paths at `strings.xml:689`, `:696`.

**Acceptance:** A CI check flags, in the fork-owned string files (R41), strings in ALL CAPS, strings with emoji, and strings containing "Click", "Tap" or "Go to Settings".

**Since:** 2026-12-06 · owner · agreed rewording; the password row's example warns that exports are not encrypted

### D-R18 · Terms

**Rule:** The UI uses one term for each thing, as the table says.

**Values:**

| Use | Not |
|---|---|
| Wi-Fi | WiFi |
| Web GUI | web GUI, WebUI, Web UI |
| configuration (in titles), setup (in explanations) | config |
| selected Wi-Fi networks | whitelisted, specified, selected WiFi networks |
| run conditions | sync conditions |
| phone | device, when the user's own phone is meant |
| device | remote device, when another Syncthing device is meant |
| Syncthing-Fork (the app), Syncthing (the sync engine) | Syncthing for Android, Syncthing Camera, Sync. Camera |
| Internal storage/… (a path shown to the user) | a path without its root |

**Evidence:** Audit counts, 2026-11-25, in upstream's English strings: "WiFi" in 11 against "Wi-Fi" in 14; four spellings of the web interface; "run condition" in 13 against "sync condition" in 2.

**Acceptance:** A CI check finds none of the Not column in the fork-owned string files (R41).

**Since:** 2026-11-25 · owner · agreed rewording

### D-R19 · Paths and long values

**Rule:** A path shown to the user names its root ("Internal storage/") and wraps after a "/" rather than mid-word. A value that cannot wrap (a device ID) is shown in full in its own screen, never cut on a summary line.

**Evidence:** Critique of the backup screen, 2026-11-25: a path broke mid-word at 320 dp and 200% text.

**Acceptance:** At 320 dp and 200% text, the backup screen's paths wrap only at "/" or spaces.

**Since:** 2026-11-25 · builder · own words

### D-R20 · Run-state words

**Rule:** The run state is named by one of the words below, the same on the notification, the tiles, the widget and Status.

**Values:**

| State | Word | Replaces |
|---|---|---|
| running, nothing to sync | "Running" | "Running: N devices online and up to date" |
| transferring | "Syncing" | "Syncing: X% complete" |
| paused by the user's run conditions | "Paused by your rules" (glance: "Paused") | "Sleeping", "Syncthing is not running." |
| forced to run | "Running anyway" | "Forced to run", "FORCE START" |
| forced to stop | "Paused by you" | "Forced to stop", "FORCE STOP" |
| starting | "Starting" | "Syncthing is starting." |
| stopped by a fault (until Syncthing starts again or the user chooses Exit) | "Stopped" | "Terminated", "Crashed" |

**Evidence:** Owner ruling 22, 2026-11-25. The words it replaced are in upstream's `strings.xml`.

**Acceptance:** A unit test maps each run state to its word, and the notification, tile and widget code take the word from that one mapping.

**Since:** 2026-12-02 · owner · Stopped ends at the next start or at Exit

### D-R21 · Reasons

**Rule:** Each reason in the run-decision explanation has a short form for glance surfaces, at most 48 characters, and a long form for Status, in the words below. While Syncthing runs, the explanation shows the reasons that let it run; while it is paused, the reasons that stop it. They replace every `reason_*` string in `strings.xml:893-930`, and finalise run-conditions R10's reason.

**Why:** Upstream's reasons repeat "Syncthing is …", use "WiFi" and "whitelisted", and one names a setting that does not exist ("Run on selected WiFi networks").

**Values:**

| Reason | Short | Long |
|---|---|---|
| forced start | "You chose Run anyway" | "Running because you chose Run anyway. Your rules apply again when you choose Follow rules." |
| forced stop | "You chose Pause" | "Paused because you chose Pause. Your rules apply again when you choose Follow rules." |
| outside the time schedule | "Waiting for the next scheduled run" | "You run Syncthing on a schedule. The last run was %s ago." |
| not charging | "Not charging" | "You run Syncthing only while the phone is charging." |
| not on battery power | "Charging" | "You run Syncthing only on battery power." |
| battery saver | "Battery saver is on" | "You pause Syncthing while battery saver is on." |
| auto-sync off | "Android auto-sync is off" | "You follow Android's auto-sync setting, and it is off." |
| on mobile data, not allowed | "On mobile data" | "Mobile data is connected, and you haven't allowed it." |
| mobile data allowed, not connected | "No mobile data" | "You allowed mobile data, but none is connected." |
| roaming, not allowed | "Roaming" | "The phone is roaming, and you allowed mobile data only when not roaming." |
| Wi-Fi not allowed | "Wi-Fi not allowed" | "You haven't allowed Wi-Fi or Ethernet." |
| no Wi-Fi | "No Wi-Fi" | "You allowed Wi-Fi, but none is connected." |
| Wi-Fi without internet (run-conditions R07, R10) | "Wi-Fi has no internet; mobile data not allowed" | "This Wi-Fi has no internet, and you haven't allowed mobile data, which Android would use instead." |
| metered Wi-Fi | "Wi-Fi is metered" | "This Wi-Fi is metered, and you allowed unmetered Wi-Fi only." |
| Wi-Fi not selected | "Not one of your Wi-Fi networks" | "This Wi-Fi isn't one of your selected Wi-Fi networks." |
| location off (needs attention, action "Turn on location") | "Can't read the Wi-Fi name" | "You run Syncthing on selected Wi-Fi networks only, and Android hides the Wi-Fi name while location is off." |
| location on, but allowed only while the app is open (needs attention, action "Open settings") | "Location allowed only while the app is open" | "You run Syncthing on selected Wi-Fi networks only, and Android hides the Wi-Fi name while the app isn't open. To change that, allow location all the time." |
| flight mode, allowed | "Flight mode" | "Running in flight mode, which you allowed." |
| on mobile data, allowed | "On mobile data, which you allowed" | "Running on mobile data, which you allowed." |
| roaming allowed | "Roaming allowed" | "You allowed mobile data while roaming too." |
| not roaming | "Not roaming" | "The phone isn't roaming." |
| on Wi-Fi, allowed | "On Wi-Fi" | "Running on Wi-Fi or Ethernet, which you allowed." |
| metered Wi-Fi allowed | "Metered Wi-Fi allowed" | "You allowed metered Wi-Fi too." |
| unmetered Wi-Fi | "Wi-Fi is unmetered" | "This Wi-Fi is unmetered." |
| allowed Wi-Fi network | "On an allowed Wi-Fi network" | "This Wi-Fi network is allowed." |
| monitor not loaded (fault, action "Restart app") | "Run conditions not loaded" | "Run conditions didn't load. Restart the app; if this comes back, report it." |

**Acceptance:** A unit test finds every short form at 48 characters or fewer, in every language the app ships, and the run decision for each case returns its row's words: the reasons that let it run while it runs, the reasons that stop it while it is paused.

**Since:** 2026-12-26 · builder · a reason for location allowed only while the app is open

### D-R22 · Help for beginners

**Rule:** Settings › About holds two help screens: "Where to begin", four short steps to a first setup, and "Words in this app", a glossary. An info icon beside the first use of a glossary term in the Folder and Device editors opens its entry, and onboarding offers "Where to begin" once at its end.

**Why:** Many Syncthing terms mean nothing to a newcomer (purpose map, axis 11), and a first setup takes steps on two devices.

**Values:**

| Screen | Content |
|---|---|
| "Where to begin" | 1 "Share your device ID" · 2 "Add the other device" · 3 "Share a folder" · 4 "Choose when it runs"; each step opens the screen it describes |
| "Words in this app" | one entry each: device ID, introducer, folder types (send and receive, send only, receive only), file versioning, ignore patterns, run conditions |

**Acceptance:** Each step of "Where to begin" opens its screen; each info icon opens its glossary entry; both screens work by D-pad.

**Not:** An online manual: it needs a hosted page and leaves the app for a short answer.

**Since:** 2026-11-25 · owner · agreed rewording

## 5. Status and glance surfaces

### D-R23 · Status destination

**Rule:** Status shows, from the top, a run-state card, one card per open fault (including one card per folder with an error), and the details. The gradient segmented button and the "Reason:\n- …" list (`StatusFragment.java:158-234`) go.

**Values:**

| Part | Content |
|---|---|
| run-state card | R06 icon, R20 word, every reason in long form (R21) as plain sentences, R25's button |
| fault cards | one per open fault: a backup failure (R34), a folder error; each with its action |
| folder card | one per folder whose status is "error" or that has pull errors; title is the folder label, or the id when the label is empty; text "Can't sync: …" (the error) or "N files couldn't sync" ("1 file couldn't sync"), the error text first when both apply; "Can't sync this folder." for an error with no text and no failed files; action "Open folder", which opens that folder |
| details | label and value rows: "Uptime" (as "%dd %02dh %02dm"), "Memory", "Download" and "Upload" (rate and total), "Announce servers" (as "2 of 3 connected"); announce servers hidden when none are configured |

**Acceptance:** With Syncthing paused by a rule, Status shows the card with the word, the long reason and "Run anyway" above the details.

**Not:** Details first: the visit comes to learn whether it runs, and why.

**Since:** 2026-12-02 · owner · folder card and details rows

### D-R24 · Persistent notification

**Rule:** The persistent notification's title is the R20 word, with progress while syncing ("Syncing · 42%"), and its text is the short reason when paused or "Up to date · 3 devices" when running. Its actions are R25's button, then "Exit"; both ask a locked phone to unlock first. On the lock screen it shows the word only, with no device or folder names.

**Values:**

| State | Title | Text |
|---|---|---|
| Running with no device connected | the word | "No devices connected" |
| Running with devices connected, up to date | the word | "Up to date · 3 devices" ("Up to date · 1 device") |
| Syncing | "Syncing · 42%" | "3 devices connected" |
| Running anyway while transferring | the word | the short reason with progress: "You chose Run anyway · 42%" |
| Paused by your rules, Running anyway, Paused by you | the word | the short reason |
| Stopped | the word | "Open Status to see why." |
| Starting | the word | none |
| Lock screen (any state) | the word only (the public version) | none |

Syncing with no devices left (completion below 0) counts as Running with "No devices connected", not "Syncing · -1%"; 0% is shown, and 100 counts as up to date. Both persistent channels (running and waiting) use private lock-screen visibility.

**Evidence:** On 2026-11-25 it showed a title only, with "Exit" as its one action, and set the lock-screen visibility on the wrong channel (`NotificationHandler.java`).

**Acceptance:** In each R20 state the notification shows its word, text and actions as the rule says; the locked screen shows the word only; the lock-screen version shows the word only; on a locked phone, pressing either button asks to unlock and does nothing until it is unlocked.

**Since:** 2026-12-06 · owner · text per state, public version, private channels; buttons ask to unlock

### D-R25 · State button

**Rule:** Every surface that changes the run state shows one button whose action follows the state, as the table says. The Quick Settings Force tile uses the same logic: its label is the R20 glance word and a tap does the button's action, after a locked phone unlocks.

**Values:**

| State | Button | Result |
|---|---|---|
| Running or Syncing | "Pause" | Paused by you |
| Paused by your rules | "Run anyway" | Running anyway |
| Running anyway or Paused by you | "Follow rules" | the run conditions decide again |
| Starting | none | — |
| Stopped | "Open" | opens Status |

The Quick Settings tile:

| Part | Content |
|---|---|
| label | the R20 glance word ("Paused", not "Paused by your rules") |
| subtitle (Android 10 and later) | the label of the button its tap performs, such as "Run anyway" |
| active | while Syncthing runs (Running, Syncing, Running anyway) |
| inactive | while paused (by your rules or by you) |
| unavailable | while starting |
| app exited (no service) | label "Syncthing", subtitle "Not running"; a tap opens the app |

**Evidence:** Owner ruling 23, 2026-11-25. Before this rule the tile cycled Follow, Force start, Force stop (`QuickSettingsTileForce.java`).

**Acceptance:** From each state, one tap on the widget, the tile or Status reaches the result in the table, and one more tap on "Follow rules" returns control to the run conditions; the tile reads its glance word and the button label as subtitle, and "Syncthing" / "Not running" with the app exited.

**Not:** A three-way cycle: a forced state is two taps away from the rules.

**Since:** 2026-12-06 · owner · tile label, subtitle, states and not-running case; a tap on a locked phone unlocks first

### D-R26 · Home-screen widget

**Rule:** The widget shows the run state, one reason and the state button, at 4 × 1 resizable down to 2 × 1; selecting its text opens Status. It follows the app's colour choice (R04) and never shows a device, folder or Wi-Fi name.

**Values:**

| Size | Content |
|---|---|
| 4 × 1 | R06 icon, R20 word, short reason (or "Up to date · N devices", or "42% · N devices"), button with its label |
| 2 × 1 | icon and word on one line, short reason cut with an ellipsis, icon-only button (label read by TalkBack) |

The word is the R20 glance word ("Paused", not "Paused by your rules"). The line per state:

| State | Line |
|---|---|
| Running, completion 0 or more | "Up to date · N devices" |
| Running, completion −1 (no devices) | "No devices connected" |
| Syncing | "42% · N devices" |
| Paused by your rules, Paused by you, Running anyway | the first short reason (R21) |
| Starting | none |
| Stopped | "Open Status to see why." |
| App not running | "Syncthing" with "Not running", the paused icon and no button; a tap opens the app (R25) |

| Measure | Value |
|---|---|
| corner radius | the system widget radius from Android 12, 16 dp below |
| button hit area | 48 dp |
| size switch | below 250 dp of width the 2 × 1 layout, otherwise 4 × 1; the 250 dp grows with the user's text size (500 dp at 200%), so large text gets the icon-only button |
| state change shown | within 2 s of the run decision |

| Colour role | Value |
|---|---|
| background | `surfaceContainer` |
| word | `onSurface` |
| line | `onSurfaceVariant` |
| icon | the R06 role colour: primary for Running, Syncing and the forced states, `onSurfaceVariant` for Paused by your rules and Starting, `error` for Stopped |
| button | text button in `primary` |

**Evidence:** Owner rulings 22 to 24, 2026-11-25; plan confirmed 2026-12-03. No widget existed before step 5.

**Acceptance:** On the owner's phone (`.debug` build beside the release), the widget shows each R20 state as the table says, the button does R25's action, and turning Wi-Fi off shows "Paused" with "No Wi-Fi" within the stop delay plus 2 s.

**Not:** Device or folder names on the widget: it sits on a home screen others can see.

**Since:** 2026-12-03 · owner · line per state, colour roles, size switch, corner radius; size switch grows with the text size

### D-R27 · Launcher shortcuts

**Rule:** A long press on the app icon shows the shortcuts below. The run-state shortcuts follow R25 and the stored force choice, not the live state: at most two show at once, those whose action differs from the force choice.

**Values:**

| Shortcut | Icon | Shown when |
|---|---|---|
| "Run anyway" | `play_arrow` | the force choice is not Run anyway |
| "Pause" | `pause` | the force choice is not Pause |
| "Follow rules" | `rule` | the force choice is not follow rules |
| "Show device ID" | `qr_code` | always |
| "Add device" | `qr_code_scanner` | always; opens the new-device form with its QR scanner started |

The words above are each shortcut's long label. Its short label, which launchers cut past about 10 characters, is the same except "Device ID" for Show device ID; in Italian "Forza avvio", "Pausa", "Segui regole", "Il mio ID" and "Aggiungi".

| Force choice | Run-state shortcuts |
|---|---|
| follow rules | "Run anyway", "Pause" |
| Run anyway | "Pause", "Follow rules" |
| Pause | "Run anyway", "Follow rules" |

| Case | Behaviour |
|---|---|
| app exited | the run-state shortcuts still follow the stored choice and open no screen; "Run anyway" and "Follow rules" store the choice and start the service; "Pause" stores the choice and starts nothing |
| onboarding not finished | every shortcut opens onboarding |
| TV (R37) | no shortcuts are published |

**Evidence:** Owner ruling 25, 2026-11-25; plan confirmed 2026-12-03.

**Acceptance:** On the owner's phone the long press shows four shortcuts, and each does its action without opening another screen first, except Show device ID and Add device.

**Since:** 2026-12-09 · owner · short labels for launchers

### D-R43 · Live state on the Run conditions screen

**Rule:** The app-wide and per-object Run conditions screens show, above the rules, a one-line card with the rules' current decision: the R06 icon, the R20 word and the R21 short reason. It updates as a rule changes.

**Why:** The user sees a rule's effect at once, without leaving the screen.

**Values:**

| Part | Content |
|---|---|
| card format | "word · short reason" (the first shown short reason), or the word alone when no reason shows |
| per-object screen, app running | the object's own decision: "Running", or "Paused by your rules" with the object's first stopping reason |
| per-object screen, app not running | the app's state |
| saving | the per-object screen saves each change at once, so the card follows it |

**Acceptance:** With Syncthing running on mobile data, turning "Run on mobile data" off changes the card to "Paused by your rules · On mobile data" within the stop delay (run-conditions R09) plus 2 s.

**Since:** 2026-12-02 · owner · card format and per-object rule

## 6. Backup and restore screen

### D-R28 · Backup screen layout

**Rule:** "Import and Export" is renamed "Backup and restore", and holds the rows below in this order. The automatic backup's status is the first thing on the screen; overwriting actions sit together under Restore.

**Values:**

| Section | Row title | Summary |
|---|---|---|
| (description) | — | "Backups hold your device ID, folders, devices and app settings, never your synced files." |
| Automatic backup | "Back up automatically" (switch) | R29 |
| Automatic backup | failure row, only while failing | R30 |
| Automatic backup | "Backup folder" | "Internal storage/backups/syncthing/auto · keeps 5" |
| Password | "Backup password" | "Set · protects the device key in every backup", or "Not set · exports are not encrypted, so other apps can read the device key" |
| Restore | "Restore a backup" | "5 automatic backups, newest 20 Nov 2026", or "No automatic backups yet" |
| Restore | "Restore from export file" | "Internal storage/backups/syncthing/config.zip" |
| Manual export | "Export file" | the path |
| Manual export | "Export configuration" | "Last exported 18 Nov 2026, 20:31", "Not exported yet", or R32's failure |

**Evidence:** Owner rulings 13 and 17, 2026-11-25, after a critique by three independent passes and a confirmation pass; the working files are not in the repository. Measured: heading spacing passes in both densities; rows sized by their text.

**Acceptance:** The screen shows the rows in this order with these words; a TalkBack walk reads each row's title and summary.

**Not:** A separate "Automatic backup" screen beside "Import and Export": restore and password would sit in two places. Import under its own section below Export: it sat one row from Export and away from Restore. An eye icon on the password row: it shows the password on a list screen.

**Since:** 2026-12-06 · owner · agreed rewording; the password row warns that exports are not encrypted when no password is set

### D-R29 · Automatic backup status

**Rule:** The switch's summary states the backup's state in the words below, with dates as date and time in the phone's format.

**Values:**

| State | Summary |
|---|---|
| on, newest backup holds the current setup | "Up to date · last backup 25 Nov 2026, 14:02" |
| on, a change is waiting for its backup | "Change waiting · last backup 25 Nov 2026, 14:02" |
| on, no backup yet | "No backup yet · the first follows your next change" |
| on, no backup yet, a change already waiting (as right after turning on) | "No backup yet · the first is on its way" |
| on, failing, no backup yet | "No backup yet" (the failure row says why) |
| on, failing | "Last backup 20 Nov 2026, 09:14" (the failure has its own row, R30) |
| off, backups exist | "Off · last backup 20 Nov 2026, 09:14" |
| off, none | "Off" |

**Evidence:** Owner ruling 19, 2026-11-25. Critique: a date alone cannot tell "nothing changed" from "a change is waiting" (confirmed against backup R13).

**Acceptance:** A unit test of the summary builder returns each row's text for its state.

**Not:** Relative times ("2 hours ago"): backup R17 rules them out.

**Since:** 2026-12-01 · owner · confirmed with the backup-screen plan

### D-R30 · Backup failure row

**Rule:** While the last automatic backup failed, a row under the switch shows the error icon, the reason in the error colour, the time of the last attempt ("Last tried 21 Nov 2026, 10:02", from `auto_backup_last_failure`), and the fix as its action. Selecting the row opens the fix; the switch row keeps its own behaviour.

**Values:**

| Reason (backup R13, R19) | Title | Action |
|---|---|---|
| no storage access | "Backup failed: no storage access" | "Allow storage access", opens the permission screen |
| folder not writable | "Backup failed: can't write to the backup folder" | "Change folder", opens the folder editor |
| out of space | "Backup failed: phone storage is full" | "Open storage settings" |
| backup failed its check | "Backup failed its check" | "Open log" |
| old backups could not be removed | "Old backups couldn't be removed" | "Open log" |
| password removed | "Automatic backup is off: no password" | "Set password", opens the password dialog |

**Evidence:** Critique, 2026-11-25: in the drafted single row, the row's tap changed meaning in the failure state, and the "on" switch outweighed the fault.

**Acceptance:** With each failure recorded, the row shows its title and action, and selecting it opens the listed target; selecting the switch row still toggles the switch.

**Not:** "Tap to fix": wrong on TV, and it does not say what the fix is.

**Since:** 2026-11-25 · owner · agreed rewording

### D-R31 · Restore list and dialogs

**Rule:** "Restore a backup" opens a list of the backups, newest first, each row giving the date and time and a second line that says whose backup it is: "Newest" on this phone's own newest, nothing on its older ones. Choosing one opens a confirmation; a password field joins the confirmation when the set password does not open that backup.

**Values:**

| Part | Words |
|---|---|
| row, second line | "Newest" on this phone's newest backup; "From another device (ABCDEFG)" with the other phone's device tag (auto-config-backup R12); "No device tag" on a backup named before tags; none on this phone's older backups |
| empty list | "No backups in Internal storage/backups/syncthing/auto. Copy your backup files there, or restore from an export file." with the action "Restore from export file" |
| confirmation title | "Restore this backup?" |
| confirmation body | "Your setup is replaced with the one from 24 Nov 2026, 21:40, and this phone takes over that setup's device ID. Turn Syncthing off on the old phone first. If the restore fails, nothing changes." |
| password field, when needed | label "This backup's password"; helper "It also becomes your backup password." only when none is set |
| buttons | "Cancel", "Restore" |
| result | snackbar "Backup restored" or "Restore failed: wrong password" |

**Evidence:** Critique, 2026-11-25: the empty state was undesigned and the device-ID handover was not warned about (both confirmed). Owner, 2026-12-08: with several phones syncing one backup folder, "Newest" could mark another phone's backup, whose restore takes over that phone's device ID.

**Acceptance:** A unit test lists backups of this phone, of another phone and untagged, and gets each row's second line from the values table. On the device run, restoring the second-newest backup onto a cleared debug install shows the confirmation with the password field and ends with "Backup restored".

**Since:** 2026-12-08 · owner · rows say whose backup they are; "Newest" is this phone's own

### D-R32 · Manual export and import feedback

**Rule:** After "Export configuration" or "Restore from export file" the screen stays open. The result shows as a snackbar and stays on the row: success as the row's last-export date, failure as the row's summary in the error colour with the fix of R30's table as the snackbar action. Restoring from the export file uses R31's confirmation, and "Export configuration" asks "Replace the export file?" first only when the export file already exists (with no file it exports at once).

**Values:**

| Export confirmation | Text |
|---|---|
| title | "Replace the export file?" |
| body | "The export from 18 Nov 2026, 20:31 is overwritten. To keep it, copy it somewhere else first." (the existing file's date and time) |
| buttons | "Replace", "Cancel" |

| Result | Snackbar | Action |
|---|---|---|
| exported | "Configuration exported" | none |
| restored from export file | "Configuration restored" | none |
| failed, known reason | "Export failed: no storage access" (and the other R30 reasons) | the R30 action |
| export failed, other reason | "Export failed" | "Open log" |
| restore from export file failed, known reason | "Restore failed: no storage access" (and the other R30 reasons) | the R30 action |
| restore from export file refused, not encrypted while a password is set (backup R17) | "Restore failed: the export file is not encrypted, but a backup password is set" | "Change password", opens the password dialog as from the password row: "Remove" lets the file restore, and saving a new password leaves automatic backup as it is |
| restore failed, wrong password | "Restore failed: wrong password" | none; the password field stays open |
| restore failed, other reason | "Restore failed. Nothing changed." | "Open log" |

**Evidence:** Before this rule a success closed all of Settings and a failure opened the log after a toast with a menu path, confirmed 2026-11-25.

**Acceptance:** After an export the backup screen is still shown with the new date; after a failure the row shows the reason until the next success. Export asks "Replace the export file?" only when the export file already exists.

**Not:** A timed snackbar as the only trace of a failure: it is gone before a TV user can reach it.

**Since:** 2026-12-06 · owner · export asks before overwriting an existing file; an unencrypted export refused while a password is set offers "Change password"

### D-R33 · Backup password dialog

**Rule:** The password dialog explains, then asks. The password is typed twice, in two masked fields that one show toggle reveals together. "Save" stays off until the password has at least 4 characters, of any kind, and both fields match.

**Values:**

| Part | Words |
|---|---|
| title | "Backup password" |
| explanation | "Encrypts the device key in every export and backup. You need it to restore. Older backups keep the password they were made with." |
| buttons | "Cancel", "Save" |
| fields | "Password", with "At least 4 characters." under it; "Confirm password" |
| when the two differ | "The passwords don't match." under the second field, once it is as long as the first |
| when a password is set | a "Remove password" text button, with "Automatic backup turns off without a password." above it |
| when opened by the switch with no password set | title "Set a backup password", with "Automatic backup needs a password." before the explanation; "Save" turns the switch on |

**Evidence:** Owner approval, 2026-11-25. Minimum length and confirm field: owner, 2026-12-07 and 2026-12-08 (code review item 9: zip4j's key derivation is fixed at 1,000 iterations, and a mistyped password locks every backup made with it).

**Acceptance:** Both fields mask their input until the toggle is selected; a unit test finds "Save" refused for 3 characters and for two different entries, and allowed for 4 matching characters; removing the password turns automatic backup off (backup R19).

**Since:** 2026-12-08 · owner · minimum length and confirm field

### D-R34 · Backup on Status and in the notification

**Rule:** While the last automatic backup failed, Status shows a fault card with "Backup failed", the reason, the last good backup and the R30 action. The 7-day notification (backup R17) reads as the table says.

**Values:**

| Part | Words |
|---|---|
| Status card | "Backup failed" · "No storage access. Last good backup 20 Nov 2026, 09:14." · action "Allow storage access" |
| notification title | "No backup for 7 days" |
| notification text | the current failure's reason as a sentence, then the R30 fix as a notification action; "Changes are waiting to be backed up." when no failure is current |
| reason sentences | "No storage access." · "Can't write to the backup folder." · "Phone storage is full." · "The backup failed its check." · "Old backups couldn't be removed." · "No password is set." |
| removed password | the card reads "Automatic backup is off" in place of "Backup failed", with "No password is set." |
| last good backup | "Last good backup 20 Nov 2026, 09:14." or "No good backup yet." |
| when the 7 days count | from the last good backup, or from the first waiting change when there was none; the waiting change must also be older than the job's longest wait (60 minutes, `AutoBackupScheduler.MAX_WAIT_MS`), so a change the job still covers raises nothing |

The card shows while a failure is current (backup R17). While automatic backup is on, a backup that failed for lack of storage access runs at once when the app is opened with access granted, whichever screen it opens on (backup R13), and the card goes away as soon as a backup succeeds, whether Syncthing runs or not. "Change folder" and "Set password" open the backup screen, because their dialogs live there; the other actions run as in R30. A tap on the notification opens the backup screen.

**Evidence:** Owner ruling 14, 2026-11-25. Running the backup again when the app opens: owner, 2026-12-27; until then only the backup screen did, so the card stayed after storage was allowed and its button could not clear it.

**Acceptance:** With a failure recorded, Status shows the card; with the feature on, a "no storage access" failure recorded and access granted, opening the app schedules the backup with no delay, and the card goes away when a backup succeeds while Syncthing is stopped; with the feature on and no good backup for 7 days with a change waiting, the notification shows these words.

**Since:** 2026-12-27 · owner · the app runs the backup again once storage is allowed

### D-R35 · Changes to other specs

**Rule:** The rulings below change rules in other specs. Each change is made in that spec, with its tests, by the implementation plan that builds it.

**Values:**

| Spec and rule | Change |
|---|---|
| auto-config-backup R13 | returning from a fix (access granted, folder changed, password set) schedules a backup at once |
| auto-config-backup R15 | the feature is turned on in "Backup and restore" |
| auto-config-backup R17 | the status shows "Up to date" or "Change waiting" (R29); "Restore from export file" restores the manual export with the same confirmation |
| run-conditions R10 | the reason's wording is R21's |

**Evidence:** Owner rulings 13, 18 and 19, 2026-11-25. Critique: after a fix, the failure stayed until an unrelated change (confirmed against backup R13).

**Acceptance:** none: each change is checked by the acceptance of the rule it changes, in its own spec.

**Since:** 2026-11-25 · owner · agreed rewording

## 7. Accessibility and TV

### D-R36 · Floors and targets

**Rule:** Every surface meets the floors below, in both densities and both colour sources. The contrast floors hold on every background a colour is drawn on, not only on `surface`: the surface container steps and surfaceVariant for text and icon roles, and each filled role (primary, error, the containers, inverseSurface) for its label. The wallpaper scheme gets this from `ContrastFloors`, which moves a colour that falls short in tone only, and moves container steps towards surface until the fixed status icons (R06) clear 3:1.

**Values:**

| Floor | Value |
|---|---|
| text contrast | 7:1 for text below 24 sp, 4.5:1 above |
| icons and control boundaries | 3:1 |
| hit area | at least 24 dp; touch controls 48 dp (Compose's minimum interactive size), compact rows 36 dp |
| text size | content fits at 320 dp wide and 200% text |
| content descriptions | every icon-only control, and every state icon whose word is not drawn beside it (where it is, the icon has none, so TalkBack reads the word once) |

**Evidence:** Design requirements floors; the 7:1 text floor is visual-craft's and the owner's (ruling 6).

**Acceptance:** Compose UI tests at 320 dp and font scale 2.0 find no clipped text on the backup screen and Status; `dk audit` passes on the theme; a unit test finds onSurface, onSurfaceVariant, primary, error, secondary and tertiary at 7:1 on surface, every surface container step and surfaceVariant, every label at 7:1 on its fill (the snackbar action, inversePrimary on inverseSurface, included), and outline and the status icons at 3:1 on the same backgrounds, for the brand scheme and wallpaper schemes from six seeds (blue, red, grey, green, yellow, purple) at levels 0.5 and 1.0, light and dark.

**Since:** 2026-12-09 · owner · no content description on a state icon drawn beside its word

### D-R37 · TV parity

**Rule:** Every app-drawn screen works by D-pad, with a visible focus ring. A settings row has one focus stop; a row with two targets (a switch and an action) is split into two rows. The widget and shortcuts are phone-only.

**Evidence:** Owner ruling 3, 2026-11-25. The app is a TV launcher activity (`LEANBACK_LAUNCHER` on `OnboardingActivity` in the manifest).

**Acceptance:** On a TV build, every row of the backup screen and every navigation rail item is reached by D-pad up and down alone.

**Since:** 2026-11-25 · owner · agreed rewording

## 8. Test plan

### D-R38 · Test plan

**Rule:** Each implementation plan carries the levels below for the rules it builds. Tests and code cite this spec's rules as `SPEC:ui-design:Rnn`, or `SPEC_ui_design_Rnn` in an identifier.

**Values:**

| Level | Covers | Rules | Runs |
|---|---|---|---|
| Unit (Robolectric) | palette ratios, wallpaper scheme levels, state words, reason lengths, summaries, density heights | R04 R05 R09 R20 R21 R29 | every commit, in CI's `testDebugUnitTest` |
| Resource checks in CI | no emoji, no ALL CAPS, no banned terms, no text-size literals, no colour literals, upstream resource files unchanged | R07 R10 R11 R17 R18 R41 | every commit, as `Fork checks / resources` (`.github/scripts/fork_resource_check.py`) |
| Owner's phones (`.debug` build beside the release) | top bars, Settings order, help screens, Status, notification, widget, shortcuts, tile, live state line, backup screen, restore | R13 R15 R22 R23 R24 R25 R26 R27 R28 R30 R31 R32 R34 R43 | once per plan before merge |

**Evidence:** speccheck 1.22.0 (dev-engineering-suite, merged 2026-11-25) reads the named form and blocks a change only for the spec a citation names; the backup and run-conditions tests use it since 2026-11-25.

**Acceptance:** CI's Build / Build Debug check passes on each plan's pull request, and the phone runs are logged in the plan's progress section.

**Not:** Emulator runs: emulators do not start on the build host.

**Since:** 2026-11-25 · owner · agreed rewording

## Acceptance list

- R03 · Purpose profile and registers: On every glance surface and on Status, a pause by the user's rules shows no error or warning colour, and a fault shows the error role with an icon and an action.
- R04 · Colour source: A unit test builds the wallpaper scheme from three seeds at level 0.5 and finds onSurfaceVariant, primary and error at 7:1 or more against surface; with the switch off, every screen uses R05's values.
- R05 · Brand palette: A unit test reads the theme's colour tokens and finds every ratio in the table within 0.05 of the stated value against the surface of its mode, and primary at 7:1 or more on surfaceContainerHigh in both modes.
- R06 · Status shown by more than colour: On each glance surface and Status, every state carries its icon and word, and TalkBack reads the word.
- R07 · Typography: A lint or grep in CI finds no `textSize` literal in layouts and no `fontSize =` override in Compose outside the theme.
- R08 · Shape: No component overrides its Material 3 shape outside the theme.
- R09 · Density: A Compose test measures a one-line and a two-line settings row in each density and finds the heights in the table within 1 dp.
- R10 · One token set for both stacks: `dk audit` over `app/src/main` reports no colour literal outside the theme files.
- R11 · Icons: A CI check finds no emoji code point in the fork-owned string files (R41), and no screen uses an upstream string that holds one.
- R12 · Main navigation: On a phone the bar shows three items with Status selected at launch; on TV the rail does, and every item is reachable by D-pad.
- R13 · Top bars: Every screen's bar matches its row; the XML `widget_toolbar` and its hidden status views are gone.
- R14 · Dialogs: No new dialog activity is added; every confirm button in `strings.xml` is a verb that names its action.
- R15 · Settings root order: The root shows the eight entries in this order, each with a summary.
- R16 · Per-folder and per-device run conditions: Opening it from a folder named "Photos" shows "Run conditions: Photos", with items in the app-wide order.
- R42 · Screen-by-screen allocation: Each implementation plan cites the rules written for its screens, and no row above is still open when its screen is built.
- R44 · Asking again for a permission: A unit test maps granted, rationale shown and neither to "go", "explain" and "ask", and a denial without a rationale after an earlier denial to "blocked"; from Android 11 a first denial is never "blocked", except for location all the time; up to Android 10 a denial without a rationale always is. On a phone, closing the scanner's first camera prompt with Back shows no settings dialog, and denying the QR scanner's camera twice and opening the scanner again shows "Camera access is off", and "Open settings" opens the app's info page. Unit tests: onboarding continues without notifications and without local network access, says once what won't work, and stays out of the way afterwards; a second refusal there offers the settings; on Android 10, a storage refusal with "Don't ask again" offers the settings, and "Continue" stays disabled; on Android 10, a storage refusal with "Don't ask again" after a failed backup offers the settings; a refusal for good of each location step in onboarding offers the settings, and "Continue" still works; the Wi-Fi networks row asks for location all the time after its reason, from Android 10 only. On a phone, with the list set up that way, Syncthing keeps running on a listed Wi-Fi after the app leaves the screen.
- R41 · Fork-owned strings and themes: The implementation plans' diffs leave `res/values*/strings.xml` and the upstream themes files unchanged, except for removals upstream also made.
- R17 · Wording style: A CI check flags, in the fork-owned string files (R41), strings in ALL CAPS, strings with emoji, and strings containing "Click", "Tap" or "Go to Settings".
- R18 · Terms: A CI check finds none of the Not column in the fork-owned string files (R41).
- R19 · Paths and long values: At 320 dp and 200% text, the backup screen's paths wrap only at "/" or spaces.
- R20 · Run-state words: A unit test maps each run state to its word, and the notification, tile and widget code take the word from that one mapping.
- R21 · Reasons: A unit test finds every short form at 48 characters or fewer, in every language the app ships, and the run decision for each case returns its row's words: the reasons that let it run while it runs, the reasons that stop it while it is paused.
- R22 · Help for beginners: Each step of "Where to begin" opens its screen; each info icon opens its glossary entry; both screens work by D-pad.
- R23 · Status destination: With Syncthing paused by a rule, Status shows the card with the word, the long reason and "Run anyway" above the details.
- R24 · Persistent notification: In each R20 state the notification shows its word, text and actions as the rule says; the locked screen shows the word only; the lock-screen version shows the word only; on a locked phone, pressing either button asks to unlock and does nothing until it is unlocked.
- R25 · State button: From each state, one tap on the widget, the tile or Status reaches the result in the table, and one more tap on "Follow rules" returns control to the run conditions; the tile reads its glance word and the button label as subtitle, and "Syncthing" / "Not running" with the app exited.
- R26 · Home-screen widget: On the owner's phone (`.debug` build beside the release), the widget shows each R20 state as the table says, the button does R25's action, and turning Wi-Fi off shows "Paused" with "No Wi-Fi" within the stop delay plus 2 s.
- R27 · Launcher shortcuts: On the owner's phone the long press shows four shortcuts, and each does its action without opening another screen first, except Show device ID and Add device.
- R43 · Live state on the Run conditions screen: With Syncthing running on mobile data, turning "Run on mobile data" off changes the card to "Paused by your rules · On mobile data" within the stop delay (run-conditions R09) plus 2 s.
- R28 · Backup screen layout: The screen shows the rows in this order with these words; a TalkBack walk reads each row's title and summary.
- R29 · Automatic backup status: A unit test of the summary builder returns each row's text for its state.
- R30 · Backup failure row: With each failure recorded, the row shows its title and action, and selecting it opens the listed target; selecting the switch row still toggles the switch.
- R31 · Restore list and dialogs: A unit test lists backups of this phone, of another phone and untagged, and gets each row's second line from the values table. On the device run, restoring the second-newest backup onto a cleared debug install shows the confirmation with the password field and ends with "Backup restored".
- R32 · Manual export and import feedback: After an export the backup screen is still shown with the new date; after a failure the row shows the reason until the next success. Export asks "Replace the export file?" only when the export file already exists.
- R33 · Backup password dialog: Both fields mask their input until the toggle is selected; a unit test finds "Save" refused for 3 characters and for two different entries, and allowed for 4 matching characters; removing the password turns automatic backup off (backup R19).
- R34 · Backup on Status and in the notification: With a failure recorded, Status shows the card; with the feature on, a "no storage access" failure recorded and access granted, opening the app schedules the backup with no delay, and the card goes away when a backup succeeds while Syncthing is stopped; with the feature on and no good backup for 7 days with a change waiting, the notification shows these words.
- R36 · Floors and targets: Compose UI tests at 320 dp and font scale 2.0 find no clipped text on the backup screen and Status; `dk audit` passes on the theme; a unit test finds onSurface, onSurfaceVariant, primary, error, secondary and tertiary at 7:1 on surface, every surface container step and surfaceVariant, every label at 7:1 on its fill (the snackbar action, inversePrimary on inverseSurface, included), and outline and the status icons at 3:1 on the same backgrounds, for the brand scheme and wallpaper schemes from six seeds (blue, red, grey, green, yellow, purple) at levels 0.5 and 1.0, light and dark.
- R37 · TV parity: On a TV build, every row of the backup screen and every navigation rail item is reached by D-pad up and down alone.
- R38 · Test plan: CI's Build / Build Debug check passes on each plan's pull request, and the phone runs are logged in the plan's progress section.

## Out of scope

### D-R39 · Web GUI content

**Rule:** The design pass covers the screen that hosts the Web GUI, not the Web GUI itself.

**Why:** The Web GUI is Syncthing's own interface, served by the sync engine.

**Acceptance:** none: a scope boundary.

**Since:** 2026-11-25 · builder · own words

### D-R40 · Restore during onboarding

**Rule:** Onboarding does not offer a restore; restore stays in the backup screen.

**Why:** Restore runs in the app's service (`SyncthingService`), which starts only after onboarding. Kept as a later idea.

**Acceptance:** none: a scope boundary.

**Since:** 2026-11-25 · owner · agreed rewording
