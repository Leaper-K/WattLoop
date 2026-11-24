# WattLoop (v1.7)

**WattLoop** is an Android indoor smart-bike trainer racing game built with Kotlin and Jetpack Compose. Connect a Bluetooth smart trainer (FTMS) and heart rate monitor—or ride in manual mode—to race AI pelotons and live online lobbies across stylized cartoon circuits, mountain passes, points races, and FTP ramp tests.

---

## Prompt History & Evolution

WattLoop was iteratively designed and built through a series of natural-language prompts, starting in Google AI Studio (v1.0–v1.2) and continuing in Antigravity (v1.3–v1.4):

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
  - **5 Standard 5 km Laps:**
    1. *Pancake Alley* (Flat `< 1%`)
    2. *Granny's Sunday Stroll* (Rolling gentle hills `< 4%`)
    3. *Quad-Buster Quartet* (4 short sharp climbs `5%–10%`)
    4. *The Oxygen Debt Express* (`~2 km` Alpine climb + descent)
    5. *The Seasick Rollercoaster* (Undulating `±5%` waves)
  - **Post-Race Commentary & Sharing:** Context-aware sarcastic verdicts on the finish podium plus a rendered PNG course card (circuit map, stats, and quote) for sharing to Strava or social apps.

### 5. Voice Chat, Mario Kart Visuals & New Race Formats (v1.3)
> *"Add: (1) Voice chat, (2) visuals closer in on the riders like Mario Kart, (3) a 5-lap points race with a sprint on each lap, (4) an FTP handicap option, and (5) a KOM hill-climb challenge on a dedicated hill course."*

- **Result:** Added peer-to-peer UDP in-game voice chat with VAD and HUD mute controls, a toggleable **Mario Kart-style 3D Chase Camera** alongside the overhead view, **5-Lap Points Race** with intermediate sprint primes, an **FTP Handicap Equalizer**, and the **KOM Mountain Challenge** on *Col du Watt* with 3 categorized summits.

### 6. HUD Redesign & Procedural Cycling Audio
> *"Combine the gradient graph with the power telemetry at the bottom of the screen, unify the top HUD into one clean card (position on the left with distance and timer stacked below, standings, and control toggles underneath), and add Kraftwerk Tour de France-inspired music plus crowd noise."*

- **Result:** Rebuilt the race HUD into a unified top card and combined bottom telemetry + elevation ribbon dashboard, and added a procedural 126 BPM electro synth soundtrack paired with dynamic roadside spectator cheering and Alpine cowbells.

### 7. Onboarding, Unique Rider IDs & League Management (v1.4)
> *"Require new users to choose a nickname on first login with a unique database-style user ID, standardize League tab buttons to high-contrast grey with light text, make leagues clickable to show the full League Table with a confirmed Delete button, and replace the race log with an Available Leagues directory."*

- **Result:** Added mandatory first-login nickname onboarding with a permanent 6-digit **Unique Rider ID** (`#XXXXXX`), high-contrast slate-grey buttons across Leagues and Paddock screens, a clickable sortable **League Table** modal with owner delete confirmation, and an **Available Leagues** directory with *Request to Join*.

### 8. Handlebar Virtual Steering & 20 km Time Trial Upgrades (v1.5)
> *"Use the phone's motion sensors as virtual steering when mounted on the handlebars, recalculate FTP after a 20 km Time Trial with an option to update the rider's profile, and add live roasting-style sarcastic commentary during the 20 km Time Trial."*

- **Result:** Added magnetometer-free `TYPE_GAME_ROTATION_VECTOR` handlebar steering (`±18°` lock, deadzone, vibration smoothing, live HUD steering bar + one-tap `CENTER`, and glowing Mario Kart-style lane **Boost Pads**), post-TT FTP estimation with a one-tap **Update My FTP** button, and live context-aware roasting banners during the 20 km Time Trial.

### 9. Decluttered HUD, BLE Filtering & Direct Strava Upload (v1.6)
> *"Switch handlebar steering to true lane-holding heading physics, declutter the race HUD into a Race Settings modal with a one-tap Screenshot button, filter Bluetooth scans strictly to trainers & HRMs, and add direct Strava workout upload."*

- **Result:** Upgraded steering to true speed-scaled heading/velocity lane holding, moved steering/Bluetooth/audio into an in-race **Settings (⚙️)** modal, replaced the camera toggle with a one-tap **Screenshot (📸)** saver (`Pictures/WattLoop`), restricted BLE scans strictly to cycling trainers and HRMs, and added 1 Hz `.TCX` telemetry recording with direct **Strava OAuth2 & VirtualRide workout upload**.

