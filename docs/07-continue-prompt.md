# 07 — Continuation prompt for the next agent

Paste the block below into a fresh agent session. It is self-contained: the agent only needs
this GitHub repo, no local context.

---

```
You are continuing work on https://github.com/nyx-dev-officials/jcom-re
(a reverse-engineered rebuild of the Android app "JCom Droid Sekolah" plus an AI exam solver).

FIRST: read AGENTS.md, then docs/00 through docs/06 in order. Do not skip
docs/04-testing.md — it explains the difference between the mechanics test and real AI accuracy.

Current state (2026-12-02):
- v1 (build/jcom-v1-locked-signed.apk), v1-ai (build/jcom-v1-ai-signed.apk) and the clone
  (build/jcom-v1-ai-clone-signed.apk, app id …jh.ai) compile and pass static verification; all
  are signed and pushed. The fake-exam variant was removed.
- No APK has been run on a device (no phone was connected). This is the top open item.
- Exit dialog: `152298` leave, `11` AI pill (v1-ai/clone), `12` toggle screen pinning (all).
- GitHub push protection blocked the live OpenRouter key, so
  build/jc-ai/JcAiSolver.java now has a placeholder (sk-or-v1-ISI_KEY_OPENROUTER_KAMU).
  The committed APKs still embed the old key. The solver prompts for a key at runtime if none
  is set (prefs jc_ai -> keys).
- OpenRouter free tier was rate-limited (429 free-models-per-day), so accuracy on the new
  20-question HOTS set is unmeasured. Last mixed-set sample: nemotron-3.5-super-vl 7/10 @0.4s.

Next tasks, in priority order:
1. Install build/jcom-v1-ai-signed.apk (or the clone) on a device/emulator:
   adb install -r -t <apk> ; adb shell am start -n com.jcomdroid_universal.jh/.Splash
   Enter the school URL and log in, open the exam, press "Mulai", then use the "Keluar ujian"
   dialog: 11 opens the AI pill, 12 toggles screen pinning. Confirm the solver reads the
   question, clicks an option, clicks next, and stops at the target. Report exactly what
   happened (including failures).
2. To test a real key: put it in build/jc-ai/JcAiSolver.java KUNCI (do NOT commit it), then
   bash build/jc-ai/build_v1_ai.sh (and build_v1_ai_clone.sh for the clone).
3. When quota allows, run: python test/fake-ujian/ai_probe.py 20 sulit
   and record accuracy + latency in docs/06-verification.md.
4. Optional cleanup: remove dead Nyonteks/NewService manifest entries, kiosk permissions,
   <queries> block and the PairIP application class from the v2 tree, then rebuild and
   re-verify build/jcom-final-signed.apk.

Hard rules:
- Never repack jcom-original.apk (PairIP + Play signature).
- Verify dex contents, not APK byte size.
- After editing JS_BACA/JS_PILIH/JS_NEXT/JS_NOMOR in JcAiSolver.java, run
  python test/fake-ujian/extract_js.py (solver.js is generated).
- run-tests.html measures mechanics only; it is not an AI accuracy score.
- Use Git Bash at C:\Program Files\Git\bin\bash.exe on Windows.
- Never force-push. Do not commit live secrets.

When done, update docs/06-verification.md with what you actually ran and observed, and say
explicitly which claims are still unverified.
```
