# Voice Island: build plan

Private voice typing and phone control for Android, in its own style (like Wispr Flow, with a top "island").

## Features
- **Island:** floating pill at the top that expands while listening, thinking or acting.
- **Dictation:** tap, speak, cleaned-up text appears in the focused field.
- **Commands:** open apps, torch, volume, alarms, calls, scroll, back, home.
- **Confirm first:** calls, messages and deletions ask before running.

## Architecture
| Part | Choice |
| --- | --- |
| Core logic (commands, audio, transcription) | Rust |
| Android layer (island, accessibility, permissions) | Thin Kotlin shell, plain Views, no Compose |
| Speech to text | Vosk via Rust bindings, small English model, streaming |
| Typing and control | Android Accessibility Service |
| Commands | Rule-based parser in Rust |
| Startup | App icon; island returns after reboot once Accessibility is on |
| Targets | APK < 15 MB without model, model ~40 MB, idle RAM < 50 MB |
| Optional AI | Own Gemini API key, off by default, sends only command text |

## Privacy
- No account, analytics or ads. Audio is never saved or uploaded.
- Internet only for the one-time model download and the optional AI.
- The model is loaded while you talk and for 30 s after.

## Phases (each ends with a testable APK)
1. [x] Skeleton: repository, automatic build, an app that opens
2. [x] Island: overlay in the status bar, animations (demo states only), theme, permission screens
3. [x] Dictation: microphone, offline transcription, text insertion
4. [x] Control: command parser, actions, confirmations
5. [ ] Polish: filler-word removal, settings, battery use, README
6. [ ] Optional AI: free-form requests through your own key

## Status and notes for a new session
- Repo `Pro-Developer-hue/Voice-Island` uses SHA-256 Git format: CI uses plain `git clone`, not `actions/checkout`.
- Every push to `main` builds and publishes an APK in Releases.
- Temporary debug key: uninstall before each update, then re-enable Accessibility.
- Play Protect may block the sideloaded APK because it declares an Accessibility service.
- Developer phone: Samsung J7, Android 8, 2 GB (also the parent's everyday screen: keep the idle pill tiny).
- Phase 3 built, not yet tested on a phone. Rust calls the Vosk C API (`core/src/vosk.rs`);
  CI takes `libvosk.so` from the official vosk-android AAR. The model stays loaded for 30 s
  after a dictation, then is freed.
- To check on phones: status-bar pill receives taps; mic works from the service on Android 13;
  typing into WhatsApp, Messenger and browser fields; J7 speed and memory.
- Phase 4 built, untested on a phone: `core/src/command.rs` parses fixed phrases, `Actions.kt`
  runs them. Calls open the dialer after a confirm tap. No message or delete commands yet.
- Next: phone test results, then decide on live AI control versus phase 5.

## Limits
- Android 8+. Slow phones transcribe more slowly; some battery savers stop overlays.
- Android blocks some actions (unlocking the screen, silently switching Wi-Fi).
- Sideloaded apps may need "Allow restricted settings" before Accessibility can be enabled.
- Google developer verification is due to expand globally in 2027.

## Decisions
- Language: English only for now.
- Test phone: Realme Narzo 50A, Android 13, 4 GB.
- Open: final app name and theme colours.
- Open: permanent signing key in GitHub Secrets (builds use a temporary debug key until then).
