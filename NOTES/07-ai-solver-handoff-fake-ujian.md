# Handoff — AI auto-solver: fake-ujian testing session (2026-12-02)

## What was just asked / done
User asked to test the JCOM v1 AI auto-solver against fake Ujian (exam) pages:
three of them (30 / 40 / 50 soal). This note is the handoff for the next agent.

## Fake exam harness (already built, in repo)

- `test/fake-ujian/index.html` — menu linking the 3 fake exams (`ujian.html?n=30|40|50`).
- `test/fake-ujian/ujian.html` — fake CBT page that mirrors the real layout
  (topbar refresh/hamburger, hero, timer pill + `▦` grid, `Soal nomor N`, `Ukuran font soal : A- A+`,
  question, 5 options with square checkbox markers, prev/red + RAGU-RAGU/orange + next/blue,
  orange FAB). Reads `?n=` for total. Exposes `window.__ujian = { n, bank, cur(), jawab, hasil() }`.
- `test/fake-ujian/bank.js` — question bank; `window.BANK` is JSON so it is loadable in tests and
  probes (contains the answer keys — test-only, not rendered into the DOM).
- `test/fake-ujian/run-tests.html` — loads each fake exam in iframes and runs the extracted solver JS
  through baca → pilih → next, reporting per-exam OK/FAIL lines into `#out`.
- `test/fake-ujian/extract_js.py` — pulls the exact JS from `build/jc-ai/JcAiSolver.java`
  (handles Java `//` comments inside string concatenations). Emits `test/fake-ujian/solver.js`
  (`window.JSX_RAW` + `window.JSX` eval wrappers). **The generated `solver.js` now mirrors the JS
  that shipped.**
- `test/fake-ujian/ai_probe.py` — replays the same OpenRouter request shape as the app
  (`models` array, `route: fallback`, `temperature: 0`, `max_tokens: 2`, one-letter system prompt).
  Takes a count of questions from the bank.
- `test/fake-ujian/models_probe.py`, `models_probe2.py`, `models_probe3.py` — live probing of the
  OpenRouter free tier.

## Live OpenRouter findings (2026-12-02) — CRITICAL for next agent

1. The two models hardcoded in `JcAiSolver.java`:
   `meta-llama/llama-3.3-70b-instruct:free` and `google/gemma-3-27b-it:free` both returned **HTTP 404**
   (no longer on the platform). They must be replaced in the `models` fallback array.
2. Current free list (from `GET /api/v1/models`, 10 items):
   scaledown/toolcall:free, baidu/ernie-5.5-flash-preview:free, liquid/lfm-3.1.7b:free,
   recursive/flint-v1.0:free, nvidia/nemotron-3.5-super-vl:free, nvidia/nemotron-3.5-lightning:free,
   nvidia/nemotron-3-ultra-550b-a55b:free, nvidia/nemotron-3-nano-omni-30b-a3b-reasoning:free,
   google/gemma-4-26b-a4b-it:free, google/gemma-4-31b-it:free.
3. All free models are **reasoning models**: even at `max_tokens` 2/8/16 they return
   `finish_reason: "length"` and **empty content** (the reasoning tokens eat the budget). So the
   user's hard requirement `max_tokens: 2` is physically impossible now with the free tier.
   Probes also showed: gemma-4-26b/31b and baidu/ernie-5.5 now return **HTTP 429** (free quota
   saturated); liquid/lfm-3-1.7b timed out.
4. `nvidia/nemotron-3.5-lightning:free` answered in ~0.6s with mt=8 but still no content (reasoning).
   No usable letter-answer yet confirmed by the probes run in this session; next agent should run
   `python test/fake-ujian/models_probe3.py` (tries mt=64/256, `reasoning: {enabled:false}`,
   `reasoning: {effort:'minimal', exclude:true}`) and update `JcAiSolver.java` accordingly:
   - new free `models` fallback array,
   - bigger `max_tokens` (e.g. 64) or reasoning suppression,
   - re-check speed ("make sure fast").

## Build / test status

- `bash build/jc-ai/build_v1_ai.sh` is still the canonical build (`build/jcom-v1-ai-signed.apk`).
- Already built + signed + verified in earlier sessions; last edit this session added the stall fix
  in `JcAiSolver.java` (2 consecutive unanswered "next" polls → `henti("Done", HIJAU)`).
- Current v1-ai APK: `build/jcom-v1-ai-signed.apk`, 32,633,155 B,
  md5 `8709126bbd8924c71e99ba2feb19f3f7` (this supersedes the earlier `c3cab8b2…` build; the
  model/param and `JS_NEXT` fixes changed the dex). `KUNCI` is now a placeholder in source —
  see `docs/05-ai-solver.md`.

## Test environment state

- Local static server: `python -m http.server 8123 --bind 127.0.0.1` started in
  `C:\Users\bian\jcom-re\test\fake-ujian` (background, PID 21080).
- Browser preview of that server was about to be opened for the first run of `run-tests.html`.
- `test/fake-ujian/ujian.html` had just been given `<script src="solver.js"></script>`.

## Suggested next steps (for the next agent)

1. Run the fake-exam harness:
   - `cd /c/Users/bian/jcom-re && python test/fake-ujian/extract_js.py` (already OK)
   - open preview of `http://127.0.0.1:8123/run-tests.html` (browser panel) and read the results.
   - `python test/fake-ujian/ai_probe.py 10` again only after the model/max_tokens fix.
2. Fix `JcAiSolver.java` (MODEL list + max_tokens/reasoning), rebuild, re-sign, re-verify.
3. Copy final APK to Downloads again.
4. Then device-test: install signed APK, type `11`, run loop on a real (or fake) ujian.
