# Changelog

Versions from 0.5.0 on are the modified version by andreds. Everything up to 0.3.1 is the original by serifdrms.

## Unreleased

- Claude can translate the messages you dictate for WhatsApp. After the language you dictate in, setting up the command asks whether to translate and into which of 35 languages; in a command that already exists it's in its details. When you stop speaking, Claude opens with the request ready. Press send, copy the answer, and tap the button above Claude: the chat opens with the translation. Claude can't hand an answer to another app by itself, and this app still has no access to the internet.

## 0.9.0

- Hears trained phrases and voice commands much better over music, and a little better without. After you have recorded a phrase, the app lays made-up music over the recordings and learns to know it under that, too, in a few seconds and on the phone. Phrases recorded before have to be recorded again for this; the app says so next to them.
- In car mode voice commands are accepted with a less exact match than before. Sentences that sound alike set them off more often, too.
- Car mode comes on by itself when the phone connects to the Bluetooth of your car and goes off when it disconnects. This replaces Google Maps, which could also be open outside the car, and no longer needs Shizuku. The app has to be listening already. The permission and the choice of your car are part of this switch in Settings → Car mode, and it stays off while one of them is missing. The music uses the same car.
- The Shizuku helper no longer reads how Google Maps navigates.
- A new voice command, **Write on WhatsApp**, next to the way home, the music and the phone. Choose a person and record your phrase: say, for example, "Write to Marco", dictate, and the chat opens with the text ready. You read it and press send; the app never sends anything itself. For more people, use **Add a command → WhatsApp → Write to a person**. The speech is taken down by Android's own recogniser on the phone, never by one on the internet, which needs Android 12 or newer; where it is missing, the chat opens without a text. The language you dictate in is chosen for each person and needn't be the phone's. While the phone is locked, it waits until you unlock it. The phone number isn't logged and isn't part of a backup, so after restoring one the person has to be chosen again.
- While you read the text in the voice training aloud, colour flows through it as you go, and the bar follows the text instead of being full after six seconds. The app goes by your voice and your pauses, so it can be a word or two off. Stopping for a moment in the middle of the text no longer ends the recording.
- What the app does after that, learning your voice with music over it, has a page of its own: the thin lines of the Voice page, at first faint like music in the background, gather into the print of your phrase, instead of the volume of a microphone that is already off.

## 0.8.0

