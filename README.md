# WattLoop (v1.4)

**WattLoop** is an Android indoor smart-bike trainer racing game built with Kotlin and Jetpack Compose. Connect a Bluetooth smart trainer (FTMS) and heart rate monitor—or ride in manual mode—to race AI pelotons and live online lobbies across stylized cartoon circuits, mountain passes, points races, and FTP ramp tests.

---

## Summary of Main Prompts & Evolution

WattLoop was iteratively designed and built through a series of feature prompts:

1. **Solo & Training Upgrades**: Added guided FTP Ramp Testing, rider profile customization with cartoon avatars, and local race history tracking.
2. **Cloud Sync, Leagues & Standard Laps**: Introduced cloud-backed profiles, user cycling leagues with Google Sheets CSV export, 5 comical standard circuit laps (ranging from flat loops to Alpine climbs), and witty sarcastic post-race commentary.
3. **Multiplayer, Voice Chat & New Race Formats**:
   - Peer-to-peer **in-game voice chat** for online group lobbies.
   - Closer **Mario Kart-style chase camera** visuals alongside an overhead tactical view.
   - **5-Lap Points Race** with intermediate sprint primes on every lap.
   - **FTP Handicap Equalizer** to level competition based on each rider's FTP.
   - **KOM Mountain Challenge** on a dedicated climbing course (*Col du Watt*) with categorized summit points.
4. **HUD Redesign & Procedural Audio**:
   - Combined the elevation gradient ribbon, incline badge, mini-map, and power/cadence/HR/speed metrics into a unified bottom telemetry bar.
   - Consolidated position, points, lap/distance, elapsed timer, expandable standings, and quick toggles into a single top HUD card.
   - Added a procedural electro soundtrack inspired by Kraftwerk's *Tour de France*, paired with dynamic roadside crowd cheering and Alpine cowbells that swell on sprints and mountain summits.
5. **Onboarding, Rider IDs & League Management**:
   - Mandatory first-login nickname selection paired with a permanent 6-digit **Unique Rider ID** (`#XXXXXX`).
   - High-contrast slate-grey buttons with light text across Leagues and Paddock screens.
   - Clickable **League Table** modal with live sorting, owner **Delete League** confirmation dialog, and an **Available Leagues** directory with *Request to Join*.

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
