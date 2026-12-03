# 05 — AI auto-solver (`JcAiSolver`)

Lives in `classes5.dex` of the v1-ai builds. Source of truth:
`build/jc-ai/JcAiSolver.java`. Built by `build/jc-ai/build_v1_ai.sh`.

## Why DOM, not native

The exam is the school's CBT **web page** inside `BrowserApp`'s WebView. There is no native
question model and no native next button (`grep -ril soal` over the app package: 0 hits). So the
solver reads and clicks through `evaluateJavascript`. It never injects `MotionEvent` and never
blocks the user's touch.

## Entry / exit

Type in the "Keluar ujian" dialog:

| Code | Action |
|---|---|
| `11` | toggle the floating AI pill (open ⇄ close + reset) |
| `13` | copy the current soal 1:1 (question + A-E) to the clipboard **and** send it to the AI |
| `14` | walk the exam (read → Next → wait) and collect every soal, then ask for all answers in one message (slow, ends on your last question) |
| `15` | check GitHub for a newer release now; always reports ("Sudah versi terbaru" / update dialog) |
| `12` | toggle the safety pin: `startLockTask()` ⇄ `stopLockTask()`, with a toast |
| `152298` | real exit (`performHardExit`) |
| other | toast "Kode salah. Hubungi pengawas untuk keluar." |

`12` is present in `v1-ai` and the clone. `v1` (the activation build) has
the same dialog with `12` and `152298` but no `11` (no solver). Screen pinning without
device-owner provisioning triggers Android's own confirmation dialog the first time; after that
the app is pinned until `12` is typed again. The dialog listener is `JcKode.smali`, the toggle is
`BrowserApp.kode()`, both written by `build/jc-ai/patch_pin_toggle.py`.

`BrowserApp.onDestroy` calls `JcAiSolver.lepas()` so the pill never survives the exam.

## The glass UI

The pill, the chat panel, the target dialog and the quick-ask ball are plain
`android.widget.*` / `android.app.Dialog` built in code: no XML, no Compose, no androidx, no new
resources, no new dependencies. One `Drawable` subclass inside `JcAiSolver` — `LiquidGlass` —
draws every panel: fill `#14161A` @78%, a 1dp rim stroke as a vertical `LinearGradient`
`#FFFFFF` 22% → 6% (`GradientDrawable` cannot do a gradient stroke), a second 0.5dp stroke inset
1.5dp at 8%, and a specular sheen clipped to the top 22%. Text tokens: title `#F5F5F7`, body
`#E5E5EA`, muted `#98989D`, sub-muted `#D1D1D6`, green `#32D74B`, danger `#FF453A` @18% fill /
@35% border / `#FF6961` text. No blue panel, no gold, no neon.

**Backdrop blur is honest, not magic.** `View.setRenderEffect` blurs the view's *own* content, so
there is no backdrop-blur primitive to call. On open the Tanya AI panel takes a `PixelCopy`
snapshot of the window, downscales it to 1/6 width and draws it `CENTER_CROP` under the glass
fill. API 31+ puts `RenderEffect.createBlurEffect(24f, 24f, CLAMP)` on that `ImageView`; API 26-30
runs a 3-pass box blur on the bitmap in Java. `ActivityManager.isLowRamDevice()` or a refused
PixelCopy keeps the plain fill + rim, which still looks deliberate. It is refreshed on open and on
expand only — never per frame, and the live WebView is never blurred.

### Tanya AI

