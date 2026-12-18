# Problems, decisions, verification

## Cluster A — Button system defeated by Material 3  *(P1, 8 screens)*

**Root cause:** `android:background` is ignored on `MaterialButton`; the theme tint wins.

**Proposals**
- **A Minimal** – keep the drawables, add `app:backgroundTint="@null"` per button. Rejected:
  47 hand edits, drifts again, keeps hard-coded text colours.
- **B Restructure** *(chosen)* – one place defines button appearance:
  `Widget.Nutridiet.Button.{Primary,Secondary,Tonal,Neutral,Destructive}` in `themes.xml`,
  built from `backgroundTint` + `shapeAppearance` (14dp) + typography + `drawableTint`.
  Layouts reference `style=` only.
- **C Convention** – copy Material 3 defaults verbatim (pill buttons, 40dp). Rejected: the
  app's card/field language is 14–20dp, pills looked foreign.

**Score** (usability / craft / engineering): A 3/3/2 · **B 5/5/4** · C 3/2/5.
**Why B wins:** it fixes hierarchy and contrast at the token layer, so every screen
inherits it; no per-screen patching.

Applied: 29 buttons restyled across `login, register, otp, main, nutrition, activities,
profile`; `android:background` + hard-coded `textColor` removed from them.

## Cluster B — Chips unreadable *(P1, Foods + Activities)*

Clearing the tint had to stay (it was what caused `IllegalArgumentException` when it was
done through `setBackground`). Chosen: `backgroundTintList = null` **then**
`setBackgroundResource()` — legal on MaterialButton and keeps the drawable's own colours.

## Cluster C — Icons *(P1, all screens)*

- `ic_cancel.xml` `pathData` was corrupt → replaced with a standard filled circle-X.
- `ic_food_*` recoloured `@color/primary`; `ic_mail`, `ic_lock`, `ic_person` toned to
  `@color/on_surface_variant`. Icons already carrying `android:tint` are unaffected.

## Cluster D — Fields invisible *(P1, login/register/otp)*

New `bg_field.xml` (white, 14dp radius, 1dp `card_stroke`), `bg_input.xml` given the same
stroke; inner "slab" fills inside bordered fields set to transparent so there is one frame,
not two. 14 floating 1px dividers removed from register/login/profile.

## Cluster E — Home hero card *(P1, Home)*

`ringView` was an empty `<View>`; nothing drew it. Replaced with a real
`CircularProgressIndicator` + centred `1.580` / `dari 2.000 kcal` label.
Note: AndroidX `CircularProgressIndicator` ignores `layout_width` — `app:indicatorSize`
is required (measured: 127px/48dp → 294px/112dp after the fix).

## Cluster F — Ring label overlap *(P2, Activities)*

Ring 84→96dp, label 20→17sp, plus the same `indicatorSize` fix. Measured after: ring
centre (274,594), label block centre (273,593).

## Verification

| criterion | how checked | result |
|---|---|---|
| Activities tab opens, no crash | navigated tab 4×, `logcat` | pass — no `FATAL EXCEPTION` |
| No MaterialButton exception | `logcat` grep | pass |
| Exactly one primary + one quiet secondary (login) | screenshot review | pass |
| Input borders visible, radii consistent | screenshot review | pass on login, register |
| Chips: light unselected, one marked selected | screenshot review | pass |
| Home ring drawn and label centred | uiautomator bounds | pass (236,856 vs 236,856) |
| Activities ring label centred | uiautomator bounds | pass (274,594 vs 273,593) |
| No black-blob icons | screenshot review | pass |
| Profile goal text not truncated | `maxLines` 1→2 | pass (code) |
| Build clean | `assembleDebug` | pass, 0 errors |
