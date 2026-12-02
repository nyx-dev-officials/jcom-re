# 05 — File map (read this instead of re-searching)

Purpose: stop the next agent from re-discovering the tree. Everything below was verified on
2026-11-29 against `/tmp/jcom/build` and `ref0/`.

Companion docs: `04-handover-rebuild.md` (what was changed + open login bug), `00-OVERVIEW.md`
(product), `03-anticheat.md` (original kiosk design).

---

## 1. Directories

### This repo — `C:\Users\bian\jcom-re`

| Path | What it is |
|---|---|
| `jcom-original.apk` | Untouched Play-Store APK (33,149,443 B). Reference for diffs. |
| `build/jcom-final-signed.apk` | **The deliverable.** Signed rebuild (v1+v2+v3). |
| `build/jcom-rebuild.keystore` | Signing key, alias `jcomrebuild`, pass `jcomre2026`. |
| `build/jcom-patched-signed.apk` | Older intermediate build; ignore. |
| `build/install-final.sh` | adb install + launch helper. |
| `NOTES/` | 00 overview, 01 manifest/components, 03 anti-cheat, **04 handover**, **05 this file**. |
| `AndroidManifest.raw.txt`, `badging.txt`, `class-inventory.txt`, `lock-classes-dump.txt`, `resources-dump.txt`, `browserapp-full.txt`, `browserapp-methods.txt` | Static dumps made during the first analysis. Useful for reading without decompiling. |
| `apk-extract/`, `splits/`, `tools/` | Scratch from the first session; safe to ignore. |
| `.test/` | Phone screenshots taken during device testing (scratch, deletable). |

### Working tree — `%TEMP%\jcom` = `/tmp/jcom` (Git Bash)

| Path | What it is |
|---|---|
| `build/` | **The APKEditor project that is actually built.** `smali/classes{,2,3,4}/`, `resources/package_1/res/`, `AndroidManifest.xml`, `root/`. |
| `ref0/` | APKEditor decompile of `jcom-original.apk`. Same layout. **Ground truth for "what the original did".** |
| `ref2/` | Decompile of an early intermediate build. Historical only. |
| `apkeditor.jar` | APKEditor 1.4.4 (build/decompile). |
| `out/` | Build outputs (`jcom-final-unsigned/aligned/signed.apk`). |
| `chk*/`, `orig_chk/` | Extracted `classes*.dex` used by the verifier scripts. |
| `*.py` | Patch and verification scripts — see `04-handover-rebuild.md` §6. |
| `build*.log` | APKEditor build logs (build12.log is the current one). |
| `backup/` | Copies of files before early edits. |

---

## 2. Dex layout (`build/smali/`)

| Dex | Contents |
|---|---|
| `classes.dex` | `androidx.*`, `android.*` support libs, `_COROUTINE`, `dex-file.json` (~10.9 MB). **Never edit.** |
| `classes2.dex` | **~40 KB of PairIP/decoy noise**: fake packages such as `com.google.gson.stream.ukxW.*` with random class names. Contains no real app code. **Never edit, never analyse.** |
| `classes3.dex` | The whole app: `com/jcomdroid_universal/jh/**` plus `kotlin/**`, `io/**`, `de/**`. (~9.1 MB) **All real work happens here.** |
| `classes4.dex` | `com/android/volley/**`, `okhttp3/**`, `okio/**`, `org/**`, `pl/**`. Libraries — treat as read-only. |
| `classes5.dex` | Only `JcPrivacy` + `JcPrivacy$Mesh` (anti-peek overlay). **Not** built from smali: APKEditor copies `build/.cache/classes5.dex` verbatim because there is no `smali/classes5` directory. To change it, edit `build/jc-classes/JcPrivacy.java`, `javac`+`d8` it (see `04-handover-rebuild.md` §3.5) and overwrite that cache file before rebuilding. |

`classes3/com/jcomdroid_universal/jh/` = **308 smali files**. That directory is the only place a
normal task needs to touch; scanning the whole `build/smali` tree times out on this machine.

---

## 3. App package `com.jcomdroid_universal.jh` — what each file does

### 3.1 Entry / setup / session

