# WattLoop — Next Update Improvements Backlog

## UI & Layout

1. ~~**Paddock Screen — Sticky "Start Race" Button Overlapping Bottom Content**~~ *(Resolved)*
   - **Reported:** 28 Nov 2026
   - **Symptom:** Scrolling all the way to the bottom of `PaddockScreen` leaves the sticky bottom `START ...` button bar partially obscuring the bottom of the `Best Finish Times` (`SavedRecordsCard`) card.
   - **Location:** `app/src/main/java/com/example/ui/screens/PaddockScreen.kt`.
   - **Resolution:** Moved `LazyColumn` (`weight(1f)`) and the sticky bottom `Surface` into a non-overlapping `Column` layout so `SavedRecordsCard` scrolls completely clear above the launch bar.
