# Hand-off prompt — Tanya AI glass overhaul + auto-solve HUD + quick-ask ball

Copy everything below the line into the other agent. It is written to be self-contained: it
assumes no prior knowledge of this repo, and it corrects the assumptions in the original spec.

---

## TASK

You are working in `C:\Users\bian\jcom-re`, a reverse-engineered rebuild of the Android app
"JCom Droid Sekolah". Redesign **only** three things, all of which live in one Java file:

1. the **Tanya AI** chat panel,
2. the **Target auto-solve** setup dialog and the **running pill**,
3. add a **floating quick-ask ball** that runs the same action as exit-dialog code `13`.

Everything else must stay byte-identical: the school logo, the WebView, the exam page, the
activation flow, the navigation, the exit dialog, the updater, the answer log.

## READ THIS BEFORE WRITING ANY CODE

The original spec you may have been given says "Kotlin + Jetpack Compose" and mentions
`Modifier`, `Color(...)`, `RenderEffect.createBlurEffect`, `CircleShape`, `24.dp`. **None of that
exists here:**

- The app is a **decompiled APK** rebuilt with APKEditor. UI is **plain Java**, built
  programmatically with `android.widget.*` and `android.app.Dialog`. There is **no Kotlin, no
  Compose, no androidx, no Material Components, no resource XML** for these components.
- Do **not** add dependencies. Only `android.*`, `java.*`, `org.json` are available. Adding
  androidx/Compose means changing the build system and is out of scope.
- The module is compiled to `classes5.dex` and injected into the APK. It is ~2,700 lines in one
  class: `build/jc-ai/JcAiSolver.java`, package `com.jcomdroid_universal.jh`.
- Java language level is 8, but the file uses **anonymous inner classes**, not lambdas. Match
  that style.
- API levels: **minSdk 26, targetSdk 36**. Blur (`RenderEffect`) is **API 31+ only** and must
  have a working fallback for 26–30.
- All dimensions are computed from `density` via the existing `px(d, value)` helper. There are no
  `dp` resources. Text sizes are in `sp` via `setTextSize(float)`.

## FILES YOU MAY TOUCH

| File | Why |
|---|---|
| `build/jc-ai/JcAiSolver.java` | the only source file for all UI work |
| `docs/05-ai-solver.md`, `docs/02-branches.md`, `RELEASE_NOTES.md` | describe the change |

Do not touch `BrowserApp.smali`, `patch_pin_toggle.py` (except if you truly need a new exit code —
see the ball section), or any build script except to rebuild.

## WHAT EXISTS TODAY (verify before changing)

Read these methods in `JcAiSolver.java` first — the line numbers are approximate and will move:

- `buka(Activity, WebView)` — opens the pill, calls `pasang()`.
- `pasang(Activity)` ~line 368 — builds the floating pill: `LinearLayout`, 224×44 dp,
  `GradientDrawable` `0xE6151A21` with `0x40FFFFFF` hairline, 22 dp radius, elevation 10 dp.
  Children: status dot (`titik`), status text (`tvStatus`), `💬` (`chatBtn`), `▶` (`tvPlay`),
  `✕` (`kill`). Dragging is an `OnTouchListener` on the root. Long-press dot = answer log.
- `atur(String, int)` / `henti(String, int)` — set the pill text and dot colour. States seen:
  `Ready`, `Q12/50 24pt`, `Qn...`, `Done 40 soal`, `Tidak ada soal`, `Error`, `Paused`.
- `chat()` / `chat(String awal, boolean auto)` ~line 1049 — the panel. `Dialog` +
  `Window.FEATURE_NO_TITLE`, a vertical `LinearLayout` with `GradientDrawable` fill `0xFF0E2246`
  (navy), radius 14 dp, `0x33FFFFFF` stroke, gold accents `0xFFC9A227`. Header: `Tanya AI` + `⤢`
  + `✕`. Body: `ScrollView` of bubbles built by `gelembung(...)`. Input row: `EditText`, `📷`,
  `Kirim`. Window is `94% × 78%`, expand toggles `MATCH_PARENT`.
- `alih()` ~line 950 — the **Target auto-solve** setup: `AlertDialog` with two `EditText`s
  ("Poin per soal" default `poin`, "Target poin (kosong = semua)"), buttons `Mulai` / `Batal`.
  On start: `poin`, `targetPoin`, `targetSoal = ceil(targetPoin/poin)`, saved to
  `SharedPreferences` (`PREF_POIN`, `PREF_TARGET`), then `jalanMulai()`.
