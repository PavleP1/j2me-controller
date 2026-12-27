# J2ME Controller Bridge

A cross-generation controller input bridge for Nokia Java ME phones, starting with the Nokia E72 and later targeting the Nokia 2700 Classic.

The first target controller is the Xbox Series X|S Bluetooth controller (Model 1914, with the Share button).

## Architecture

```text
Xbox Series controller
        │ Bluetooth LE / HID (paired by Android)
        ▼
Android bridge app
        │ Bluetooth Classic RFCOMM (SPP)
        ▼
Nokia E72 J2ME tester
```

The Nokia E72 supports Bluetooth Classic but not Bluetooth Low Energy. The Android phone therefore acts as the BLE-capable controller host and forwards normalized input events to the Nokia over an RFCOMM serial connection.

## Modules

- `android-bridge/` — Android application. Receives controller key/axis events exposed by Android's input system and forwards them over RFCOMM.
- `nokia-j2me/` — Java ME application for the E72. Connects to the bridge, parses input packets, and displays live controller state.
- `protocol/` — versioned wire protocol shared by both applications.
- `docs/` — pairing, testing, compatibility, and build notes.

## Important compatibility note

The Xbox Series controller must first be paired with Android in Android Bluetooth settings. Android must expose it as a game controller/input device. The bridge does not attempt to implement Microsoft's controller BLE HID/GATT protocol itself.

The Share button is controller/firmware/Android dependent: Android may expose it as a key event, map it to a system action, or suppress it. The tester will report it if the OS delivers it; this must be verified on the actual controller and Android version.

## Development status

- [x] Repository and protocol architecture
- [ ] Android controller input receiver
- [ ] Android RFCOMM forwarding server
- [ ] Nokia E72 JSR-82 client and tester UI
- [ ] Nokia 2700 Classic compatibility pass
- [ ] End-to-end hardware testing

## Build targets

- Android: Android Studio / Gradle, Kotlin.
- Nokia: Java ME SDK or compatible J2ME toolchain; MIDP 2.0 and CLDC 1.1 where supported.

No online account or internet connection is required for gameplay. The bridge is local Bluetooth only.
