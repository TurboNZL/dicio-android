# TurboSuite voice hooks, spec v0 (draft)

Licence of this document: GPL-3.0-or-later. Each side (TurboDroid Auto, and every TurboSuite app that
offers a hook) implements this contract independently; no code is shared between the two.

## Idea
TurboDroid Auto keeps doing speech recognition and sentence matching locally. A TurboSuite app that
wants voice control only provides **data** (its sentences) and a **small service** that runs a command.

## Discovery
An app offers hooks by declaring an exported service with the action `turbonzl.droidauto.HOOK`.

## Trust (both directions are checked, because TurboSuite apps are not all signed with one key yet)
- The **service** checks every message: the caller's package must be `turbonzl.turbodroidauto.android`
  and its signing certificate must have the TurboSuite key's SHA-256
  (`5039379be5058a5ed1c1299b79ecf2304efda0e1fe75e8e62d91d656f5a11364`). Use `Message.sendingUid`.
- **TurboDroid Auto** only talks to services of apps signed with its own key or on its list of known
  TurboSuite package names (`app.turbokeep.android`, `app.turbomusic.android`).
- No signature permission is used: Android would not grant it between apps with different keys.

## Messages (bound `Messenger` service, JSON in the `json` string extra of the Bundle)
- `what = 1` DESCRIBE. Reply `what = 1`:
  `{"v":1,"app":"turbokeep","name":"TurboKeep","commands":[{"id":"add_item","sentences":["add .item. to my? (shopping)? list"]}]}`
  Sentences use Dicio's sentence syntax (`.name.` captures free text; `a|b` alternatives; `x?` optional).
- `what = 2` INVOKE, `{"v":1,"command":"add_item","captures":{"item":"milk"},"lang":"en"}`.
  Reply `what = 2`: `{"ok":true,"speech":"Added milk to your list"}`; `ok:false` plus `speech` on failure.

## Rules
- Describe once per connection; TurboDroid Auto caches it until the app updates.
- An invoke must answer within 5 seconds. Anything slower should reply at once and finish in the app.
- `speech` is plain text, one or two short sentences, read aloud.
- Unknown fields are ignored, so v1 apps keep working with newer versions.

## Car player (TurboMusic mirrored by TurboDroid Auto) — v0 draft

Goal: in the car (Android Auto, a plain media app, no Car App Library) there is ONE player, TurboDroid Auto's, that looks like TurboMusic and has a talk button.

- **What the voice app reads.** The voice app connects, as an ordinary `MediaBrowser`, to TurboMusic's `app.turbomusic.android/.PlaybackService` and reads its media session: metadata (title, artist, cover), playback state, position. It forwards the buttons (play, pause, skip, previous, seek, `playFromMediaId`) to that session. TurboMusic keeps making the sound.
- **Browse.** The voice app's root has "Tap to talk" and, when linked, a "Music" folder. Its children are TurboMusic's own browse tree (albums, artists, playlists, singles), asked from TurboMusic and handed on with the ids prefixed `tm:`; selecting a track sends the original id back to TurboMusic. Keep and Pantry folders can be added next to it later.
- **Talk.** A custom action `org.stypox.dicio.TALK` on the session (and the "Tap to talk" item) starts listening on the phone microphone. Android limits starting the microphone from the background; test it with the wake word on and off.
- **Trust.** Only the installed package `app.turbomusic.android` is used (a package name is unique on a device). TurboMusic's side only checks the package name `turbonzl.turbodroidauto.android` is installed.
- **Hand-off.** While the voice app is installed and TurboMusic's setting "Hide TurboMusic's own player from Android Auto" is on (default), TurboMusic refuses its browse root to Android Auto's own packages. The phone notification, lock screen, Bluetooth, the voice hooks and the voice app keep using TurboMusic's session unchanged. With the setting off, or without the voice app, the car shows TurboMusic's player as before.
- **Licence.** The fork is GPL-3.0-or-later and TurboMusic is not: nothing is shared but this contract.

## Private commands
A command in `describe` can carry `"private": true` (default: true when its id starts with `read`). It reads personal content aloud (notes, tasks), so only the local sentence matcher may run it; the Gemini fallback is never offered it. Gemini is given command ids and example sentences. What a command answers goes to speech; Gemini is only told whether it worked, or the answer itself when the user shares that app's data (below), so that follow-up questions make sense. The setting "Let Gemini use my apps" turns the whole feature off.

## Sharing data with Gemini (opt in, per app)
Message `what=3` (CONTEXT), request `{"v":1}`, reply `{"text":"..."}`: a short plain-text summary the app is willing to share about the user's data (TurboMusic: playlists, artists, songs, cut at 20000 characters), or empty. The voice app only sends it when the user switched on "Let Gemini read <app> data" for that app in its settings (off by default), and then adds it to the Gemini request, which goes to Google. The same caller checks as the other messages apply.
