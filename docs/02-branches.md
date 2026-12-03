# 02 — Build variants

Four APKs are shipped in `build/`. All are signed with the same key
(`build/jcom-rebuild.keystore`, alias `jcomrebuild`, pass `jcomre2026`,
cert SHA-256 `2f2c94b4e52d51d03b540574c688ab3b1338908bb44220ec4b0b05c13ac9fbf0`).
Only the original is Play-signed, so installing over it requires uninstalling first.

| APK | Base | Purpose |
|---|---|---|
| `jcom-original.apk` | Play Store | untouched reference, for diffing |
| `jcom-v1-locked-signed.apk` | `base2v1` | 1:1 rebuild + activation code + exit dialog (`152298` / `12` / `15` update check) |
| `jcom-v1-ai-signed.apk` | `base2` | v1 + "Keluar ujian" dialog + AI solver (`classes5.dex`): chat, multi-answer auto-solve |
| `jcom-v1-ai-clone-signed.apk` | `base2clone` | v1-ai under app ID `…jh.ai`, installs beside v1 |

## v1 — activation gate

Only `Splash` is patched. Before the splash proceeds, `Splash.mintaKode()` shows a non-cancelable
**Aktivasi** dialog; the correct code is `152298`. On success it stores
`SharedPreferences("jc").getBoolean("akt", false)` and continues. A wrong code shows
"Kode aktivasi salah" and kills the process after 2 s. One-time per install.

Everything else in v1 is byte-for-byte the rebuild the author ran (the 1:1 build), with two
additions: the exit dialog accepts `152298` (leave), `12` (toggle screen pinning) and `15` (check
GitHub for a newer release, via `JcUpdater` in `classes5.dex`). There is no `11` because v1 has no
solver.

## `12` — safety pin toggle

`12` in the exit dialog toggles Android screen pinning for `BrowserApp`:

- currently unpinned → `startLockTask()` (Android asks to confirm pinning once, unless the app is
  device owner), toast "Safety ON: layar terkunci."
- currently pinned → `stopLockTask()`, toast "Safety OFF: layar bebas."

Implemented by `build/jc-ai/patch_pin_toggle.py` (replaces `showExitDialog`, writes
`JcKode.smali` as the dialog listener, replaces `BrowserApp.kode()`). The rebuild has no other
anti-cheat left to toggle: `Nyonteks`, `NewService`, `detectSecurityIssue()` and the usage-stats
guard are absent from the dex (verified in `docs/06-verification.md`).

## v1-ai — AI auto-solver

Built on `base2`. Two changes:

1. `BrowserApp` gets a "Keluar ujian" dialog (password box, Batal/Keluar, not cancelable).
   `152298` = real exit, `11` = open the AI pill (chat + auto-solve), `13` = copy this soal + send it
   to the AI, `14` = walk the exam, collect every soal, then ask for all answers, `15` = check GitHub
for an update, `16` = show the quick-ask ball `✦`, `12` = toggle screen pinning,
anything else = error toast. The smali label chain is
`:cek13 → :cek14 → :cek15 → :cek16 → :cek12`; every `if-eqz` target is emitted, so APKEditor
never stops with "Missing target label".
2. A new `classes5.dex` with `JcAiSolver` (source in `build/jc-ai/JcAiSolver.java`).

UI (rebuilt 2026-12-03, same `versionCode`): the pill, **Tanya AI**, the target dialog and the
quick-ask ball are now a dark neutral glass kit drawn by a single `Drawable` (`LiquidGlass`) —
no navy/gold panel, no XML, no new resources. The chat grows from the `💬` button and sits
bottom-centred at 90% × 42%; the running pill is the old host re-skinned (dot + solving line +
STOP / KILL); `✦` floats on the right and taps the code-`13` path. Real backdrop blur behind the
chat on API 31+ (`PixelCopy` snapshot + `RenderEffect`), box blur on 26-30, plain glass as the
fallback. Details in `05-ai-solver.md`.

See `05-ai-solver.md` for the request shape, selectors and tuning history.

## v2 — de-kiosked build (not shipped)

