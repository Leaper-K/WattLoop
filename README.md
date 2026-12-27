# WattLoop (v2.1.4)

**WattLoop** is an Android indoor smart-bike trainer racing game and structured ERG training app built with Kotlin and Jetpack Compose. Connect a Bluetooth smart trainer (FTMS), standalone crank cadence/power sensor, heart rate monitor, and BLE virtual shifter—or ride in manual mode—to race AI pelotons, train with AI-built ERG intervals, and join live online lobbies across stylized cartoon circuits.

📖 **New to WattLoop?** Read the **[Basic User Guide (`USER_GUIDE.md`)](USER_GUIDE.md)** for sensor setup, race modes, ERG training controls, virtual shifting, playlists, and Strava sync.

---

## Prompt History & Evolution

WattLoop was iteratively designed and built through natural-language prompts, starting in Google AI Studio (v1.0–v1.2) and continuing in Antigravity (v1.3–v2.1):

### 1. Core Concept & Smart Trainer Prototype (v1.0)
> *"Build a simple bicycle racing game to use with an e-bike trainer, featuring real-time cadence and speed tracking and Bluetooth LE connectivity. Base it on a 5 km circuit loop with procedurally generated terrain, leaderboard integration with 5 computer-generated opponents like Micro Machines, cartoon graphics, a minimalist HUD for power output stats, and automatic trainer resistance based on the simulated incline of the virtual track."*

- **Result:** Native Android (Kotlin + Jetpack Compose) app with BLE FTMS/CSC smart trainer support, live power/cadence/speed telemetry, automatic incline resistance control, procedurally generated 5 km top-down cartoon circuits, 5 AI rivals, and a minimalist race HUD.

### 2. Baseline Check & Roadmap Planning
> *"Tested v1 with my trainer and it works well. Explore feasibility for: (1) HRM connection, (2) user nickname with a cartoon face generated from a few questions, (3) high score database / Google Sheets upload for a user league, (4) FTP ramp test to scale computer opponents competitively, (5) 20 km time trial option, (6) online group racing for up to 5 players, and (7) Strava sharing with a course image and overall race stats."*

### 3. Solo & Training Upgrades (v1.1)
> *"Implement the v1.1 Solo & Training upgrades first."*

- **Result:** Added BLE Heart Rate Monitor (HRM) pairing, a questionnaire-driven cartoon rider avatar & nickname builder, an ERG-capable FTP Ramp Test that scales CPU opponent difficulty to the rider's FTP, and a 20 km (4-lap) Time Trial mode against an FTP ghost pacer.

### 4. Cloud, Multiplayer, Standard Circuits & Commentary (v1.2)
> *"Add Firebase to the app and include the v1.2 features. Create 5 standard laps with comical names: (1) flat loop, (2) rolling gentle hills under 4%, (3) 4 short sharp climbs between 5% and 10%, (4) ~2 km Alpine-style climb, and (5) undulating 5% lap. Also add witty, sarcastic comments on the post-race results page."*

- **Result:**
  - **Firebase Auth & Cloud Firestore:** Google Sign-In, synced rider profiles, cloud race history, shareable-code **User Leagues** with CSV export for Google Sheets, and **5-player live online group race lobbies**.
  - **5 Standard 5 km Laps:** *Pancake Alley* (`< 1%`), *Granny's Sunday Stroll* (`< 4%`), *Quad-Buster Quartet* (`5%–10%`), *The Oxygen Debt Express* (`~2 km` Alpine climb), and *The Seasick Rollercoaster* (`±5%` waves).
  - **Post-Race Commentary & Sharing:** Context-aware sarcastic verdicts on the finish podium plus a shareable PNG course card.

### 5. Voice Chat, Mario Kart Visuals & New Race Formats (v1.3)
> *"Add: (1) Voice chat, (2) visuals closer in on the riders like Mario Kart, (3) a 5-lap points race with a sprint on each lap, (4) an FTP handicap option, and (5) a KOM hill-climb challenge on a dedicated hill course."*

- **Result:** Added peer-to-peer UDP in-game voice chat with VAD and HUD mute controls, a toggleable **Mario Kart-style 3D Chase Camera**, **5-Lap Points Race** with intermediate sprint primes, an **FTP Handicap Equalizer**, and the **KOM Mountain Challenge** on *Col du Watt* with 3 categorized summits.

### 6. HUD Redesign & Procedural Cycling Audio
> *"Combine the gradient graph with the power telemetry at the bottom of the screen, unify the top HUD into one clean card, and add Kraftwerk Tour de France-inspired music plus crowd noise."*

- **Result:** Combined bottom telemetry + elevation ribbon dashboard, and added a procedural electro synth soundtrack paired with dynamic roadside spectator cheering and Alpine cowbells.

