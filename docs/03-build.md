# 03 — Build and sign

Everything here is Windows + Git Bash. Paths in the notes use `/tmp/jcom`, which Git Bash maps to
`%TEMP%\jcom`.

## Toolchain

| Tool | Version / path |
|---|---|
| APKEditor | 1.4.4 (`jar`), not in the repo — download it as `%TEMP%\jcom\apkeditor.jar` |
| Android build-tools | `%LOCALAPPDATA%\Android\Sdk\build-tools\36.0.0` |
| Platform jar | `%LOCALAPPDATA%\Android\Sdk\platforms\android-36\android.jar` |
| JDK | any `javac` + `d8` from build-tools |
| Keystore | `build/jcom-rebuild.keystore`, alias `jcomrebuild`, pass `jcomre2026` |

## Recreate the working tree

The editable projects are **not** in this repo (176 MB each). Recreate them:

```bash
cd "$TEMP/jcom"                                  # /tmp/jcom in Git Bash
java -jar apkeditor.jar d -i /c/Users/bian/jcom-re/jcom-original.apk -o ref0
java -jar apkeditor.jar d -i <the 1:1 v1 apk>    -o base2
```

The v2 APK is no longer shipped, so the v2 project can only be recreated from an existing v2 build
you still have, or from `%TEMP%\jcom\build` if it is present. `ref0` is ground truth for "what the original did". `build` is the v2 project.

For v1 the editable tree is **`base2v1`**, decoded from the shipped v1 APK:

```bash
java -jar apkeditor.jar d -i /c/Users/bian/jcom-re/build/jcom-v1-locked-signed.apk -o base2v1
```

`base2` is the **v1-ai** tree. It already contains the AI patch (it was patched in place), so do
not use it for the plain v1 build. If `base2v1` is missing, rebuild the v1 APK with
`java -jar apkeditor.jar d …` as above first.

To rebuild v2 from scratch you must also re-apply the v2 patches. They are not shipped as a
single script; the historical passes are listed in `NOTES/04-handover-rebuild.md` §6. The nine
app files that differ from `ref0` are:

```
BrowserApp.smali
BrowserApp$1.smali
BrowserApp$$ExternalSyntheticLambda8.smali
ExamEntryActivity.smali
ExamConfig$Callback.smali
R$menu.smali
SchoolBrandingApplication$1.smali
SchoolBrandingUi.smali
Splash.smali
```

## classes5.dex (hand-built module)

APKEditor copies `build/.cache/classes5.dex` verbatim when the project has no `smali/classes5`
directory. Two modules use this:

- `JcPrivacy` — source `build/jc-classes/JcPrivacy.java`
- `JcAiSolver` — source `build/jc-ai/JcAiSolver.java`, plus `inject_key.py` (bakes
  `openrouter.key` into the compiled dex), `inject_dex.py` (inserts the dex into the APK),
  `patch_update_perm.py` (adds `REQUEST_INSTALL_PACKAGES`), `bump_version.py` and `release.sh`
  (versionCode bump + build + tag + upload)

Compile and dex:

```bash
# the live key is never in the tracked source: inject_key.py writes srcgen/JcAiSolver.java
python inject_key.py JcAiSolver.java srcgen/JcAiSolver.java
javac -source 8 -target 8 -classpath "$SDK/platforms/android-36/android.jar" -d cls srcgen/JcAiSolver.java
java -cp "$SDK/build-tools/36.0.0/lib/d8.jar" com.android.tools.r8.D8 \
     --release --min-api 26 --lib android.jar --output dex cls/com/jcomdroid_universal/jh/*.class
```

## Canonical builds

```bash
# plain v1 (activation + exit dialog + 12 safety toggle + 15 update check) — needs base2v1
bash build/jc-ai/build_v1.sh

# v1-ai
bash build/jc-ai/build_v1_ai.sh

# v1-ai as a second app (own application id, installs beside v1)
bash build/jc-ai/build_v1_ai_clone.sh
```

The clone script copies `base2` to `base2clone`, applies the v1-ai patch with
`JCOM_BASE=…/base2clone`, then rewrites only the manifest identity
(`build/jc-ai/patch_clone_manifest.py`). To clone a different build, change `SRC`, `DST` and
`NEWID` at the top of the script. Never copy `base2clone` back over `base2`.

Each script: patch/concat → APKEditor `b` → inject `classes5.dex` stored (uncompressed) →
`zipalign -p 4` → `apksigner sign --v2 --v3` → copy to `build/` and `~/Downloads`.

v2 was built by hand:

```bash
cd "$TEMP/jcom"
java -jar apkeditor.jar b -i build -o out/jcom-final-unsigned.apk -f
zipalign -f -p 4 out/jcom-final-unsigned.apk out/jcom-final-aligned.apk
apksigner sign --ks /c/Users/bian/jcom-re/build/jcom-rebuild.keystore \
  --ks-pass pass:jcomre2026 --key-pass pass:jcomre2026 --ks-key-alias jcomrebuild \
  --min-sdk-version 26 --v2-signing-enabled true --v3-signing-enabled true \
  --out out/jcom-final-signed.apk out/jcom-final-aligned.apk
```

## Install

```bash
export MSYS2_ARG_CONV_EXCL='*'
ADB="$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe"
"$ADB" install -r -t build/jcom-v1-ai-signed.apk     # MIUI: approve on screen
"$ADB" shell am start -n com.jcomdroid_universal.jh/.Splash
"$ADB" exec-out screencap -p > shot.png
```

The Play-signed original cannot be updated over. `adb install-multiple` with
`split_config.in.apk` + `split_config.xhdpi.apk` is only needed for the original.

## Gotchas

- Verify **dex contents**, not APK size. Byte size has been identical across different builds.
- `dexdump -d` on `classes3.dex` (~9 MB) takes minutes; redirect to a file.
- Do not `os.walk` the whole `build/smali` tree; scan
  `build/smali/classes3/com/jcomdroid_universal/jh` (~310 files) only.
- Background shells may die between steps. Check the signed file's timestamp and `apksigner verify`.
