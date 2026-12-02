# AGENTS.md — how to work in this repo

This file is the entry point for any AI agent (or human) picking this project up cold.
Read it fully before touching a file.

## What this repo is

A reverse-engineered, rebuilt **JCom Droid Sekolah** Android app plus a set of AI-exam
test tools. It is not official software. It contains:

- `jcom-original.apk` — untouched Play-signed original, reference only
- `build/*.apk` — rebuilt, self-signed variants (see `docs/02-branches.md`)
- `build/jc-ai/` — source + build scripts for the AI solver added on top
- `test/fake-ujian/` — a fake CBT web page used to test the solver offline
- `docs/` — the documentation set you are reading
- `NOTES/` — raw historical working notes (author's lab notebook; may be stale)

## The five-minute orientation

1. `docs/00-overview.md` — what the app is, screens, stack
2. `docs/01-original-app.md` — manifest + anti-cheat in the original
3. `docs/02-branches.md` — which APK is which, what each changes
4. `docs/03-build.md` — how to recreate the decompiled tree and build/sign
5. `docs/04-testing.md` — how to test (mechanics vs AI accuracy — read the warning)
6. `docs/05-ai-solver.md` — the solver internals, request shape, selector fixes
7. `docs/06-verification.md` — what is actually verified, checksums, open items
8. `docs/07-continue-prompt.md` — copy-paste prompt to hand the project to another agent
9. `docs/08-release.md` — tag and publish a GitHub release

## Hard rules

- **Never repack `jcom-original.apk`.** It is PairIP-protected and Play-signed. Build from a
  decompiled project instead.
- **Verify dex contents, not APK byte size.** Different builds have produced identical sizes.
- **`solver.js` is generated.** After any edit to `JS_BACA` / `JS_PILIH` / `JS_NEXT` / `JS_NOMOR`
  in `build/jc-ai/JcAiSolver.java`, run `python test/fake-ujian/extract_js.py`.
- **Do not confuse the two test types.** `run-tests.html` measures mechanics; it answers from
  the bank key, not from a model. Only `ai_probe.py` measures AI accuracy. See `docs/04-testing.md`.
- **Check the background shell.** Long builds (APKEditor, dexdump) must run in the background and
  be confirmed by timestamp + `apksigner verify`, not by assuming success.
- Git Bash only: `C:\Program Files\Git\bin\bash.exe`. Plain `bash` may lack `$TEMP`.
- **Clones** (`build_v1_ai_clone.sh`) change only the manifest application ID; the launcher label
  stays "JCom Droid Sekolah" so it looks like the original. Build them from a copy
  (`base2clone`), never from `base2`, or the next normal build inherits the clone's ID.
- **`base2` is the v1-ai tree**, already patched. The plain v1 build uses **`base2v1`**, decoded
  from the shipped v1 APK (see `docs/03-build.md`). `build_v1.sh` will stop if it is missing.
- **Code `12`** toggles screen pinning (`startLockTask`/`stopLockTask`). It is added by
  `patch_pin_toggle.py`; all exit-dialog builds run it.

## Secrets in this repo

- **OpenRouter key.** The tracked source `build/jc-ai/JcAiSolver.java` keeps a placeholder
  (`sk-or-v1-ISI_KEY_OPENROUTER_KAMU`) so pushes are not rejected. The live key lives in the
  git-ignored `build/jc-ai/openrouter.key`; `inject_key.py` swaps it into a generated copy of
  `JcAiSolver.java` right before `javac`, so the shipped dex works with no setup. Without that
  file the build still succeeds and the app asks for a key on first use (the placeholder is
  filtered out by `JcAiSolver.kunci()`). The key is extractable from any published APK — assume
  it is public and keep the balance small. Rotate at https://openrouter.ai/keys.
- the **keystore** `build/jcom-rebuild.keystore` and its password `jcomre2026` (public by design,
  for repro).
- the exit/activation codes `152298` (exit / activation) and `11`–`16` (v2 actions).

## Current state (2026-12-02)

- v1, v1-ai and the clone compile and pass static verification. The v2 APK was dropped from the
  repo and the release; its tree is no longer shipped.
- None of the APKs have been run on a physical device (no phone connected).
- The OpenRouter free tier hit its daily cap (`429 free-models-per-day`), so live accuracy is
  currently unmeasured. See `docs/06-verification.md` for the last good numbers.
- The AI builds now answer multi-answer (PGK) questions, have a two-pass audit, a chat panel
  (`💬`), and a Gemini provider keyed by prefix (`AIza…`). None of that has been run on a phone.
- `test/ekonomi/` holds the 20-question PGK set used to measure accuracy (`probe_ekonomi.py`,
  `ekonomi.html`).

## Where to continue

Open items are at the end of `docs/06-verification.md`. The top three:

1. Install and run `jcom-v1-ai-signed.apk` (or the `…jh.ai` clone) on a device; confirm the AI
   pill opens with `11` and solves.
2. Wait for the OpenRouter quota reset (or use a paid key) and rerun `ai_probe.py` on the HOTS set.
3. Confirm `12` shows Android's pin confirmation and toggles off again on the device.
