# WattLoop — UI, Typography & HUD Design Specification Sheet

**Version:** `v2.1.4`  
**Source of Truth:** `ui/theme/Color.kt`, `ui/theme/Type.kt`, `ui/theme/Theme.kt`, `ui/screens/PaddockScreen.kt`, `ui/screens/RaceScreen.kt`  
**Design Philosophy:** Playful arcade racing (*Micro Machines* cel-shaded energy) paired with high-contrast, sweat-proof indoor cycling & treadmill HUD telemetry. Dynamic Android 12+ wallpaper colors are explicitly disabled (`dynamicColor = false`) to preserve unmistakable brand & training-zone color coding across every device.

---

## 1. Color System & Semantic Tokens

### 1.1 Core Brand & Neutral Palette (`Color.kt`)
| Token Name | Hex | RGB | Alpha | Primary Usage |
| :--- | :--- | :--- | :--- | :--- |
| **`VoltLime`** | `#C8F526` | `200, 245, 38` | `100%` | Primary arcade accent, HUD Start CTA border/icon/label, Resume CTAs, ERG power highlights |
| **`CobaltBlue`** | `#166AFE` | `22, 106, 254` | `100%` | Light-mode primary, transport Pause actions, ramp ladder reached steps |
| **`CobaltDark`** | `#0E47B8` | `14, 71, 184` | `100%` | Dark-mode secondary container, pressed/deep blue state |
| **`InkNavy`** / **`OutlineStroke`** | `#141821` | `20, 24, 33` | `100%` | Dark background, hero workout cards, cel-shaded 2dp cartoon outlines, base color for HUD glass |
| **`AsphaltDark`** | `#232936` | `35, 41, 54` | `100%` | Dark-mode elevated card surface |
| **`SlateMuted`** | `#5A6478` | `90, 100, 120` | `100%` | Light-mode secondary body & metadata labels |
| **`PaperCream`** | `#F6F8FC` | `246, 248, 252` | `100%` | Light-mode app canvas background |
| **`SurfaceWhite`** | `#FFFFFF` | `255, 255, 255` | `100%` | Light-mode card surface |

### 1.2 Telemetry, Training Zones & Status Accents
| Token Name | Hex | RGB | Zone / Telemetry Role |
| :--- | :--- | :--- | :--- |
| **`SkyCyan`** | `#2CD4FF` | `44, 212, 255` | Z2 Endurance, Cadence (`RPM`), Distance (`km`), FTPace cards, Music launcher icon |
| **`MintSprint`** | `#1CE89A` | `28, 232, 154` | Z3 Tempo / Sprint primes, BLE sensor connected badge, Avg Speed, Elevation Gain (`▲ m`) |
| **`SunGold`** | `#FFC933` | `255, 201, 51` | Z4 Threshold, Treadmill Incline, Simulator Mode badge, KOM & Podium highlights |
| **`Tangerine`** | `#FF8C24` | `255, 140, 36` | Sweet-spot / high-tempo alerts and warm world props |
| **`CoralClimb`** | `#FF5A36` | `255, 90, 54` | Z5 VO2Max, Climbs/KOM, Heart Rate (`BPM`), **End & Save** / **Reached Exhaustion** actions |
| **`BubblegumViolet`** | `#A259FF` | `162, 89, 255` | Z6 Anaerobic capacity & arcade boost power-ups |
| **`StravaOrange`** *(external)* | `#FC4C02` | `252, 76, 2` | Strava `.TCX` sync banner & upload buttons |

