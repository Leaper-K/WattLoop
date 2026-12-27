# WattLoop — Visual & UI Style Guide

WattLoop blends **playful arcade racing** (*Micro Machines* / *Mario Kart* energy) with **high-contrast indoor cycling & treadmill telemetry**. Every screen should feel bold, legible at a glance while sweating on a bike or treadmill, and free of visual clutter.

---

## 1. Color Palette

Defined in `app/src/main/java/com/example/ui/theme/Color.kt` and mapped in `Theme.kt` (`dynamicColor = false` so brand colors remain consistent across devices).

### Brand & Primary Colors
| Token | Hex | Role |
| :--- | :--- | :--- |
| **`VoltLime`** | `#C8F526` | Primary arcade CTA, active ERG/boost highlight, dark-mode primary accent |
| **`CobaltBlue`** | `#166AFE` | Light-mode primary, pause/action buttons, finish-time highlights |
| **`CobaltDark`** | `#0E47B8` | Dark-mode secondary container, pressed/deep blue accents |

### Neutrals & Surfaces
| Token | Hex | Role |
| :--- | :--- | :--- |
| **`InkNavy`** | `#141821` | Dark-mode background, hero workout cards, crisp 2dp arcade borders (`OutlineStroke`) |
| **`AsphaltDark`** | `#232936` | Dark-mode card surface |
| **`SlateMuted`** | `#5A6478` | Muted labels and secondary metadata in light mode |
| **`PaperCream`** | `#F6F8FC` | Light-mode app background |
| **`SurfaceWhite`** | `#FFFFFF` | Light-mode card surface |

### Telemetry, Training Zones & World Accents
| Token | Hex | Usage |
| :--- | :--- | :--- |
| **`SkyCyan`** | `#2CD4FF` | Z2 Endurance, cadence readouts, music/playlist actions |
| **`MintSprint`** | `#1CE89A` | Z3/Sprint highlights, BLE connected status, distance, GAP lock ON |
| **`SunGold`** | `#FFC933` | Z4/Tempo, incline controls, KOM & podium highlights |
| **`Tangerine`** | `#FF8C24` | High-tempo alerts and warm accents |
| **`CoralClimb`** | `#FF5A36` | Climbs, heart rate (`BPM`), **End & Save** / **STOP** destructive actions |
| **`BubblegumViolet`** | `#A259FF` | VO2 / anaerobic highlights and special power-ups |

---

## 2. Typography

Defined in `app/src/main/java/com/example/ui/theme/Type.kt` using three bundled fonts:

| Role | Font Family | Scale / Usage |
| :--- | :--- | :--- |
| **Arcade Display & Headings** | **Fredoka** | `displayLarge` (`42sp` Bold), `headlineMedium` (`26sp` Bold), `titleLarge` (`20sp` SemiBold) — screen titles, banners, major CTAs |
| **UI & Body Copy** | **Plus Jakarta Sans** | `titleMedium` (`16sp` Bold), `bodyLarge` (`15sp` Medium), `bodyMedium` (`13sp`), `labelLarge` (`13sp` Bold) — descriptions, settings, buttons |
| **Telemetry, Timers & Badges** | **JetBrains Mono** | `labelSmall` (`11sp` Bold), plus `26sp–44sp` tabular readouts — Watts, Pace, Cadence, HR, Distance, Block Countdowns, and uppercase micro-labels |

---

## 3. Shape, Borders & Elevation

- **Hero & Feature Cards:** `RoundedCornerShape(18.dp–22.dp)` with a `1.dp–2.dp` border (`InkNavy` / `OutlineStroke` on light cards; active zone color or `VoltLime` / `SkyCyan` on dark hero cards).
- **Translucent HUD Glass Pods & Floating Launch CTA:** `InkNavy.copy(alpha = 0.84f..0.88f)` (`#D6141821`–`#E0141821`), `RoundedCornerShape(16.dp–20.dp)`, `1.2.dp–1.8.dp` border (`#3DFFFFFF` translucent white on passive telemetry pods; `VoltLime` `#C8F526` on the floating `58.dp` Paddock Ride Start pod), floating inside a transparent `Box` with `0.dp` shadow slab.
- **Action Buttons:** `RoundedCornerShape(12.dp–14.dp)`, `42.dp–48.dp` height (`58.dp` for floating bottom launch CTAs).
- **Pills & Status Badges:** `RoundedCornerShape(8.dp–10.dp)` with uppercase `JetBrains Mono` (`10sp–11sp`).

---

## 4. Layout & Responsive Rules

1. **Transparent Floating Bottom CTAs with Full Scroll Clearance:**
   - Float primary launch CTAs (such as Paddock's `start_race_button`) at `Alignment.BottomCenter` inside a **transparent** `Box` (`Color.Transparent`, zero solid background bar) using translucent HUD-pod styling (`InkNavy @ 84%` + `1.8.dp` `VoltLime` border), and give the underlying `LazyColumn` `bottom = 104.dp` `contentPadding` so cards glide behind the pod while scrolling completely clear at the bottom.
2. **Accidental Back-Button Session Protection:**
   - Never exit an unfinished ride, workout, ramp test, or treadmill run on system Back (`BackHandler`) or top-left Back-arrow taps. Pressing Back during an active session must **pause** the session (staying paused on repeated Back presses) and display a modal Pause overlay with a primary `VoltLime` **Resume** action alongside explicit **End & Save** and **Discard / Exit** choices.
3. **No Button Text Wrapping or Clipping:**
   - Always override Material 3's wide default horizontal padding on row buttons with `contentPadding = PaddingValues(horizontal = 6.dp..10.dp, vertical = 4.dp)` and `maxLines = 1, softWrap = false`.
4. **Aligned Telemetry Columns:**
   - Side-by-side primary readouts (e.g., `ERG TARGET` vs. `ACTUAL POWER`) must use `verticalAlignment = Alignment.Top` and equal `Modifier.weight(1f)` columns so numbers share a horizontal baseline even when one side has a status line underneath.
   - Multi-metric rows (`CADENCE`, `AVG SPD`, `HR`, `DIST`) use `Modifier.weight(1f)` per cell with the unit (`RPM`, `km/h`, `BPM`, `km`) on a dedicated line below the numeric value.
5. **Single-Screen Active Session Fit:**
   - Active workout/run HUDs must fit cleanly inside `statusBarsPadding()` and `navigationBarsPadding()` on standard portrait phones without requiring scrolling.
6. **Unobstructed Race Corridor:**
   - Keep the central road clear during races using split Left/Right corner HUD pods and a right-edge vertical `1–14` gear shifter.

> See [`DESIGN_SHEET.md`](DESIGN_SHEET.md) and [`WattLoop_Design_Sheet.pdf`](WattLoop_Design_Sheet.pdf) for the complete token-level color, font, HUD translucency, and component specification sheet.

---

## 5. World, Audio & Copy Tone

- **Cartoon World:** Cel-shaded riders and props with crisp `OutlineStroke` (`#141821`) outlines across three biomes (*Sunny Toybox*, *Alpine Ridge*, *Coastal Loop*), animated waving spectators, *Flamme Rouge* 1 km arches, and `"ALLEZ!"` road chalk.
- **Audio:** Kraftwerk-inspired procedural electro synth themes with dynamic `1.16×` sprint tempo surges, paired with optional external music app launching (which auto-mutes the in-app synth).
- **Copy Voice:** Punchy, playful, and slightly cheeky — e.g., sarcastic post-race podium verdicts and *WattLoop Roasts* in Strava descriptions.
