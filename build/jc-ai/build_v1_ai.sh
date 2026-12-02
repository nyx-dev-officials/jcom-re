#!/usr/bin/env bash
# Rebuild the v1 (base2) project with the AI solver module and sign it.
set -e
REPO="/c/Users/bian/jcom-re"
WORK="/tmp/jcom"
SDK="$LOCALAPPDATA/Android/Sdk"
BT="$SDK/build-tools/36.0.0"
AJ="$SDK/platforms/android-36/android.jar"

cd "$WORK"
mkdir -p out
rm -f out/v1ai-unsigned.apk out/v1ai-aligned.apk

echo "== 1. compile module -> classes5.dex =="
cd "$REPO/build/jc-ai"
rm -rf cls dex srcgen; mkdir -p cls dex srcgen
python inject_key.py JcAiSolver.java srcgen/JcAiSolver.java
javac -encoding UTF-8 -source 8 -target 8 -classpath "$AJ" -d cls srcgen/JcAiSolver.java
java -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 --release --min-api 26 \
     --lib "$AJ" --output dex cls/com/jcomdroid_universal/jh/*.class
ls -l dex/classes.dex

echo "== 1b. exit dialog + 12 safety toggle =="
python "$REPO/build/jc-ai/patch_pin_toggle.py" "$WORK/base2"
python "$REPO/build/jc-ai/patch_update_perm.py" "$WORK/base2"

echo "== 2. APKEditor build =="
cd "$WORK"
java -jar apkeditor.jar b -i base2 -o out/v1ai-unsigned.apk -f 2>&1 | tail -5
ls -l out/v1ai-unsigned.apk

echo "== 3. inject classes5.dex (stored, uncompressed) =="
python "$REPO/build/jc-ai/inject_dex.py" out/v1ai-unsigned.apk "$REPO/build/jc-ai/dex/classes.dex"

echo "== 4. zipalign =="
"$BT/zipalign.exe" -f -p 4 out/v1ai-unsigned.apk out/v1ai-aligned.apk
echo "align ok"

echo "== 5. sign =="
"$BT/apksigner.bat" sign \
  --ks "$REPO/build/jcom-rebuild.keystore" \
  --ks-pass pass:jcomre2026 --key-pass pass:jcomre2026 --ks-key-alias jcomrebuild \
  --min-sdk-version 26 --v2-signing-enabled true --v3-signing-enabled true \
  --out out/v1ai-signed.apk out/v1ai-aligned.apk
cp out/v1ai-signed.apk "$REPO/build/jcom-v1-ai-signed.apk"
ls -l "$REPO/build/jcom-v1-ai-signed.apk"

echo "== 6. verify =="
"$BT/apksigner.bat" verify --print-certs out/v1ai-signed.apk | sed -n '1,6p'
"$BT/aapt2.exe" dump badging out/v1ai-signed.apk | sed -n '1,3p'
unzip -l out/v1ai-signed.apk | grep -E "classes[0-9]?\.dex"
unzip -p out/v1ai-signed.apk classes5.dex > out/chk5.dex
"$BT/dexdump.exe" -f out/chk5.dex 2>/dev/null | grep -E "Class descriptor.*(JcAiSolver|Pindah)" | head -5
unzip -p out/v1ai-signed.apk classes3.dex > out/chk3.dex
"$BT/dexdump.exe" out/chk3.dex 2>/dev/null | grep -c "JcAiSolver" || true
echo "done"