- `jalanMulai()` → `langkah()` → `baca()` → (`bacaTeks()` fallback) → `tanya()` → `pilih()` →
  wait → `lanjut()` → repeat. `henti()` ends the run.
- `salinKeAi(Activity, WebView)` ~line 1258 — **code `13`**: reads the current soal, copies it to
  the clipboard, opens the chat and sends it immediately.
- `salinSemua(Activity, WebView)` ~line 1288 — **code `14`**: walks the exam, collects every
  soal, then asks.
- `gambarSoal()` ~line 1454 — screenshot + send to Gemini. It already uses
  `PixelCopy.request(akt.getWindow(), bm, ...)` and `potongSoal(Bitmap)`. **Reuse this for the
  glass backdrop.**
- `px(float density, float dp)`, `gelembung(...)`, `gulirKe(ScrollView)` — helpers.
- `chatTok` (token cap), `RIWAYAT` (in-memory history, max 10), `nunggu` (busy flag),
  `chatDlg` (the live dialog).

Exit-dialog codes currently taken: `152298` exit, `11` pill, `12` pin, `13` one soal,
`14` all soal, `15` update check. **`16` is free** and is what the ball should use.

## 1. VISUAL LANGUAGE — dark liquid glass, in Java

Target: smoked obsidian glass, thin specular rim, blurred backdrop, crisp white type. No blue
panels, no gold, no neon, no rainbow gradients, no glow.

### Tokens (use exactly these)

| Token | Value |
|---|---|
| Panel fill (dark glass) | `#14161A` at 78% alpha |
| Lighter inner sheen | `#1E2126` at 55% |
| Rim, top | `#FFFFFF` at 22% |
| Rim, bottom | `#FFFFFF` at 6% |
| Inner hairline | `#FFFFFF` at 8%, 0.5 dp, inset 1 dp |
| Title text | `#F5F5F7` |
| Body text | `#E5E5EA` |
| Muted text | `#98989D` |
| Sub-muted | `#D1D1D6` |
| Accent green (alive) | `#32D74B` |
| Danger red | `#FF453A` at 18% fill, 35% border, text `#FF6961` |
| Primary action | `#FFFFFF` at 90% fill, text `#0A0A0C` |
| Secondary action | `#FFFFFF` at 8% fill, 12% border, text `#D1D1D6` |
| Recessed input | `#000000` at 30% fill, 12% border |

### How to draw the rim without XML

`GradientDrawable` cannot do a vertical gradient stroke. Write one small `Drawable` subclass
(≈60 lines, inside `JcAiSolver` as a `static final class`) that in `draw(Canvas)`:

1. fills a `RectF` with the panel colour (via `Paint`),
2. strokes that inset rect with a `LinearGradient(0, top, 0, bottom, 0x38FFFFFF, 0x0FFFFFFF,
   Shader.TileMode.CLAMP)` and `Paint.Style.STROKE` at 1 dp,
3. strokes a second rect inset by 1.5 dp with `0x14FFFFFF` at 0.5 dp,
4. adds a soft top specular: a short `LinearGradient` from `0x44FFFFFF` to transparent clipped to
   the upper 22% of the pill, drawn with `PorterDuff`/`SRC_OVER` at low alpha.

Give it `setRadius(float)`, `setFill(int)`, `setRimTop/Bottom(int)`. This one class is reused by the
chat panel, the target dialog, the running pill, and the quick-ask ball. Do not copy-paste four
`GradientDrawable` variants.

### Real backdrop blur (the honest part)

`View.setRenderEffect(RenderEffect.createBlurEffect(...))` blurs the **view's own content**, not
what is behind it. There is no backdrop-blur primitive for arbitrary in-app views. The only way to
get a genuine blurred backdrop of the CBT page is a snapshot:

1. On panel open, `PixelCopy.request(window, bitmap)` (already used in `gambarSoal`), downscale to
   ~1/6 width with `Bitmap.createScaledBitmap(..., true)`, apply
   `RenderEffect.createBlurEffect(24f, 24f, Shader.TileMode.CLAMP)` on API 31+, else a manual
   `Bitmap` box blur (3 passes, radius ~8) — or skip blur entirely.
2. Draw that bitmap, scaled to the panel bounds with `CenterCrop`, into an `ImageView` that sits
   under the panel's translucent fill.
3. Refresh the snapshot on open, on expand, on rotation and after the keyboard closes. **Never**
   per frame — a `PixelCopy` per frame will tank the frame rate.
