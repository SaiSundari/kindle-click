# Sai's Matcha Kindle

An independent Android BLE HID remote for Kindle e-readers that support the Kindle Click accessory. **Kindle Click remote control is the app's only feature**: it sends page-turn, front-light, sleep, and battery reports directly over Bluetooth Low Energy. It does not include general-purpose mouse, keyboard, or joystick modes.

## Features

- Pair the phone as a Kindle Click BLE HID peripheral.
- On-screen **Next page** and **Previous page** controls.
- **Volume UP advances** and **Volume DOWN goes back**, with the screen on and through Android's media-session volume routing while the screen is off (device and Android-version support varies).
- Front-light up/down buttons; hold **Sleep** to send the Kindle power key.
- Report phone battery or choose a fixed battery level.
- Restarts the BLE peripheral after Bluetooth is toggled and retains Kindle connection state needed to diagnose reconnection.
- Uses no Internet permission, analytics, or telemetry. Only the launcher activity is exported; optional profile-installation components are excluded.

## Pairing and controls

1. Install and open Sai's Matcha Kindle on an Android phone that supports BLE peripheral mode.
2. Grant the requested Bluetooth permissions and enable Bluetooth.
3. Choose **Pair Kindle** and follow the instructions to forget any old pairing on both devices. Then confirm pairing on the Kindle and phone. Setup times out after two minutes. Android may retain OS-level bonds separately; the app cannot erase them.
4. On the Kindle, select the remote listed using the phone's Bluetooth name. The app cannot set a separate BLE advertising name without changing the phone's global Bluetooth name.
5. Tap **Next page** or **Previous page**. Volume UP advances and volume DOWN goes back. Hold **Sleep** to put an awake Kindle to sleep.

The phone's BLE peripheral capability is required. The app supports Android API 21 and later, subject to device BLE peripheral support and platform-specific background volume-key behavior. Screen-off operation requires the remote screen to be open when the phone sleeps. Some phones reclaim volume keys after calls or other media sessions; see the status text and reconnect the Kindle if it reports a stale link.

## Build

Requirements: JDK 17, Android SDK Platform 35, and the Android SDK build tools installed. The checked-in wrapper pins Gradle 9.6.0 and the project pins Android Gradle Plugin 9.4.1.

```sh
./gradlew --no-daemon assembleDebug testDebugUnitTest lint
```

The debug APK is written to `app/build/outputs/apk/debug/Sai's Matcha Kindle-debug.apk`. No release signing key is read from the project or included.

See [TESTING.md](TESTING.md) for the latest observed test/build/lint results and the Android phone and Kindle checks that remain. Automated JVM tests do not emulate Android BLE GATT callbacks or establish physical-device compatibility.

The first pairing requires an explicit setup action. See [PAIRING_INVESTIGATION.md](PAIRING_INVESTIGATION.md) for the old-bond limitation, setup steps, app identity, and Bluetooth advertised-name behavior.

## Upstream source and license

This application adapts selected files from [Open Kindle Click Android](https://github.com/zuyan9/Open-Kindle-Click-Android), pinned to commit `f0c27cab9b3769e5a8f2aff011c282816da955ad`. It retains the upstream Apache License 2.0 and attribution; see [LICENSE](LICENSE) and [NOTICE](NOTICE). The generic mouse, keyboard, and joystick demo screens were removed. The application identity, launcher, permissions, backup rules, logging, and volume-key mapping were adapted for this focused remote.

Sai's Matcha Kindle is an independent project. It is not affiliated with, endorsed by, or sponsored by Amazon.com, Inc. **Kindle** is a trademark of Amazon.com, Inc. or its affiliates.

## Related upstream references

The fork's README also references these related Kindle Click implementations, preserved here for attribution and context:

- [Flipper Zero Kindle Click](https://github.com/zuyan9/Flipper-Zero-Kindle-Click)
- [Open Kindle Click ESP32-C6](https://github.com/zuyan9/Open-Kindle-Click-ESP32-C6)
- [Open Kindle Click nRF52840](https://github.com/zuyan9/Open-Kindle-Click-nRF52840)

The fork's later README notes that the Kindle sleep-timer issue reported by older firmware was fixed in firmware 5.20.1.0.2. Hardware behavior remains firmware-specific and should be checked on the target Kindle.
