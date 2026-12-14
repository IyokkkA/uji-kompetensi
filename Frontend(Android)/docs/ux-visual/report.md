# UX Visual — Report

## Skill

`ux-visual` (free-pi skills) — exhaustive visual review + redesign. Its browser-based
steps were adapted to Android: `adb exec-out screencap` for shots, `uiautomator dump` for
geometry (tap targets, centres, overlaps, clipping), `look_at_image` for hierarchy and
craft judgement.

## Before → after

| Surface | Before | After |
|---|---|---|
| Login | two identical solid-green buttons, unreadable Google label, black blob icon, borderless fields, ~131dp dead space | one filled primary + one outlined secondary, clean circle-X, bordered 14dp fields, divider noise gone. Vision rating 4/10 → **8.5/10** |
| Home | hero card half empty (undrawn `ringView`), no focal metric | real progress ring + `1.580 / 2.000 kcal` centred (verified by bounds) |
| Activities | chips dark-on-dark, `64%` spilling out of the ring | chips legible with a single marked selection, ring label concentric (verified) |
| Foods | category chips state unreadable, black placeholder icons | chip states clear, food icons in brand green |
| Register / OTP | fields with no border, floating hairlines, all buttons primary green | bordered fields, single primary CTA, neutral keypad tiles |
| Globally | 47 buttons driven by an attribute Material 3 ignores | 5 button styles + card/field tokens in `themes.xml` |

## Verified

- Activities tab no longer force-closes (navigated 4×, no `FATAL EXCEPTION`).
- No `MaterialButton`/`InflateException` in logcat.
- Ring label centring checked numerically, not just visually.
- `assembleDebug` clean.

## Deferred (still open)

- C11 Google button still has no visible "G" mark (drawable tint hides it).
- C12 Login keeps ~130dp of empty space above the gesture bar.
- C13 `clearEmailBtn` tap target is 40dp, below the 48dp recommendation.
- Home still repeats the calorie budget three times ("420 kcal" subtitle, ring, "Batas
  Kalori" banner) — needs a content decision, not a style fix.
- Activities: the Save CTA sits below the fold on a long form; a docked action bar is the
  right fix but changes the screen's structure.

## Files changed

- `res/values/themes.xml` — button/card styles
- `res/drawable/` — `bg_field.xml` (new), `bg_avatar_primary.xml` (new), `bg_card`,
  `bg_input`, `ic_cancel`, `ic_mail`, `ic_food_*`
- `layout/` — `login, register, otp, main, nutrition, activities, profile`
- `java/…/UiUtils.kt` — chip tint + crash-safe background
- animations: `slide_in_*/slide_out_*/fade_*`, `TabNavigation.kt`