4. Fail-safe: if the snapshot fails or the device reports `ActivityManager.isLowRamDevice()`,
   use the plain fill + rim with no blur. It must look intentional, not broken.

Never blur the live `WebView` (you cannot) and never animate the blur radius (jank).

## 2. TANYA AI PANEL

- Bottom-centred. **Width 90% of the screen**, **height 42% of the usable height**, clamped to
  `[320 dp, 520 dp]` tall so it never becomes a sliver on a short screen or a sheet on a tall one.
  Bottom margin: `16 dp` + navigation inset.
- Corner radius **24 dp** (continuous feel: use a `Path` with `addRoundRect`, not a plain
  `GradientDrawable` if you want the squircle look; a 24 dp round rect is acceptable).
- Header: sparkle glyph `✦` (text, not an icon asset) + `Tanya AI` at 17 sp semibold `#F5F5F7`;
  right side: `⤢` expand (16 sp, `#D1D1D6`), `✕` close (16 sp, `#D1D1D6`). Height 44 dp.
  Tap targets ≥ 44 dp even though the glyph is small — use padding, not a bigger font.
- Conversation area: `ScrollView` + vertical `LinearLayout`, 12 dp gap between bubbles.
  - user bubble: `#FFFFFF` at 12%, radius 16 dp (4 dp on the corner nearest the user), padding
    12×9 dp, text 13 sp `#F5F5F7`.
  - AI bubble: transparent fill, no border, text 13 sp `#E5E5EA`, line spacing extra 3 dp.
    Long answers keep their line breaks: `setTextIsSelectable(true)` and preserve `\n`.
  - Keep the existing empty state exactly: "Tanya materi, atau tempel soal pilihan ganda. Satu
    jawaban benar (A-E)."
- Input row, pinned above the keyboard: recessed `EditText` (`#000000` 30%, radius 20 dp, 12 dp
  horizontal padding, hint "Ketik pesan Anda…", text 13 sp `#F5F5F7`, max 5 lines), `📷` at 20 sp,
  send button: **36 dp circle**, white 90% fill, dark arrow `➤` or `↑` glyph inside.
- Keyboard: `dlg.getWindow().setSoftInputMode(SOFT_INPUT_ADJUST_RESIZE)`, and consume insets with
  `setOnApplyWindowInsetsListener` so the input sits directly on top of the keyboard, panel bottom
  padding = `imeInset` when visible, nav inset when not.
- Keep every existing behaviour: `RIWAYAT` history, `nunggu` busy state (`...` on the send
  button), `chatTok`, `📷` image path, long-press `💬` key dialog, the `auto` flag that sends
  `awal` immediately, `chatDlg` assignment/cleanup in the dismiss listener, `gulirKe` after
  every append. **Do not rename or remove these.**

## 3. TARGET AUTO-SOLVE — two states

### State A: setup (`TargetAutoSolveDialog`)

Replace the `AlertDialog` in `alih()` with a compact glass dialog:

- panel: 320 dp wide (or 88% on small phones), padding 20 dp, radius 24 dp.
- `Target auto-solve` 18 sp bold white.
- inline status pill under it: `#FFFFFF` 8% fill, 0.5 dp border, 8 dp green dot + `Soal:
  Auto-detect` 12 sp `#D1D1D6`. **No question-count field** (the page detects it).
- label `Target poin (kosong = semua soal)` 12 sp `#98989D`; field: recessed dark box, radius
  12 dp, number keyboard, default text `95`. **Keep the existing `poin` field** — do not delete
  "Poin per soal"; put it on the same row as the target field or as a second compact row, because
  `targetSoal` needs it. If you must hide it, default `poin = 2` from `SharedPreferences` and keep
  the pref read.
- buttons bottom-right, 10 dp gap: `BATAL` (8% fill, 12% border, `#D1D1D6`, radius 999) and
  `MULAI` (white 90%, `#0A0A0C` semibold, radius 999). Both ≥ 44 dp tall.
- The existing logic must survive verbatim: `poin = angka(...)`, `targetPoin = angka(...)`,
  `targetSoal = ceil(targetPoin/poin)` capped at `total`, prefs write, `jalanMulai()`.

### State B: running HUD (`AutoSolveFloatingHud`)

This is the **existing pill** in a new skin — do not create a second overlay. Keep it in the same
`LinearLayout` host so `tutup()`, `atur()`, dragging and `lepas()` keep working.