### 10. Strava Roasts, KOM Energy Bank & 25 km Points Race Pacing (v1.7)
> *"Include a WattLoop roast in the Strava description, add a bot energy bank + post-peak elastic band regroup to the KOM Challenge, and structure the 25 km Points Race with Zone 2 recovery regrouping between final-1 km sprint zones."*

- **Result:** Added dedicated **🔥 WattLoop Roast** headers & quips to Strava activity descriptions, gave AI climbers a stamina **energy bank** plus descent/valley **elastic band regrouping** on *Col du Watt*, and tuned the 25 km Points Race so the peloton regroups at Zone 2 recovery pace for the first 4 km of each lap before exploding into a 1 km sprint prime battle (plus lightweight GitHub Releases in-app update checking).

---

## Game Features

### Smart Trainer & Sensor Integration
- **Bluetooth Low Energy (BLE)**: Connects to FTMS smart trainers (automatic grade/incline resistance simulation, live watts, cadence, and speed), Cycling Power Service (CPS) meters, and Bluetooth Heart Rate Monitors (HRM).
- **Manual Pedal Mode**: Built-in wattage slider and sprint burst controls so you can test and play without a connected trainer.

### Race Modes & Training
- **5 km Circuit Race**: 1-lap head-to-head race against 5 AI rivals with drafting slipstreams and dynamic pacing.
- **20 km Time Trial**: 4-lap solo pacing effort against a live ghost paced to your FTP.
- **5-Lap Points Race**: 25 km race awarding intermediate sprint points at the end of every lap (5, 3, 2, 1 pts, with double points on the final lap).
- **KOM Mountain Challenge**: Dedicated climbing event on *Col du Watt* featuring 3 categorized mountain summits (Cat 3, Cat 2, and HC) with summit prime banners and KOM points.
- **FTP Handicap Equalizer**: Optional toggle that scales effective power output relative to each rider's FTP so cyclists of different fitness levels can race competitively together.
- **Guided FTP Ramp Test**: Progressive ERG-style ramp workout that calculates and saves your updated FTP.

### Courses, Visuals & Audio
- **Comical Standard Laps & Custom Seeds**: 5 themed standard elevation profiles (*Pancake Alley*, *Granny's Sunday Stroll*, *Quad-Buster Quartet*, *Oxygen Debt*, *Seasick Rollercoaster*), the dedicated *Col du Watt* mountain course, plus randomized custom track seeds across multiple visual biomes.
- **Dual Camera Modes**: Toggle live between the close-in **Mario Kart-style 3D Chase Cam** (with corner banking and animated pedaling avatars) and a full-circuit **Overhead View**.
- **Cartoon Rider Customizer**: Personalize your nickname, FTP, riding vibe, eyewear, hair style, skin tone, and jersey kit.
- **Procedural Soundtrack & Crowd FX**: Lightweight real-time PCM synth engine delivering a 126 BPM *Tour de France*-inspired electro loop plus dynamic spectator cheering and Alpine cowbells.

### Online Multiplayer, Voice Chat & Leagues
- **5-Rider Online Group Lobbies**: Host or join multiplayer races with a 6-character room code, live ready checks, and synchronized rider positions.
- **In-Game Voice Chat**: Low-latency peer-to-peer UDP voice chat with Voice Activity Detection (VAD), speaking indicators, and a one-tap HUD mute toggle.
- **User Onboarding & Unique Rider IDs**: New players choose their own nickname on first sign-in and receive a permanent 6-digit Rider ID (`#XXXXXX`) displayed across profiles, lobbies, league tables, and CSV exports.
- **User Leagues & Available Leagues**:
  - Create custom club leagues, share join codes, or browse the **Available Leagues** directory and tap **Request to Join**.
  - Tap any league card to open the full **League Table** modal with live sorting (5K Time, Peak Watts, Races), Google Sheets **Export CSV**, and owner **Delete League** with confirmation.
- **Post-Race Commentary & Posters**: Witty sarcastic race verdicts and shareable finish posters.

---

## Tech Stack
- **Language & UI**: Kotlin, Jetpack Compose, Material 3
- **Local Storage**: Room Database, Jetpack DataStore Preferences
- **Sensors & Audio**: Android BLE (FTMS / CPS / HRM), Android `AudioTrack` / `AudioRecord` (procedural synth & UDP voice)
- **Cloud Services**: Cloud authentication and real-time league/lobby synchronization

---

## Building Locally

1. Open the project in **Android Studio** (or set `JAVA_HOME` to Android Studio's JBR).
2. Run unit tests and assemble the debug APK:
   ```powershell
   .\gradlew.bat testDebugUnitTest assembleDebug
   ```
3. The built APK is output to `app/build/outputs/apk/debug/app-debug.apk`.
