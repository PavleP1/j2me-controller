# Nokia J2ME Controller Tester

## Requirements

- MIDP 2.0
- CLDC 1.1
- JSR-82 Bluetooth API
- A phone with Bluetooth Classic and Java ME Bluetooth permissions (initial target: Nokia E72)

## Source

`src/com/pavlep1/j2mecontroller/ControllerTester.java`

MIDlet class: `com.pavlep1.j2mecontroller.ControllerTester`

Use `MANIFEST.MF` when packaging the JAR. Your Java ME toolchain must include the JSR-82 API classes at compile time. The Bluetooth client permission must be granted by the phone when prompted.

## Test

1. Install and launch the Android app.
2. Pair the Xbox controller with Android in Android Bluetooth settings.
3. In the Android bridge, tap **Start Bluetooth server** and approve discoverability.
4. On the Nokia, launch Controller Tester and press **Search**.
5. Approve Bluetooth discovery/connection prompts.
6. Move sticks and press buttons; the tester displays live axes and button bits.

The first build is a hardware-test implementation. Compile it with the exact Nokia/Java ME SDK you use for the E72; no device build or physical-phone test has yet been completed.