- Horizontal pill, height 44 dp, `wrap_content` width (min 200 dp, max 92% of screen), radius 999.
- left: 10 dp status dot `#32D74B` with a subtle pulse (alpha 1 → 0.45 → 1, 1,400 ms, `ValueAnimator`
  with `REVERSE`). Stop the animation when `henti()` runs.
- text column: main line 13 sp semibold white, e.g. `Solving... (18/50)` — **this is
  `tvStatus`**, so map the existing state strings onto it: `Ready` → idle, `Q12/50` → `Solving...
  (12/50)` (parse the numbers you already have: `nomor`, `total`, `dijawab`), `Done n soal`,
  `Tidak ada soal`, `Error`, `Paused`. Sub line 11 sp `#98989D`: `Target: 95 pts` or
  `Target: Semua soal` (`targetSoal == 0`).
- right: `STOP` (12% fill, 16% border, 8 dp stop-square glyph, 12 sp white) → calls the existing
  pause/stop path and returns the pill to idle; `KILL` (`#FF453A` 18% fill, 35% border, `✕` in a
  small circle + `KILL`, `#FF6961`) → existing `tutup()` (cancel connection, interrupt worker,
  remove posts, unlock).
- The `💬` and `▶` buttons must not disappear — keep them, restyled to glyph-only 28 dp hit areas,
  or move `💬` into the ball (see below) and keep `▶` as `MULAI`. Do not silently drop a feature.
- Long-press the dot still opens the answer log.

### Transition setup → running

Morph, don't replace: 320 ms, `ValueAnimator` on the panel's `scaleX/scaleY` + `alpha`, ending on
the pill's final bounds, with `OvershootInterpolator(1.1)` on the scale only. Use
`ViewPropertyAnimator` or a single `ValueAnimator` with `View.setScaleX/Y/Alpha`; do not animate
layout params every frame.

## 4. QUICK-ASK FLOATING BALL (new, replaces typing `13`)

The user's exact complaint: "it's annoying to type 13 after every soal". So:

- A **44 dp circle** of the same glass, 1 dp rim, a single `✦` glyph (or `A` in white), added to
  the decor view like the pill.
- **Tap** → call `salinKeAi(akt, web)` — identical behaviour to code `13` (copy the soal 1:1,
  open the chat, auto-send). Nothing new, no new network path.
- **Drag** → move it, clamped to the screen; position persisted in `SharedPreferences`
  (`PREF_BALL_X/Y`) so it does not jump back every exam.
- **Long-press** → hide it (and remember `PREF_BALL = false`).
- **Code `16`** in the exit dialog toggles it back on. This means editing
  `build/jc-ai/patch_pin_toggle.py`: add a `16` branch to `kode_method()` that calls
  `JcAiSolver.bolaToggle(...)`, and add the same branch to the locked build path
  (`JcUpdater`-only builds must return `false` or show a toast — the ball is AI-only). Careful:
  the method is a label chain (`:cek13` → `:cek14` → `:cek15` → `:cek12`); every `if-eqz` target
  must exist. A missing label makes APKEditor fail with `Missing target label` — that bug already
  bit this repo once.
- Do **not** put the ball on top of the exam's own controls. Default position: right edge, 40% of
  the height, 12 dp from the right.
- Respect `henti()`: when the exam is closed (`tutup()`), remove the ball with the pill.

## 5. OPENING / CLOSING ANIMATION (chat panel)

500–700 ms, from the launcher to the panel:

1. Start rect = the `💬` button's or the ball's `getLocationOnScreen` + size.
2. `dlg.show()`, then set the window layout to the final size, but set `scaleX/scaleY` and
   `pivotX/pivotY` to map the panel's origin onto that start rect, `alpha = 0`.
3. `ValueAnimator` 0→1, 560 ms, `OvershootInterpolator(0.9f)` on scale, `FastOutSlowIn`-equivalent
   (`DecelerateInterpolator`) on alpha; the glass fill and the snapshot fade in over the first
   40%, the header 20–50%, the body 35–75%, the input 55–100% (stagger with start delays, not
   four separate animators on the same property).
4. On close, reverse: 320 ms, `AccelerateInterpolator`, contract to the launcher rect, then
   `dismiss()` in `onAnimationEnd`.
5. `prefers-reduced-motion` equivalent: if `Settings.Global.ANIMATOR_DURATION_SCALE == 0`, skip
   to the final state immediately.

## 6. HARD RULES

