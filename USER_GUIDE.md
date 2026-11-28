# WattLoop — Basic User Guide

Welcome to **WattLoop**, an indoor smart-trainer cycling game and structured ERG workout companion for Android. This guide covers everything you need to get set up, pair sensors, race, train, and sync rides to Strava.

---

## 1. Quick Start (First Launch)

1. **Sign In:** Launch WattLoop and sign in with your Google account so your profile, race records, and league standings stay synced.
2. **Choose Your Nickname:** On first sign-in, enter your rider nickname (2–20 characters). WattLoop automatically assigns you a permanent 6-digit **Rider ID** (`#XXXXXX`).
3. **Set Up Your Profile & FTP:** Tap **Edit Face** on the Paddock screen to customize your cartoon rider (expression, eyewear, hair/beard, skin tone, and jersey colour) and set your **FTP (Functional Threshold Power in Watts)**.
   - *Not sure of your FTP?* Tap **FTP Ramp Test** on the Paddock or **Train** tab to run a guided progressive test that calculates it automatically.

---

## 2. Connecting Bluetooth Sensors

Tap **Sensors** in the top-right of the Paddock (or **⚙️ Settings → Manage** during a ride) to pair up to **4 Bluetooth LE devices simultaneously**:

| Slot | Device Type | What It Does |
| :--- | :--- | :--- |
| **1. Smart Trainer (FTMS)** | Wahoo, Tacx, Elite, Zwift Hub, JetBlack, etc. | Simulates road gradients automatically in races & Free Ride, and locks target wattage in ERG workouts. |
| **2. Heart Rate Monitor** | Chest strap or optical arm band (BLE HRM) | Streams live BPM, average HR, and max HR to your HUD and Strava `.TCX` file. |
| **3. Power / Cadence Sensor** | Crank cadence (CSC) or power pedals/crank (CPS) | Takes automatic priority over trainer cadence estimates for accurate RPM readings. |
| **4. Virtual Shifter** | Zwift Click / Play or BLE HID button remote | Shifts virtual gears (`1`–`14`) directly from your handlebars. |

> **No trainer handy?** If no power sensor is connected, WattLoop automatically displays an on-screen **Pedal Effort Slider** and **SPRINT** burst button so you can test courses or play anywhere.

---

## 3. App Modes & Navigation Tabs

Use the bottom navigation bar (or side rail on tablets/landscape) to switch between four main hubs:

### A. Solo & Laps (Paddock)
- **Choose a Mode:**
  - **5 km Scratch Race:** 1-lap race against 5 AI riders scaled to your FTP (plus your **PB Ghost** once you set a course record).
  - **5-Lap Points Race (25 km):** Zone 2 peloton cruising for the first 4 km of each lap, followed by a full-gas 1 km sprint prime at every lap banner (double points on Lap 5).
  - **KOM Mountain Challenge:** Climb *Col du Watt* across 3 categorized summits (Cat 3, Cat 2, and Cat 1 HC) for polka-dot King of the Mountains points.
  - **20 km Time Trial:** 4-lap pacing test against a steady FTP Ghost, complete with live commentary and an optional post-ride **Update My FTP** calculation.
  - **Free Ride (Open Loop):** Ride as many laps as you want at your own pace with lane power-ups; pause anytime and tap **End & Save Ride** to upload to Strava.
- **Pick a Course & Biome:** Choose from *Pancake Alley* (`<1%`), *Granny's Sunday Stroll* (`<4%`), *Quad-Buster Quartet* (`5–10%` punches), *The Oxygen Debt Express* (`~2 km` Alpine climb), *The Seasick Rollercoaster* (`5%` rollers), *Col du Watt KOM*, or roll a random **Mystery Chaos** seed.
- **Optional Toggles:**
  - **FTP Handicap Equalizer:** Normalizes speeds by `% of FTP` so riders of different power levels can race wheel-to-wheel fairly.
  - **Handlebar Steering:** Uses your phone's motion sensors when mounted on your handlebars to carve lanes and hit (or dodge) **Boost Pads**.

