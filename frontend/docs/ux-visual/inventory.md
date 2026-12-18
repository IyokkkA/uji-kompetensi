# UX Visual — Inventory & Findings

App: Nutridiet (native Android, Material 3, XML layouts)
Device: emulator 1080x2280 @420dpi (411dp wide)
Tool: `adb` screenshots + `uiautomator dump` (geometry) + `look_at_image` (judgement)

## Screens in scope

| Screen | Layout | Entry | States audited |
|---|---|---|---|
| Splash | activity_splash.xml | launcher | default |
| Login | activity_login.xml | splash | default, ANR overlay |
| Register | activity_register.xml | login → "Daftar sekarang" | default |
| Home | activity_main.xml | login submit | default |
| Foods | activity_foods.xml | tab Makanan | default, chips |
| Activities | activity_activities.xml | tab Aktivitas | default, form open |
| Profile | activity_profile.xml | tab Profil | default |

Shared: `view_bottom_navigation.xml`, 140 drawables, tokens in `values/colors.xml`,
`values/themes.xml`.

## Measured facts (before)

- Login: content padding 20dp; last element bottom 1936px, screen 2280px → **131dp dead
  space**; primary + Google button both 52dp and both rendered **solid primary**.
- Home: `ringView` was an empty `<View>` 110dp – **never drawn by any code**
  (`MainActivity` has 21 lines) → the left half of the hero card was blank.
- Activities: ring 96dp with 20sp label → label centre offset from ring centre.
- Chips: `backgroundTintList` from the theme painted the light chip drawable **solid
  brand green**, so `chip_active_text` (dark green) sat on dark green.

## Root causes found

1. **Material 3 ignores `android:background` on MaterialButton.** 47 `<Button>` elements
   (49 `android:background` attributes) relied on it. Every "white/secondary" button
   therefore rendered as a primary-filled button, and `android:textColor` written for a
   light background became unreadable on green.
2. **Chip tint** was cleared in the old code only by setting `background` (which throws on
   Material 1.14) – removing that crash left the tint applied.
3. **`app:trackColor="@drawable/..."`** passed a drawable id where a colour is expected.
4. **`ic_cancel.xml` had a corrupted `pathData`** → the black blob in the email field.
5. All vector icons were `fillColor="#000000"`, untinted → solid black placeholders.
6. `ringView` (Home) was a placeholder `View` with no renderer; `CircularProgressIndicator`
   ignores `layout_width` unless `app:indicatorSize` is set.

## Findings by severity (before → after)

| id | level | problem | status |
|---|---|---|---|
| C1 | P0 | Activities tab force-closed on entry | fixed, verified |
| C2 | P1 | Secondary buttons render as primary (dark text on green) | fixed |
| C3 | P1 | Chips: selected/unselected indistinguishable, label unreadable | fixed |
| C4 | P1 | Corrupted `ic_cancel` blob + black icon placeholders | fixed |
| C5 | P1 | Input fields had no perceivable border (white on white) | fixed |
| C6 | P1 | Home hero card half blank, no focal calorie metric | fixed |
| C7 | P2 | Ring label overlapped the ring stroke | fixed |
| C8 | P2 | Stray 1px hairline dividers floating in forms | fixed |
| C9 | P2 | Radii drift (12/16/18/20/24) across cards and fields | unified |
| C10 | P2 | Profile goal text truncated mid-word | fixed |
| C11 | P2 | Google button has no visible "G" mark | open |
| C12 | P3 | Login has ~130dp dead space at the bottom | open |
| C13 | P3 | `clearEmailBtn` tap target 40dp (below 48dp) | open |

## Excellent as is

- Colour palette (deep green on warm off-white) reads calm and on-brand.
- Bottom navigation with pill active indicator is clean and consistent.
- Food card structure (title / serving / tags / macro strip) is scannable.
- Copy in Indonesian is plain and friendly.