### 7. Onboarding, Unique Rider IDs & League Management (v1.4)
> *"Require new users to choose a nickname on first login with a unique database-style user ID, standardize League tab buttons to high-contrast grey with light text, make leagues clickable to show the full League Table with a confirmed Delete button, and replace the race log with an Available Leagues directory."*

- **Result:** Mandatory first-login nickname onboarding with a permanent 6-digit **Unique Rider ID** (`#XXXXXX`), sortable **League Table** modal with owner delete confirmation, and an **Available Leagues** directory.

### 8. Handlebar Virtual Steering & 20 km Time Trial Upgrades (v1.5)
> *"Use the phone's motion sensors as virtual steering when mounted on the handlebars, recalculate FTP after a 20 km Time Trial with an option to update the rider's profile, and add live roasting-style sarcastic commentary during the 20 km Time Trial."*

- **Result:** Magnetometer-free `TYPE_GAME_ROTATION_VECTOR` handlebar steering with lane-holding physics, `CENTER` calibration, glowing lane **Boost Pads**, post-TT FTP estimation, and live TT roasting banners.

### 9. Decluttered HUD, BLE Filtering & Direct Strava Upload (v1.6)
> *"Switch handlebar steering to true lane-holding heading physics, declutter the race HUD into a Race Settings modal with a one-tap Screenshot button, filter Bluetooth scans strictly to trainers & HRMs, and add direct Strava workout upload."*

- **Result:** True speed-scaled lane holding, in-race **Settings (⚙️)** modal, one-tap **Screenshot (📸)** saver, cycling-only BLE scan filtering, and 1 Hz `.TCX` telemetry recording with direct **Strava OAuth2 & VirtualRide upload**.

### 10. Strava Roasts, KOM Energy Bank & 25 km Points Race Pacing (v1.7)
> *"Include a WattLoop roast in the Strava description, add a bot energy bank + post-peak elastic band regroup to the KOM Challenge, and structure the 25 km Points Race with Zone 2 recovery regrouping between final-1 km sprint zones."*

- **Result:** **🔥 WattLoop Roast** Strava descriptions, AI climber stamina **energy bank** + valley elastic regrouping, Zone 2 recovery / 1 km sprint Points Race pacing, and GitHub Releases in-app update notifications.

### 11. Structured ERG Training, AI Coach & Free Ride (v1.8)
- **Result:** Dedicated **Train** hub with 6 structured ERG presets, a custom **Workout Block Editor**, a Gemini-powered **AI Workout Builder** (with offline deterministic parser), and open-ended **Free Ride** mode.

### 12. 4-Slot BLE, Virtual Shifting, PB Ghost & Offline Strava Queue (v1.9)
- **Result:** 4 simultaneous BLE slots (Trainer, HRM, Aux Power/Cadence, and **Zwift Click / BLE HID Shifters**), sequential **Virtual Shifting**, automatic **Personal Best (PB) Ghost**, offline **Strava Upload Queue**, Paddock **Best Finish Times** filterable by course/mode, and 4 *Tour de France* audio themes with finish-line crowd cheers/jeers.

### 13. Field-Test Fixes, Split HUD, Vertical Shifter & Living Cycling World (v2.0)
- **Result:**
  - **Reliable FTMS ERG & Manual Resistance:** Indication-gated (`0x80`) FTMS Control Point queue with automatic control recovery, periodic 4s ERG target refresh, and manual **Resistance Level (`1–20`)** controls when ERG is turned off.
  - **Multi-Sensor Cadence Priority:** Per-GATT crank revolution tracking (`Aux Crank > Primary Crank > Trainer FTMS Estimate`) so trainer cadence estimates never overwrite a dedicated cadence sensor.
  - **True Micro-Interval Parsing:** `40/20`, `30/30`, and `30/15` workouts generate multi-set second-accurate surge/float blocks, plus **Minutes + Seconds** sliders in the custom block editor.
  - **Split Top HUD & Vertical `1–14` Side Shifter:** Left/right corner HUD pods keep the road ahead clear (with Standings hidden in Free Ride and collapsed in portrait), paired with a right-edge vertical **`+` / `1..14` / `−`** gear shifter.
  - **Elevation Climbed & Average Speed:** Live `▲+m` elevation climbed and `AVG SPD` (`km/h`) across race/training HUDs, post-ride summaries, and Strava descriptions, plus clean rider nicknames on Paddock records.
  - **Dynamic Sprint Music, Playlist Launcher & Livelier World:** Auto-cycling TDF themes every ~2 minutes with **1.16× sprint tempo boost**, one-tap **Spotify / YouTube Music / Custom Playlist** launcher (auto-muting synth audio), and lush roadside tree groves, **animated waving spectators**, *Flamme Rouge* 1 km arch, crowd barriers, team support cars, hay bales, and spinning bike-wheel monuments.

---

