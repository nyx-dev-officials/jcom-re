# 06 — Verification, checksums, open items

Everything here was checked on 2026-12-02 on Windows with the toolchain in `docs/03-build.md`.
"Verified" means a command was run and its output observed. Anything not listed here is unverified.

## Checksums

| File | Bytes | MD5 |
|---|---|---|
| `jcom-original.apk` | 33,149,443 | `ada4c04e49a192650501fbe4629b6f90` |
| `build/jcom-v1-locked-signed.apk` | 32,596,233 | `9f333ce0919a0321b4bdde0636ac973e` |
| `build/jcom-v1-ai-signed.apk` | 32,633,155 | `630e401ce2decdb73fa1a5afa335e60b` |
| `build/jcom-v1-ai-clone-signed.apk` | 32,633,155 | `3018432ac6e6162d60c1e0ee03a13600` |
| `build/jcom-final-signed.apk` | 32,010,493 | `7dc4da13387a10d2a82372b46abf07da` |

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
| Rebuilds are signed | `apksigner verify --print-certs` | v2+v3, cert SHA-256 above |
| Original is Play-signed / PairIP | manifest + `apksigner` | different cert, `com.pairip.application.Application` |
| v2 has 5 dex | `unzip -l` | `classes`..`classes5.dex` |
| v2 `classes5.dex` is `JcPrivacy` | dex string scan | `JcPrivacy` + `JcPrivacy$Mesh` present, no `JcAiSolver` |
| v2 removed `Nyonteks`/`NewService` classes | dex scan | absent |
| v2 still declares them in manifest | `aapt2 dump xmltree` | present (dead entries) |
| v2 keeps `com.pairip.application.Application` | manifest | present; `SchoolBrandingApplication` unreferenced |
| v2 has `resizeableActivity=true`, no `lockTaskMode` | manifest | confirmed |
| v2 kiosk permissions + `<queries>` still present | manifest | confirmed |
| v1-ai carries `JcAiSolver` | dex scan of `classes5.dex` | 12 nested classes, model strings present |
| `12` toggle present | dex scan of `classes3.dex` | `JcKode` + `startLockTask` present in v1, v1-ai, clone |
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

1. **v2 manifest leftovers** — dead `Nyonteks` / `NewService` declarations, kiosk permissions,
   `<queries>` block and the PairIP application class are still in `jcom-final-signed.apk`.
   They are unused but should be removed for a clean build. Rebuild + re-verify afterwards.
2. **OpenRouter free quota** — the solver depends on free models; when the daily cap is hit the
   pill shows `Error`. Consider a paid key or more fallback models.
3. **Hard-coded key** — `JcAiSolver.KUNCI` is a placeholder in source (GitHub push protection
   blocked the live key), but the APKs committed in `build/` still embed the original live key.
   Revoke/rotate that key at <https://openrouter.ai/keys> before real use.
4. **Model list staleness** — `llama-3.3-70b` and `gemma-3-27b` were removed from OpenRouter and
   return 404. Do not reintroduce them. Re-probe with `models_probe.py` when updating.
5. **v2 rebuild is manual** — the v2 patch series is not a script (see
   `docs/03-build.md` and `NOTES/04-handover-rebuild.md` §6). A `build_v2.sh` would help.
6. **`run-tests.html` is a mechanics test only** — the 80/100 it prints is not an AI score. Any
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
