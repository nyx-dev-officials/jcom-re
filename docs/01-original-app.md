# 01 — The original app: manifest and anti-cheat

Reference: `jcom-original.apk` (Play-signed, 33,149,443 bytes) and `AndroidManifest.raw.txt`.
The decompiled project of the original is not in this repo; recreate it with APKEditor
(`docs/03-build.md`).

## Manifest facts (original)

- `application@name = com.pairip.application.Application` (PairIP wrapper; extends the real app)
- `lockTaskMode="3"` (ALWAYS) on `.BrowserApp` → entering it pins the device with no prompt
- `PACKAGE_USAGE_STATS`, `SYSTEM_ALERT_WINDOW`, `HIDE_OVERLAY_WINDOWS`, `EXPAND_STATUS_BAR`,
  `DISABLE_KEYGUARD`, `REORDER_TASKS`, `MODIFY_AUDIO_SETTINGS`, `VIBRATE`,
  `com.android.vending.CHECK_LICENSE`, boot + location + camera + Bluetooth permissions
- a 28-package `<queries>` block used for clone/parallel-app detection (with
  `com.openai.chatgpt` in the list)
- `com.android.vending.splits.required=true`: the app refuses to run from `base.apk` alone;
  `split_config.in.apk` (Indonesian) and `split_config.xhdpi.apk` are required
- `uses-library org.apache.http.legacy`, `usesCleartextTraffic=false`

Activities declared: `Splash` (launcher), `UserLoginActivity`, `Beranda`, `DashboardActivity`,
`Scanqr`, `absen`, `Kehadiran`, `Lokasi`, `seting`, `setingqr`, `rpp`, `Silabus`, `modul`,
`Rapor`, `Jadwal`, `Agenda`, `Berita`/`DetailBerita`, `carivideo`/`list_video`/`detailvideo`,
`Profil`, `gaji`, `spp`/`Keuangan`, `adminguru`, `resetpassword`, `AlamatWeb`,
`ExamEntryActivity`, `BrowserApp`, `Nyonteks`, plus ZXing `CaptureActivity` and PairIP
`LicenseActivity`.

## Anti-cheat (`BrowserApp`, from `03-anticheat.md`)

`BrowserApp` runs four guards on top of the WebView:

1. **Pin monitor** — a `Handler` loop calls `isAppPinned()`; it does not trust `startLockTask()`.
   `everPinned` remembers that pinning happened, `startPinDeadline()` treats "never pinned within
   `PIN_TIMEOUT_MS`" as a violation.
2. **Security scan** — `detectSecurityIssue()`: USB debugging, developer options, floating/overlay
   apps, wired headset, multi-window. Each check is gated by a server config flag
   (`cfgUsbDebug`, `cfgDevMode`, `cfgFloatApp`, `cfgMultiWindows`, …).
3. **Lifecycle escapes** — `onUserLeaveHint`, `onPause`, `onWindowFocusChanged`,
   `onMultiWindowModeChanged`, `dispatchKeyEvent`, `onBackPressed` all funnel into
   `handleLeavingExam(reason)`.
4. **Consequence** — `securityViolation()` blocks touch, shows a non-dismissible dialog and calls
   `autoSubmitExam()` → injects JS + logs out. It submits the exam, it does not just warn.

Plus a wired-headset freeze guard (`initWiredHeadsetFreezeGuard`) and `BootDeviceReceivers`
relaunching the app after reboot.

## Known weak points (from the notes, useful for review)

- `detectFloatingApps()` is heuristic and unreliable on API 29+.
- The `PIN_TIMEOUT_MS` window is unpinned by design.
- All checks live in one Activity; `NewService` surviving `BrowserApp` cannot force it back to front.
- `dispatchKeyEvent` cannot stop a hardware Home gesture.
