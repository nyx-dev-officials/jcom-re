# JCom Droid Sekolah — rebuild + AI exam solver

A reverse-engineered rebuild of the **JCom Droid Sekolah** Android app
(`com.jcomdroid_universal.jh`), plus an AI auto-solver for its CBT exam WebView and an
offline test harness for that solver.

This is not official software. It exists to study how the app works and to test whether a
DOM-driven AI solver can answer the school's exam page. Read the disclaimer at the bottom.

## What's in here

```
jcom-original.apk                  Play-signed original (reference, never repack)
build/
  jcom-v1-locked-signed.apk        1:1 rebuild + activation code 152298
  jcom-v1-ai-signed.apk            v1 + "Keluar ujian" dialog + AI solver
  jc-ai/                           solver source + build scripts
  jc-classes/                      v2 anti-peek mesh source
  jcom-rebuild.keystore            signing key (pass jcomre2026)
test/fake-ujian/                   fake CBT page + solver test harness
test/ekonomi/                      20 soan PGK + live accuracy runner (html + python)
test/pilihan/                      25 soal single-answer + probe.py (matches the real exam)
docs/                              documentation set (start here)
NOTES/                             raw historical working notes
```

## Start here

- **New to the project?** [`AGENTS.md`](AGENTS.md) — orientation, hard rules, current state.
- **What the app is:** [`docs/00-overview.md`](docs/00-overview.md)
- **The original + anti-cheat:** [`docs/01-original-app.md`](docs/01-original-app.md)
- **Which APK is which:** [`docs/02-branches.md`](docs/02-branches.md)
- **Build and sign:** [`docs/03-build.md`](docs/03-build.md)
- **Testing (read the mechanics-vs-AI warning):** [`docs/04-testing.md`](docs/04-testing.md)
- **The solver:** [`docs/05-ai-solver.md`](docs/05-ai-solver.md)
- **What is actually verified:** [`docs/06-verification.md`](docs/06-verification.md)
- **Hand off to another agent:** [`docs/07-continue-prompt.md`](docs/07-continue-prompt.md)
- **Cut a GitHub release:** [`docs/08-release.md`](docs/08-release.md)

## Quick test (no device, no API key)

```bash
cd test/fake-ujian
python -m http.server 8123 --bind 127.0.0.1
```

Open <http://127.0.0.1:8123/run-tests.html>. It runs the shipped `solver.js` through the fake
CBT and reports whether the selectors, clicking, next-button detection and target-stop logic
work. It does **not** test AI accuracy — see `docs/04-testing.md`.

For real AI accuracy (needs network + key):

```bash
python test/fake-ujian/ai_probe.py 10 sulit
```

## Build

```bash
# plain v1 (needs the base2v1 tree, see docs/03-build.md)
bash build/jc-ai/build_v1.sh

# v1 + AI solver
bash build/jc-ai/build_v1_ai.sh

# v1-ai as a second app beside v1
bash build/jc-ai/build_v1_ai_clone.sh
```

Details, toolchain versions and the v2 hand build are in [`docs/03-build.md`](docs/03-build.md).

## Secrets

- The **keystore** (`build/jcom-rebuild.keystore`, pass `jcomre2026`) and the activation/exit
  codes are public by design, for reproducibility.
- The **OpenRouter key** is a placeholder in `build/jc-ai/JcAiSolver.java` because GitHub push
  protection blocks committing live keys. The pre-built APKs in `build/` were made before that
  substitution and still embed the original key. To build a working APK, replace the placeholder
  (or enter a key at runtime when the solver asks). Revoke any exposed key at
  <https://openrouter.ai/keys>.

## Disclaimer

This project is unofficial and unaffiliated with JCom or any school. It modifies an app to
remove exam restrictions and to answer exam questions automatically. Using it in a real exam is
cheating and likely violates school policy and local law. The code is published for security
research and interoperability study only. The authors accept no liability.