### 1.3 Translucent HUD Glass & Overlay Tokens
| Surface / Scrim Role | Compose Expression | ARGB Hex | Opacity | Border Spec |
| :--- | :--- | :--- | :--- | :--- |
| **HUD Pod Glass (Standard)** | `InkNavy.copy(alpha = 0.84f)` | `#D6141821` | `84%` | `1.2dp` `#3DFFFFFF` (or `1.8dp` `VoltLime` on Ride Start CTA) |
| **Gear Shifter Glass** | `InkNavy.copy(alpha = 0.86f)` | `#DB141821` | `86%` | `1.2dp` `#3DFFFFFF` |
| **Bottom Power HUD Glass** | `InkNavy.copy(alpha = 0.88f)` | `#E0141821` | `88%` | `1.5dp` `#3DFFFFFF` |
| **Pause Modal Glass Card** | `InkNavy.copy(alpha = 0.96f)` | `#F5141821` | `96%` | `1.8dp` `VoltLime` (`#C8F526`) |
| **Pause Backdrop Scrim** | `Color(0xB80A0E17)` | `#B80A0E17` | `72%` | Full-bleed modal dim scrim |
| **HUD Hairline Divider** | `Color(0x33FFFFFF)` | `#33FFFFFF` | `20%` | `1dp × 34dp` vertical separator between stat cells |

### 1.4 Material 3 Light vs. Dark Color Scheme Mapping (`Theme.kt`)
| M3 Slot | Light Theme | Dark Theme |
| :--- | :--- | :--- |
| `primary` / `onPrimary` | `CobaltBlue` (`#166AFE`) / `#FFFFFF` | `VoltLime` (`#C8F526`) / `InkNavy` (`#141821`) |
| `primaryContainer` / `onPrimaryContainer` | `#DCE7FF` / `InkNavy` | `#334400` / `VoltLime` |
| `secondary` / `onSecondary` | `VoltLime` (`#C8F526`) / `InkNavy` | `CobaltBlue` (`#166AFE`) / `#FFFFFF` |
| `secondaryContainer` / `onSecondaryContainer` | `#ECFCC0` / `InkNavy` | `CobaltDark` (`#0E47B8`) / `#FFFFFF` |
| `tertiary` / `onTertiary` | `CoralClimb` (`#FF5A36`) / `#FFFFFF` | `CoralClimb` (`#FF5A36`) / `#FFFFFF` |
| `background` / `onBackground` | `PaperCream` (`#F6F8FC`) / `InkNavy` | `InkNavy` (`#141821`) / `PaperCream` |
| `surface` / `onSurface` | `SurfaceWhite` (`#FFFFFF`) / `InkNavy` | `AsphaltDark` (`#232936`) / `PaperCream` |
| `surfaceVariant` / `onSurfaceVariant` | `#EAF0F8` / `SlateMuted` (`#5A6478`) | `#2D3546` / `#ABB5C7` |
| `outline` | `#CFD8E6` | `#3F495E` |

---

## 2. Typography & Font Families (`Type.kt`)

### 2.1 Bundled Font Assets (`app/src/main/res/font/`)
1. **`FredokaFontFamily`** (`R.font.fredoka` — weights: `Normal 400`, `SemiBold 600`, `Bold 700`)
   - Rounded, friendly arcade display typeface used for screen headers, race banners, pause titles, and the Ride Start CTA.
2. **`JakartaFontFamily`** (`R.font.plus_jakarta_sans` — weights: `Normal 400`, `Medium 500`, `Bold 700`)
   - High-legibility geometric sans-serif for card subtitles, settings rows, descriptions, and secondary controls.
3. **`JetBrainsMonoFontFamily`** (`R.font.jetbrains_mono` — weights: `Medium 500`, `Bold 700`)
   - Fixed-width tabular numeral font preventing horizontal jitter on live Watts, RPM, BPM, km/h, Pace (`/km`), and countdown clocks.

