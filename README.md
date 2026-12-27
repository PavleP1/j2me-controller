# J2ME Controller Bridge

Cross-platform local Bluetooth controller bridge for Nokia Java ME phones, starting with the Nokia E72. The Android phone receives a paired gamepad through Android's input system and forwards its state to the Nokia over Bluetooth Classic RFCOMM/SPP.

## Architecture

```text
Xbox Series controller
        | Bluetooth (paired in Android settings)
        v
Android bridge app
        | Bluetooth Classic RFCOMM / SPP
        v
Nokia E72 J2ME controller tester
```

The Android app does not implement the controller's BLE protocol. Pair the controller with Android first; Android must expose it as a gamepad/input device. The Share button is OS- and firmware-dependent and must be verified on the actual phone.

## Repository layout

- `android/` — Kotlin Android app; foreground RFCOMM server and live input diagnostics.
- `j2me/` — MIDP 2.0 / CLDC 1.1 tester for phones with JSR-82 Bluetooth APIs.
- `protocol/PROTOCOL.md` — version 1 wire protocol and button/axis mapping.

## Android build

Open the repository root in Android Studio and let Gradle sync. Run the `android` application module on an Android 6.0+ device. On Android 12+, grant the requested Nearby devices/Bluetooth permissions. Pair the Xbox controller in Android settings, open the app, and tap **Start Bluetooth server**. Keep the app in the foreground while testing.

The Android app advertises the Serial Port Profile service named **J2ME Controller Bridge** with the standard SPP UUID. The Nokia searches nearby devices for that service.

## Nokia build

Compile `j2me/src/com/pavlep1/j2mecontroller/ControllerTester.java` with a Java ME toolchain providing MIDP 2.0, CLDC 1.1, and JSR-82 (Bluetooth API). Package it as a MIDlet with the MIDlet class `com.pavlep1.j2mecontroller.ControllerTester`. On the E72, allow Bluetooth discovery and connection when prompted, start the Android server first, then press **Search** in the MIDlet.

JSR-82 availability and permission prompts vary by phone firmware. This source is a first hardware-test implementation; it has not yet been verified on a physical E72 or built against a specific Nokia SDK.

## Protocol

See [protocol/PROTOCOL.md](protocol/PROTOCOL.md). Android sends complete controller snapshots at 20 Hz. Stick axes use -1000..1000 and triggers use 0..1000. The Nokia tester shows the live state and has a second information page.

## Current status

- [x] Shared protocol definition
- [x] Android project and RFCOMM server source
- [x] Android gamepad key/axis diagnostics
- [x] Nokia JSR-82 discovery/client/tester source
- [ ] Android build verification
- [ ] Nokia SDK compilation and physical E72 test
- [ ] Share button verification
- [ ] Nokia 2700 Classic compatibility pass

No cloud service or internet connection is used for the Bluetooth bridge.