### 14. Treadmill Run Mode — FTPace, Pace Zones & Treadmill ERG (v2.1)
> *"Add a Structured Running & Training Mode on top of the Everlast XV9 BLE FTMS bridge: FTPace tests and 6 pace zones, manual + automated incline with GAP, and a structured pace & incline workout player with safety-first console/safety-key handling."*

- **Result:**
  - **FTMS Treadmill Support:** Treadmill Data (`0x2ACD`) parsing, Target Speed (`0x02`), Target Inclination (`0x03`), Start (`0x07`) / Stop (`0x08`), and Fitness Machine Status (`0x2ADA`) decoding. Treadmills are never auto-started on connect.
  - **FTPace & Zones:** Ramp Test (`+0.5 km/h`/min, 76% of best minute), 20-Min Threshold Test (95% of average), and manual pace / race-time (Riegel) entry seeding 6 pace zones in pace and `km/h`.
  - **Treadmill ERG Player:** Block engine (time or distance, % FTPace ramps, incline ramps), 5-second audio/haptic pre-change warnings, ±10% intensity bias, GAP display & effort lock, outdoor Level-1 baseline, soft-start resume, and automatic back-off when the console or safety key takes over. Includes an offline Simulator Mode.
  - **Library, Builder & History:** 7 run presets, custom run builder, local run history with time-in-zone, and Strava *Virtual Run* upload.

---

## Key Features Overview

- **4-Slot Bluetooth LE:** Simultaneous FTMS Smart Trainer, BLE Heart Rate Monitor, Aux Power/Cadence sensor, and BLE Virtual Shifter—plus on-screen manual pedal mode.
- **5 Race Formats + Structured ERG Training:** *5 km Scratch*, *25 km Points Race*, *KOM Challenge*, *20 km Time Trial*, *Free Ride*, *FTP Ramp Test*, 6 ERG presets, custom block builder, and AI Workout Coach.
- **Treadmill Run Mode:** FTMS treadmill speed & incline control (Everlast XV9 bridge), FTPace Ramp / 20-Min tests, 6 pace zones, 7 run presets, custom run builder, GAP effort lock, and run history.
- **6 Courses & Living Cartoon World:** 5 signature elevation profiles + *Col du Watt* + procedural seeds across 3 biomes (*Sunny Toybox*, *Alpine Ridge*, *Coastal Loop*) with waving spectators, cycling landmarks, and Mario Kart-style 3D Chase Cam or Overhead Cam.
- **Online Multiplayer, Leagues & Strava:** 5-player live rooms with UDP voice chat, club leagues with Google Sheets CSV export, and 1 Hz `.TCX` Strava uploads with offline queueing.

---

## Documentation
- **[Basic User Guide (`USER_GUIDE.md`)](USER_GUIDE.md)** — Setup, sensors, controls, modes, ERG workouts, music/playlists, and Strava sync.
- **[Design Specification Sheet (`DESIGN_SHEET.md`)](DESIGN_SHEET.md)** & **[Visual PDF Spec (`WattLoop_Design_Sheet.pdf`)](WattLoop_Design_Sheet.pdf)** — Token-level color swatches, bundled font scale, translucent HUD glass specs, floating Ride Start CTA blueprint, and session Back-button pause UX.
- **[Style Guide (`STYLE_GUIDE.md`)](STYLE_GUIDE.md)** — Color palette, typography, card/button standards, layout rules, and world/tone guidelines.
- **[Next Update Backlog (`NEXT_IMPROVEMENTS.md`)](NEXT_IMPROVEMENTS.md)** — Queued UI & gameplay polish items.

---

## Tech Stack
- **Language & UI:** Kotlin, Jetpack Compose, Material 3
- **Local Storage:** Room Database, Jetpack DataStore Preferences
- **Sensors & Audio:** Android BLE (FTMS / CPS / CSC / HRM / HID), Motion Sensors (`TYPE_GAME_ROTATION_VECTOR`), Android `AudioTrack` / `AudioRecord` (procedural PCM synth & UDP voice)
- **Cloud & Integrations:** Firebase Authentication, Cloud Firestore, Firebase Analytics, Strava OAuth2 & Uploads API (`.TCX`)

---

## Building Locally

1. Open the project in **Android Studio** (or set `JAVA_HOME` to Android Studio's JBR).
2. Run unit tests and assemble the debug APK:
   ```powershell
   .\gradlew.bat testDebugUnitTest assembleDebug
   ```
3. The built APK is output to `app/build/outputs/apk/debug/app-debug.apk`.

---

## Support & Feedback

- **Support WattLoop:** If you enjoy riding or running with WattLoop, you can [buy me a coffee on Ko-fi](https://ko-fi.com/leaperk).
- **Feedback & Bug Reports:** Share reviews, feature ideas, or bug reports on [GitHub Issues / Discussions](https://github.com/Leaper-K/WattLoop/issues).
