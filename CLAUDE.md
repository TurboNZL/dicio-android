# TurboDroid Auto: project handoff

A TurboSuite fork of Dicio (the local, privacy-first Android voice assistant). It must stay functionally and performance-wise the Dicio we like (local Vosk speech recognition, fast), and add what TurboSuite needs. Read this first; update it when a decision changes.

## Licence rules
- Dicio is **GPL-3.0-or-later**, so this fork and every file added to it are GPL-3.0-or-later. Keep Dicio's credit (Kotlin package stays `org.stypox.dicio`).
- TurboSuite apps and the engine are **PolyForm Noncommercial**. Never copy code across the two. They talk only through the hook contract in `docs/turbosuite-hooks.md` (data and intents), each side written independently. The engine module `droid-auto-hook` in TurboNZL/turboengine is the app side.

## Identity (never change again: a new id forces a reinstall and loses the voice models)
- Repo `TurboNZL/turbodroid-auto`, applicationId `turbonzl.turbodroidauto.android`, name "TurboDroid Auto", signed with the TurboSuite key (CI re-signs the debug APK with `TURBOSUITE_SIGNING_PASS`, alias `turbosuite`; certificate SHA-256 `5039379be5058a5ed1c1299b79ecf2304efda0e1fe75e8e62d91d656f5a11364`).
- Versions `2026.M.N` (N = CI run number). Push straight to `main`; every push builds. The APK is a plain asset (`turbodroid-auto.apk`) on the rolling prerelease `gemini-latest`; the in-app updater (Gemini skill settings, "Check for updates") installs from it. CI builds arm64 only (`ABI_FILTER`).
- Commits are authored `Claude <noreply@anthropic.com>` (GitHub rejects the owner's personal email).

## What was added to Dicio (all under `app/src/main/kotlin/org/stypox/dicio/`)
- `skills/gemini`: ask Gemini ("hey gemini ...") and answer unmatched questions with it; key and model in SharedPreferences; fast model list with fallbacks.
- `skills/turbosuite`: the hook client. Discovers apps with a `turbonzl.droidauto.HOOK` service, loads their sentences as data (`SentencePattern` turns Dicio's sentence syntax into regexes at runtime), runs commands over a Messenger. Providers are trusted by signature or by a package allowlist (`HookRegistry.TRUSTED_PACKAGES`).
- `skills/navigation`: opens HERE WeGo on directions; "navigate home" with a typed home address (settings).
- `io/MicGain.kt` and `io/input/vosk/GainSpeechService.kt`: software mic boost (x1 to x8) for wake word and speech recognition; `io/input/vosk/SpeechModel.kt`: opt-in large English model.
- `io/CarState.kt`: marks chat items asked while Android Auto is projecting (blue with a car icon).
- `io/DuckFocus.kt`: lowers other apps' audio while listening and speaking.
- `car/DicioMediaService.kt`: Dicio as an Android Auto MEDIA app (the only kind Android Auto reliably lists; a Car App Library template app never appeared). One "Tap to talk" item wakes listening on the phone mic; play or pause also wakes it.

## Decisions (owner)
- No cloud speech recognition (speed is the point), and nothing that needs the Google app or Gemini app: the owner has them disabled and Android Auto has no voice assistant. No "Hey Google, play X on Dicio" path.
- The car microphone is not reachable (CarAudioRecord needs a template car app, which Android Auto did not list). Phone mic and the wake word are the paths.
- Builds go through GitHub Actions. A local build is allowed only if really needed and lightweight (no Android SDK on the roost; check `uptime` and other sessions first).

## Open work
TurboMusic and TurboPantry hooks; fuzzy command matching; one-tap wake from a head-unit button (Sony XAV-AX3200, untested); owner testing of the marker, the large model, ducking and the hook skill.
