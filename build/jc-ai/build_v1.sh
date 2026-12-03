#!/usr/bin/env bash
# Rebuild the plain v1 (activation gate) with the exit dialog and the 12 safety toggle.
#
# The editable v1 tree is base2v1, decoded from the shipped jcom-v1-locked-signed.apk
# (base2 itself is contaminated with the AI patch). Rebuild base2v1 with:
#   java -jar apkeditor.jar d -i build/jcom-v1-locked-signed.apk -o base2v1
#
# Output: build/jcom-v1-locked-signed.apk, ~/Downloads/JCom-v1-safety.apk
set -e
REPO="/c/Users/bian/jcom-re"
WORK="/tmp/jcom"
SDK="$LOCALAPPDATA/Android/Sdk"
BT="$SDK/build-tools/36.0.0"

cd "$WORK"
mkdir -p out
rm -f out/v1safety-unsigned.apk out/v1safety-aligned.apk

if [ ! -d base2v1 ]; then
  echo "base2v1 missing: decode it first (see header)" >&2
  exit 1
fi

echo "== 1. exit dialog + 12 safety toggle + 15 update check (no AI) =="
python "$REPO/build/jc-ai/patch_pin_toggle.py" base2v1 --updater

echo "== 1b. compile JcUpdater -> classes5.dex =="
cd "$REPO/build/jc-ai"
rm -rf cls dexu; mkdir -p cls dexu
javac -encoding UTF-8 -source 8 -target 8 \
  -classpath "$SDK/platforms/android-36/android.jar" -d cls JcUpdater.java
java -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 --release --min-api 26 \
     --lib "$SDK/platforms/android-36/android.jar" --output dexu \
     cls/com/jcomdroid_universal/jh/*.class
ls -l dexu/classes.dex

echo "== 1c. install permission =="
python "$REPO/build/jc-ai/patch_update_perm.py" "$WORK/base2v1"

echo "== 2. APKEditor build =="
cd "$WORK"
java -jar apkeditor.jar b -i base2v1 -o out/v1safety-unsigned.apk -f 2>&1 | tail -4

echo "== 2b. inject classes5.dex (stored, uncompressed) =="
python "$REPO/build/jc-ai/inject_dex.py" out/v1safety-unsigned.apk \
       "$REPO/build/jc-ai/dexu/classes.dex"

echo "== 3. zipalign =="
"$BT/zipalign.exe" -f -p 4 out/v1safety-unsigned.apk out/v1safety-aligned.apk

echo "== 4. sign =="
"$BT/apksigner.bat" sign \
  --ks "$REPO/build/jcom-rebuild.keystore" \
  --ks-pass pass:jcomre2026 --key-pass pass:jcomre2026 --ks-key-alias jcomrebuild \
  --min-sdk-version 26 --v2-signing-enabled true --v3-signing-enabled true \
  --out out/v1safety-signed.apk out/v1safety-aligned.apk
cp out/v1safety-signed.apk "$REPO/build/jcom-v1-locked-signed.apk"
mkdir -p "/c/Users/bian/Downloads"
cp out/v1safety-signed.apk "/c/Users/bian/Downloads/JCom-v1-safety.apk"
ls -l "$REPO/build/jcom-v1-locked-signed.apk"

echo "== 5. verify =="
"$BT/apksigner.bat" verify --print-certs out/v1safety-signed.apk | sed -n '1,4p'
"$BT/aapt2.exe" dump badging out/v1safety-signed.apk | sed -n '1,3p'
"$BT/aapt2.exe" dump permissions out/v1safety-signed.apk | grep -i install_packages || true
unzip -p out/v1safety-signed.apk classes3.dex > out/chk3v1.dex
"$BT/dexdump.exe" out/chk3v1.dex 2>/dev/null | grep -E "JcKode|startLockTask" | head -5
unzip -p out/v1safety-signed.apk classes5.dex > out/chk5v1.dex
"$BT/dexdump.exe" -f out/chk5v1.dex 2>/dev/null | grep -E "Class descriptor.*JcUpdater" | head -3
unzip -p out/v1safety-signed.apk classes3.dex > out/chk3v1.dex
"$BT/dexdump.exe" out/chk3v1.dex 2>/dev/null | grep -c "cekPembaruan\|JcUpdater" || true
echo "done"
