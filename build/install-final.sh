#!/usr/bin/env bash
# Installs the rebuilt JCom Droid Sekolah APK (com.jcomdroid_universal.jh 31.0) on the connected phone.
# Requires: phone plugged in via USB, USB debugging on, screen awake & unlocked.
set -e
export MSYS2_ARG_CONV_EXCL='*'
ADB="${LOCALAPPDATA}/Android/Sdk/platform-tools/adb.exe"
APK="$(dirname "$0")/jcom-final-signed.apk"

"$ADB" start-server >/dev/null 2>&1 || true
"$ADB" wait-for-device
"$ADB" shell svc power stayon true
"$ADB" shell wm dismiss-keyguard || true

SZ=$(stat -c %s "$APK")
"$ADB" push "$APK" /data/local/tmp/jcom-final.apk
SID=$("$ADB" shell "cmd package install-create -r -t -S $SZ" | grep -o '[0-9]\+' | head -1)
if [ -z "$SID" ]; then echo "install-create failed"; exit 1; fi
"$ADB" shell "cmd package install-write -S $SZ $SID base /data/local/tmp/jcom-final.apk"
"$ADB" shell "cmd package install-commit $SID"
"$ADB" shell dumpsys package com.jcomdroid_universal.jh | grep -E 'lastUpdateTime|versionName='
"$ADB" shell am start -n com.jcomdroid_universal.jh/.Splash
echo "DONE - app launched"
