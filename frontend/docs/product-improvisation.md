# Nutridiet — product improvisation

## Research first

**Market** (MyFitnessPal, Cronometer, MacroFactor, Yazio, Lifesum, Fitia, Noom, Lose It!):

| Finding | Source | What it means for this app |
|---|---|---|
| Logging friction is the top reason people quit tracking | Fimbl 2026 comparison, StrideFuel 2025 | Every log action must be one tap and give instant feedback |
| Adherence beats precision: an app used consistently at ±1.4% beats a precise app that is abandoned | Health Tech Reviews 2025 | Prefer simple, fast entry over exhaustive fields |
| MacroFactor's differentiator is an **adaptive** calorie target derived from measured intake + weight change, not a static formula | MacroFactor reviews 2025-2026 | Ship a real adaptive expenditure estimate |
| Barcode scan, history and basic macro goals are expected to be free | Fimbl 2026 | Do not paywall the core loop |
| "How the app treats an off day" decides retention | Fimbl 2026 | No guilt copy; show remaining budget neutrally |

**Evidence** (BCT research):
- JMIR mHealth 2025 systematic review + meta-analysis: the most used behaviour-change techniques in effective app trials are self-monitoring of behaviour (n=25) and goal setting/planning (n=24); app interventions reduced weight by 1.45 kg on average.
- Obesity Reviews 2021 meta-analysis: digital self-monitoring of **diet and activity together** produced −2.87 kg and a −182 kcal/day intake reduction; tailored interventions were more effective than generic ones.
- Component network meta-analysis 2025: "best bets" are information/education, specialist contact and **incentives/rewards**.

Design decision that follows: build the **self-monitoring → feedback → goal setting** triangle properly, tailoring every target to the individual, and make expenditure adaptive. Do not add AI photo logging (needs a model + backend) or a crowd food database (needs a server).

## What was built

### 1. Nutrition engine — `data/NutritionMath.kt`
- BMR: Mifflin-St Jeor (sex-specific constants).
- TDEE = BMR × activity factor (1.2 … 1.9).
- Calorie target = TDEE + goal delta, where the delta is `7700 kcal × kg/week / 7`; clamped to a 1500/1200 kcal safety floor.
- Macro split: protein 1.8 g/kg (cut, gain) or 1.6 (maintain), fat 25% of kcal, carbs the remainder; protein capped at 35% of the budget.
- BMI + category (Asian cut-offs: 23 and 25).
- **Adaptive expenditure**: `expenditure ≈ average intake − (Δweight × 7700) / days`, needs ≥7 logged days and a weight change.
- Weight trend by least squares over all weighings (kg/week).

### 2. Persistent log — `data/LogRepository.kt`
JSON in SharedPreferences: food entries per day with meal bucket, activities, water, weighings. Provides day totals, N-day series, streaks, weight trend and the adaptive estimate. Offline, no backend, no new dependencies.

### 3. Food catalogue — `data/FoodCatalog.kt`
The 7 foods from the UI with their real macros, keyed by the "+" button that logs them, plus search and "fits in remaining kcal".

### 4. Screens wired to real data
| Screen | Before | Now |
|---|---|---|
| Home | hard-coded 1.580 / 2.000 kcal, macros 88/165/42 | ring, kcal, macros, water and burned calories all from the log; "+250 ml" writes water; greeting from clock and profile |
| Foods | "+" only showed a toast | "+" writes a real entry with the correct meal bucket, summary shows today's total, tap the toast to undo |
| Activities | save only changed button text | writes a real activity, summary ring/minutes/kcal recompute against a burn goal derived from TDEE, sticky save bar above the nav, real date |
| Profile | static 68.5 / 22.4 / 1.980 | weight, BMI + category, BMR/TDEE and target computed from the profile |
| **Settings (new)** | system App-info page | body data, sex, activity level, goal, rate; live recalculation; reset log |
| **Insights (new)** | none | 7-day intake chart vs target, adherence %, streak, adaptive expenditure vs formula, weight trend, today's log with delete |

## Verification

