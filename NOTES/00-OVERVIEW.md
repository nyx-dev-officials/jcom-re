# 00 — Overview (read this first)

> **Current state:** a patched, rebuilt APK exists and is signed. Read `04-handover-rebuild.md` first
> for the deliverable path, the build pipeline, everything that was removed/neutralised, the hidden
> 152298 exit code + typed codes 11-16 (§3.5). Then `05-file-map.md` for a per-file map of the
> app package and the where-to-look cheat-sheet. The student-login "bug" is closed: it was a wrong
> NIS, not the app. This file describes the **original** app and remains the reference for it.

## What this app is

**JCom Droid Sekolah** — a white-label **school management + CBT exam** app for Indonesian schools.

- Package `com.jcomdroid_universal.jh`, v31.0 (code 31)
- Backend is per-school: the user enters a base URL on first run (`Hubungkan sekolah`
  → e.g. `https://sekolah.sch.id/cbt/`), and everything after that is that school's server.
- Two jobs in one app: **school admin** (attendance, grades, payroll, tuition, news, videos)
  and **supervised exam taking** (CBT with kiosk lockdown + cheat detection).

## Stack

| Layer | What's used |
|---|---|
| UI | Classic **Activities** (no Compose, no Navigation component). ~32 declared activities, portrait-locked on the main ones |
| Language | Java, with **Kotlin stdlib + coroutines** present (Kamran/library code) |
| Network | `org.apache.http.legacy` (`HttpClient`) alongside OkHttp; `usesCleartextTraffic=false` |
| Images | Picasso (`PicassoProvider` registered) |
| QR | ZXing `journeyapps` embedded (`CaptureActivity`) + ML Kit barcode dependency |
| Push | OneSignal (present, `NotificationOpened.DEFAULT=DISABLE`) + Play Services |
| Build | AGP, `compileSdk 36`, `minSdk 26`, `extractNativeLibs=false`, **no native libs** |
| Protection | **PairIP** (`com.pairip.licensecheck`) + obfuscated wrapper classes |

## Functional map

```
Splash ─┬─ (no school configured) → AlamatWeb  "Hubungkan sekolah"  [base URL]
        └─ (configured)           → UserLoginActivity
                                        ↓
                                    Beranda (home, portrait)
                                        ↓
      ┌──────────────┬──────────────┬───┴────────┬─────────────┬──────────────┐
   Absensi        Akademik       Keuangan      Berita/Video   Profil
   Scanqr         rpp            spp            Berita         Profil
   absen          Silabus        Keuangan       carivideo      resetpassword
   Kehadiran      modul          gaji           list_video     Lokasi
   seting         Jadwal         adminguru      detailvideo    setingqr
   setingqr       Rapor          DashboardActivity
                  Agenda
```

Exam branch (separate, exclusive):

```
ExamEntryActivity "Persiapan Ujian"
        ↓ startLockTask / lockTaskMode=3
BrowserApp  ← the kiosk WebView that runs the CBT page
        ↓ if user escapes (home / recents / another app)
NewService (usage-stats watcher) → Nyonteks  "PERINGATAN"
        ↓
"kamu ketahuan keluar saat ujian berlangsung"
"hubungi pengawas ujian untuk keluar dari aplikasi"
```

## The three files that matter for the lock

| File | Role |
|---|---|
| `BrowserApp.java` | Exam WebView. Manifest sets `lockTaskMode=3` (= ALWAYS) so starting it pins the device with no prompt |
| `NewService.java` | Background watcher started with the exam; uses `PACKAGE_USAGE_STATS` to see when another app comes to the foreground |
| `Nyonteks.java` | The "PERINGATAN" (cheating detected) warning screen |

`BootDeviceReceivers.java` relaunches the app after reboot, so killing it is not enough.

## Obfuscation notes

`classes2.dex` is almost entirely **decoy/fake packages**: `com.google.gson.stream.ukxW.*`
with random 10-30 char names and junk constants. That's PairIP/stamp noise, not real code.
Do not try to understand it, and do not carry it into a rebuild.

## What the next agent should produce

1. A real Gradle project with these modules: `core-ui`, `auth`, `attendance`, `academic`,
   `finance`, `content`, `exam`.
2. Port the 32 activities as **screens**, keeping the manifest contract (exported flags,
   orientation locks) unless deliberately changed.
3. Re-implement the network layer against the school's API; take base URL from the same
   `Hubungkan sekolah` flow, don't hardcode.
4. For the exam feature, decide *deliberately* whether kiosk mode stays. It must be a product
   decision, logged and reviewed — not silently deleted.
