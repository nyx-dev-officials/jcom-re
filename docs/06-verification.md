# 06 — Verification, checksums, open items

Everything here was checked on 2026-12-02 on Windows with the toolchain in `docs/03-build.md`.
"Verified" means a command was run and its output observed. Anything not listed here is unverified.

## Checksums

| File | Bytes | MD5 |
|---|---|---|
| `jcom-original.apk` | 33,149,443 | `ada4c04e49a192650501fbe4629b6f90` |
| `build/jcom-v1-locked-signed.apk` | 32,596,233 | `b6014caf1bb77b18cd24afa0ff0af9d5` |
| `build/jcom-v1-ai-signed.apk` | 32,633,155 | `8709126bbd8924c71e99ba2feb19f3f7` |
| `build/jcom-v1-ai-fakeexam-signed.apk` | 32,645,711 | `a08e79b4e2e7d1b6bded4817ada376f5` |
| `build/jcom-final-signed.apk` | 32,010,493 | `7dc4da13387a10d2a82372b46abf07da` |
| `build/jcom-v1-ai-clone-signed.apk` | 32,633,155 | `f46490e464bbf071e6234ab5dd89aa5a` |

All rebuilds are signed with cert SHA-256
`2f2c94b4e52d51d03b540574c688ab3b1338908bb44220ec4b0b05c13ac9fbf0` (DN
`CN=JCom Droid Sekolah Rebuild, O=Rebuild, C=ID`). `apksigner verify` passes v2 + v3 on each.

> APK byte size is not a reliable build indicator: earlier v1-ai and fake-exam builds had the
> same size despite different contents. Compare MD5 and dex contents, never size alone. The
> fake-exam build also once silently shipped **without** `assets/fake/` because APKEditor only
> writes files it indexed at decode time; `build/jc-ai/add_assets.py` injects them after the
> APKEditor step and verifies they are present.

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
| fake-exam APK carries patched `loadConfig` | dex string scan | `android_asset/fake/ujian.html` present in `classes3.dex` |
| fake-exam APK bundles the fake CBT | `unzip -l` | `assets/fake/{index,ujian}.html, bank.js, solver.js` |
| `solver.js` matches the Java | `extract_js.py` regeneration | byte-identical |
| Mechanics harness | `run-tests.html` (50/40/30) | pass, 0 anomalies, target 80 reached |
| `JS_NEXT` smallest-anchor fix | harness before/after | was stuck at soal 1, now advances through all |
| Solver request shape | `ai_probe.py` vs `JcAiSolver.badan()` | identical fields |

## What is NOT verified

- **On-device run.** No phone was connected. The fake-exam APK was compiled and statically
  verified, but the activation screen, the "Mulai" hand-off, the bundled page loading in the
  WebView, and the AI pill opening with `11` are all unrun.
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

# assets
unzip -l build/jcom-v1-ai-fakeexam-signed.apk | grep assets/fake
```
