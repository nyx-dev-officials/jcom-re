# 03 — Anti-cheat engine (`BrowserApp`)

Recovered from `classes3.dex` via `dexdump` (method tables, no decompilation).
Field/method names are the real ones — the class is not obfuscated.

## Shape

`BrowserApp` is one Activity that runs **four concurrent guards** on top of a WebView:

```
onCreate
 ├─ startPinDeadline()        grace window, PIN_TIMEOUT_MS
 ├─ startLockTaskMonitor()    Handler loop → isAppPinned()
 ├─ securityLoop              Runnable → detectSecurityIssue()
 ├─ initWiredHeadsetFreezeGuard()  BroadcastReceiver for wired/USB
 └─ WebView + progress bar + touchBlocker
```

## Guard 1 — pin monitoring (`everPinned`, `lastPinnedState`)

| Method | Job |
|---|---|
| `startLockTaskMonitor()` | schedules `securityLoop` on a `Handler` |
| `isAppPinned()` | reads whether the task is actually in Lock Task |
| `markPinned()` | sets `everPinned` / `lastPinnedState`, records `pinStartedAt` |
| `onUnpinnedDetected()` | fires when pinned → unpinned transition is seen |
| `startPinDeadline()` + `pinDeadlineHandled` | if pinning never engages inside `PIN_TIMEOUT_MS`, treat it as a violation |

This is the core trick: it does not trust `startLockTask()` returning. It **polls the OS state**
and remembers that pinning must persist (`everPinned`). Leaving pin = violation, permanently.

## Guard 2 — security scan (`detectSecurityIssue()` → reason string)

| Check | Method |
|---|---|
| USB debugging | `isUsbDebuggingEnabled()` |
| Developer options | `isDeveloperModeEnabled()` |
| Floating / overlay apps | `detectFloatingApps()` |
| Wired headset / USB device | `isWiredHeadsetActive()` + `checkWiredAndApply()` |
| Multi-window | `onMultiWindowModeChanged(Z)` |
| Previous detections | `detectedAIApp`, `detectedCloneApp`, `detectedFloatingApp` |

Each is gated by a config flag (`cfgUsbDebug`, `cfgDevMode`, `cfgFloatApp`, `cfgMultiWindows`,
`cfgAlarm`, `wiredGuardEnabled`) — so the server decides which checks are active per school.

## Guard 3 — lifecycle escapes

```
onUserLeaveHint()      → handleLeavingExam(reason)
onPause()              → handleLeavingExam(reason)
onWindowFocusChanged(Z)→ focus lost while pinned = suspect
onMultiWindowModeChanged(Z) → split screen = suspect
dispatchKeyEvent()     → swallows Back/Home key events
onBackPressed()        → isBackPressed flag instead of exiting
```

`handleLeavingExam(String)` is the single funnel. Everything suspicious lands there.

## Guard 4 — consequence, not just a warning

```
securityViolation(String)
 ├─ touchBlocker  (full-screen View swallowing MotionEvents → lambda returns true)
 ├─ blockDialog   (AlertDialog, cannot be dismissed by touch)
 ├─ warningOpened = true
 └─ autoSubmitExam(reason) / autoSubmitAndLogout(reason)
        ├─ runJs(jsEscape(...))   → injects JS into the exam page
        └─ buildLogoutUrl()       → POSTs the submission, then logoutSilently()
```

So the design is: **a violation submits and closes the exam**, it does not merely nag.
`performHardExit()` is the terminal path; `confirmExitAfterPassword()` + `askPassword()`
(`Nyonteks`) is the supervised exit, with `MediaPlayer` audio + `vibrator` in `NewService`.

## Guard 5 — wired freeze (`wiredReceiver`)

`initWiredHeadsetFreezeGuard()` registers a receiver; `checkWiredAndApply()` on state change calls
`applyFreezeForWired(Z)` → `freezeWebView()` when a wired device appears or disappears.
`hasSubmittedOnWired` / `violationSubmitted` prevent double-submission.
Purpose: a wired headset appearing mid-exam is treated as external communication/recording.

## State flags (the whole state machine)

`everPinned`, `lastPinnedState`, `pinDeadlineHandled`, `violationTriggered`,
`violationSubmitted`, `warningOpened`, `isExiting`, `isUserLeaving`, `isBackPressed`,
`wiredGuardEnabled`, `hasSubmittedOnWired`, `loadingStartedAt`, `pinStartedAt`.

Note how many flags guard against *double* firing — the original author clearly hit
re-entrancy bugs (dialog spam, duplicate submits) and hardened it.

## What it does well

- Doesn't trust its own intent — verifies OS lock-task state.
- Single funnel (`handleLeavingExam`) for every escape vector.
- Consequence is server-side submission, not a UI nag.
- Server-tunable checks instead of hardcoded policy.

## Where it is weak (design review, not a bypass guide)

- `detectFloatingApps()` is heuristic; floating-window detection via usage stats is
  unreliable on modern Android (background activity launch restrictions changed in API 29+).
- `lockTaskMode=3` requires the user to accept pinning on non-whitelisted devices, so the
  `PIN_TIMEOUT_MS` window exists to catch refusal — but during that window the app is
  technically unpinned by design.
- All checks live in one Activity. `NewService` continuing after `BrowserApp` is destroyed is
  the classic hole: the siren runs but nothing can force the exam back to front.
- `dispatchKeyEvent` swallowing Back does nothing against a hardware Home gesture.