### 2.2 Material 3 Type Scale (`WattLoopTypography`)
| Style Token | Font Family | Weight | Size | Line Height | Letter Spacing | Typical Usage |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `displayLarge` | **Fredoka** | Bold (`700`) | `42.sp` | `46.sp` | `-0.5.sp` | Splash / race countdown & podium hero rank |
| `headlineMedium` | **Fredoka** | Bold (`700`) | `26.sp` | `32.sp` | `0.sp` | Screen headers, Pause modal titles (`Workout Paused`) |
| `titleLarge` | **Fredoka** | SemiBold (`600`)* | `20.sp` | `26.sp` | `0.sp` | Floating Ride Start CTA (`Bold 700` override), Card titles |
| `titleMedium` | **Plus Jakarta Sans** | Bold (`700`) | `16.sp` | `22.sp` | `0.sp` | Active workout header title, section cards |
| `bodyLarge` | **Plus Jakarta Sans** | Medium (`500`) | `15.sp` | `21.sp` | `0.sp` | Primary card copy & commentary quips |
| `bodyMedium` | **Plus Jakarta Sans** | Normal (`400`) | `13.sp` | `18.sp` | `0.sp` | Secondary helper copy, release notes, settings hints |
| `labelLarge` | **Plus Jakarta Sans** | Bold (`700`) | `13.sp` | `16.sp` | `+0.6.sp` | Standard buttons, tabs, filter chips |
| `labelSmall` | **JetBrains Mono** | Bold (`700`) | `11.sp` | `14.sp` | `+0.5.sp` | Uppercase telemetry headers, mode tags, sensor pills |

### 2.3 Specialized Telemetry Readout Sizes
| Component Readout | Font Family | Weight | Size | Color Token |
| :--- | :--- | :--- | :--- | :--- |
| Ramp Test Target Power (`240 W`) | `JetBrains Mono` | Bold (`700`) | `56.sp` (`22.sp` unit) | `VoltLime` (`#C8F526`) |
| New FTP Result (`265 W`) | `JetBrains Mono` | Bold (`700`) | `48.sp` | `VoltLime` (`#C8F526`) |
| Interval / Run Block Countdown | `JetBrains Mono` | Bold (`700`) | `42.sp–44.sp` | Active Zone Color |
| Primary Power / FTPace Hero Value | `JetBrains Mono` | Bold (`700`) | `28.sp–32.sp` | `VoltLime` / `White` |
| Race Bottom HUD Stat Cell Value | `JetBrains Mono` | Bold (`700`) | `18.sp` (portrait) / `20.sp` (landscape) | Per-metric accent |
| HUD Micro-Unit & Cell Header | `JetBrains Mono` | Bold (`700`) | `9.sp–10.sp` (`+0.3.sp` tracking) | `#9AA8C4` / `#94A3B8` |

---

## 3. Component & Layout Specifications

### 3.1 Floating Translucent Ride Start Button (`PaddockScreen.kt`)
Designed to match the in-race HUD pods with **zero solid background slab**:
- **Parent Backdrop:** `Box` aligned `Alignment.BottomCenter`, `Color.Transparent` background, `navigationBarsPadding()`, `padding(horizontal = 16.dp, vertical = 12.dp)`.
- **Scroll Clearance:** Underlying `LazyColumn` uses `contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp)` so cards visibly glide behind the translucent button while scrolling completely clear above it at the bottom of the page.
- **Button Pod (`testTag = "start_race_button"`):**
  - **Dimensions:** `height = 58.dp`, `fillMaxWidth()`, `widthIn(max = 760.dp)`
  - **Shape:** `RoundedCornerShape(18.dp)`
  - **Fill:** `InkNavy.copy(alpha = 0.84f)` (`#D6141821` translucent HUD glass)
  - **Border:** `1.8.dp` solid `VoltLime` (`#C8F526`)
  - **Elevation:** `0.dp` (no opaque shadow halo)
  - **Leading Icon Badge:** `32.dp × 32.dp` `RoundedCornerShape(10.dp)` in solid `VoltLime` containing a `22.dp` `Icons.Rounded.PlayArrow` tinted `InkNavy`, followed by `10.dp` spacing.
  - **Label:** Uppercase `Fredoka Bold` `20.sp` in `VoltLime` (`START 5KM RACE`, `START FREE RIDE`, `START 20KM TIME TRIAL`, `START 25KM POINTS RACE`, `START KOM CHALLENGE`).

