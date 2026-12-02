# 00 — What the app is

**JCom Droid Sekolah** — a white-label school management + CBT exam app for Indonesian schools.
Package `com.jcomdroid_universal.jh`, versionName `31.0`, versionCode `31`, minSdk 26, targetSdk 36.

The backend is **per school**: on first run the user types a base URL
("Hubungkan sekolah" → e.g. `https://sekolah.sch.id/cbt/`). Everything after that is that
school's server. There is no central JCom API baked into the APK.

## Stack

| Layer | What is used |
|---|---|
| UI | Classic Activities, ~32 declared, portrait on most. No Compose, no Navigation component |
| Language | Java (plus Kotlin stdlib/coroutines from libraries) |
| Network | Volley (`VideoNetwork`) for login, Apache legacy `HttpClient` + `HttpURLConnection` elsewhere, OkHttp/Retrofit in newer screens |
| Images | Picasso |
| QR | ZXing `journeyapps` embedded + ML Kit barcode dependency |
| Push | OneSignal (open handler disabled) + FCM |
| Protection | PairIP license check in the original APK |
| Dex | `classes.dex` support libs, `classes2.dex` PairIP decoy noise, `classes3.dex` the app, `classes4.dex` libraries |

## Screens

```
Splash ─┬─ no base URL  → AlamatWeb  "Hubungkan sekolah"
        └─ configured   → UserLoginActivity → Beranda
                                                ├ Absensi (Scanqr, absen, Kehadiran, seting, setingqr, Lokasi)
                                                ├ Akademik (rpp, Silabus, modul, Jadwal, Rapor, Agenda)
                                                ├ Keuangan (spp, Keuangan, gaji)
                                                ├ Konten (Berita, DetailBerita, carivideo, list_video, detailvideo)
                                                └ Profil (Profil, resetpassword, adminguru, DashboardActivity)
```

## Exam branch

```
ExamEntryActivity "Persiapan Ujian"
        ↓  original: lockTaskMode=3 on BrowserApp (kiosk, no confirmation)
BrowserApp  — WebView that runs the school's CBT page
        ↓ user escapes (home / recents / another app)
NewService (usage-stats watcher) → Nyonteks "PERINGATAN"
        ↓
securityViolation() → auto-submit + logout, or supervised exit by password
```

The original design is documented in `01-original-app.md`. What each rebuild removes or keeps is
in `02-branches.md`. The AI solver added on top is in `05-ai-solver.md`.

## Obfuscation

`classes2.dex` is decoy noise (`com.google.gson.stream.ukxW.*`, random names, junk constants).
Do not analyse it, do not carry it into a rebuild. The app package itself is **not** obfuscated.

## Ground rule

The original APK is Play-signed and PairIP-protected. Never repack it; build from a decompiled
project and sign with your own key (see `03-build.md`).