Bottom-centred custom `Dialog`, 90% of screen width, 42% of screen height clamped to
[320, 520] dp, 24 dp radius, 16 dp above the bottom. Header 44 dp: `✦` + "Tanya AI" 17sp
semibold, `⤢` expand (fullscreen ⇄ panel, re-snapshots the backdrop) and `✕` close, both 44 dp
touch targets. Conversation is a `ScrollView` + `LinearLayout` with 12 dp gaps: user bubbles
`#FFFFFF` @12% with a 16 dp radius (4 dp on the top-right corner), padding 12×9 dp, 13sp
`#F5F5F7`; AI bubbles have no fill and no border, 13sp `#E5E5EA`, 3 dp extra line spacing,
`setTextIsSelectable(true)` and keep `\n`. Empty state: "Tanya materi, atau tempel soal pilihan
ganda. Satu jawaban benar (A-E)." Input row: recessed `#000000` @30% field (12 dp radius, hint
"Ketik pesan Anda...", max 5 lines), `📷` at 44 dp, and a 36 dp white circle with a dark `➤`.

Keyboard: `SOFT_INPUT_ADJUST_RESIZE` plus an `OnApplyWindowInsetsListener` that pads the panel
by the IME/stable bottom inset, so the input row sits above the keyboard and the list still
scrolls. Opening animates 560 ms from the `💬` rect (pivot mapped onto it, scale 0.2 → 1 with
`OvershootInterpolator(0.9)`, alpha on `DecelerateInterpolator`, staged header 20-50%, body
35-75%, input 55-100%); closing reverses in 320 ms and dismisses in `onAnimationEnd`. With
`ANIMATOR_DURATION_SCALE == 0` it jumps to the end state.

State is unchanged underneath: `RIWAYAT` keeps 10 turns and is flattened by `gabungRiwayat()`,
`nunggu` blocks a second send and shows `Mengetik…`, `chatTok` is 220 (800 for `14`), `📷` still
goes through `gambarSoal()` → `PixelCopy` → Gemini, and the dialog is still released in the
dismiss listener. `📷` sends a screenshot of the WebView (Gemini only).
**Long-press `💬`**
  opens the key dialog, so a Gemini key can be added even though OpenRouter is baked in.

### Running HUD

Same host view as before (so `tutup()`, `atur()`, dragging and `lepas()` still work), re-skinned:
44 dp glass pill, min 200 dp / max 92% of the screen. Left: 10 dp `#32D74B` dot with a
`ValueAnimator` breath (alpha 1 → 0.45, 1400 ms, `REVERSE`, cancelled in `henti()`/`jeda()`).
Text column: 13sp semibold white main line — `Q12/50` renders as `Solving... (12/50)`,
`Ready` → `Siap`, `Paused` → `Jeda`, `Done` → `Selesai n soal` — over an 11sp `#98989D` sub-line
`Target: 95 pts` or `Target: Semua soal`. Right: `■ STOP` (secondary glass, the old pause path),
`✕ KILL` (danger tint, `tutup()`), and `💬` / `▶` kept as 28 dp glyphs so nothing was dropped.
`▶` is still start/pause (`alih()`), STOP appears only while solving, long-press the dot still
opens the answer log. `MULAI` morphs the pill 320 ms (scale 0.9 → 1 with
`OvershootInterpolator(1.1)`, alpha 0.5 → 1) instead of a per-frame layout animation.

### Quick-ask ball (code `16`)

44 dp glass circle with a single `✦`, added to the decor view like the pill. Tap runs
`salinKeAi(akt, web)` — byte-for-byte the code `13` path (copy the soal 1:1, open Tanya AI,
auto-send), no new network path and no new prompt. Drag moves it, clamped to the screen, and
persists `jc_ai → ball_x / ball_y`; long-press hides it (`ball=false`); code `16` in the exit
dialog puts it back. Default position is the right edge at 40% height, 12 dp in. It is removed in
`tutup()` with the pill, and only exists in the AI build (the ball lives in `JcAiSolver`).

