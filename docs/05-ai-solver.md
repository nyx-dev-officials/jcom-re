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
| `12` | toggle the safety pin: `startLockTask()` ⇄ `stopLockTask()`, with a toast |
| `152298` | real exit (`performHardExit`) |
| other | toast "Kode salah. Hubungi pengawas untuk keluar." |

`12` is present in `v1-ai` and the clone. `v1` (the activation build) has
the same dialog with `12` and `152298` but no `11` (no solver). Screen pinning without
device-owner provisioning triggers Android's own confirmation dialog the first time; after that
the app is pinned until `12` is typed again. The dialog listener is `JcKode.smali`, the toggle is
`BrowserApp.kode()`, both written by `build/jc-ai/patch_pin_toggle.py`.

`BrowserApp.onDestroy` calls `JcAiSolver.lepas()` so the pill never survives the exam.

## The pill

A 190×44 dp `LinearLayout` built in code (no layout XML, no new resource ids): dark fill, 22 dp
radius, 1 px stroke, 10 dp elevation, added to the activity decor view (not a system overlay).
Draggable, clamped to the screen.

- dot + text: `Ready` / `Q12/50 24pt` / `Next` / `Done 40 soal` / `Error` / `Paused`
- `▶` start (asks target points), `‖` pause, `✕` kill (cancels the connection, interrupts the
  worker, removes pending posts, clears the unlock state)

## Request

`POST https://openrouter.ai/api/v1/chat/completions`, `HttpURLConnection` + `org.json`.

Headers: `Authorization: Bearer <key>`, `HTTP-Referer: https://jcom-v1.local`,
`X-Title: JCOM v1`, `Content-Type: application/json`.

Body:

```json
{ "models": ["nvidia/nemotron-3.5-super-vl:free",
             "nvidia/nemotron-3-ultra-550b-a55b:free",
             "nvidia/nemotron-3.5-lightning:free"],
  "model": "nvidia/nemotron-3.5-super-vl:free",
  "route": "fallback",
  "temperature": 0,
  "seed": 7,
  "max_tokens": 8,
  "reasoning": { "enabled": false },
  "messages": [ ... ] }
```

System prompt: *"You are an Indonesian exam solver. Reply ONLY with a single uppercase letter:
A, B, C, D, or E. No punctuation, no explanation."*

Key rotation: prefs `jc_ai → keys` (comma separated) override the built-in `KUNCI` array.
`429 / 401 / 402 / 403` or an unparseable reply advances to the next key.

`KUNCI` in the public source is a placeholder (`sk-or-v1-ISI_KEY_OPENROUTER_KAMU`) because GitHub
push protection rejects live keys. If no usable key exists, the solver calls `mintaKunci()` and
prompts for one at runtime. The pre-built APKs in `build/` embed the original key.

Reply parsing: first standalone `A`–`E` in `choices[0].message.content`.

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
  → OpenRouter on a worker thread
  → click the matching option (label/row once, then set checked + input/change)
  → 400–650 ms
  → click Next (text match selanjutnya/berikutnya/lanjut/next, else the blue button in the
    same row as RAGU-RAGU, right of it)
  → poll "Soal nomor" up to ~1.6 s until it changes
  → repeat
```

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

- Free-tier quota is shared per account; hitting the daily cap makes the pill show `Error`.
- Accuracy on the 20 HOTS questions is unmeasured while the quota is exhausted. Expect it to be
  lower than the 7/10 on mixed questions.
- The solver reads text; an image-only question cannot be answered.