### B. Train (Structured ERG & AI Coach)
- **Built-In Presets:** Jump straight into *Zone 2 Aerobic Base*, *Sweet Spot 3×8*, *Threshold 2×15*, *VO2 Max 5×3*, *40/20 Micro-Sprints*, or *Active Recovery Spin*.
- **AI Workout Builder:** Type what you want in plain English (e.g., *"30 min 40/20 sprint intervals"* or *"45 min climbing sweet spot 3x8 min"*) and tap **Generate Workout** to create editable blocks scaled to your FTP.
- **Custom Block Editor:** Tap **Build Blocks** (or **Edit Blocks** on any workout) to add warmup, work, float/recovery, and cooldown blocks using **Minutes** and **Seconds** sliders.

### C. Leagues
- **Create or Join:** Start a private club league and share its 6-character **Join Code**, or join a community club from the **Available Leagues** directory.
- **League Tables & Sheets Export:** Tap any league card to sort riders by **5K Time**, **Peak Watts**, or **Total Races**, or tap **Export CSV** to share directly into Google Sheets.

### D. Group (Online 5-Rider Lobbies)
- **Host or Join:** Create a live multiplayer race room (up to 5 human riders) and share the 6-character room code with friends.
- **Voice Chat:** Talk hands-free during group races using built-in voice activity detection—tap the **🎙️ Mic** icon in the top-right HUD anytime to mute/unmute.

---

## 4. In-Ride HUD, Shifting & Controls

```
┌──────────────────────┐                  ┌──────────────────────┐
│ [1ST/6] LEAD         │   (Open Road)    │  [📸] [🎙️] [⚙️] [⏸]  │
│ L1/1 • 2.40 / 5.0 KM │                  │  STANDINGS ▾         │
│ TIME 04:12.8         │                  └──────────────────────┘
└──────────────────────┘                                   ┌─────┐
                                                           │  +  │
                                                           │GEAR │
                                                           │  8  │
                                                           │  −  │
                                                           └─────┘
┌────────────────────────────────────────────────────────────────┐
│ [+3.5% FTMS] [▲+42m] ═══════ Elevation Ribbon ═══════ [Radar] │
│  POWER (W)  │ CADENCE (RPM) │  HR (BPM)  │ SPEED │  AVG SPD   │
└────────────────────────────────────────────────────────────────┘
```

- **Vertical Gear Shifter (Right Edge):**
  - Tap **`+`** (top) to shift **up** into a harder gear; tap **`−`** (bottom) to shift **down** into an easier climbing gear.
  - Gears are numbered **`1` (easiest)** to **`14` (hardest)**. You can also shift with a paired BLE shifter, keyboard (`+`/`-` or `W`/`S`), or gamepad shoulder buttons.
- **Race Settings (`⚙️` Top-Right):**
  - Toggle **Handlebar Steering** on/off and tap **Center** while holding your bars straight to calibrate.
  - Manage **Bluetooth Sensors** mid-ride without losing progress.
  - Toggle in-game **Music & Crowd FX**, skip to the **Next Tune**, or tap **Music App** / **Open Playlist** to mute WattLoop's synth soundtrack and launch Spotify, YouTube Music, or your saved cycling playlist URL.
- **Structured ERG Workout Controls:**
  - **ERG: ON:** Your smart trainer automatically adjusts resistance to hold the block's target wattage at any cadence. Use **`-5% Bias` / `+5% Bias`** (`70%–130%`) to nudge workout intensity down or up.
  - **ERG: OFF:** Switches to manual trainer brake control (**Level `1`–`20`**) using **`− Resist` / `+ Resist`**.

---

## 5. Saving Rides & Strava Sync

- **Direct Strava Upload (`.TCX`):** Connect Strava once on the Paddock card (or at the end of a ride). Tap **Upload Workout to Strava (.TCX)** on any Finish Podium or Workout Complete screen to upload full 1 Hz power, cadence, heart rate, speed, distance, and elevation data.
- **Offline Queue:** If you finish a ride in a garage or pain cave without Wi-Fi, WattLoop automatically saves the `.TCX` workout to an offline queue and syncs it to Strava once you're back online.
- **Share Course Poster & Screenshots:** Tap **📸** during a race to save a clean screenshot to `Pictures/WattLoop`, or tap **Share Course Card (PNG)** on the finish screen to share a summary card with your stats and post-race verdict.
