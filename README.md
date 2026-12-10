# hellOS app

An open source Android app to control Denon and Marantz HEOS devices in the local network. It is
an alternative to the official HEOS app: no HEOS account, no cloud, only the HEOS CLI protocol
between your phone and your devices. The only exception is the optional station search for
internet radio, see [Internet radio](#internet-radio).

The app is built on [hellOS](https://github.com/D4RK463/hellOS), a Java library for the HEOS CLI
protocol.

> hellOS app is not affiliated with or endorsed by Denon, Marantz or Sound United. HEOS, Denon and
> Marantz are trademarks of their respective owners.

## Features

- **Connect:** finds HEOS devices in the network automatically, or connects to an IP address.
  The last device is remembered. One device is enough to control the whole HEOS system.
- **Now playing:** cover, title, artist, album or station, progress, play/pause, previous/next,
  shuffle and repeat (off / all / one).
- **Volume and input:** volume slider, mute and input selection (HDMI, optical, AUX, …) are always
  at hand at the bottom of every screen. The hardware volume keys of the phone control the
  selected player.
- **Music from your network:** browse DLNA/UPnP media servers (e.g. a NAS) and USB drives
  connected to a HEOS device. Play a title, play it next, add it to the queue, or play or queue a
  whole folder.
- **Internet radio:** search stations by name and keep favorites, both in the music tab. A tap
  plays the station on the selected player; name and logo of the station are shown in now playing.
- **Queue:** shows the queue of the selected player; tap to play a title, swipe to remove it, clear
  the whole queue.
- **Rooms:** all players and groups; select a player, group players, ungroup, group volume and
  mute.
- **Sound mode (HEOS AVR):** shows the sound mode of the original Denon HEOS AVR (Direct, Stereo,
  Dolby Pro Logic, DTS Neo:6, …) in the Now playing tab and lets you change it. Only the modes the
  AVR reports are offered. The AVR keeps one mode per input.
- **Device settings (HEOS AVR):** in the menu of the toolbar. Night mode, dialogue enhancement
  (off, low, medium, high) and bass boost. Level (−12 to +12 dB) and distance of each active speaker, and a test tone that plays on one speaker at a time to match the levels from
  the listening position. The tone stops when the screen is left.
- **Quick selects (AVR):** in the device settings: recall the input, volume and sound mode stored
  in one, store the current setting in it, rename it (renaming: HEOS AVR). They are stored in the
  AVR: the same quick selects the remote control recalls, so storing or renaming one in the app
  changes it for the remote control too.
- **Maximum volume and status light (HEOS AVR):** in the device settings. The app does not set the
  AVR louder than the maximum volume, also not with the volume keys of the phone. The brightness of
  the status light goes from off to 100 %.
- **Live updates:** changes made on the device, with the remote or in another app appear
  immediately.
- English and German user interface.

### Internet radio

The stations come from [radio-browser.info](https://www.radio-browser.info/), a free, community
maintained station directory without account or API key. Only the search goes there: the
service sees your IP address and what you search for. The favorites are stored on the phone
only. The stream itself is played by the HEOS device, the phone does not take part in it.

All stations are listed. Not every stream plays on every HEOS device (e.g. HTTPS or HLS streams
on older devices, or stream URLs longer than about 255 characters, a limit of the HEOS firmware),
so each station shows its format as a tag, e.g. `MP3 · HTTP`. If the device cannot play a
stream, the app shows the station, its format and the reason.

### Not included, on purpose

Everything that needs a HEOS account: favorites, HEOS playlists, history and streaming services
(Spotify, TIDAL, TuneIn, …). Shared folders over SMB are not supported by HEOS devices; enable
DLNA/UPnP on your NAS instead.

The app controls the devices while it is open. It does not keep a connection in the background.

### Planned

- Sound mode, sound and speaker settings of newer Denon/Marantz AVRs (AVR-X models, Telnet/HTTP control)
- Online radio: entering stream URLs by hand, sorting favorites
- Reordering the queue, and more

See [docs/IDEAS.md](docs/IDEAS.md) for the full list of ideas.

## Requirements

- Android 14 (API 34) or newer
- Phone and HEOS devices in the same Wi-Fi network
- HEOS devices reachable on TCP port 1255; discovery uses SSDP (UDP multicast)
- Sound mode and device settings of the HEOS AVR: HTTP on TCP port 60006 of the AVR

### Sound mode of the HEOS AVR

The HEOS CLI protocol cannot change the sound mode, and the original HEOS AVR has no Telnet control
(port 23). The app uses the AVR's own UPnP service instead (`urn:schemas-denon-com:service:ACT:1`,
actions `GetAudioConfig` / `SetAudioConfig`), the same way as the HEOS app. To change the mode, the
app reads the current audio configuration and sends it back with only the sound mode changed, so
speaker settings are never touched. If the AVR does not apply a mode (e.g. a mode that does not fit
the current signal), the app says so.

### Speaker settings of the HEOS AVR

The speakers use the same UPnP service (actions `GetSurroundSpeakerConfig` /
`SetSurroundSpeakerConfig`). Found out on a HEOS AVR:

- The AVR rejects the whole configuration, but accepts a single speaker group (`Front`, `Center`,
  `Subwoofer`, `Rear`, `RearBack`, `RearBackMono`). The app sends only the group of the changed
  speaker, with all other values as read just before.
- `level` 0–24 is −12 to +12 dB (12 = 0 dB); `distance` is in feet, `DistUnit` is only the unit the
  AVR shows; `test_tone` 1 plays noise on that speaker.
- The AVR stores any value it gets, also out of range ones. The app keeps levels within −12 to
  +12 dB and distances within 0 to 60 ft (about 18 m).

### Sound settings of the HEOS AVR

- Night mode and dialogue enhancement are part of `GetTvConfig` / `SetTvConfig`, e.g.
  `<nightMode>0<level>0</level><enabled>1</enabled></nightMode>`: `level` is the setting (0 = off),
  `enabled` says whether the AVR offers it. Night mode knows 0 and 1, dialogue enhancement 0 to 3.
- `SetTvConfig` rejects the whole configuration, but accepts a single setting. With `<enabled>` in
  it, switching off is ignored, so the app sends only the value and `level`.
- Bass boost is `bassBoost` (0 or 1) in the audio configuration, changed like the sound mode.
- Not offered: `tilt` (range unknown) and `audioDelay` / `syncMode`, which belong to sending the TV
  sound to other HEOS devices (TV Sound Grouping), not to lip sync. `hdmiVolume` is a status value:
  it cannot be set and the AVR computes it anew after a change of the TV configuration.

### Quick selects

Quick selects are six slots in the AVR, the same ones the remote control recalls. The HEOS AVR can
also learn buttons of a TV remote control for them (`irCodeQuickSel1` to `irCodeQuickSel6` in
`GetTvConfig`, learned with `SetTvIrLearn`; not offered by the app yet).

Showing, recalling and storing quick selects is part of the HEOS protocol (hellOS `Player`), so
it works with every AVR that has them. Renaming is not: the HEOS AVR renames them over UPnP
(`GetQuickSelectNames` / `SetQuickSelectNames`, one `QSn` element at a time, names up to 64
characters). The HEOS protocol reports a new name after about 3 seconds, so the app shows it
right away itself.

### Maximum volume

`GetVolumeLimit` / `SetVolumeLimit` store the limit (100 = none) in the AVR, like the HEOS app.
The AVR does not apply it to the HEOS protocol: with a limit of 31, `player/set_volume` to 35 still
sets 35. The app therefore keeps to the limit itself (volume slider and volume keys). The AVR does
not check the value either: 101 becomes 100, but 150 becomes 0, which would keep it silent. The app
only sets 10 to 100.

### Status light

`GetLEDConfig` / `SetLEDConfig` hold one `led` per light. The status light is
`<led><name>NETWORK</name><brightness>27</brightness></led>`, 0 = off up to 100 ("Status Light" in
the HEOS app). A document with only this `led` changes only it. The other `led` (`TOUCH`, with
`enable`) is not offered yet: the manual does not say whether it locks the touch controls or only
switches their light.

The UI only knows the protocol-neutral interfaces `SoundControl`, `SpeakerControl`,
`DeviceControl` and `QuickSelectNaming`; `AvrControls` picks the implementation a device answers
to. Newer AVRs (Telnet) get their own implementations there.

### Permissions

| Permission | Why |
|---|---|
| `INTERNET` | Connection to the HEOS device and loading cover art |
| `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE` | Network state |
| `CHANGE_WIFI_MULTICAST_STATE` | Device discovery: Android drops multicast packets unless the app holds a multicast lock |

Cover art is often served over plain HTTP by devices and media servers in the local network, so
cleartext HTTP is allowed (`res/xml/network_security_config.xml`).

## Build

### What you need

- JDK 21 or newer (built with JDK 25)
- Android SDK with the platform for API 36. With Android Studio this is installed for you;
  without, Gradle downloads missing SDK packages on the first build if the licenses are accepted.
- The location of the SDK, either in `local.properties`:

  ```properties
  sdk.dir=/home/you/Android/Sdk
  ```

  or in the environment variable `ANDROID_HOME`.

Everything else (Gradle 9.9.1, Android Gradle Plugin, libraries) is downloaded by the Gradle
wrapper.

### Commands

```sh
./gradlew assembleDebug        # debug APK: app/build/outputs/apk/debug/app-debug.apk
./gradlew lintDebug            # Android lint
./gradlew testDebugUnitTest    # unit tests
./gradlew assembleRelease      # shrunk release APK (unsigned): app/build/outputs/apk/release/
```

Install the debug APK on a phone with USB debugging enabled:

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

A release APK has to be signed before it can be installed. Signed APKs are attached to the
[GitHub releases](https://github.com/D4RK463/hellOS_app/releases); to sign locally, set the
environment variables `RELEASE_KEYSTORE_FILE`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS` and
`RELEASE_KEY_PASSWORD` before `assembleRelease`. The version is `0.1.0` unless it is passed with
`-PappVersionName=X.Y.Z`.

You can also open the project in Android Studio and run it from there.

## Releases

Every pull request merged into `main` becomes a release (`.github/workflows/release.yml`): the
workflow derives the next version from the commits since the last tag, builds and signs the APK,
and creates the tag `vX.Y.Z` and a GitHub release with generated release notes.

Pull requests are merged with **squash merge**, and the title becomes the commit message. The title
follows [Conventional Commits](https://www.conventionalcommits.org/), which is checked for every
pull request (`.github/workflows/pr-title.yml`):

| Title | Version | Release notes section |
|---|---|---|
| `feat!: …`, `fix!: …` or `BREAKING CHANGE:` in the body | major | Breaking changes |
| `feat: …`, `feat(scope): …` | minor | Features |
| `fix: …`, `perf: …` | patch | Fixes |
| `refactor`, `docs`, `test`, `build`, `ci`, `chore`, `style`, `revert` | patch | Other changes |

Each pull request is also tested, built and linted (`.github/workflows/ci.yml`).

### The hellOS library

The library is not published to a Maven repository yet. Its jar from the
[GitHub release](https://github.com/D4RK463/hellOS/releases) is part of this project in
`app/libs/` (currently `hellOS-0.1.1.jar`; Android support starts with 0.1.1). The jar has no POM,
so its dependency Jackson (`tools.jackson.core:jackson-databind`) is declared in
`app/build.gradle.kts`.

To update the library, put the new jar into `app/libs/`, remove the old one and change the file
name and, if needed, the Jackson version in `app/build.gradle.kts` and
`gradle/libs.versions.toml`.

## Project structure

| Path | Content |
|---|---|
| `app/src/main/java/org/hellos/app/heos` | Connection to the HEOS system (`HeosRepository`), discovery, settings |
| `app/src/main/java/org/hellos/app/avr` | Sound mode, sound and speaker settings of the HEOS AVR over UPnP (plain Java, no Android dependencies) |
| `app/src/main/java/org/hellos/app/ui` | Activity, the screens (fragments) and the volume/input bar |
| `app/src/main/res` | Layouts, icons, texts (`values` English, `values-de` German) |
| `app/libs` | hellOS library jar |
| `docs/IDEAS.md` | Ideas for later |
| `.github` | CI and release workflows |

## License

GNU General Public License v3.0 or later, see [LICENSE](LICENSE).