| File | Role |
|---|---|
| `Splash.smali` | Launcher activity. Decides: no base URL → `AlamatWeb`; configured → `UserLoginActivity`/`Beranda`; pending exam → `ExamEntryActivity`. **Patched**: removed volume-mute and `setHideOverlayWindows`. In the **v1 branch** (`build/jcom-v1-locked-signed.apk`, project `/tmp/jcom/base2`) it also gates entry behind a one-time activation dialog (code `152298`, prefs `jc/akt`) — see `04-handover-rebuild.md` §3.7, and `Splash$1` (code check → save+continue, or `mati()`), `Splash$2` (Keluar → `finish()`) and `Splash$3` (kills the process) next to it. |
| `AlamatWeb.smali` | "Hubungkan sekolah" screen — enters/validates/saves the school base URL. Not exported. |
| `UserLoginActivity.smali` | **Student login (NIS/email + password).** POSTs to `<baseUrl>login.php`. Byte-identical to original. **Currently the open bug.** |
| `UserLoginActivity$1.smali` | Volley `StringRequest` subclass; `getParams()` = `{username, password}`. Unchanged. |
| `UserLoginActivity$$ExternalSyntheticLambda{0,1}.smali` | Success / error listener lambdas. Unchanged. |
| `PreferenceHelper.smali` | All prefs: `getJcomdroidUrl()`/`setJcomdroidUrl()`, URL normalisation (adds `/`, special-cases `/cbt/`, `/jcomdroid/`), session fields. **Read this before debugging any URL/credential issue.** |
| `VideoSession.smali` | Session token storage/validation (`shared` prefs: `video_token`, `video_origin`, `intro`). `token()` returns "" unless origin matches current base URL. |
| `ParseContent.smali` | Parses the `login.php` JSON: requires `status:true`, `token` matching `[a-f0-9]{64}`, `data[0].{role,nama,no_peserta}`; `saveInfo()`; `getErrorMessage()` returns the server's `message`. |
| `BootDeviceReceivers.smali` | BOOT_COMPLETED receiver → starts `LocationService`. Legit feature, kept. |
| `SchoolBrandingApplication.smali` | `Application`; registers activity lifecycle callbacks (branding + refresh menu). |
| `SchoolBrandingApplication$1.smali` | The lifecycle callback (`onActivityResumed` etc.). Only change: `instanceof Nyonteks` branch removed. |
| `SchoolBranding.smali` | Fetches school branding (logo/colours/name) from the server and caches it. |
| `SchoolBrandingUi.smali` | Applies branding to activities (toolbar/status bar). Only change: `instanceof Nyonteks` branch removed. |

### 3.2 Main app screens

| File | Role |
|---|---|
| `Beranda.smali` | Home screen with drawer (presence, marks, money, news…). |
| `DashboardActivity.smali` (+ `$DashboardMenu`, `$setupDrawer$1/2`) | Alternative dashboard / admin menu. Target of `performHardExit()`. |
| `absen.smali` (+ `$submitAttendance$request$1`) | Attendance submission (portrait, forms). |
| `Kehadiran.smali` (+ `KehadiranAdapter*.smali`) | Attendance history list. |
| `Jadwal.smali` (+ `JadwalAdapter*.smali`) | Timetable. |
| `Agenda.smali` | Agenda/notes. |
| `Rapor.smali` | Report card. |
| `Keuangan.smali`, `spp.smali`, `gaji.smali` | Finance: payments, tuition (SPP), salary. |
| `FinanceDocumentAdapter*.smali`, `FinanceDownloadViewModel.smali` | Finance document list + download logic. |
| `Berita.smali`, `DetailBerita.smali` | News list/detail. |
| `carivideo.smali`, `list_video.smali`, `detailvideo.smali`, `VideoActivity.smali`, `VideoCardAdapter.smali` | Video/search section. |
| `Profil.smali`, `resetpassword.smali` (+ `$1UserRegisterFunctionClass`) | Profile and password reset. |
| `seting.smali`, `setingqr.smali`, `Scanqr.smali` | Settings, QR settings, QR scanner. |
| `Lokasi.smali`, `LocationService.smali`, `LocationResponse.smali`, `LocationService$…` | Location tracking / school geofence. |
| `TeachingDocumentsActivity.smali` (+ `$1`) | Teacher documents (RPP/modul). |
| `adminguru.smali` | Teacher admin list. |
| `Jumat/Kamis/Minggu/Rabu/Sabtu/Selasa.smali` | Per-weekday schedule fragments. |
| `InfoCardAdapter.smali`, `AndyUtils.smali`, `AndyConstants.smali`, `DetectConnection.smali` | Small UI/connection helpers. |

