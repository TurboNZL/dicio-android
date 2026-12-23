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
