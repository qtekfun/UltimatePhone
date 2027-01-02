# Changelog

All notable changes to UltimatePhone. Versions follow [SemVer](https://semver.org/); the
same text is kept under `fastlane/metadata/android/*/changelogs` for F-Droid.

## [Unreleased]

- A link to the source code, in Settings. The code is public again.

## [0.7.1]

- Fix: the keypad of a call shows the digits you have pressed. They stay until the call ends and are never stored.

## [0.7.0]

- Nextcloud: log in with the browser, with your usual user, two-factor login included. There are no app passwords to create or copy.
- Logging out also closes the session of this phone in Nextcloud. Accounts already connected keep working.

## [0.6.2]

- Built, signed and published from the project's own server.

## [0.6.1]

- New package name: `com.alforjadigital.ultimatephone`. Android sees a new app: it installs next to the old one and does not take its data.

## [0.6.0]

- New call screen: drag right to answer or left to decline. Let go halfway and nothing happens.
- Prefer buttons? Turn off "Slide to answer" in Settings. With a screen reader or very large text you always get buttons.
- During a call, phone, speaker and Bluetooth are one tap away, with no menu, and the controls sit together at the bottom.
- Fix: with the dark theme the name of the caller was black.

## [0.5.2]

- Fix: the call screen turned with the phone even with "Lock portrait orientation" on in Settings.

## [0.5.1]

- Fix: testing the Nextcloud connection could close the app when the server took a while to answer.
- An old data list no longer replaces a newer one.

## [0.5.0]

- Favorites widget for the home screen: touch one and the keypad opens with the number written.
- A long press on the icons offers "New contact", and on the phone's also your first favorites.
- Import the contacts kept on the SIM, from the menu of Contacts. The SIM is not changed.
- The names under the icons follow the language of the phone: Phone and Contacts, or Teléfono and Contactos.

## [0.4.0]

- New keypad: larger keys that change shape as you press them, a wide call button and, with two SIMs, a button beside it that shows and changes the SIM.
- New call screen: larger picture, wide Decline and Answer buttons and bigger controls.

## [0.3.0]

- Contacts keep more: photo, nickname, job title, addresses, websites and other dates. The editor shows only what each contact uses and adds the rest with a tap.
- A contact opens with a large photo and buttons to call, message, email or see the address on a map.
- Favorites at the top of the list, a menu to add a contact, a group or a file, and several contacts deleted at once.

## [0.2.0]

- New look, with Material 3 Expressive: the green of the icon through the whole app, avatars with a shape of their own for each person, button groups, rows on separate cards and springier screen changes.
- On tablets and unfolded phones the tabs move to the side.

## [0.1.9]

- Contacts now has its own icon and its own window. The Contacts tab in the phone stays, and the icon can be hidden in Settings.
- Other apps can use it as the contacts app: to show, create, edit or choose a contact, or open a contacts file (.vcf). Android asks which app to use the first time.
- New icon for the phone; the previous one is now the icon of Contacts.

## [0.1.8]

- Editing a contact keeps everything the editor does not show: job title, phonetic name, address, website, nickname, other dates and which number is the default. Before, some of it was lost when saving.

## [0.1.7]

- New app icon, in the style of the other apps of the suite.

## [0.1.6]

- The icon on the home screen now says Phone. The app keeps its full name, UltimatePhone, in the system settings and inside the app.

## [0.1.5]

- Dual SIM: with two SIMs and no default SIM for calls, the call screen now asks which SIM to use (with "Remember for this number") instead of getting stuck. History, call details and contacts now follow the same SIM choice as the keypad: the SIM remembered for the number, then the SIM of the last call with it, then the default.
- Keypad: long press on 0 gives "+" again from an empty number. Long press on * and # adds a pause and a wait for extensions, and the call screen offers to send the tones after a wait. Long press on 1 calls the voicemail. Android secret codes (`*#*#…#*#*`) work. The system's missed-call notification opens the call history.
- Call screen: decline a call with a text message, and "Hold and answer" or "End call and answer" when a second call comes in.

## [0.1.4]

- Settings: a new switch keeps the app in portrait so it no longer rotates with the phone.
- Call recording now steps aside on phones where the system silently blocks it. When every microphone source records only silence during calls, the app stops offering recording (and hides its buttons and settings) until the next system update, instead of leaving empty files.

## [0.1.3]

- Call recording: when a microphone source starts but records only silence during a call, the app now notices after a few seconds and switches to another microphone source (voice recognition, unprocessed, camcorder). If every source stays silent the recording ends with a clear "no audio" message instead of leaving an empty file.

## [0.1.2]

- Updated the HTTP library used for Nextcloud sync (OkHttp 4.12 to 5.5).
- Dependabot now proposes dependency and GitHub Actions updates every week, grouped by family.
- Fixed an intermittent unit-test failure; no change in how the app behaves.

## [0.1.1]

- New look: a brand palette (deep teal and mint; system colours are an option in Settings), grouped settings lists, large title bars, a redesigned keypad and call screens (bigger End call, pulsing ring while ringing), a step-by-step setup guide and consistent screens everywhere.
- If the app ever closes unexpectedly, the next start shows what happened with Copy and Share buttons (phone numbers hidden, nothing is sent).
- Start-up fix carried from 0.1.0-rc2: versions 0.1.0-rc1 close on first start; update to this one.

## [0.1.0]

First version. A phone app with contacts and a spam filter that decides on your device.

- Phone: keypad with search by contact and business name, call screen (answer, decline, mute, keypad, speaker and Bluetooth, hold, merge), dual SIM with a SIM per number, call history with filters and details.
- Contacts: create, edit, favourites, accounts such as DAVx5, duplicates with a safe merge, groups, vCard import and export.
- Spam filter: your own list, allowed numbers, sources by URL, prefix rules (Spain 400 is shown as a commercial call, not spam), decided before the call rings, with an explanation of why a call was flagged.
- Data packs from UltimatePhone-data (OpenStreetMap businesses for Spain, Germany and Austria), signed and verified before use.
- Optional Nextcloud sync of the spam list and allowed numbers, and encrypted export and import of settings.
- Call recording from the microphone (the other person is recorded only through the speaker unless the phone allows line capture), with a legal notice and a folder of your choice.
- Setup guide with battery and auto-start help for each manufacturer. English and Spanish. No Google services, no analytics.

Known limits: tried on few devices so far; the cold start and call-screening times are not yet measured on a phone; call recording and the lock-screen call UI need real-device testing.

## [0.1.0-rc4]

- Faster start: heavy work moved off the main thread; the first call after opening the app is still handled.
- Accessibility: TalkBack reads rows, keys and states properly; the call screen and keypad work with large text; recording and spam states no longer rely on colour alone.
- Spanish and English wording reviewed, plurals fixed.

## [0.1.0-rc3]

- Business names on the keypad now work: the data packs use an index that Android supports (the previous one needed a SQLite module Android does not include). Data packs are updated automatically.
- Contacts: find and merge duplicates (nothing is lost), groups, vCard import and export.
- Call recording (microphone; it records the other person only through the speaker unless the phone allows line capture), with a legal notice and a folder of your choice.
- Emulator smoke tests in CI, on Android with and without Google apps.

## [0.1.0-rc2]

- Fixed a crash when opening the app for the first time (the contacts observer was registered before the permission was granted).
- New launcher icon, centred.

## [0.1.0-rc1]

First release candidate. Not tested on a wide range of devices yet.

- Phone app: keypad with contact and business search, call screen (answer, decline, mute, keypad, speaker and Bluetooth, hold, merge), dual SIM, call history with filters, contacts.
- Local spam filter: your own list, allowed numbers, community sources by URL, prefix rules (Spain 400 is shown as a commercial call, not spam). Decided on the device, before the call rings.
- Data packs from UltimatePhone-data: businesses for Spain, Germany and Austria (OpenStreetMap), signed and verified.
- Nextcloud sync of the spam list and allowed numbers, and encrypted settings export and import.
- Setup guide with battery and auto-start help for each manufacturer. English and Spanish.

## [0.0.1]

Phase 0 spike (not a usable phone yet).

- Test app for the phone and call-screening roles, the in-call screen, pre-ring screening timing, dual SIM,
  contacts, call log, call-recording sources and background work, with an event log that masks phone numbers.