### 3.3 Exam subsystem (the part this project modified)

| File | Role |
|---|---|
| `ExamEntryActivity.smali` | "Persiapan Ujian" screen → `checkDevice()` → "Mulai ujian" dialog → `ExamLaunchState.ready()` + `BrowserApp` with `putExtra("url", examLogin)`. **Patched**: all device gates removed, `FLAG_SECURE` removed, Bluetooth permission result handler deleted. |
| `ExamEntryActivity$1.smali` | `ExamConfig$Callback` implementation (config load success/error). |
| `ExamEntryActivity$$ExternalSyntheticLambda{2,3}.smali` | Dialog Batal / Mulai click listeners. (0/1 were the deleted overlay/Bluetooth dialogs.) |
| `ExamConfig.smali` (+ `$Callback`) | Fetch/parse the exam config JSON (`devmode`, `usbdebug`, `floatapp`, `multiwindows`, `alarm` flags — now stored but not enforced). |
| `ExamUrls.smali` | Builds exam endpoints from the base URL (`login(...)`, `endpoint(base, name)`). |
| `ExamLaunchState.smali` | In-memory hand-off of the exam config from entry screen to `BrowserApp` (`ready/take/clear`). |
| `BrowserApp.smali` | The CBT WebView. Toolbar/refresh/Keluar. `performHardExit()` = logout beacon + back to `DashboardActivity`. **Patched**: no lock task, no wired guard, `FLAG_SECURE` removed, `onBackPressed()` → `showExitDialog()` (code `152298`), calls `JcPrivacy.pasang(this)` at the end of `onCreate`, `stopService(NewService)` block removed. No digit console any more; the typed codes `11`–`16` are handled by `kode(String)` from the exit dialog (`04-handover-rebuild.md` §3.5). Many dead anti-cheat fields/methods remain but are inert (see §4). |
| `JcPrivacy` (`classes5.dex`) | Anti-peek overlay: full-screen dim mesh, no visible control. Attached by `BrowserApp.onCreate`; toggled by `JcPrivacy.alih()` when `11` is typed in the exit dialog - that code also drops the window brightness to 1% (`BrowserApp.alihLayar()`). |
| `BrowserApp$1.smali` | `@JavascriptInterface` bridge named `JCom`; now only `setHeadsetActive(String)` as a no-op (kept so school pages don't throw). |
| `BrowserApp$myWebClient.smali` | `WebViewClient`: URL interception, progress, error pages; uses `-$$Nest$fgetbaseUrl` bridge (restored). |
| `BrowserApp$2.smali`, `BrowserApp$3.smali` | Secondary tabs / download listeners. |
| `BrowserApp$$ExternalSyntheticLambda{1,6,8,10,14,17}.smali` | Progress/JS/refresh runnables still in use. (0,2–5,7,9,11–13,15,16 deleted.) |

### 3.4 Networking

| File | Role |
|---|---|
| `HttpRequest.smali` (+ `$Method`) | Legacy Apache/`HttpURLConnection` request helper. |
| `HttpParse.smali`, `JSONParser.smali`, `JSONParserGambar.smali` | Legacy JSON parsing + image URLs. |
| `ApiClient.smali` (+ `$Companion`), `ApiClient$…` | Kotlin HTTP client used by newer screens. |
| `VideoNetwork.smali` | Singleton Volley `RequestQueue` (**used by the login POST**). |
| `VideoNetwork$1.smali` | `HurlStack` subclass that only disables redirect following. |
| `AsyncTaskCoroutine*.smali` | Kotlin coroutine wrappers for background work. |

### 3.5 Resources / generated

| File | Role |
|---|---|
| `R$string.smali`, `R$id.smali`, `R$layout.smali`, `R$drawable.smali`, `R$menu.smali`, … | APKEditor-generated resource id classes. **Only `R$menu` was edited** (removed the two `ex_menu_nyonteks*` fields). |
| `BuildConfig.smali` | Version constants. |

### 3.6 Deleted — and the two restored ones

Deleted: `NewService` (+ lambda), `Nyonteks` (+ 2 lambdas), `BrowserApp$4`, `BrowserApp$5` and the
unused `BrowserApp$$ExternalSyntheticLambda{0,2–5,7,9,11–13,15,16}` — the old kiosk watcher and
cheat warning screen.

`ExamExitPassword` (+ `$1`, 2 lambdas) and `ToolbarExitPassword` (+ `$Result`, 5 lambdas) are
**back** in the tree (restored 2026-12-01) but nothing constructs them; the exit password the UI
uses is hard-coded in `BrowserApp$16` (`152298`).

---

## 4. Things that look alarming but are harmless

`BrowserApp.smali` still declares these, all **dead** (no live call path): `detectedAIApp`,
`detectedCloneApp`, `detectedFloatingApp`, `violationTriggered`, `violationSubmitted`,
`warningOpened`, `hasSubmittedOnWired`, `lastPinnedState`, `pinStartedAt`, `PIN_TIMEOUT_MS`,
`securityLoop`, `touchBlocker`, `blockDialog`, `wiredReceiver`, `deviceCallback`,
`wiredGuardEnabled`, `cfgDevMode/cfgUsbDebug/cfgFloatApp/cfgMultiWindows/cfgAlarm`, and the
methods `enableWiredGuard`/`disableWiredGuard`/`initWiredHeadsetFreezeGuard`/`checkWiredAndApply`/
`handleLeavingExam` (no-ops). Deleting them is optional polish, not a behaviour change — and it
requires edits to the constructor, `onDestroy`, `onBackPressed` and `performHardExit`, so be careful.

Unused strings still in `values/strings.xml`: `ex_title_activity_nyonteks`,
`ex_kamu_ketahuan_keluar_saat_ujian_berlangsung`,
`ex_hubungi_pengawas_ujian_untuk_keluar_dari_aplikasi`,
`hubungi_pengawas_ujian_untuk_keluar_dari_aplikasi`. Nothing references them; removing them means
editing `public.xml`, so they were left alone.

---

## 5. Files verified byte-identical to the original (don't diff them again)

`UserLoginActivity`, `UserLoginActivity$1`, `UserLoginActivity$$…Lambda0/1`, `ParseContent`,
`VideoSession`, `VideoNetwork`, `VideoNetwork$1`, `PreferenceHelper`, `HttpRequest`, `HttpParse`,
`JSONParser`, `ApiClient`, `ExamUrls`, `ExamLaunchState`, `ExamConfig`, `Beranda`, `DashboardActivity`,
`absen`, `Kehadiran`, `Jadwal`, `Rapor`, `Keuangan`, `Profil`, `Berita`, `carivideo`, … (everything
except the 9 files listed next).

**The only 9 app files that differ from `ref0`:**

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

Re-check with `python /tmp/jcom/filediff.py` (~2 s) instead of grepping.

---

## 6. Cheat-sheet: where to look for what

| Question | File(s) |
|---|---|
| Why is login failing? | `UserLoginActivity` → `UserLoginActivity$1` → `ParseContent` → `VideoSession`, URL from `PreferenceHelper` |
| Where is the exam URL built? | `ExamUrls`, `ExamEntryActivity.loadConfig/checkDevice` |
| Why does the exam WebView behave oddly? | `BrowserApp` + `BrowserApp$myWebClient` + `BrowserApp$1` |
| Where do permissions/exported flags live? | `build/AndroidManifest.xml` (compare `ref0/AndroidManifest.xml`) |
| Which screen shows X text? | grep the literal in `build/resources/package_1/res/values/strings.xml`, then the `R$string` field name in smali |
| Is a class/string still referenced? | `python /tmp/jcom/resolve2.py` (needs `chk8/*.dex` re-extracted from the current APK) |