The v2 APK was removed from the repo and release; this section is kept as build history for the
local v2 tree only. Built from the separate v2 tree. What the notes say was intended: no `lockTaskMode`,
`resizeableActivity=true`, PairIP application class replaced by `SchoolBrandingApplication`,
kiosk permissions and `<queries>` removed, `NewService`/`Nyonteks` deleted, anti-cheat methods
neutralised, `FLAG_SECURE` removed.

**Verified reality of the shipped `jcom-final-signed.apk`** (checked 2026-12-02 with aapt2 and
dex string scan):

- 5 dex files: support, decoy, app, libraries, `classes5.dex` = `JcPrivacy` (+ `$Mesh`)
- `NewService` / `Nyonteks` classes are **gone**, but their `<activity>`/`<service>` entries are
  **still in the manifest** — nothing starts them, so they are dead declarations that would crash
  if launched
- `BrowserApp` has `resizeableActivity=true` and **no** `lockTaskMode`
- the manifest still declares `com.pairip.application.Application`; `LicenseClient.checkLicense`
  is a no-op stub. `SchoolBrandingApplication` exists but is not referenced by the manifest
- kiosk permissions and the `<queries>` block are **still present** in the manifest (unused)
- `FLAG_SECURE` (0x2000) is absent from the app package, so screenshots work again

Treat the "intended" list in `NOTES/04-handover-rebuild.md` §3 as intent, not as the state of this
file. Cleaning the manifest leftovers is listed as an open item in `06-verification.md`.

### Exit codes in v2

Type in the "Keluar ujian" dialog:

| Code | Action |
|---|---|
| `152298` | exit the exam (`performHardExit` → logout → Dashboard) |
| `11` | toggle anti-peek mesh + brightness 1% / normal |
| `12` | reload the CBT page |
| `13` | open the CBT login page (`baseUrl`) |
| `14` | clear WebView cache/history/form data + cookies |
| `15` | brightness 1% |
| `16` | brightness back to system |

`JcPrivacy` is a full-screen dark mesh (`0xB4` grid every 3 dp + `0x33` scrim) added to the
decor view, hidden by default, non-touchable. It is a software filter — it lowers readability at
an angle, it cannot narrow the LCD's physical viewing angle.

## Clone variant (two apps at once)

Android allows only one install per application ID, so the v1-ai build replaces the v1 build
when installed. `jcom-v1-ai-clone-signed.apk` is the same v1-ai build under application ID
`com.jcomdroid_universal.jh.ai` (launcher label kept as "JCom Droid Sekolah", same as the
original), so it installs **alongside** `jcom-v1-locked-signed.apk` with identical icon/text.

This is possible because:

- all component names in the manifest are already fully qualified (no `.Splash` shorthand);
- the app never calls `getPackageName()` and has no `const-string` of its own package;
- `applicationId` and the Java/smali package can differ — the `R` class and resource IDs stay
  at `com.jcomdroid_universal.jh`.

`build/jc-ai/patch_clone_manifest.py` changes only the `package` attribute plus the four
identity strings (the AndroidX dynamic-receiver permission and the `androidx-startup` /
Picasso provider authorities). Class names are untouched and the script asserts that.

The clone also skips the v1 activation dialog: `build/jc-ai/patch_clone_no_activation.py`
rewrites `Splash.sudahAktif()` to return true, so first launch goes straight to
"Hubungkan sekolah" like the Play original. The activation code stays in the `v1-locked` build.

Install both with `adb install -r` (same signing key, no uninstall needed). The activation code
is per-package `SharedPreferences`, so enter `152298` again in the clone. Exam attempt state is
on the school server, not in the app, so the clone sees the same account.

Caveat: both APKs are signed with the same key and the original app has a package-visibility
`<queries>` block used for clone/parallel-app detection. A clone has a different app ID, so it
is not in that list, but whether a school CBT server notices two JCom installs is **unverified**.

## Offline test harness (not shipped)

`test/fake-ujian/` is a browser-only fake CBT page used to test the solver selectors. It is not
compiled into any APK. The old `jcom-v1-ai-fakeexam-signed.apk` (assets bundled into the app) was
removed; use `run-tests.html` in a desktop browser instead (`docs/04-testing.md`).
