# Ideas for later

Features that are not part of the first version (MVP) of the hellOS app.

## Planned

### Sound mode and speaker settings of newer Denon/Marantz AVRs

Sound mode and speaker settings work for the original HEOS AVR (UPnP, see README). Newer AVR-X
models use Telnet (port 23) or HTTP instead. For the speakers, a Telnet implementation of
`SpeakerControl` and `SoundControl` is added to `AvrControls`; the settings screen needs no change. Channel levels
are documented in the Telnet protocol (`CV`, steps of 0.5 dB); distances and the test tone depend on
the model and need to be checked.

### More device settings of the HEOS AVR

The UPnP service of the HEOS AVR offers more, as sections of the device settings screen:

- Sound: tilt (`GetAudioConfig`; range unknown, negative values come back as unsigned 32-bit
  numbers), crossover and subwoofer (`GetSurroundSpeakerConfig`)
- TV remote control: learn buttons of the TV remote for volume, inputs and quick selects
  (`SetTvIrLearn`; learned buttons are the `irCode…` values of `GetTvConfig`)
- Device: touch controls (`TOUCH` in `GetLEDConfig`; first find out on the device whether it locks
  them or only switches their light), Bluetooth, firmware
- Live updates of these settings over a UPnP event subscription

Not offered on purpose: amplifier and impedance settings (`ampBridged`, `impedance`, `ampPower`)
and network settings.

### Online radio streams

- Open: collect which stream formats play on which devices (each station shows a format tag);
  HTTPS and HLS are untested, and which metadata HEOS shows for a URL stream (station name, ICY
  title).
- Enter a stream URL by hand, sort favorites (drag and drop), browse by country or genre.

## Possible extensions

From the hellOS feature list, not built yet (none of them needs a HEOS account):

- Move queue items (drag and drop)
- Play the input of another player
- Check for firmware updates, reboot the device

Out of scope on purpose: everything that needs a HEOS account sign-in (favorites, HEOS playlists,
history, streaming services, saving the queue as a playlist).
