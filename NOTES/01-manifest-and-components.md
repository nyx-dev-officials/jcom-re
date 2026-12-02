# 01 — Manifest & Component Map

Source of truth: `AndroidManifest.raw.txt` (aapt2 xmltree dump of the shipped APK).

- Package: `com.jcomdroid_universal.jh`
- App label: **JCom Droid Sekolah**
- versionName `31.0`, versionCode `31`
- minSdk 26, targetSdk 36, compileSdk 36
- Application class: default (`android:name` absent) → no custom Application; `appComponentFactory` is `androidx.core.app.CoreComponentFactory`
- `allowBackup=true`, `usesCleartextTraffic=false`, `extractNativeLibs=false`, `networkSecurityConfig=@xml/...`
- Signing: Play Store (v3), `CHECK_LICENSE` permission + `com.pairip.licensecheck.LicenseActivity` → **PairIP license check present**

## Activities (declared order = navigation surface)

| Class | Label (id) | Exported | Notes |
|---|---|---|---|
| `.Splash` | – | true | LAUNCHER entry point (MAIN/LAUNCHER intent-filter) |
| `.UserLoginActivity` | – | false | login screen, custom theme |
| `.Beranda` | – | true | home, portrait-locked |
| `.DashboardActivity` | DASHBOARD | false | portrait-locked |
| `.Scanqr` | ABSENSI SCAN QR | false | QR attendance scanner |
| `.absen` | ABSENSI | true | attendance |
| `.Kehadiran` | REKAP ABSENSI | true | attendance recap |
| `.Lokasi` | LOKASI | true | location / geofence |
| `.seting` | SETTING KOORDINAT | false | coordinate setup (school geofence config) |
| `.setingqr` | SETTING QR CODE | false | QR config |
| `.rpp` | RPP | true | lesson plans (Rencana Pelaksanaan Pembelajaran) |
| `.Silabus` | SILABUS/CP | true | syllabus / capaian pembelajaran |
| `.modul` | MODUL PEMBELAJARAN | true | teaching modules |
| `.Rapor` | RAPOT | false | report cards |
| `.Jadwal` | JADWAL | false | schedule |
| `.Agenda` | AGENDA | true | agenda |
| `.Berita` / `.DetailBerita` | BERITA | true | news list / detail |
| `.carivideo` / `.list_video` / `.detailvideo` | – | false | video learning flow |
| `.Profil` | PROFIL | true | profile |
| `.gaji` | GAJI PEGAWAI | true | staff payroll |
| `.spp` / `.Keuangan` | KEUANGAN | true | finance / tuition |
| `.adminguru` | ADMIN GURU | true | teacher admin |
| `.resetpassword` | RESET PASSWORD | true | password reset |
| `.AlamatWeb` | Pengaturan Sekolah | false | **base URL config screen** |
| `.ExamEntryActivity` | **Persiapan Ujian** | false | exam entry / prep |
| `.BrowserApp` | " " | false | **WebView exam shell** — the lockdown screen |
| `.Nyonteks` | **PERINGATAN** | false | cheat-detection warning screen ("nyontek" = cheat) |
| `com.journeyapps.barcodescanner.CaptureActivity` | – | (lib) | ZXing embedded scanner |
| `com.pairip.licensecheck.LicenseActivity` | – | false | PairIP license gate |

## The lockdown component

```xml
<activity android:name=".BrowserApp"
    android:launchMode="2"            <!-- singleTask -->
    android:screenOrientation="1"     <!-- portrait -->
    android:configChanges="0xfb0"
    android:windowSwipeToDismiss="false"
    android:lockTaskMode="3"          <!-- ALWAYS: auto-enters lock task on start -->
    android:resizeableActivity="false"
    android:enableOnBackInvokedCallback="false" />
```

`lockTaskMode=3` = `LOCK_TASK_MODE_ALWAYS`: entering this activity forces Android Lock Task
(screen pinning) with no user confirmation, which is the "Prioritaskan aplikasi / Mulai" prompt
you see. `Nyonteks` is the separate warning surface shown when the app detects the user leaving.

## Service / receivers

| Component | Purpose |
|---|---|
| `.NewService` | plain service (no intent-filter, no exported attr → default). Likely the exam watcher / usage-stats monitor |
| `.BootDeviceReceivers` | exported, `BOOT_COMPLETED` → relaunches app/service after reboot |

## Permissions and why they exist

| Permission | Used for |
|---|---|
| `PACKAGE_USAGE_STATS` | detect which app is in the foreground during an exam |
| `SYSTEM_ALERT_WINDOW` | overlay windows |
| `HIDE_OVERLAY_WINDOWS` | block other apps' overlays on top of the exam |
| `EXPAND_STATUS_BAR` | control/lock the notification shade |
| `DISABLE_KEYGUARD` | keep the screen awake / bypass lock screen |
| `REORDER_TASKS` | bring itself to front |
| `RECEIVE_BOOT_COMPLETED` | autostart |
| `FOREGROUND_SERVICE`, `VIBRATE`, `MODIFY_AUDIO_SETTINGS` | persistent service + feedback |
| `ACCESS_FINE/COARSE_LOCATION` | attendance geofencing |
| `CAMERA` | QR scan + possibly proctor capture |
| `BLUETOOTH_CONNECT` / `BLUETOOTH` / `BLUETOOTH_ADMIN` | device pairing checks |
| `READ/WRITE_EXTERNAL_STORAGE` | file export/import |
| `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE` | backend API |
| `com.android.vending.CHECK_LICENSE` | Play licensing |

## Meta-data worth knowing

- `com.onesignal.NotificationOpened.DEFAULT = DISABLE` → **OneSignal SDK is bundled** but its open handler is disabled
- `com.google.android.gms.vision.DEPENDENCIES = barcode` → bundled ML Kit/Play Services barcode model
- `com.android.vending.splits.required = true` + split metadata → **the app will not run from `base.apk` alone**; it needs `split_config.in.apk` (Indonesian) and `split_config.xhdpi.apk`
- `uses-library org.apache.http.legacy` (required=false) → legacy `HttpClient` code in use

## Rebuild implications (important for the next agent)

1. `com.android.vending.splits.required=true` means `adb install` of a single rebuilt APK must use
   `adb install-multiple` with the splits, or the meta-data must be removed in the rebuilt manifest.
2. PairIP (`com.pairip.licensecheck`) verifies the install is Play-signed. A rebuilt APK with a
   different key will fail the license gate unless the check is removed at the source level.
3. Uninstalling the Play version loses app data (login/session). Mention to the user before install.
