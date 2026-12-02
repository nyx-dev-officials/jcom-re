#!/usr/bin/env bash
# Build a second installable copy of the AI build, with its own application ID,
# so it can sit beside plain v1 on the same phone.
#
#   output: build/jcom-v1-ai-clone-signed.apk
#           ~/Downloads/JCom-AI-clone.apk
#   app id: com.jcomdroid_universal.jh.ai   (label "JCom AI")
set -e
REPO="/c/Users/bian/jcom-re"
WORK="/tmp/jcom"
SDK="$LOCALAPPDATA/Android/Sdk"
BT="$SDK/build-tools/36.0.0"
AJ="$SDK/platforms/android-36/android.jar"
SRC="$WORK/base2"
DST="$WORK/base2clone"
NEWID="com.jcomdroid_universal.jh.ai"

cd "$WORK"
mkdir -p out

echo "== 1. copy base2 -> base2clone =="
if [ ! -d "$DST" ]; then
  cp -a "$SRC" "$DST"
fi

echo "== 2. apply v1-ai patch to the clone =="
JCOM_BASE="$DST" python "$REPO/build/jc-ai/patch_v1_ai.py"

echo "== 3. new application id + launcher label =="
python "$REPO/build/jc-ai/patch_clone_manifest.py" "$DST" "$NEWID" "JCom Droid Sekolah"

echo "== 3b. no activation dialog (match the original's first run) =="
python "$REPO/build/jc-ai/patch_clone_no_activation.py" "$DST"

echo "== 3c. exit dialog + 12 safety toggle =="
python "$REPO/build/jc-ai/patch_pin_toggle.py" "$DST"
python "$REPO/build/jc-ai/patch_update_perm.py" "$DST"

echo "== 4. compile module -> classes5.dex =="
cd "$REPO/build/jc-ai"
rm -rf cls dex srcgen; mkdir -p cls dex srcgen
python inject_key.py JcAiSolver.java srcgen/JcAiSolver.java
javac -encoding UTF-8 -source 8 -target 8 -classpath "$AJ" -d cls srcgen/JcAiSolver.java
java -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 --release --min-api 26 \
     --lib "$AJ" --output dex cls/com/jcomdroid_universal/jh/*.class
ls -l dex/classes.dex

echo "== 5. APKEditor build =="
cd "$WORK"
rm -f out/v1aiclone-unsigned.apk out/v1aiclone-aligned.apk
java -jar apkeditor.jar b -i base2clone -o out/v1aiclone-unsigned.apk -f 2>&1 | tail -4

echo "== 6. inject classes5.dex =="
python "$REPO/build/jc-ai/inject_dex.py" out/v1aiclone-unsigned.apk "$REPO/build/jc-ai/dex/classes.dex"

echo "== 7. zipalign =="
"$BT/zipalign.exe" -f -p 4 out/v1aiclone-unsigned.apk out/v1aiclone-aligned.apk

echo "== 8. sign =="
"$BT/apksigner.bat" sign \
  --ks "$REPO/build/jcom-rebuild.keystore" \
  --ks-pass pass:jcomre2026 --key-pass pass:jcomre2026 --ks-key-alias jcomrebuild \
  --min-sdk-version 26 --v2-signing-enabled true --v3-signing-enabled true \
  --out out/v1aiclone-signed.apk out/v1aiclone-aligned.apk
cp out/v1aiclone-signed.apk "$REPO/build/jcom-v1-ai-clone-signed.apk"
mkdir -p "/c/Users/bian/Downloads"
cp out/v1aiclone-signed.apk "/c/Users/bian/Downloads/JCom-AI-clone.apk"
ls -l "$REPO/build/jcom-v1-ai-clone-signed.apk"

echo "== 9. verify =="
"$BT/apksigner.bat" verify --print-certs out/v1aiclone-signed.apk | sed -n '1,4p'
"$BT/aapt2.exe" dump badging out/v1aiclone-signed.apk | grep -E "^package:|^application-label:|launchable-activity" | head -4
unzip -p out/v1aiclone-signed.apk classes5.dex > out/chk5c.dex
"$BT/dexdump.exe" -f out/chk5c.dex 2>/dev/null | grep -c "JcAiSolver" || true
echo "done"
