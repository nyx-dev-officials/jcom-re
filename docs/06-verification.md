# 06 — Verification, checksums, open items

Everything here was checked on 2026-12-02 on Windows with the toolchain in `docs/03-build.md`.
"Verified" means a command was run and its output observed. Anything not listed here is unverified.

## Checksums

| File | Bytes | MD5 |
|---|---|---|
| `jcom-original.apk` | 33,149,443 | `ada4c04e49a192650501fbe4629b6f90` |
| `build/jcom-v1-locked-signed.apk` | 32,608,579 | `02f47d2019d60a2bc7a04778e0d278a2` |
| `build/jcom-v1-ai-signed.apk` | 32,670,019 | `0e22b6aba0f060adde3bc177e450c3cd` |
| `build/jcom-v1-ai-clone-signed.apk` | 32,670,019 | `ec2f1f9113bbd9167e22317333ff3f3d` |

All rebuilds are signed with cert SHA-256
`2f2c94b4e52d51d03b540574c688ab3b1338908bb44220ec4b0b05c13ac9fbf0` (DN
`CN=JCom Droid Sekolah Rebuild, O=Rebuild, C=ID`). `apksigner verify` passes v2 + v3 on each.

> APK byte size is not a reliable build indicator: different builds have produced identical
> sizes. Compare MD5 and dex contents, never size alone. v1 and v1-ai are both ~32.6 MB and
> differ only by the `classes5.dex` solver and the `12` toggle.

## What is verified

| Claim | How | Result |
|---|---|---|
| Original package/version | `aapt2 dump badging` | `com.jcomdroid_universal.jh` 31 (31.0), minSdk 26, targetSdk 36 |
| Rebuilds are version 33 | `aapt2 dump badging` | all three report `versionCode 33` / `33.0`; the tag `v33.0-r1` equals it, so `15` and the automatic check can offer it to an installed 32 |
| Rebuilds are signed | `apksigner verify --print-certs` | v2+v3, cert SHA-256 above |
| Original is Play-signed / PairIP | manifest + `apksigner` | different cert, `com.pairip.application.Application` |
| v1-ai carries `JcAiSolver` | dex scan of `classes5.dex` | 12 nested classes, model strings present |
| multi-answer support | dex scan | `SISTEM_VERIF`, `Proposed answer`, `semuaHuruf` present |
| Gemini provider compiled in | dex scan | `generativelanguage.googleapis.com`, `thinkingBudget`, `gemini-2.5-flash` present |
| chat panel compiled in | dex scan | `Tanya AI`, `Mengetik`, `Kirim` string constants present |
| key baked into v1-ai/clone | dex scan | live `AQ.` Gemini key and `sk-or-v1-…` present in `classes5.dex` (source keeps placeholders) |
| single-answer enforced | dexdump + offline parser test | `satuHuruf` present; `A,C,D`→`A`, `ACD`→`A`, `Jawaban: C …`→`C`, empty→fail |
| single-answer prompt in dex | dex scan | "exactly ONE correct option" present |
| accuracy on `test/pilihan/` | `probe.py`, 25 questions | **24/25 (96%)**, avg 4.0 s with `gemini-flash-lite-latest` (2026-12-03); the miss is `4/5 + 1/2` |
| dynamic Gemini model list | live `GET /v1beta/models` with the shipped key | 27 usable models; `gemini-flash-lite-latest` ranked first; `gemini-2.5-flash-lite` answered 404 "no longer available to new users" and is dropped from the cache |
| `thinkingConfig` rejected today | direct POST to `gemini-flash-lite-latest` | `HTTP 400 INVALID_ARGUMENT` with `thinkingBudget`, `OK` without it — payload no longer sends it |
| no-question state | dex scan | `Tidak ada soal` present; used instead of `Done` when the page has no readable question |
| image capture | dexdump | `PixelCopy`, `potongSoal`, `kosong`, `kirimGambar` present |
| Gemini PGK accuracy | `probe_gemini.py`, 20 questions | 16/20 exact, 3 partial, avg 1.7 s (`gemini-3.5-flash-lite`) |
| Gemini 2.5 models retired | `models` list + 404 | must not be used as the primary |
| audit pass (2nd call) | same probe, `app` mode | 15/20 — worse than one pass, default off |
| code 13/14 wired | dexdump of `classes3.dex` | `kode()` invokes `JcAiSolver.salinKeAi` and `salinSemua` |
| code 15 wired | dexdump of `classes3.dex` | `kode()` invokes `JcAiSolver.cekPembaruan` (manual update check) |
| auto-solve text fallback | dex scan of `classes5.dex` | `bacaTeks` + `dariTeks` present; when `JS_BACA` yields < 2 options or < 3 chars, the soal is re-read with `JS_SALIN` (the same function code 13 copies) and parsed in Java |
| inline option layout parsed | offline port of `dariTeks`, 3 layouts | `A. text` inline, bare `A.` + text on the next line, numbered question: all give the right question + 5 options |
| code 14 walks the exam | dexdump of `classes5.dex` | `salinSemua` → `jalanKumpul` → `JS_SALIN`/`JS_NEXT`, 350 ms read gap + 900 ms settle, cap 100, stops when the text repeats |
| updater compiled | dex scan | `api.github.com`, `unduh`, download-complete receiver present |
| install permission | `aapt2 dump permissions` | `REQUEST_INSTALL_PACKAGES` in both AI builds |
| update signature check | dex scan | `File update tidak valid`, `tandaTanganSama` present |
| image answer path | dexdump | `gambarSoal`, `panggilGambar`, `badanGambar` present; `inline_data` in dex |
| release tooling | `bump_version.py --show` | reports `31 31.0` for both `/tmp/jcom` trees |
| `12` toggle present | dex scan of `classes3.dex` | `JcKode` + `startLockTask` present in v1, v1-ai, clone |
| locked build has an updater | dex scan of `classes5.dex` + `classes3.dex` | `JcUpdater` present, `JcAiSolver` absent, `kode()` invokes `JcUpdater.cek`; asset name `jcom-v1-locked-signed.apk` hardcoded |
| v1-ai and clone keep the AI pill | dex scan | `JcAiSolver;->buka` reachable from `BrowserApp.kode` |
| `solver.js` matches the Java | `extract_js.py` regeneration | byte-identical |
| Mechanics harness | `run-tests.html` (50/40/30) | pass, 0 anomalies, target 80 reached |
| `JS_NEXT` smallest-anchor fix | harness before/after | was stuck at soal 1, now advances through all |
| Solver request shape | `ai_probe.py` vs `JcAiSolver.badan()` | identical fields |