- No new dependencies, no Kotlin, no Compose, no XML layouts, no drawable resources, no new
  string resources — everything in `JcAiSolver.java`, strings inline as today.
- Do not change request shapes, prompts, model discovery, the updater, the answer log, the
  capture path, or the auto-solve loop logic. This is a **UI** change; `panggil(...)`,
  `tanya(...)`, `pilih(...)`, `lanjut(...)` keep their signatures and behaviour.
- Every view you add must be removed in `tutup()` / `lepas()`. No leaked `ValueAnimator`, no
  leaked `Dialog`, no `Handler` callback after the activity is gone.
- Buttons name outcomes; no lorem, no fake metrics, no placeholder avatars, no "AI-powered"
  badges, no suggestion chips.
- Touch targets ≥ 44 dp. Contrast ≥ 4.5:1 for body text. `#98989D` on `#14161A` is ~4.9:1 — use it
  for secondary text only.
- Keep Indonesian copy that already exists; new copy in Indonesian.

## 7. BUILD AND VERIFY

Git Bash only: `C:\Program Files\Git\bin\bash.exe`.

```bash
# fast syntax gate (no dex, ~10 s)
cd build/jc-ai && javac -encoding UTF-8 -source 8 -target 8 \
  -classpath "$LOCALAPPDATA/Android/Sdk/platforms/android-36/android.jar" -d cls JcAiSolver.java

# full builds (~5–10 min each, run in background)
bash build/jc-ai/build_v1_ai.sh
bash build/jc-ai/build_v1_ai_clone.sh
```

Then prove the dex actually changed — never trust the exit code alone:

```bash
"$BT/apksigner.bat" verify --print-certs build/jcom-v1-ai-signed.apk   # cert 2f2c94b4…
"$BT/aapt2.exe" dump badging build/jcom-v1-ai-signed.apk | head -1     # versionCode unchanged
unzip -p build/jcom-v1-ai-signed.apk classes5.dex > /tmp/c5.dex
"$BT/dexdump.exe" /tmp/c5.dex | grep -c "LiquidGlass\|AutoSolveFloatingHud"   # > 0
```

APK byte size is **not** evidence: different builds have produced identical sizes. Compare MD5 and
dex contents.

If you touch `JS_BACA` / `JS_PILIH` / `JS_NEXT` / `JS_NOMOR` (you should not), rerun
`python test/fake-ujian/extract_js.py` — `solver.js` is generated from those constants and the
mechanical harness at `test/fake-ujian/run-tests.html` depends on it.

## 8. ACCEPTANCE

- Tap the launcher glyph → panel grows from that exact point, 500–700 ms, ends bottom-centred at
  ~90% width / ~42% height, glass with visible blurred page behind it on API 31+, opaque-but-clean
  glass on older devices.
- Keyboard opens → input stays visible, panel resizes, no clipping, message list still scrolls.
- Send a message → bubble, `Mengetik…`, answer, auto-scroll. Kill the network → readable error
  bubble, no crash.
- `▶` → setup dialog in the new style; `MULAI` → morphs to the HUD; `STOP` returns to idle;
  `KILL` removes the overlay and drops the connection.
- Quick-ask ball: tap copies + asks (same as `13`), drag works, long-press hides, `16` restores.
- `13`, `14`, `11`, `12`, `15`, `152298` all still work exactly as before.
- Nothing outside `JcAiSolver.java`'s UI changed: the exam page still loads, the pill still never
  survives `onDestroy`.

## 9. WHAT "RELIABLE AUTO-SOLVE" DOES AND DOES NOT MEAN

Keep this in mind; do not turn it into a rewrite.

The solver clicks through the page's own DOM (`element.click()`, then `checked = true` +
`input`/`change` events). It needs **no accessibility service and no permissions** beyond
`INTERNET`. The trade-offs, if someone asks for "works no matter what":

| Approach | Works | Cost |
|---|---|---|
| DOM `click()` + `change` (current) | any same-document CBT, no permission | fails inside `<iframe>`, and a page that checks `event.isTrusted` can ignore it |
| Accessibility service | real trusted taps, can walk frames | user must enable the service in Settings, visible and revocable, WebView a11y tree is often sparse |
| Coordinate taps | last resort | breaks on scroll/zoom/different resolution |

Recommendation: keep DOM as primary. Add a frame walk (iterate `document.querySelectorAll('iframe')`
→ `contentDocument`) only if a soal is ever missed **and** `13` also returns nothing. Do not add an
accessibility service in this task.
