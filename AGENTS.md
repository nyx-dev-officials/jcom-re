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

- **API keys.** The tracked source `build/jc-ai/JcAiSolver.java` keeps placeholders so pushes are
  not rejected. The live keys live in the git-ignored `build/jc-ai/openrouter.key`, one per line
  (Gemini `AQ.…` / `AIza…` and OpenRouter `sk-or-v1-…`); `inject_key.py` swaps all of them into a
  generated copy of `JcAiSolver.java` right before `javac`, so the shipped dex works with no
  setup. Without that file the build still succeeds and the app asks for a key on first use (the
  placeholders are filtered out by `JcAiSolver.kunci()`). Provider is picked by key prefix, and a
  `429/401/402/403` moves to the next key. The keys are extractable from any published APK —
  assume they are public and keep the balance small. Rotate at https://openrouter.ai/keys and
  https://aistudio.google.com/apikey.
- the **keystore** `build/jcom-rebuild.keystore` and its password `jcomre2026` (public by design,
  for repro).
- the exit/activation codes `152298` (exit / activation), `11`–`15` (v1-ai: pill, pin toggle,
  copy+ask one soal, copy+ask all soal, manual update check).

## Releases

- **Tag number = `versionCode`.** `v32.0-r1` means `versionCode 32`. The in-app updater compares
  the tag's leading number with the installed `versionCode`, so a re-upload under the same tag is
  never offered to phones that already have that version.
- Use `bash build/jc-ai/release.sh v32.0-r1`: it bumps both `/tmp/jcom` trees (`base2`,
  `base2clone`) via `bump_version.py`, builds, signs, rewrites the md5 table in
  `docs/06-verification.md`, commits, force-moves the tag and uploads the two assets.
- The updater only installs an APK signed with the same certificate (checked on-device), so the
  keystore must stay the same.

## Current state (2026-12-02)

- v1, v1-ai and the clone compile and pass static verification. The v2 APK was dropped from the
  repo and the release; its tree is no longer shipped.
- None of the APKs have been run on a physical device (no phone connected).
- The exam is **single answer** (pilihan ganda biasa, A–E). `panggil()` keeps only the first
  letter, so auto-solve never ticks two options. `test/pilihan/` (25 single-answer questions +
  `probe.py`) measured **24/25 (96%)** with `gemini-flash-lite-latest` on 2026-12-03, avg 4.0 s,
  zero multi-letter replies.
- Gemini model ids are **discovered at runtime** (`GET /v1beta/models`), because Google retires
  models and hides them from new keys (`HTTP 404 … no longer available to new users`). The static
  `GMODEL` ladder is only a fallback; a retired model is dropped from the cache on first 404.
  Requests no longer send `thinkingConfig` (current lite models reject it with HTTP 400).
- `test/ekonomi/` (20 PGK questions) measured 16/20 with `gemini-3.5-flash-lite`; kept for
  provider comparison only.
- The AI builds answer single-answer (pilihan ganda biasa) questions and have a chat panel (`💬`,
  long-press for the key dialog) themed navy/gold with an expand toggle, and pick provider by key
  prefix: `AQ.`/`AIza…` Gemini, `sk-or-…` OpenRouter. Codes `13`/`14` copy the soal 1:1 and ask
  the AI (one / all). The pill's `11` also checks GitHub for a newer release and offers to install
  it. None of that has been run on a phone.
- `test/ekonomi/` holds the 20-question PGK set used to measure accuracy (`probe_gemini.py`,
  `probe_ekonomi.py`, `ekonomi.html`).
- Each answered question is logged to `filesDir/jc_answers.txt` (`time | Qn | letter | ms`);
  long-press the pill's dot to read or clear it.

## Where to continue

Open items are at the end of `docs/06-verification.md`. The top three:

1. Install and run `jcom-v1-ai-signed.apk` (or the `…jh.ai` clone) on a device; confirm the AI
   pill opens with `11`, the chat works, and a single-answer question ticks exactly one option.
2. Verify the on-device Gemini request. The host probe measured 16/20 on the old PGK set; the APK
   path is compiled but has never made a real call from a phone. Image answers (`📷` in the chat)
   go through the same untested network path.
3. Confirm `12` shows Android's pin confirmation and toggles off again on the device.