## What is NOT verified

- **On-device run.** No phone was connected. The APKs were compiled and statically verified, but
  the activation screen, the "Mulai" hand-off, the WebView exam page, the AI pill (`11`) and the
  safety pin (`12`) are all unrun.
- **AI accuracy on the new HOTS set.** The OpenRouter account hit
  `429 free-models-per-day`. Last good sample, on 10 mixed bank questions with the current
  three models: `nemotron-3.5-super-vl` 7/10 @ ~0.4 s, `nemotron-3-ultra-550b` 7/10 @ ~1.1 s,
  `nemotron-3.5-lightning` 4/10 @ ~0.6 s. These are *model* scores; the end-to-end app also
  depends on DOM extraction, which the harness covers separately.
- **A real school CBT page.** Only the fake page was tested. Different CBT themes may need
  `JS_BACA` / `JS_NEXT` changes.
- **Student login end-to-end.** The earlier "login bug" was a wrong NIS; login was never
  completed on a device.

## Known defects / open items

1. **v2 build dropped** — the de-kiosked v2 APK was removed from the repo and release. The v2
   working tree still exists locally; its manifest leftovers (`Nyonteks`/`NewService` entries,
   kiosk permissions, `<queries>`, PairIP application class) are documented in
   `docs/02-branches.md` but are no longer shipped.
2. **OpenRouter free quota** — the solver depends on free models; when the daily cap is hit the
   pill shows `Error`. Consider a paid key or more fallback models.
3. **Hard-coded key** — `JcAiSolver.KUNCI` is a placeholder in source (GitHub push protection
   blocked the live key), but the APKs committed in `build/` still embed the original live key.
   Revoke/rotate that key at <https://openrouter.ai/keys> before real use.
4. **Model list staleness** — `llama-3.3-70b` and `gemma-3-27b` were removed from OpenRouter and
   return 404. Do not reintroduce them. Re-probe with `models_probe.py` when updating.
5. **`run-tests.html` is a mechanics test only** — the 80/100 it prints is not an AI score. Any
   documentation must keep saying this.

## Repro commands

```bash
# checksums
python -c "import hashlib;print(hashlib.md5(open('build/jcom-v1-ai-signed.apk','rb').read()).hexdigest())"

# signature
"$LOCALAPPDATA/Android/Sdk/build-tools/36.0.0/apksigner.bat" verify --print-certs \
  build/jcom-v1-ai-signed.apk

# dex contents
"$LOCALAPPDATA/Android/Sdk/build-tools/36.0.0/dexdump.exe" build/jcom-v1-ai-signed.apk 2>/dev/null | grep JcAiSolver | head

# package id + launcher label
"$LOCALAPPDATA/Android/Sdk/build-tools/36.0.0/aapt2.exe" dump badging \
  build/jcom-v1-ai-clone-signed.apk | head -3

# 12 toggle present
"$LOCALAPPDATA/Android/Sdk/build-tools/36.0.0/dexdump.exe" build/jcom-v1-ai-signed.apk 2>/dev/null | grep -c JcKode
```
