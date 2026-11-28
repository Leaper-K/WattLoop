# WattLoop — Next Update Improvements Backlog

## UI & Layout

1. **Paddock Screen — Sticky "Start Race" Button Overlapping Bottom Content**
   - **Reported:** 28 Nov 2026
   - **Symptom:** Scrolling all the way to the bottom of `PaddockScreen` leaves the sticky bottom `START ...` button bar partially obscuring the bottom of the `Best Finish Times` (`SavedRecordsCard`) card.
   - **Location:** `app/src/main/java/com/example/ui/screens/PaddockScreen.kt` (`LazyColumn` `contentPadding(bottom = 108.dp)` vs. sticky `Alignment.BottomCenter` `Surface` with `navigationBarsPadding()` + `58.dp` button + `24.dp` padding).
   - **Planned Fix:** Increase `LazyColumn` bottom `contentPadding` (accounting for `navigationBars` insets + CTA height, ~`136.dp`–`148.dp`) or move the sticky launch bar into a dedicated non-overlapping bottom slot above the `Scaffold` navigation bar so the last card scrolls completely clear above the button.