`patch_pin_toggle.py` now emits the `:cek13 → :cek14 → :cek15 → :cek16 → :cek12` chain; every
`if-eqz` target is emitted, including `:cek12`, so APKEditor cannot fail with
"Missing target label".
- `13` (exit dialog) copies the current soal 1:1 and sends it to the chat automatically; `14`
  walks the exam — read soal, click Next, wait 0.9 s, repeat (cap 100) until the text stops
  changing — then copies everything and asks for all answers in one message (larger token cap).
  It never clicks Selesai/Submit.
  `15` runs the update check on demand (`cekPembaruan()` → `cekUpdate(true)`), attaches the
  activity with `siap()` first so it works before the pill has ever been opened, and reports via
  Toast when there is nothing new; the automatic check stays silent.
- **Image input**: `📷` screenshots the soal with `PixelCopy` (whole window, cropped to the
  WebView, so a hardware-accelerated WebView cannot come back blank the way `View.draw(Canvas)`
  does), scales to 600–1100 px wide, JPEG 78, and sends it to Gemini as `inline_data`. A uniform
  (blank) capture is refused before sending. OpenRouter keys cannot do this — the app says
  "butuh key Gemini" instead of failing silently. Chat cap 220 tokens, 800 for code `14`.
- **Long-press the dot** shows "Jawaban tersimpan": one line per answered question
  (`time | Qn | letter | ms`), written to `filesDir/jc_answers.txt` by `catat()`. "Hapus" clears
  it. No network, no permission.
- `▶` start (asks target points), `‖` pause, `✕` kill (cancels the connection, interrupts the
  worker, removes pending posts, clears the unlock state)
- long-press the dot opens the saved-answer log (`time | Qn | letter | ms`), with a clear button

### In-app update

Opening the pill (`11`) starts `cekUpdate()` on a daemon thread: `GET
https://api.github.com/repos/nyx-dev-officials/jcom-re/releases/latest`, compare `tag_name`'s
numeric part with `versionCode`. A higher version shows "Update tersedia"; Download accepts and
`DownloadManager` saves the matching asset (`jcom-v1-ai-clone-signed.apk` for the `.ai` package,
otherwise `jcom-v1-ai-signed.apk`) into the app's external files dir, then hands the content URI to
the system installer. `REQUEST_INSTALL_PACKAGES` is added to the manifest by
`patch_update_perm.py`; Android still asks for the install permission the first time. Before the
installer opens, `tandaTanganSama()` compares the SHA-256 of the downloaded APK's signer
certificate with this build's own and refuses on any mismatch (wrong file, tampered asset,
different keystore). Silent on network/API errors, and a same-version release never prompts —
`build/jc-ai/release.sh v32.0-r1` bumps `versionCode`, rebuilds, refreshes the checksum table, tags
and uploads.

## Request

Two providers, chosen per key by prefix — `AIza…` is Gemini, `sk-or-…` is OpenRouter. Both talk
`HttpURLConnection` + `org.json`; no SDK, no play-services.

### OpenRouter

`POST https://openrouter.ai/api/v1/chat/completions`

Headers: `Authorization: Bearer <key>`, `HTTP-Referer: https://jcom-v1.local`,
`X-Title: JCOM v1`, `Content-Type: application/json`.

```json
{ "models": ["nvidia/nemotron-3.5-super-vl:free",
             "nvidia/nemotron-3-ultra-550b-a55b:free",
             "nvidia/nemotron-3.5-lightning:free"],
  "model": "nvidia/nemotron-3.5-super-vl:free",
  "route": "fallback",
  "temperature": 0,
  "seed": 7,
  "max_tokens": 12,
  "reasoning": { "enabled": false },
  "messages": [ ... ] }
```

### Gemini (free tier, own Google account)

`POST https://generativelanguage.googleapis.com/v1beta/models/<model>:generateContent?key=<key>`

