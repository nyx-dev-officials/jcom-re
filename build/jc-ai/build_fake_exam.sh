#!/usr/bin/env bash
# Build the self-contained fake-exam test APK (v1-ai + bundled fake CBT).
# Output: build/jcom-v1-ai-fakeexam-signed.apk  (and a copy in ~/Downloads)
set -e
REPO="/c/Users/bian/jcom-re"
WORK="/tmp/jcom"
SDK="$LOCALAPPDATA/Android/Sdk"
BT="$SDK/build-tools/36.0.0"
AJ="$SDK/platforms/android-36/android.jar"

cd "$WORK"
mkdir -p out
rm -f out/v1aifake-unsigned.apk out/v1aifake-aligned.apk

echo "== 1. patch base2fake =="
python "$REPO/build/jc-ai/patch_fake_exam.py"

echo "== 2. compile module -> classes5.dex =="
cd "$REPO/build/jc-ai"
rm -rf cls dex; mkdir -p cls dex
javac -encoding UTF-8 -source 8 -target 8 -classpath "$AJ" -d cls JcAiSolver.java
java -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 --release --min-api 26 \
     --lib "$AJ" --output dex cls/com/jcomdroid_universal/jh/*.class
ls -l dex/classes.dex

echo "== 3. APKEditor build =="
cd "$WORK"
java -jar apkeditor.jar b -i base2fake -o out/v1aifake-unsigned.apk -f 2>&1 | tail -5
ls -l out/v1aifake-unsigned.apk

echo "== 3b. inject assets/fake (APKEditor drops post-decode assets) =="
python "$REPO/build/jc-ai/add_assets.py" out/v1aifake-unsigned.apk \
       "$WORK/base2fake/assets/fake" assets/fake

echo "== 4. inject classes5.dex (stored) =="
python "$REPO/build/jc-ai/inject_dex.py" out/v1aifake-unsigned.apk "$REPO/build/jc-ai/dex/classes.dex"

echo "== 5. zipalign =="
"$BT/zipalign.exe" -f -p 4 out/v1aifake-unsigned.apk out/v1aifake-aligned.apk

echo "== 6. sign =="
"$BT/apksigner.bat" sign \
  --ks "$REPO/build/jcom-rebuild.keystore" \
  --ks-pass pass:jcomre2026 --key-pass pass:jcomre2026 --ks-key-alias jcomrebuild \
  --min-sdk-version 26 --v2-signing-enabled true --v3-signing-enabled true \
  --out out/v1aifake-signed.apk out/v1aifake-aligned.apk
cp out/v1aifake-signed.apk "$REPO/build/jcom-v1-ai-fakeexam-signed.apk"
mkdir -p "/c/Users/bian/Downloads"
cp out/v1aifake-signed.apk "/c/Users/bian/Downloads/JCom-v1-ai-fakeexam.apk"
ls -l "$REPO/build/jcom-v1-ai-fakeexam-signed.apk"

echo "== 7. verify =="
"$BT/apksigner.bat" verify --print-certs out/v1aifake-signed.apk | sed -n '1,4p'
"$BT/aapt2.exe" dump badging out/v1aifake-signed.apk | sed -n '1,3p'
unzip -l out/v1aifake-signed.apk | grep -E "assets/fake/|classes[0-9]?\.dex"
unzip -p out/v1aifake-signed.apk classes3.dex > out/chk3f.dex
"$BT/dexdump.exe" out/chk3f.dex 2>/dev/null | grep -E "android_asset/fake/ujian" | head -3
echo "done"
