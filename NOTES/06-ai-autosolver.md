# 06 — AI auto-solver (v1 branch)

Built 2026-12-02 on the **v1** tree (`%TEMP%\jcom\base2`, from `base2.apk` =
`JCom-Droid-Sekolah-31.0-rebuild-v1-locked.apk`). Not part of the v2 tree.

| Item | Value |
|---|---|
| Output APK | `build/jcom-v1-ai-signed.apk` |
| Signing | same `jcomrebuild` key, cert SHA-256 `2f2c94b4…` |
| Module source | `build/jc-ai/JcAiSolver.java` → `classes5.dex` (new, 5th dex) |
| Build script | `build/jc-ai/build_v1_ai.sh` (compile → APKEditor → inject dex → zipalign → sign → verify) |
| Smali patch | `build/jc-ai/patch_v1_ai.py` + `build/jc-ai/fix_v1_dialog.py` |
| OpenRouter key(s) | `sk-or-v1-ISI_KEY_OPENROUTER_KAMU` (also overridable at runtime, see §4) |

## 1. Why it is DOM-driven, not native

v1's exam screen is `BrowserApp` → `activity_browser_app.xml` → Toolbar + WebView
(`content_main31.xml`). The questions, options A–E and the blue next button are the
**school's CBT web page**. There is no native question model, no `TextView` per soal and no
native Next button (`grep -ril soal` over all 311 app classes: 0 hits). So the solver reads
and clicks the page through `evaluateJavascript` — no `MotionEvent` is injected and the
user's touch is never blocked.

## 2. Entry / exit codes (type in the "Keluar ujian" dialog)

v1's Keluar used to exit instantly (`showExitDialog()` → `performHardExit()`). It now opens
the same dialog the v2 build uses: password box, Batal / Keluar, not cancelable.

| Code | Action |
|---|---|
| `11` | toggle the floating AI pill (open ⇄ close+reset) |
| `152298` | real exit (`exitSekarang()` → `performHardExit()`) |
| anything else | toast "Kode salah. Hubungi pengawas untuk keluar." |

`BrowserApp.kode(String)` claims `11`; `BrowserApp$16.onClick` compares `152298` first.

## 3. The floating pill

`JcAiSolver.buka(Activity, WebView)` builds a 190×44dp `LinearLayout` in code (no layout
XML, no new resource ids): `#E6151A21` fill, 22dp radius, 1px `#40FFFFFF` stroke, 10dp
elevation, added to the Activity decor view (not a system overlay — v1 has no
`SYSTEM_ALERT_WINDOW`). Draggable with raw-touch deltas, clamped to the screen.

* dot + text: `Ready` / `Q12/50 24pt` / `Next` / `Done 40 soal` / `Error` / `Paused`
* `▶` / `‖` : start · pause (re-open dialog asks for the target again)
* `✕` : sets the kill flag, bumps the generation counter, disconnects the HTTP connection,
  interrupts the worker thread, removes every pending `postDelayed`, removes the view from
  its parent and clears the unlock state (`terbuka=false`) — the pill is gone and cannot
  come back without typing `11` again.

`BrowserApp.onDestroy` calls `JcAiSolver.lepas()` so the pill never survives the exam.

## 4. OpenRouter client

`https://openrouter.ai/api/v1/chat/completions`, `HttpURLConnection` + `org.json`, no new
libraries.

* headers: `Authorization: Bearer <key>`, `HTTP-Referer: https://jcom-v1.local`,
  `X-Title: JCOM v1`, `Content-Type: application/json`
* body: `"models": ["meta-llama/llama-3.3-70b-instruct:free",
  "google/gemma-3-27b-it:free", "openrouter/free"]`, `"route":"fallback"`,
  `"model": <first>`, `temperature: 0`, `max_tokens: 2`
* system prompt: *"You are an Indonesian exam solver. Reply ONLY with a single uppercase
  letter: A, B, C, D, or E. No punctuation, no explanation."*
* key rotation: array; `429 / 401 / 402 / 403` or an empty/unparseable reply advances to the
  next key, and the last good index is reused next time. Keys come from prefs
  `jc_ai → keys` (comma separated) first, then the built-in `KUNCI` array above.
* reply parsing: first standalone `A`–`E` character in `choices[0].message.content`.

## 5. Target / points

Pressing `▶` opens **Target auto-solve**: `Poin per soal` (default 2) and
`Target poin` (empty = all questions). `targetSoal = ceil(targetPoin / poin)`, capped at the
detected total. Saved in prefs `jc_ai → poin / target`. The loop stops as soon as
`dijawab >= targetSoal`, or when the page has no next button, and shows `Done N soal`.

Total-soal detection: `"dari N"` / `"N soal"` in the page text, else the highest number on a
sidebar/nav element (≤300). When it cannot be detected the header says so and the target
still works. Question number comes from the `Soal nomor N` heading.

## 6. Loop

```
read DOM (radio/checkbox options, question text, nomor, total)
  → OpenRouter on a worker thread
  → click the matching option (label/row click once, then set checked + input/change)
  → 400–650 ms
  → click Next (text match selanjutnya/berikutnya/lanjut/next, else the blue button in the
    same row as RAGU-RAGU, right of it)
  → poll `Soal nomor` up to ~1.6 s until it changes
  → repeat
```

Never clicks `selesai / akhiri / kumpul / submit / keluar / logout`, so it cannot submit the
exam by itself. Every step is generation-checked; pause/kill drops in-flight results.

Selectors were written against the 2026-12-02 screenshots (square option markers, timer,
"Soal nomor 50", icon-only blue next). If a different CBT theme is used, the option/next
heuristics in `JS_BACA` / `JS_NEXT` are the two places to adjust.

## 7. Rebuild

```bash
bash build/jc-ai/build_v1_ai.sh
```

Patches are idempotent (`patch_v1_ai.py` checks for `Kode keluar` / `kode(` / `lepas`).
`classes5.dex` is injected **stored** (uncompressed) by `inject_dex.py` after APKEditor,
then zipalign + apksigner run on the result.