- Car mode, on the home page: hears the phrase and the voice commands over loud music by accepting a less exact match. Switched on and off by hand, or by itself while Google Maps navigates by car (needs Shizuku; not on foot or by bicycle). A notification pops up to say so and can switch it off for that trip.
- Listening hours: outside them the microphone stays off. They can run past midnight.
- Pause when not in use: with the screen off, listening stops some minutes after the phone was last used, 15 unless changed, and comes back when it is unlocked. Both are off by default and don't apply in car mode.
- Home page: car mode is a large switch right below the microphone. What is chosen once has moved away from there: the voice commands to the Voice page, and the automatic car mode to the settings. The note that everything stays on the phone is a quiet line of text at the bottom.
- The sensitivity is on the home page too, a ruler to slide right below the microphone instead of a part of the Voice page; the light of the microphone follows it, and seven dots show the level. While car mode is on it rests at its highest, and your own level comes back afterwards.
- Car mode is a pill like the one of the navigation, filled with the accent while it is on, instead of a dark card with a switch.
- Voice page: the phrase that opens Claude and its training are in the middle, trying and changing it open right below. Its sound wave is always gently moving, and your voice runs through it from the middle outward while the app listens. A line leads from there to the voice commands, each with what to say, a switch, and its options behind a tap.
- Music in the car: when the phone connects to the Bluetooth of the car you pick, Spotify opens and the music continues where you left off. Off by default, in Settings → Car mode. Works without Shizuku and also while the app isn't listening. Needs the "Nearby devices" permission, which is only asked for when it is switched on.
- The setup shows on the home page only while something is missing, and only what is missing. The whole list is in the settings.
- The `debug` variant is now a separate app, Ehilà Test, with its own name and icon. It installs next to the real one.
- Restoring a backup also brings back the options that were at their default when it was saved. Before, an option changed since then stayed changed.
- Removed what was left of an unfinished Turkish translation. Phones set to Turkish showed a mix of Turkish and English; now the app is in English there.
- More depth in the same look: cards, buttons and the navigation bar lie above the page with a soft shadow and a lit upper edge, while the search field and the tracks of switches are set into it.
- The app starts with the amber theme again. A theme chosen before stays; where none was ever chosen, the colours change from violet to amber.
- Languages are listed without flags or icons, each set apart by a thin line.
- The moving background is now made of wide zones, from nearly black to nearly white in the shades of the theme, that flow into each other under a fine film grain. It stays darker where there is text, and headings on it are easier to read. It is on the home page too, where the zones gather around the microphone and light up while it listens. Swiping between pages stirs it in the direction of the swipe.
- Quieter settings: each group is one card with a line for every section, and the sections have new icons drawn in thin lines. The short descriptions below the names are gone, and "Quick Settings and notifications" is now just "Notifications". An open section lies set into its card, with a line between its options. What scrolls up fades out below the status bar.
- Share, Support and the new Feedback stand at the end of the settings, outside the categories: plain names with a small icon, and what opens below them is written the same way. Feedback opens the forms for problems and ideas on GitHub, in the browser; the app adds nothing to them.
- Whatever is opened on a page moves to the middle of the screen, or with its title to the top if it is taller than that.
- Even spacing everywhere: the same kinds of elements are equally far apart on every page, in every open menu, in the guide and in the voice training. Headings, text and icons line up from one card to the next.
- The home page, the opening and the guide show the name as a logo of its own, in round letters drawn with one even line. Its dot and accent take the colour of the theme. On the home page it stands in the middle.
- The large button on the home page shows a microphone with the e of the name as its head. Switched off, it is crossed out as before. The opening writes the same symbol in white, which then moves into the button.
- New app icon: the same microphone, in amber on a dark ground; Ehilà Test has it in teal. The themed icon, the notification, the Quick Settings tile and the About section show it too.
- In English, the voice command for the phone app is now called "Open phone". A phrase trained before keeps working.
- Clearer texts in every language, above all where something is missing or went wrong: they say what to do next instead of what happened inside the app. The home page no longer shows a match in percent or technical details of an error.
- Every screen moves in the same calm way. On the Voice page the phrase and its button come in one after the other, and the line draws itself down to the commands. Texts, buttons and results turn into each other instead of jumping, a permission that was given springs into a check, the steps of the voice training arrive in turn, and good training ends with a check in a ring of light. A new theme, or light and dark, fades in over the old one. The quick tour fades out at its end. Coming back to the home page, the name, the microphone and everything below come in again, like on the other pages.
- With the phone's animations turned off, everything is there at once. The rings around the microphone rest while another page is in view.
- Uses less battery while it is open: the background, the microphone's light and the navigation bar draw far fewer pictures a second than a fast display asks for, and the pages are no longer rebuilt with every sound. They look the same.
- Comparing what is heard with trained phrases takes about a fifth of the work, with exactly the same result.
- Easier to find your way, after walking through the app as eight kinds of people:
  - Car mode also starts listening when it was off.
  - A permission refused twice, which Android no longer asks for, leads to the right page of the phone's settings and says what to switch on there.
  - Setting up Shizuku is explained in the app, one step at a time with a button for each, and next to it is a way to use the text chat for now.
  - A dot on the sensitivity ruler marks the recommended level.
  - With large text, buttons go below the text they belong to instead of squeezing it.
  - Deleting a trained phrase asks first. So does going back in the voice training once something is recorded, and back leads to the step before instead of out of it. Resetting says that the home address goes too.
  - The notification and the Quick Settings tile say when listening is paused; the notification also says why.
  - After training that is hard to tell apart, the main button is to start over. Commands are just saved, without claiming that listening starts.
  - Without the microphone, the Voice page asks for it. The switch of a voice command goes on by itself as soon as it has all it needs; until then a tap on it shows what to do.
  - The search knows many more everyday words, and Help has a list of what to try when the phrase isn't heard.
  - The home page says how to start while it is stopped, and the navigation shows the name of the open page.
- A short sound when the phrase is heard, for when you can't look at the screen. Only in car mode unless changed; it can also play always or never, in the settings under "Behaviour". Outside car mode, a phone on silent stays silent.
- Text fields have their name above them instead of in a gap in their border.
- Voice commands of your own, up to three: choose an app on the Voice page and record the words that open it. Until the recording is saved nothing is created, and leaving before that asks first. Each shows the app's own symbol in the colours of the theme, or one of 24 icons to pick from. They are part of the backup. The app only opens; nothing happens inside it.
- Coming back from voice training no longer lights up that part of the Voice page; only the search still does.

