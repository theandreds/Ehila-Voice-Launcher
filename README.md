![Ehilà: say the word, and Claude opens ready to listen](docs/images/banner.jpg)

https://github.com/user-attachments/assets/f5fde844-b2fa-4961-b8c5-713a734e479d

# Ehilà

*A hands-free voice launcher for Android. Ehilà is Italian for "hey there".*

[![Build](https://github.com/theandreds/Ehila-Voice-Launcher/actions/workflows/build.yml/badge.svg)](https://github.com/theandreds/Ehila-Voice-Launcher/actions/workflows/build.yml)

**Say your phrase, such as "Hey Claude", and the Claude app opens in voice mode, ready to listen. No button, no tap.**

Android lets you set Claude as your default digital assistant, but the only way to call it is to hold the side key. This app adds hands-free activation: it listens for a wake word on the phone itself and, when it hears it, triggers the assistant exactly the way the side key does.

- 🎙️ **Hands-free.** Say the wake word from across the room; Claude comes up already listening.
- 🔒 **Private by design.** No internet permission, nothing recorded, nothing leaves the phone.
- 🌙 **Screen off too.** Hears you while the phone is locked and opens Claude once you unlock it. Can be switched off.
- 🗣️ **Your own phrase.** Teach it any phrase in your voice and language in about a minute.
- ✨ **You see that it heard you.** The edge of the screen lights up, above any app, and can stay lit while you speak to Claude.
- 🔔 **You hear it too.** A short sound in car mode, when you can't look at the screen. Always or never, if you prefer.
- 🧭 **Voice commands.** Start the way home in Google Maps, play music in Spotify, open the phone app, or dictate a WhatsApp message to one person. Add up to three of your own, each opening an app you choose or writing to somebody else.
- 🚗 **Car mode.** Hears you over loud music. One tap on the home page, or by itself while the phone is connected to your car's Bluetooth.
- 🎵 **Music in the car.** If you like, Spotify starts playing when the phone connects to your car's Bluetooth.
- 🕙 **Listens when you want.** Only at certain hours, or only while the phone is in use.
- 🔋 **Light.** The neural networks rest while the room is quiet, and the app steps aside whenever another app needs the microphone.
- 🎨 **Your colours.** Five themes, the colours of your phone or your own, light or dark.
- 🌍 **Seven languages.** English, Italian, Spanish, French, German, Portuguese and Chinese.

![The three pages of the app in dark mode: Voice, with a phrase trained in your own voice and the voice commands, one of them added by the user; the home page while it listens, with the sensitivity ruler and car mode; and the settings](docs/images/screens.jpg)

![The app in light mode: listening hours in the settings, the home page with car mode on, and the choice of colours](docs/images/options.jpg)

> **Where it comes from.** Ehilà, by andreds, is a modified version of [serifdrms/hey-claude-android](https://github.com/serifdrms/hey-claude-android) by Ömer Şerif Durmuş, who solved the hard parts: recognising the phrase on the phone and opening Claude in voice mode. [CHANGELOG.md](CHANGELOG.md) lists what is different.

> **Unofficial project.** Ehilà is an independent app that opens the Claude app. It is not affiliated with, sponsored by, or endorsed by Anthropic. "Claude" is a trademark of Anthropic, PBC.

---

## Contents

- [How it works](#how-it-works)
- [Why Shizuku?](#why-shizuku)
- [Requirements](#requirements)
- [Setup](#setup)
- [Using it without Shizuku](#using-it-without-shizuku)
- [Voice commands](#voice-commands)
- [Tuning](#tuning)
- [Privacy and security](#privacy-and-security)
- [Battery](#battery)
- [Training your own wake word](#training-your-own-wake-word)
- [Building from source](#building-from-source)
- [Ideas for later](#ideas-for-later)
- [Contributing](#contributing)
- [Support](#support)
- [How this was built](#how-this-was-built)
- [Acknowledgements](#acknowledgements)
- [License](#license)

---

## How it works

```mermaid
flowchart LR
    A[Microphone<br/>16 kHz, 80 ms chunks] --> B[Mel spectrogram<br/>ONNX]
    B --> C[Speech embedding<br/>ONNX, 96-dim]
    C --> D[Wake word classifier<br/>ONNX, last 1.28 s]
    D -->|score ≥ threshold<br/>2 chunks in a row| E[Assistant key<br/>via Shizuku]
    E --> F[Claude voice mode]
```

Detection uses the [openWakeWord](https://github.com/dscripka/openWakeWord) model architecture, re-implemented in Kotlin on top of ONNX Runtime:

1. Every 80 ms, the newest 1280 audio samples (plus 480 samples of context) go through a mel spectrogram model.
2. The last 76 mel frames are turned into a 96-dimensional speech embedding by Google's speech embedding model.
3. The wake word model scores the last 16 embeddings (about 1.3 seconds of speech). A detection needs **two consecutive chunks** above the threshold, which filters out most one-off spikes from TV or music.

A phrase you train yourself skips the third step. The app keeps the embeddings of your recordings and compares live speech to them with dynamic time warping ([`PersonalModel.kt`](app/src/main/java/io/github/serifdrms/heyclaude/wakeword/PersonalModel.kt)). A small classifier, trained on the phone right after the recording, does the same for speech that music partly covers ([`PhraseClassifier.kt`](app/src/main/java/io/github/serifdrms/heyclaude/wakeword/PhraseClassifier.kt)).

The Kotlin pipeline was checked against the reference Python implementation of openWakeWord on its test recordings and produces **bit-identical scores**.

When the wake word is detected, the app releases the microphone and presses the assistant key. Android then starts the default assistant, and Claude opens in the same listening overlay you get from the side key. While Claude (or any other app) is recording, the app stays quiet; it picks up again a few seconds after the microphone is free.

## Why Shizuku?

This was the hardest part of the project. Opening the Claude app is easy, but opening it **in voice mode** is not:

| Approach | Result |
|---|---|
| `Intent.ACTION_ASSIST` to the Claude app | Opens the text chat with the keyboard up |
| `Intent.ACTION_VOICE_COMMAND` | Not supported by the Claude app |
| `VOICE_ASSIST` on Claude's assistant activity | Opens the text chat |
| Claude's "Voice chat" launcher shortcut | Dynamic shortcut, not readable by other apps |
| `claude://` deep links | The voice shortcut goes through an activity that isn't exported |
| **Assistant key (`KEYCODE_ASSIST`)** | ✅ **Opens Claude in voice mode, exactly like the side key** |

Regular apps aren't allowed to inject key events, though. That's where **[Shizuku](https://github.com/RikkaApps/Shizuku)** comes in. Shizuku, by [RikkaW](https://github.com/RikkaW), lets an app run code with the same rights as `adb shell`, without root. It is started once through Android's own wireless debugging and then hands out access only to apps you approve.

How this app uses it:

- **Where:** [`shizuku/AssistKeyService.kt`](app/src/main/java/io/github/serifdrms/heyclaude/shizuku/AssistKeyService.kt) runs in a separate process that Shizuku starts. [`shizuku/ShizukuBridge.kt`](app/src/main/java/io/github/serifdrms/heyclaude/shizuku/ShizukuBridge.kt) tracks Shizuku's state, asks for permission and talks to that process.
- **What:** a short list of fixed actions, all in [`IAssistKeyService.aidl`](app/src/main/aidl/io/github/serifdrms/heyclaude/shizuku/IAssistKeyService.aidl): press the assistant key, turn the screen on, show the unlock prompt, start the app's own listening service, add or remove its own Quick Settings tile, and tell whether Google Maps is navigating. None of them takes a command or any text, so the helper can't be used to run anything else.
- **When:** at the moment a phrase is recognised, when you use the test button or the tile, and once after a reboot.

Integration follows the official [Shizuku-API](https://github.com/RikkaApps/Shizuku-API) guide, using a `UserService` rather than the deprecated `newProcess`.

> Why not an accessibility service that taps Claude's voice button? It would need permission to read everything on screen, including your conversations. Shizuku lets the app do one fixed thing instead of watching the screen.

## Requirements

- Android 10 (API 29) or newer. The original was tested on a Samsung Galaxy A17 5G, this version on a Nothing phone with Android 17.
- The [Claude app](https://play.google.com/store/apps/details?id=com.anthropic.claude), set as the **default digital assistant**
- [Shizuku](https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api) for voice mode (optional, see [below](#using-it-without-shizuku))
- A Wi-Fi network, only when starting Shizuku

## Setup

### 1. Make Claude the default assistant

**Settings → Apps → Choose default apps → Digital assistant app → Claude.**
Check that holding the side key now opens Claude.

### 2. Install and start Shizuku

1. Install **Shizuku** from Google Play.
2. Enable developer options: **Settings → About phone → Software information** and tap **Build number** seven times.
3. In Shizuku, choose **Start via Wireless debugging → Pairing**.
4. Open **Settings → Developer options → Wireless debugging → Pair device with pairing code**, then type the code into Shizuku's notification.
5. Back in Shizuku, tap **Start**. It should say Shizuku is running.

Pairing is a one-time step. Ehilà also walks you through all of this, under **Settings → Setup → Shizuku → Step by step**.

### 3. Set up Ehilà

1. On your phone, download the `.apk` file from the [latest release](https://github.com/theandreds/Ehila-Voice-Launcher/releases/latest) and open it. Android asks you to allow installs from the browser or file manager you used.
2. If Android refuses a permission later on and mentions a **restricted setting**, open the phone's **Settings → Apps → Ehilà → ⋮ → Allow restricted settings**, then try again. Android does this for apps that don't come from a store. The wording varies by phone.

Prefer to build it yourself? See [Building from source](#building-from-source). A version you built can't update a downloaded one, or the other way round, because the signatures differ: save a backup in the app before you switch.

Then open the app: a short guide asks for what it needs, lets you choose how Claude opens and offers to learn your voice. Then say **"Hey Claude"**.

You can repeat the guide and the tour from **Settings → Help**, where **Can't I hear you?** lists what to try if the phrase isn't recognised. As long as something is missing, for example Shizuku after a reboot, the home page shows it and how to fix it. The whole list is under **Settings → Setup**.

### After a reboot

Android doesn't let an app open the microphone by itself after booting, and Shizuku stops on reboot. Open Shizuku and tap **Start** (while connected to Wi-Fi): listening then comes back by itself. Without Shizuku, tap the notification that offers to resume.

Once Shizuku is running you can turn Wi-Fi and wireless debugging off; it keeps working. **Don't disable Developer options or USB debugging**, as that stops Shizuku.

## Using it without Shizuku

Shizuku is optional. Choose **Text chat** under **Settings → Opening Claude**, and also grant **Display over other apps**, which is what lets the app bring Claude up while you're in another app. The wake word then opens Claude's text chat instead of voice mode.

The app falls back to this automatically if Shizuku stops (for example after a reboot), so saying the wake word always opens Claude in some form.

## Voice commands

Each command is switched on and set up on the **Voice** page, where you also teach it a phrase in your own voice.

| Command | What it does | Needs |
|---|---|---|
| Take me home | Starts navigation in Google Maps from wherever you are | Google Maps and your address |
| Play music | Opens Spotify and presses play | Spotify |
| Open phone | Opens the phone app or its keypad. Never calls anyone | – |
| Write on WhatsApp | Takes down a message for one person and opens the chat with the text ready. Sending it is up to you | WhatsApp, the person, and Android 12 for the dictation |
| Your own, up to three | Opens the app you choose, and nothing more, or writes to one more person on WhatsApp | That app |

They also need **Display over other apps**, because Android otherwise keeps an app in the background from opening another one. Your address stays on the phone: it isn't logged and isn't part of a backup.

To write to somebody, open **Write on WhatsApp** on the Voice page, pick them from your contacts, choose the language you will dictate in, and record your phrase. For a second person, choose **Add a command → WhatsApp → Write to a person**. Their number needs its country code unless the phone can work it out. Say your phrase, wait for the window at the bottom of the screen, and dictate. When you pause, the chat opens with the text; it's only sent when you press send. The language belongs to the person and needn't be the phone's: all languages of the app are there to choose from, and those of your phone and keyboard. If Android hasn't downloaded it for dictation yet, the command says so and asks Android for it. Where none was chosen, Android 14 and newer recognise it where they can, and the window has a button for each likely one.

Claude can translate the message before the chat opens. After the language you dictate in, choose the one to translate into, or **Don't translate**; in an existing command, tap **Change** next to it. When you stop speaking, the Claude app opens with the request ready. Press send, copy the answer, and tap **Copied? Open the chat** at the top of the screen. If you come back without a copy, you can try again or open the chat with the text as you dictated it.

## Tuning

- **Sensitivity** (Home page). Slide the ruler below the microphone towards **Reacts more easily** if you have to repeat yourself, towards **Stricter** if Claude opens by itself. A tap beside the needle moves it by one level, and a dot marks the recommended one. **Try it**, on the Voice page, shows whether you were understood, without opening Claude.
- **Car mode** (Home page). For loud music, such as a car radio. It listens at the most sensitive setting, for the voice commands too, so it also opens by itself more easily. It comes on by itself when the phone connects to your car by Bluetooth and goes off when it disconnects: pick your car under **Settings → Car mode**, where you can also turn that off. The app has to be listening already, because Android doesn't let it open the microphone by itself. Switched on by hand, it stays on until you switch it off.
- **Music when I connect to the car** (Settings → Car mode). Whenever the phone connects to the car you picked, Spotify opens and presses play. Nothing starts during a call, and what is already playing isn't interrupted. It needs **Nearby devices** and **Display over other apps**, but neither Shizuku nor that the app is listening. While the phone is locked, Spotify opens behind the lock screen.
- **Training** (Voice page). The bundled "Hey Claude" recognises English accents best. Training it with your own voice helps more than any slider. At the end the app lays made-up music over your recordings, on the phone, and learns to know the phrase under it, too. Phrases recorded before 0.9.0 have to be recorded again for that.
- **Pause after opening Claude** (Settings → Behaviour). The minimum time listening stays off after a detection. It also stays off for as long as another app is using the microphone.

## Privacy and security

- **No network access.** The manifest strips `INTERNET` and `ACCESS_NETWORK_STATE`, even if a dependency asks for them. Audio can't leave the phone through this app.
- **Nothing is recorded.** At most the last second of audio is kept in memory. It is never written to disk or logged. Training keeps only the embeddings of your phrase and what was learned from them, not the recordings.
- **Never unlocks the phone.** Heard while locked, it shows Android's own unlock prompt and waits for you.
- **Steps aside for other apps.** The app doesn't reopen the microphone while any other app is recording. Android only reports that some recording is active; the app never learns which app it is or what it hears.
- **No screen access.** No accessibility service. The edge light only draws above other apps; touches go through it. The app can't see what's on screen.
- **Dictation stays on the phone.** A dictated message is taken down by the recogniser that is part of Android and works on the phone itself. Where there is none, the app doesn't fall back to one on the internet. The text goes to WhatsApp and nowhere else, unless you choose a language to translate it into: then it goes to the Claude app first, without the person's name or number, and is a chat like any other there. To bring the answer back, the app reads the clipboard once, when you return, and only if something was copied since. You pick the person in Android's own contact list, so the app can't read your contacts. It keeps the name and number you picked; the number isn't logged and isn't part of a backup.
- **Bluetooth only for the car.** Under **Settings → Car mode** the app reads the list of paired devices to let you choose yours, and remembers the one you picked on the phone: it isn't logged and isn't part of a backup. It never searches for devices or connects to any.
- **Narrow privileged code.** The only code running with Shizuku's rights is the list of fixed actions described above.
- **Pinned models.** Every bundled model is checked against a SHA-256 hash before it's loaded.
- **Minimal surface.** Apart from the launcher screen, everything exported is behind a permission that only the system or `adb` holds: the listening service (`DUMP`), the tile and Shizuku's provider. The one receiver without such a permission is for Bluetooth connections, a message only Android itself can send. Android's automatic backups are disabled; the backup in the settings is a file you save yourself.

## Battery

Shizuku sleeps until it's needed and costs practically nothing. The detection pipeline takes about 1.9 ms per 80 ms chunk on a single desktop CPU core (about 2.4%); phone cores are slower, but it stays a small fraction of one core. While the room is quiet a [sound gate](app/src/main/java/io/github/serifdrms/heyclaude/audio/SoundGate.kt) skips it altogether.

Listening with the screen off keeps the processor awake, which is probably the largest part of the consumption: Android holds it awake for as long as any app records, even in silence. So what helps is closing the microphone. Three options in **Settings → Behaviour** do that:

- **Listen only at certain hours.** Outside them the microphone is off, even with the screen on. After the hours begin, Android may take a few minutes to wake the app.
- **Pause when not in use.** With the screen off, listening stops between 1 and 60 minutes after the phone was last unlocked or the phrase was last heard. It comes back when you unlock the phone.
- **Listen with the screen off.** Turn it off to listen only while the phone is unlocked.

Neither of the first two applies while car mode is on.

## Training your own wake word

The bundled model was trained with openWakeWord's automatic training notebook on Google Colab (free T4 GPU, about 35 minutes of training). The upstream notebook doesn't run on current Colab anymore; [this pull request](https://github.com/dscripka/openWakeWord/pull/359) fixes it:

**[Open the fixed notebook in Colab](https://colab.research.google.com/github/Oreozisbored/openWakeWord/blob/modernize-training-notebook/notebooks/automatic_model_training.ipynb)**

Tips:

- Run the cells one at a time instead of "Run all", and set your phrase in step 5 before training.
- Use step 6 to listen to the synthetic voices before the 16 GB download. Non-English words usually need an English-style spelling.
- If step 3 fails with `undefined symbol: torch_exception_get_what_without_backtrace`, `torch` and `torchaudio` were installed in mismatched versions. Add a cell after step 3 with
  ```
  !{UV_BIN} pip install --python /content/py311 --reinstall "torch==2.8.0" "torchaudio==2.8.0" --index-url https://download.pytorch.org/whl/cu126
  ```
  then run step 3 again.
- Skip step 8 (TFLite); the app uses the `.onnx` file.

To add the model to the app, copy it into `app/src/main/assets/models/` and register it in [`ModelCatalog.kt`](app/src/main/java/io/github/serifdrms/heyclaude/wakeword/ModelCatalog.kt) with its SHA-256 hash (`Get-FileHash file.onnx -Algorithm SHA256` on Windows, `sha256sum file.onnx` on Linux and macOS).

## Building from source

1. Clone the repository (`git clone https://github.com/theandreds/Ehila-Voice-Launcher.git`) and open it in Android Studio.
2. The project uses AGP 9.4, Kotlin 2.4 and Gradle 9.8, so the JDK bundled with a recent Android Studio works. If sync complains about the JVM, check **Settings → Build, Execution, Deployment → Build Tools → Gradle → Gradle JDK**.
3. Run the `app` configuration, or build an APK with **Build → Build App Bundle(s) / APK(s) → Build APK(s)**.

There are two variants, chosen in **Build → Select Build Variant**. `release` is the real app: it takes longer to build but is smaller and opens faster. `debug` builds quickly and is meant for trying out changes. It installs as a separate app called **Ehilà Test**, with a teal icon, next to the real one and without touching its data.

Ehilà Test starts out empty and needs its own permissions, including Shizuku's. A backup saved in the real app brings over the settings and the phrases. Stop listening in one of the two apps while you use the other; otherwise both react to the same phrase and compete for the microphone.

Both variants are signed with your debug key. To update a downloaded Ehilà, use the next download: a `release` you built yourself has a different signature.

Unit tests run on the plain JVM:

```
./gradlew testDebugUnitTest
```

## Ideas for later

Not promises, but good places to help:

- **When to listen.** Only while charging, or not with a low battery.
- **More than one step.** A command of your own that does several things in a row.
- **A diary of what was heard.** Mark mistakes, so that the app adjusts its sensitivity.
- **A desk clock** that keeps listening while the phone charges.

## Contributing

Help is welcome: translations, testing on other phones, bug reports, code. To report a problem or suggest something, open an [issue](https://github.com/theandreds/Ehila-Voice-Launcher/issues/new/choose); **Settings → Feedback** in the app leads there too. [CONTRIBUTING.md](CONTRIBUTING.md) has a map of the code, the rules the project keeps to, and recipes for common changes such as adding a voice command, a setting or a language.

## Support

I'm a developer just starting out, and Ehilà is free. If you find it useful, a star, a word to a friend or a coffee helps me keep going: [PayPal](https://paypal.me/andrearossi0014) · [Revolut](https://revolut.me/rossiandrea00). Donations are voluntary and unlock nothing.

## How this was built

The full story, including every dead end on the way to voice mode, is in **[docs/DEVELOPMENT.md](docs/DEVELOPMENT.md)**.

## Acknowledgements

- **[openWakeWord](https://github.com/dscripka/openWakeWord)** by David Scripka: model architecture, feature models and training pipeline
- **[Shizuku](https://github.com/RikkaApps/Shizuku)** and **[Shizuku-API](https://github.com/RikkaApps/Shizuku-API)** by RikkaW: privileged access without root
- **[Hey Claude for Android](https://github.com/serifdrms/hey-claude-android)** by Ömer Şerif Durmuş: the original this version is built on, including its wake word model
- **[ONNX Runtime](https://github.com/microsoft/onnxruntime)** by Microsoft: on-device inference
- **[Piper](https://github.com/rhasspy/piper)**: the synthetic voices used for training
- **[@Oreozisbored](https://github.com/Oreozisbored)**: the updated Colab training notebook

## License

The code is released under the [Apache License 2.0](LICENSE).

The bundled `hey_claude.onnx` wake word model is **not for commercial use**: it is released under [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/), because part of its training data uses that license. Third-party components are listed in [NOTICE](NOTICE).
