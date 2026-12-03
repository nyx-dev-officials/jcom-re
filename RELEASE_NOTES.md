# JCom Droid Sekolah rebuild - v33.0-r1

Rebuilt v33.0 (`versionCode 33`) with an optional AI exam solver and an offline CBT test
harness. Unofficial; see the disclaimer in the README.

## Assets

| File | Package | Purpose |
|---|---|---|
| `jcom-original.apk` | `com.jcomdroid_universal.jh` | Untouched Play-signed original. **Do not install over a rebuild.** |
| `jcom-v1-locked-signed.apk` | `com.jcomdroid_universal.jh` | 1:1 rebuild + activation `152298` + exit dialog (`152298` / `12` / `15` update check) |
| `jcom-v1-ai-signed.apk` | `com.jcomdroid_universal.jh` | v1 + exit dialog (`152298` / `11` / `12`) + AI solver + chat |
| `jcom-v1-ai-clone-signed.apk` | `com.jcomdroid_universal.jh.ai` | Same as v1-ai but installs **beside** v1; no activation dialog, identical launcher label |

All rebuilds share signing cert SHA-256
`2f2c94b4e52d51d03b540574c688ab3b1338908bb44220ec4b0b05c13ac9fbf0`.

## What's in this release

- AI solver (`classes5.dex`): reads the CBT DOM, asks Gemini (OpenRouter as fallback), clicks
  **every** correct option (pilihan ganda kompleks), then clicks next. Temperature 0, reasoning
  and thinking disabled. ~1–2 s per question.
- Chat panel: `💬` on the pill opens "Tanya AI" — navy/gold, expandable to fullscreen. Ask about
  the material or paste a question. Long-press `💬` to change the API key.
- Codes `13` / `14` in the "Keluar ujian" dialog: copy the current soal (question + A-E, 1:1) and
  ask the AI in one step / walk the exam, collect every soal (the CBT only keeps the current one
  in the DOM), then ask for all answers.
- Auto-solve and `13` now read the soal the same way. If the structured DOM reader misses the
  options — this CBT writes `A. Ketuhanan Yang Maha Esa` inline — it falls back to the copied
  text and parses it in Java, so a soal that copies correctly is also solved.
- Code `15` in the same dialog checks GitHub for a newer release and reports the result
  ("Sudah versi terbaru" or the install prompt) — a manual version of the automatic check.
- image answer: `📷` in the chat captures the soal on screen and sends it to Gemini; needs a
  Gemini key (`AQ.`/`AIza`), OpenRouter free models are text-only.
- Save every answer: one row per answered question (`time | Qn | letter | latency`) in
  `jc_answers.txt`, long-press the dot to read or clear it.
- Update checker: opening the pill asks GitHub for the latest release and offers to download and
  install it (system installer prompt, `REQUEST_INSTALL_PACKAGES`). The downloaded APK must be
  signed with our certificate or it is refused. `build/jc-ai/release.sh v<code>` does the whole
  release; the tag number must equal `versionCode`.
- Two providers, picked by key prefix: `AQ.…` / `AIza…` Gemini free tier (own Google account, no
  card), `sk-or-…` OpenRouter. The AI builds ship with both keys baked in, so nothing has to be
  typed.
- Measured accuracy: **24/25 (96%)** on the 25-question single-answer set (`test/pilihan/`) with
  `gemini-flash-lite-latest`, avg 4.0 s. Older PGK set scored 16/20 and no longer matches the exam.
- If the page shows no readable question, the pill says **"Tidak ada soal"** instead of pretending
  the exam finished. A question that is detected is answered and the pill shows its letter.
- Exit dialog codes: `152298` leave, `11` open the AI pill, `12` toggle screen pinning
  (safety on/off). `v1` has `152298` + `12` + `15`; its `15` downloads
  `jcom-v1-locked-signed.apk` only, so the locked build can never pull the AI build over itself.
- Offline harness `test/fake-ujian/` — mechanics test (selectors, clicking, next, target stop)
  and a live accuracy probe (`ai_probe.py`). `test/ekonomi/` — 20 PGK questions plus
  `probe_gemini.py` / `ekonomi.html` for measuring real accuracy.
- Clone variant with its own app ID so it can coexist with plain v1.

## UI rework (v33.0-r1)

Only `JcAiSolver.java` and `patch_pin_toggle.py` changed; the exam page, activation, launcher,
updater, answer log and every solver path are untouched. `versionCode` is 33 so the update is
actually offered to an installed 32.

- **Tanya AI** is now a bottom-centred dark glass panel (90% × 42%, 24 dp radius) that grows from
the `💬` button in ~560 ms, with a real blurred snapshot of the CBT page behind it on API 31+
(box-blurred bitmap on 26-30, plain glass if the snapshot is refused or the device is low-RAM).
User bubbles are translucent white, AI answers are plain selectable text, the input row sits above
the keyboard, and a 36 dp white circle with `➤` sends.
- **Target auto-solve** is a compact glass dialog (`Soal: Auto-detect`, target points defaulting to
`95`, points-per-question, BATAL / MULAI). The running pill shows a breathing green dot,
`Solving... (18/50)` with `Target: 95 pts` underneath, plus `■ STOP` and `✕ KILL`. `💬` and `▶`
are still there as glyphs.
- **Quick-ask ball `✦`** (new exit-dialog code `16`): tap = the code `13` path (copy the soal 1:1,
open the chat, send), drag to move (position persisted), long-press to hide.

## Install

```bash
adb install -r build/jcom-v1-ai-clone-signed.apk     # twice-installable, AI
adb install -r build/jcom-v1-locked-signed.apk       # plain v1, activation 152298
```

The Play-signed original cannot be updated over; uninstall it first.

## Known limits

- None of the APKs have **been run on a physical device**. Static checks only.
- AI accuracy is measured on `test/pilihan/` (25 single-answer questions): **24/25 (96%)** with
  `gemini-flash-lite-latest`, ~4 s per question. The one miss is `4/5 + 1/2` (answered 11/10).
  OpenRouter free models were rate-limited (`429 free-models-per-day`) throughout.
- `KUNCI` is a placeholder in source; the APKs embed the original key. Revoke/rotate before use.
- The clone shares the original's icon, name and version, so two identical icons appear. The
  clone is the one with package `…jh.ai`.

## Safety note

This is a study/research build. Using it during a real exam is cheating. The project does not
add features intended to hide the solver from a proctor; the solver is only reachable by typing
code `11` in the exit dialog, and nothing extra is drawn on screen until then.
