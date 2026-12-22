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
- The model is loaded only while you talk.

## Phases (each ends with a testable APK)
1. [x] Skeleton: repository, automatic build, an app that opens
2. [ ] Island: overlay, animations, theme, permission screens
3. [ ] Dictation: microphone, offline transcription, text insertion
4. [ ] Control: command parser, actions, confirmations
5. [ ] Polish: filler-word removal, settings, battery use, README
6. [ ] Optional AI: free-form requests through your own key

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