## 0.7.0

- New name: Ehilà. "Claude" is a trademark of Anthropic, so it only describes what the app opens and no longer names it. "Hey Claude" is still the phrase to begin with.
- Its own application id, `io.github.theandreds.ehila`. It installs next to an older version instead of updating it; a backup carries the settings and the phrase over.
- The microphone is white with a soft shadow in light mode too.
- Voice training follows the voice instead of a clock: one tap starts it, all five sayings go in one go, and it notices when you have finished.
- The text to read during training is a different one each time, out of seven per language.
- The edge light goes sooner: when Claude starts to answer or lets go of the microphone, and after twelve seconds at the latest.
- Skipping the guide or the tour asks first.
- Way home: clear steps for short Maps links, a visible confirmation once the address is saved, and an edit button. Command settings say what is missing and can always be folded away.
- "Display over other apps" is asked for once, during setup, instead of for every command.
- The pause after opening Claude goes from one to five seconds and starts at three.
- Flags next to the languages; following the phone's language is spelled out.
- The switch for the permanent notification shows its real state and always leads to the system setting for just that notification.
- Section to share the app by link or QR code and to support its developer.
- The backup also holds the phrases and choices of the voice commands. The home address still stays on the phone.

## 0.6.0

- Light around the edge of the screen when the phrase is heard and, if wanted, for as long as Claude listens. Uses the colours of the theme and goes above any app.
- The app starts with the violet theme, and its icon is violet too. The other themes are still there, and a theme chosen before stays.

## 0.5.0 (modified version)

Changes made by andreds to the original project by serifdrms:

- Optional listening while the screen is off or locked (on by default). Holds a partial wake lock.
- Turns the screen on through Shizuku before opening Claude if the phone is locked.
- Italian translation.
- Trainable wake phrases: five recordings plus ordinary speech, matched on the phone. Only embeddings are stored.
- Redesigned screens, match meter with peak hold, last activation, vibration, default assistant check.
- Heard while locked: shows the unlock prompt, then opens Claude after the unlock.
- Resumes listening after a reboot, through Shizuku or a notification.
- Skips the neural networks while the room is quiet.
- New look with themes, free colours and a light/dark choice; Quick Settings tile with preview.
- Settings and trained phrases can be saved to a file and restored on another phone.
- New logo and an animated opening in the colours of the active theme.
- Trying the phrase no longer opens Claude; stricter sensitivity levels.
- Search over all options, with suggestions.
- Lower default threshold for the bundled model.
- Spanish, French, German, Brazilian Portuguese and Simplified Chinese, with a language choice in the settings.
- Active navigation icons give off light; stronger light in light mode; the name moves seamlessly from the opening to the home page.
- Backup to the phone or, through the share sheet, to Drive and similar apps.
- Elements make an entrance while scrolling and when changing page.
- Icons for settings, setup steps and search results.
- Reset to defaults; warmer amber theme.
- Privacy note on the home page.
- Guided first start and a quick tour, both repeatable from the settings.
- Voice command that starts navigation home in Google Maps. The address stays on the phone and out of backups.
  Two more commands open Spotify and the phone app; all three can be switched on the home page.
  Home can be an address, coordinates or a Google Maps link.
- Settings sections fold away; search and shortcuts open the right one.
- Asking for the way home again while Maps is navigating only brings it back to the front.
- About section; brighter lava light.
- Optional section to pass the app on, with a QR code, and to donate.
- Opens faster: models load in the background, pages are built when needed, shorter opening.
- Code split by topic, more unit tests, CONTRIBUTING.md; the release variant installs over a debug build.

## 0.3.1

- Doesn't reopen the microphone while another app (such as Claude's voice mode) is recording, and steps aside immediately if one starts. Fixes Claude not hearing you after the first reply.

## 0.3.0

- Bundled the "Hey Claude" wake word model.

## 0.2.1

- Fixed listening sometimes not resuming after the screen had been locked for a few minutes.

## 0.2.0

- Opens Claude in voice mode by pressing the assistant key through Shizuku.
- Falls back to Claude's text chat when Shizuku isn't available.

## 0.1.0

- First version: on-device wake word detection with openWakeWord models in Kotlin, foreground service, pause on screen lock.