Keys start with `AQ.` (new AI Studio format) or `AIza`. The model list is **not hardcoded**: on the
first request the app calls `GET /v1beta/models?key=…`, keeps the entries that advertise
`generateContent`, drops non-chat models (embedding, tts, image, aqa, live, transcribe,
computer-use, robotics, nano-banana, omni, customtools), and sorts them
`gemini-flash-lite-latest` → lite → flash → rest, newest version first, stable before preview.
That is what survives Google retiring a model or withholding it from new accounts
(`HTTP 404 … no longer available to new users`): the model is removed from the cached list on the
first such answer, so later questions do not pay for it again. The static ladder
(`GMODEL` in `JcAiSolver.java`) is only a fallback when listing fails (offline, 429).
`temperature 0`, `maxOutputTokens 12`, no `thinkingConfig` (current lite models reject it with
HTTP 400); if a reply comes back empty the same model is retried once with
`thinkingConfig.thinkingBudget 0`. 400/404/503 moves to the next model, 429 rotates the key.

Measured 2026-12-03 on `test/pilihan/` (25 single-answer questions, manual key):

| model | exact | avg latency |
|---|---|---|
| `gemini-flash-lite-latest` | **24/25 (96%)** | 4.0 s |
| `gemini-3.5-flash-lite` | same set, retired/hidden for some keys | — |
| `gemini-2.5-flash-lite` | — | HTTP 404, "no longer available to new users" |

The single miss is `4/5 + 1/2`: the model answered `11/10` instead of `13/10`. Older numbers on
`test/ekonomi/` (20 PGK questions, `gemini-3.5-flash-lite`):

| model | exact | partial | avg latency |
|---|---|---|---|
| `gemini-3.5-flash-lite` 1 pass | 16/20 (80%) | 3 | 1.7 s |
| `gemini-3.5-flash-lite` 2 passes | 15/20 (75%) | 3 | 6.5 s |
| `gemini-3-flash-preview` 1 pass | 16/20 (80%) | 3 | 8.0 s |
| `gemini-2.5-flash` / `-lite` | — | — | HTTP 404, retired for new keys |

The audit pass **lost** accuracy here while doubling latency, so it defaults to off
(`jc_ai → verif`). Misses are under-selection (e.g. `A` instead of `ACD`), never a letter outside
the key.

There is **no** "sign in with Gmail" path: Google does not expose consumer Gemini quota to third
party apps, and the API rejects a plain Google account token. Each user makes a free key at
`aistudio.google.com` (no card) and pastes it into the key dialog.

### Prompts

`SISTEM` is a single-answer prompt: exactly one letter `A`–`E`, nothing else, token cap 12. The
exam is pilihan ganda biasa (one correct option), so `panggil()` runs every reply through
`satuHuruf()`, which keeps only the first letter of `semuaHuruf()`. If the model still returns
`A,C,D`, the first letter is clicked — the app never ticks more than one option in auto-solve.
`SISTEM_VERIF` (second pass) is **off by default** (`jc_ai → verif`). `SISTEM_CHAT` answers with
the answer letter first, at most one sentence of reason; chat cap 220 tokens, 800 for code `14`.

Two keys are baked into the shipped builds (Gemini first, then OpenRouter), and the app rotates on
`429 / 401 / 402 / 403`, so a dead provider falls through to the other.

Key rotation: prefs `jc_ai → keys` (comma separated) override the built-in `KUNCI` array.
`429 / 401 / 402 / 403` or an unparseable reply advances to the next key.

`KUNCI` in the public source is a placeholder (`sk-or-v1-ISI_KEY_OPENROUTER_KAMU`) because GitHub
push protection rejects live keys. The real key lives in the git-ignored
`build/jc-ai/openrouter.key` and `inject_key.py` swaps it into a generated copy of the source just
before `javac`. Without that file the placeholder is filtered out by `kunci()` and the solver
calls `mintaKunci()` instead — the shipped APKs have the key baked in.

Reply parsing: every standalone `A`–`E` in the reply, de-duplicated and sorted (`semuaHuruf`). A
bare run like `ACD` is accepted as a fallback when no standalone letter is found.

### Why `reasoning: {enabled:false}`

