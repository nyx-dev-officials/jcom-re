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

## The pill and the chat

A 224×44 dp `LinearLayout` built in code (no layout XML, no new resource ids): dark fill, 22 dp
radius, 1 px stroke, 10 dp elevation, added to the activity decor view (not a system overlay).
Draggable, clamped to the screen.

- dot + text: `Ready` / `Q12/50 24pt` / `Next` / `Done 40 soal` / `Tidak ada soal` / `Error` /
  `Paused`. `Tidak ada soal` means the page had no readable question (not the same as finishing):
  auto-solve never clicks Next into the unknown when a question cannot be parsed.
- `💬` opens **Tanya AI**: a custom `Dialog` (not an `AlertDialog`) themed in the school's navy
  and gold — `#0E2246` panel, `#C9A227` user bubbles and send button, `#16294A` AI bubbles. Header
  has `⤢` to expand to fullscreen (`⤡` shrinks back) and `✕` to close. Message list, input box,
  Kirim. History is kept in memory for 10 turns and flattened into one prompt (`gabungRiwayat()`),
  so no multi-turn request shape is needed. `📷` sends a screenshot of the WebView (Gemini only).
**Long-press `💬`**
  opens the key dialog, so a Gemini key can be added even though OpenRouter is baked in.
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

`▶` opens **Target auto-solve**: `Poin per soal` (default 2) and `Target poin` (empty = all).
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
