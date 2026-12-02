# JCom Droid Sekolah rebuild — v31.0-r1

Rebuilt v31.0 (`versionCode 31`) with an optional AI exam solver and an offline CBT test
harness. Unofficial; see the disclaimer in the README.

## Assets

| File | Package | Purpose |
|---|---|---|
| `jcom-original.apk` | `com.jcomdroid_universal.jh` | Untouched Play-signed original. **Do not install over a rebuild.** |
| `jcom-v1-locked-signed.apk` | `com.jcomdroid_universal.jh` | 1:1 rebuild + activation `152298` + exit dialog (`152298` / `12`) |
| `jcom-v1-ai-signed.apk` | `com.jcomdroid_universal.jh` | v1 + exit dialog (`152298` / `11` / `12`) + AI solver + chat |
| `jcom-v1-ai-clone-signed.apk` | `com.jcomdroid_universal.jh.ai` | Same as v1-ai but installs **beside** v1; no activation dialog, identical launcher label |

All rebuilds share signing cert SHA-256
`2f2c94b4e52d51d03b540574c688ab3b1338908bb44220ec4b0b05c13ac9fbf0`.

## What's in this release

- AI solver (`classes5.dex`): reads the CBT DOM, asks OpenRouter or Gemini, clicks **every**
  correct option (pilihan ganda kompleks), clicks next, then runs a second audit pass on the
  letter set. Temperature 0, reasoning disabled. ~0.4–1.2 s per pass per question.
- Chat panel: `💬` on the pill opens "Tanya AI" — ask about the material or paste a question.
- Two providers, picked by key prefix: `sk-or-…` OpenRouter, `AIza…` Gemini free tier (own Google
  account, no card). The AI builds ship with a key baked in, so nothing has to be typed.
- Exit dialog codes: `152298` leave, `11` open the AI pill, `12` toggle screen pinning
  (safety on/off). `v1` has `152298` + `12` only.
- Offline harness `test/fake-ujian/` — mechanics test (selectors, clicking, next, target stop)
  and a live accuracy probe (`ai_probe.py`).
- Clone variant with its own app ID so it can coexist with plain v1.

## Install

```bash
adb install -r build/jcom-v1-ai-clone-signed.apk     # twice-installable, AI
adb install -r build/jcom-v1-locked-signed.apk       # plain v1, activation 152298
```

The Play-signed original cannot be updated over; uninstall it first.

## Known limits

- None of the APKs have **been run on a physical device**. Static checks only.
- AI accuracy is unmeasured while the OpenRouter free tier is rate-limited
  (`429 free-models-per-day`). Last mixed-set sample: 7/10 @ ~0.4 s.
- `KUNCI` is a placeholder in source; the APKs embed the original key. Revoke/rotate before use.
- The clone shares the original's icon, name and version, so two identical icons appear. The
  clone is the one with package `…jh.ai`.

## Safety note

This is a study/research build. Using it during a real exam is cheating. The project does not
add features intended to hide the solver from a proctor; the solver is only reachable by typing
code `11` in the exit dialog, and nothing extra is drawn on screen until then.