- `./gradlew :app:testDebugUnitTest` — 12 tests, all pass. The suite caught a real sign error in the adaptive formula (expenditure = intake − stored energy), now fixed.
- Emulator, end to end:
  - target 1.703 kcal for 68.5 kg / 175 cm / 29 y / light / −0.5 kg per week (matches the hand calculation in the test),
  - logging chicken → ring 165 kcal, protein 31/123 g,
  - logging 30 min of running → 240 kcal, ring caption 240/350 kcal, 69%,
  - changing weight to 80 kg → BMR 1.753, TDEE 2.411, target 1.861, protein 144 g,
  - Home remaining 1.936 kcal = 1.861 − 165 + 240,
  - no `FATAL EXCEPTION` in logcat.

## Not done (and why)

- **AI photo / voice logging** — needs a model and a backend; faking it would be worse than not having it.
- **Barcode scanning** — needs a large verified food database; a stub scanner would produce wrong numbers.
- **Local reminders** — needs `POST_NOTIFICATIONS` (API 33) plus an alarm, and the profile already has a reminder switch that is not yet backed by a scheduler.
- **Micronutrients (Cronometer's strength)** — the catalogue has no micronutrient data.
- **Goal weight / projection UI** — `weeksToGoal` exists in the engine but is not surfaced yet.

---

# Round 2 — Settings redesign + deferred items

The user supplied an HTML reference for the settings screen (grouped cards, icon +
title + trailing value/switch rows, toast feedback). That pattern is now the app's
settings screen, and the deferred items around it were implemented.

## Settings screen (rebuilt)

Sections: **Target Harian** (live summary + projection) · **Data Tubuh & Target** ·
**Notifikasi & Pengingat** · **Tampilan** · **Data & Riwayat** · **Tentang Aplikasi**.

Every row does something real; there are no decorative toggles.

## Local reminders (the deferred item)

`reminders/Reminders.kt` — AlarmManager + `ReminderReceiver`, no server:

| Reminder | Schedule | Notification copy comes from the log |
|---|---|---|
| Minum air | every 2 h, first at 08.00 | "1.750 / 2.500 ml — kurang 750 ml lagi" |
| Catat makanan | 07.00 / 12.00 / 18.00 daily | "Sisa anggaran hari ini 420 kcal…" |
| Laporan mingguan | Sunday 19.00 | "5/7 hari tercatat · rata-rata 1.780 kcal" |

- `POST_NOTIFICATIONS` is requested through `ActivityResultContracts.RequestPermission`;
  if denied, the switch is rolled back and the user is told why.
- Channel `nutridiet_reminders` is created at app start and re-scheduled there, so a
  process restart keeps the alarms.
- Verified with `dumpsys alarm`: switch ON → 1 live alarm, OFF → 0, ON → 1.
- Verified with `dumpsys notification`: channel present, importance DEFAULT.

Not verified: an alarm firing end-to-end (would need to wait for 08.00 or fake the clock).

## Goal weight + projection (the deferred item)

- `UserProfile.goalWeightKg` is stored with the rest of the profile.
- `NutritionMath.weeksToGoal()` is now surfaced twice: in the Settings summary
  ("target 65 kg tercapai dalam ± 30 minggu") and on the Insights screen.

## CSV export (matches the reference's "Ekspor Data Nutrisi")

Writes `Download/Nutridiet/nutridiet-YYYYMMDD-HHmm.csv` via MediaStore, then opens the
share sheet. Header: `tanggal,jenis,nama,detail,kcal,protein_g,karbo_g,lemak_g`.
Verified content after logging two meals:

```
2026-11-26,makanan,Dada Ayam Panggang,Sarapan,165,31.0,0.0,3.6
2026-11-26,makanan,Dada Ayam Panggang,Sarapan,165,31.0,0.0,3.6
```

## Bugs found and fixed while testing

| Bug | Cause | Fix |
|---|---|---|
| Projection sentence ended with a comma | `.replace('.', ',')` also hit the final period | format only the number |
| "Alexander Wright" saved as "AlexanderWright" | `toJson()` compacted by stripping every space | real `JSONObject` writer |
| "0.5 kg/minggu" used a dot | `formatNumber` used `Locale.US` | decimal comma helper |
| Theme switch lost unsaved field edits | night-mode change recreates the activity | persist profile before switching |

## Still not done

- **AI photo/voice logging** and **barcode scanning**: both need a model or a verified
  food database plus a backend. A stub would produce wrong numbers, which is worse than
  no feature.
- **Micronutrients**: the catalogue has no micronutrient data.
- **Reminder boot persistence**: alarms are re-scheduled on app start, not on
  `BOOT_COMPLETED` (that needs a boot receiver).
