# 04 — Testing the solver

Two different things are tested, and they must not be confused:

1. **Mechanics** (browser, offline): does the JS find the question, the five options, click the
   right one, click next, and stop at a target? Measured by `run-tests.html`.
2. **AI accuracy** (live API): does the model pick the right letter? Measured by `ai_probe.py`.

`run-tests.html` **cannot** measure AI accuracy: it answers with the bank's key
(`bank[i].k`), not with a model. A "nilai 80" there means "it clicked the correct option 40 times
and stopped", not "the AI scored 80".

## Fake CBT harness

`test/fake-ujian/`

| File | Job |
|---|---|
| `index.html` | menu linking the fake exams (30/40/50 soal) |
| `ujian.html` | fake CBT page mirroring the real layout; reads `?n=` for the count and `?d=sulit` for the hard set |
| `bank.js` | 40 questions: 20 mixed (`d:2`) + 20 HOTS (`d:3`), with keys (test-only, never in the DOM) |
| `solver.js` | generated from `JcAiSolver.java` by `extract_js.py` — the exact shipped JS |
| `extract_js.py` | pulls `JS_BACA` / `JS_PILIH` / `JS_NEXT` / `JS_NOMOR` out of the Java source |
| `run-tests.html` | runs baca → pilih → next in iframes and reports per-exam metrics |
| `ai_probe.py` | sends bank questions through the app's real request body, reports accuracy + latency |
| `make_bank.py` | one-off generator that added the HOTS questions |
| `probe_*.py`, `models_probe*.py` | earlier model/latency probes, kept for reference |

## Run the mechanics test

```bash
cd test/fake-ujian
python -m http.server 8123 --bind 127.0.0.1
```

Open `http://127.0.0.1:8123/run-tests.html`. Controls:

- **Tingkat** — `Campur` (40 questions) or `Sulit / HOTS` (20 questions)
- **Target nilai** — 0–100, default 80
- **berhenti setelah target tercapai** — when on, the loop stops at
  `ceil(target/100 × N)` correct answers, mirroring the app's "Target poin"

Per exam it shows: answered/total, anomaly counts (baca, nomor, opsi, pilih, next, total),
achieved nilai, pass/fail, and a detail log.

After editing `JcAiSolver.java`:

```bash
python extract_js.py       # regenerate solver.js
```

## Run the accuracy probe

```bash
python ai_probe.py 10 sulit     # 10 HOTS questions
python ai_probe.py 20 campur
```

It uses the same endpoint, headers, models array, `route: fallback`, `temperature: 0`, `seed: 7`,
`max_tokens: 8` and `reasoning: {enabled: false}` as the app. Output: per-question verdict,
accuracy, average latency. Override the key with `OPENROUTER_KEY=...`.

**Status 2026-12-02:** the account hit the free-tier daily cap
(`429 free-models-per-day`), so the probe returns 0 rows. A previous sample with the current
models on 10 mixed questions: `nemotron-3.5-super-vl` 7/10 @ 0.4 s,
`nemotron-3-ultra-550b` 7/10 @ 1.1 s, `nemotron-3.5-lightning` 4/10 @ 0.6 s.

## On-device test

Install `build/jcom-v1-ai-signed.apk` (or the `…jh.ai` clone). Enter the school URL, log in,
open the exam, press **Mulai**, then use `Keluar ujian` → `11` for the AI pill and `12` for the
safety pin.

A device is required; there is no bundled offline page any more. None of the APKs have been run
on a phone: no device was connected during the 2026-12-02 session. That is the top open item.