### 3.2 In-Race Cockpit HUD Boxes (`RaceScreen.kt`)
- **Top-Left & Top-Right Split Pods:**
  - Float on either side of the central road corridor (`Arrangement.SpaceBetween`) so the rider ahead is never obscured.
  - `Surface` fill `InkNavy.copy(alpha = 0.84f)`, `RoundedCornerShape(16.dp)`, `BorderStroke(1.2.dp, Color(0x3DFFFFFF))`, internal padding `10.dp × 7.dp`, max width `168.dp` (portrait) / `224.dp` (landscape).
- **Vertical Gear Controller (`1–14`):**
  - Right-aligned vertical pod (`InkNavy.copy(alpha = 0.86f)`, `RoundedCornerShape(18.dp)`): `+` (harder gear) at top, current gear number (`1` = easiest .. `14` = hardest) in `JetBrains Mono Bold` at center, `−` (easier gear) at bottom.
- **Bottom Minimalist Power HUD:**
  - `InkNavy.copy(alpha = 0.88f)`, `RoundedCornerShape(20.dp)`, `BorderStroke(1.5.dp, Color(0x3DFFFFFF))`, `maxWidth = 600.dp`.

### 3.3 Button Hierarchy & Touch Targets
| Tier | Container Fill | Text / Icon | Border | Height | Corner Radius |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Floating Launch HUD CTA** | `InkNavy @ 84%` | `VoltLime` (+ `VoltLime` play pill) | `1.8.dp` `VoltLime` | `58.dp` | `18.dp` |
| **Primary Modal / Resume CTA** | `VoltLime` (`#C8F526`) | `InkNavy` (`#141821`) | None / `2.dp` `InkNavy` | `48.dp–50.dp` | `14.dp` |
| **Transport / Pause Action** | `CobaltBlue` (`#166AFE`) | `#FFFFFF` | None | `46.dp–50.dp` | `12.dp–14.dp` |
| **End & Save / Stop Action** | `CoralClimb` (`#FF5A36`) | `#FFFFFF` | None | `48.dp–54.dp` | `12.dp–16.dp` |
| **Secondary Slate Action** | `#475569` | `#FFFFFF` | None | `42.dp–50.dp` | `12.dp` |
| **Outlined Dismiss / Exit** | `Color.Transparent` | `#FFFFFF` or `InkNavy` | `1.dp` `#66FFFFFF` | `46.dp–48.dp` | `14.dp` |

- **Row Button Anti-Wrap Rule:** Multi-button rows must override Material 3's wide horizontal padding with `contentPadding = PaddingValues(horizontal = 6.dp..10.dp, vertical = 4.dp)` and `maxLines = 1, softWrap = false`.

### 3.4 Session Navigation & Accidental Back-Button Safety Spec
Applies uniformly across **`RaceScreen`**, **`TrainingSessionScreen`**, **`RampTestScreen`**, and **`RunSessionScreen`**:
1. **Active Session (`!isFinished && !isPaused`):** System Back gesture/button (`BackHandler`) or top-left `ArrowBack` icon **never exits** to the Paddock/Hub. Instead, it immediately **pauses** the session clock/belt/ERG target and opens the translucent **Pause Modal** (`InkNavy @ 96%`, `1.8.dp` `VoltLime` border, `RoundedCornerShape(24.dp)` over `#B80A0E17` scrim).
2. **While Paused (`isPaused && !isFinished`):** Repeated system Back presses are **ignored (disabled)** so an accidental double-swipe from the screen edge cannot discard a ride or run.
3. **Explicit User Resolution:** Inside the Pause Modal, the athlete explicitly chooses:
   - **Resume** (`VoltLime` primary `48.dp` button — resumes immediately, or via the 3-second belt countdown on a treadmill)
   - **End & Save** (`MintSprint` / `CoralClimb` — saves metrics & unlocks Strava `.TCX` upload)
   - **Back to Paddock / Discard & Exit to Hub** (`OutlinedButton` — intentional exit)
4. **Completed Session (`isFinished == true`):** System Back returns directly to the originating Paddock or Hub screen.