Every current free model is a reasoning model. With `max_tokens: 2/8/64` they spend the whole
budget thinking and return `finish_reason: "length"` with **empty content**. Disabling reasoning
gives a direct letter and drops latency to ~0.4 s. Models that reject the parameter return
HTTP 400, so only the three NVIDIA entries are in the fallback array.

Models were re-probed on 2026-12-02. The two original entries
(`meta-llama/llama-3.3-70b-instruct:free`, `google/gemma-3-27b-it:free`) are **404** — they no
longer exist and must not be put back.

## Loop

```
read DOM (question, 5 options, number, total)
  → provider on a worker thread (answer pass, then audit pass)
  → click every returned option in turn (label/row once, then set checked + input/change)
  → 400–650 ms
  → click Next (text match selanjutnya/berikutnya/lanjut/next, else the blue button in the
    same row as RAGU-RAGU, right of it)
  → poll "Soal nomor" up to ~1.6 s until it changes
  → repeat
```

If the DOM reader returns fewer than 2 options or under 3 characters of question, the step is
retried once against `JS_SALIN` (the block code `13` copies) and parsed as text in Java
(`dariTeks`). The inline layout is why: this CBT writes `A. Ketuhanan Yang Maha Esa` on one line,
while the structured reader only accepted a bare `A.` with the text on the next line — so copying
worked while solving said "Tidak ada soal".

Never clicks `selesai / akhiri / kumpul / submit / keluar / logout`. Every step is
generation-checked; pause/kill drops in-flight results.

## Target / points

`▶` opens **Target auto-solve** as a 320 dp glass dialog (88% on small screens, 24 dp radius):
title, an inline `Soal: Auto-detect` pill with a green dot (no question-count field), "Target poin
(kosong = semua soal)" defaulting to `95`, "Poin per soal" (default 2) on a compact second row, and
BATAL / MULAI at the bottom right. Parsing is unchanged: `poin` (1-1000), `targetPoin`
(empty = all).
`targetSoal = ceil(targetPoin / poin)`, capped at the detected total. Saved in
`jc_ai → poin / target`. The loop stops when `dijawab >= targetSoal`, when the page has no next
button, or after 2 consecutive unanswered next-polls.

## Selector fixes

`JS_NEXT` used to resolve "ragu" to the parent row (its `innerText` contains the word), then
rejected the next button because it required `left >= ragu.right`. Fixed 2026-12-02: both `ragu`
and the text-match `next` now keep the **smallest-area** match, so the anchor is the button, not
the container. `test/fake-ujian/run-tests.html` now passes all three sizes at target 80.

If a different CBT theme is used, the two places to adjust are `JS_BACA` (option detection) and
`JS_NEXT` (next button). Rerun `extract_js.py` and the harness after every edit.

## Honest limits

- The real exam is **single answer** (pilihan ganda biasa). `test/pilihan/` holds 25 such
  questions and `probe.py` asks them exactly the way the app now does (one letter, cap 12).
  Measured 2026-12-03 with `gemini-flash-lite-latest`: **24/25 (96%)**, avg 4.0 s, 0 replies with
  more than one letter. The miss is the fraction sum above.
- The parsing rule is also checked offline (`B`, `B.`, `Jawaban: C karena…`, `A,C,D` → `A`,
  `ACD` → `A`, empty → fail).
- The older `test/ekonomi/` 20-question PGK set measured 16/20 with `gemini-3.5-flash-lite`;
  it no longer matches the exam shape and is kept only for provider comparison.
- Free-tier quota: Gemini ~250 requests/day per key, OpenRouter with 0 credits a few dozen. The
  pill shows `Error` when both run out.
- The chat and the Gemini path are compiled and dex-verified, and the Gemini request shape was
  exercised from the host probe — but the **APK itself** has not been run on a phone.
- Auto-solve reads text only; a question that is *only* an image is not solved automatically.
  Manual `📷` in the chat sends the screenshot, and code `13` sends the soal text (not an image).
  The image path is dex-verified but has never made a real call from a phone.
