# Contributing

Thanks for taking a look. Bug reports, translations, tests on other phones and code are all welcome.

## Getting started

1. Open the project in Android Studio and run the `app` configuration on a real phone. The emulator can't open Claude's voice mode. It installs as **Ehilà Test**, next to the real app; stop listening in one of the two.
2. Run the unit tests with `./gradlew testDebugUnitTest`.
3. Shizuku is only needed for voice mode and for resuming after a reboot. Everything else works without it.

## Rules the project keeps to

- **No internet permission.** Nothing may need one, not even an optional feature.
- **No audio on disk and none in the log.** The same goes for the home address, and for phone numbers and dictated messages.
- **The Shizuku helper only does fixed things.** Its methods never take a command, a path or any text.
- **The app never unlocks the phone** and never weakens the lock screen. It may show Android's own prompt.
- **Nothing slow on the main thread.** Loading models, Shizuku calls and opening other apps run in the background.

## Map of the code

Everything is under `app/src/main/java/io/github/serifdrms/heyclaude/`. The package keeps the name of the original project; the app itself is `io.github.theandreds.ehila`.

| Package | What it does | Start reading at |
|---|---|---|
| `audio` | Microphone, loudness, and the gate that skips quiet moments | `MicCapture` |
| `wakeword` | Recognition: feature extraction, the bundled model, trained phrases | `WakeWordEngine` |
| `service` | Listening in the background, edge light, notifications, tile, resuming after a reboot | `ListenerService` |
| `launch` | What happens once a phrase is heard: Claude and the voice commands | `ClaudeLauncher`, `VoiceCommand` |
| `dictation` | Taking down a message for WhatsApp, in a window above other apps | `DictationActivity` |
| `translate` | Having that message translated in the Claude app | `ClaudeTranslation` |
| `shizuku` | The helper process with `adb` rights, and the connection to it | `ShizukuBridge` |
| `settings` | Saved choices and the backup file | `AppSettings` |
| `ui` | The screens, in Jetpack Compose | `App` |

What happens when somebody speaks:

```mermaid
flowchart LR
    MicCapture -->|80 ms| SoundGate -->|if not quiet| WakeWordDetector -->|match| ListenerService
    ListenerService --> ClaudeLauncher --> ShizukuBridge
    ListenerService --> VoiceCommands
    ListenerService -->|status, loudness| ListenerState --> ui
```

The service and the screens don't know each other. They meet in `ListenerState`, which holds what is going on, and in `AppSettings`, which holds what the user wants.

### Inside `ui`

| Files | Contents |
|---|---|
| `App`, `MainPages` | Which screen is shown; the three pages and what they share |
| `HomePage`, `VoicePage`, `SettingsPage` | One page each. Larger parts have their own `…Panel` or `…Card` file; `VoicePage` holds the phrase and the voice commands |
| `Guide`, `Tour`, `TrainScreen`, `Intro` | First start, quick tour, voice training, opening animation |
| `Components`, `Controls`, `Section`, `Motion`, `Entrance` | Building blocks. Look here before writing a new button, slider or animation |
| `Beat` | What moves all the time, such as the lava lamp and the light of the microphone: how often, and following the voice |
| `Spacing` | `Space`: every distance between elements |
| `Wordmark` | The name as a logo in letters of its own, for the home page, the guide and the opening |
| `Relief` | Depth: the shadows, lit edges and sunken tracks that cards and controls share |
| `Hero`, `Ambient` | The microphone's light and the lava lamp behind every page |
| `Options`, `OptionSearch`, `SettingsSearch` | The list of searchable options, the matching, and the search bar |
| `theme/Look`, `theme/Theme` | The chosen theme and its colours; light and dark schemes, typography |

## Recipes

**A setting.** Add a key and a property to `AppSettings`, and list the key under `PORTABLE` if it should go into a backup. Show it in `SettingsPage`, usually as a `ToggleRow` inside an `Entry`. Add it to `Option` so the search finds it, and mark its row with `Modifier.findable(...)`.

**A voice command.** Add it to `VoiceCommand` and say what it does in `VoiceCommands.launch`. Describe it in `VoiceCommand.texts` (`ui/Commands.kt`) and add an `Option`. The compiler points out what is missing. If it opens another app, list that app under `<queries>` in the manifest.

**Another bundled model.** Copy the `.onnx` file into `assets/models` and add it to `ModelCatalog` with its SHA-256 hash.

**A language.** Copy `values/strings.xml` into `values-xx/` and translate the texts, but leave out any text marked `translatable="false"`. Add the language to `res/xml/locales_config.xml` and to `ui/LanguagePanel.kt`.

**A change to the Shizuku helper.** Raise `versionCode` in `app/build.gradle.kts` whenever `IAssistKeyService.aidl` changes. Otherwise an old helper that is still running gets the new calls.

**A release.** Only the maintainer publishes one, from Android Studio with **Build → Generate Signed App Bundle or APK**. The signing key is neither in the repository nor on GitHub, and it has to stay the same: Android only updates an app that is signed with the key it was installed with. What GitHub builds is signed with a throwaway key and only shows that the code compiles. For each release, raise `versionCode` and `versionName`, give the changes under "Unreleased" in `CHANGELOG.md` their version, and keep the `mapping.txt` of the build, which the next one overwrites.

## Style

- Texts always go into `strings.xml`, in every language and under the same heading. A text that exists only in a translation stops the build.
- Distances between elements come from `Space`, by what the neighbours are and not by what looks right in one place. The touch area of a row reaches past its content (`rowShape`, `outset`) and doesn't count as distance. Only the inside of a control, such as the padding of a button, has numbers of its own.
- Comments say *why*, not *what*. One line above a function is usually enough.
- Animated values are read while drawing (`graphicsLayer`, `drawBehind`, `Canvas`), not while composing, so that an animation doesn't rebuild the page on every frame.
- What moves all the time goes through `keepMoving` or `rememberFollowing` in `Beat`, never through an endless Compose animation. Those draw every picture the display can show, which is 120 a second on many phones, and keep the whole screen from resting.
- Timings come from `Pace` and `settle` in `Motion`. What replaces something else goes through `Swap`, what unfolds uses `unfold` and `fold`, and what arrives with its page uses `enter` or `appear`.
- Classes that don't need Android, such as `HomePlace` or `PersonalModel`, stay free of it, so that they can be tested without a phone. Tests of what is saved use Robolectric, which brings Android along.
- `.editorconfig` holds the formatting; Android Studio picks it up by itself.
