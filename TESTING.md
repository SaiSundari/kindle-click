# Testing and verification

## Build and automated checks

Environment: macOS arm64, Oracle JDK 17.0.11, Android SDK Platform 35 / Build Tools 35.0.1, pinned Gradle 9.6.0 and Android Gradle Plugin 9.4.1.

Command run from the project root:

```sh
./gradlew --no-daemon assembleDebug testDebugUnitTest :lib:testDebugUnitTest lint
```

The app build names APKs with the product label and variant (for example, `Sai's Matcha Kindle-debug.apk`).

Result on 2026-12-08: **BUILD SUCCESSFUL**. The debug APK is generated at `app/build/outputs/apk/debug/Sai's Matcha Kindle-debug.apk`. Twenty-eight JVM unit tests pass: eleven app tests and seventeen BLE-library tests, with zero failures or skips. App and library lint completed with zero errors; reports show five app warnings and two library warnings. The warnings are newer target/API/dependency suggestions; Gradle also reports inherited deprecated Android Gradle Plugin compatibility properties. The library's JUnit 4.13.2 dependency is test-only and locked; it does not enter the app runtime.

Dependency resolution was inspected with `:app:dependencies --configuration debugRuntimeClasspath`. Gradle dependency locking is enabled and app/library lockfiles are committed. SHA-256 artifact verification metadata is in `gradle/verification-metadata.xml`; the wrapper distribution SHA-256 is also pinned in `gradle/wrapper/gradle-wrapper.properties`. On 2026-12-08, all 47 locked runtime artifacts were queried against OSV; no matching advisories were returned. This check is advisory-database matching, not a full code audit or guarantee that no vulnerability exists.

The merged debug manifest and APK metadata were inspected. The package is `com.saisundari.matchakindle`, min SDK 21, target SDK 35. App permissions are legacy Bluetooth / Bluetooth Admin through API 30, Bluetooth Connect, Bluetooth Advertise, and Wake Lock. The manifest has backup disabled and private-data backup/extraction rules. ProfileInstaller is excluded; the launcher is the only exported component, and the AndroidX Startup provider is not exported. The project build does not read local release signing credentials. The Activity's dynamic receiver is exported to reliably receive the protected Bluetooth adapter state broadcast from the privileged Bluetooth app; the other registered actions are protected system broadcasts.

## Source and behavior checks

- Confirmed the app launcher, on-screen controls, foreground volume handler, and screen-off media-session callback all route through the shared mapping: volume UP → next page; volume DOWN → previous page.
- Added JVM tests for first launch without an enrolled Central, rejection of pre-existing bonds, new bond plus HID subscription enrollment, approved-address-only reconnection, canceled pairing/reset, timeout/disconnect state reset, private preference namespace isolation, malformed addresses and GATT handle snapshots, malformed read offsets and attribute lengths, callback-shared characteristic write decisions and ATT status mapping, CCCD enable/disable/indication/prepared-write/ownership/UUID cases, per-Central subscription state, queue-recipient snapshots, disconnect/teardown filtering, task-stop gating, and invalidation of queued screen-off volume events. The existing two page-mapping tests remain. Total: 30 passed, 0 failed, 0 skipped.
- Characteristic and descriptor callback adapters call `GattRequestProcessor` for validation/status decisions; tests exercise that same processor and response mapping. `InputReportQueue`, `SubscriptionRegistry`, and `PeripheralTaskGate` are tested directly. These are JVM seam tests; they do **not** instantiate Android `BluetoothGattServerCallback`, deliver Binder callbacks, or prove that Android sends the ATT responses over radio. The current project has no Robolectric or instrumentation setup for a usable GATT server callback harness.
- Source review confirms disconnect removes that address's subscriptions; the report queue snapshots recipients at enqueue time and filters them against current subscriptions before notification; teardown terminally stops the queue/registry, invalidates scheduled work, and closes the GATT server on the Handler. Battery notification and page-key resend runnables check the stopped gate, and Handler callbacks are removed during shutdown. These lifecycle conclusions are source-level review plus unit-tested seams, not an Android callback race test.
- The editable Bluetooth device-name feature introduced by commit `ace278a1ad1c16fc57dbe02b6a0455c3a6779f52` was reverted. The pre-feature advertising path (Android system Bluetooth name in advertising/scan response) and Device Information Service Model Number setup are restored. The phone's global Bluetooth name is not changed. No physical BLE advertising packet or Model Number read was captured during this review.
- Fresh pairing now starts only after explicit user confirmation. The new preference file has dedicated namespaced keys and does not read/migrate the old Activity preference file. The callback policy accepts only a newly observed bond transition plus input-report subscription for initial enrollment, and later reconnects only to that enrolled Central. Android/Kindle system bonds are not removed by the app. See `PAIRING_INVESTIGATION.md` for root cause, state/key inventory, limitations, and the physical acceptance checklist.
- Reviewed screen-off media-session state, call-mode handling, timed 5-second WakeLock, teardown, BLE advertising restart on Bluetooth restoration, and report resend-on-reconnect flow.
- Scanned app/library sources for report-byte/address logging, network permission/calls, and embedded secret patterns. No sensitive log output, Internet permission, telemetry, or credentials were found.

## Not verified on physical hardware

No Android phone/emulator or Kindle was available in this session. BLE pairing and reconnection, pairing cancellation on real bond broadcasts, advertising name as seen by scanners, Device Information Service Model Number read, multiple-Central callback ordering, CCCD ATT responses on Android stacks, Android-version/OEM screen-off volume routing, call/ringing transitions (especially API 21–30), live page turns, battery display, front-light adjustments, sleep, and behavior after Bluetooth reconnect still require testing on a compatible phone and Kindle. A successful build does not establish hardware compatibility.

### Physical acceptance checklist

1. On the Kindle, forget any `Sai's Matcha Kindle` or `Kindle Click` entry. In Android Bluetooth settings, forget the Kindle if it is listed.
2. Launch the app; confirm it shows pairing setup and does not connect/advertise before explicit confirmation.
3. Open setup, inspect its phone settings shortcut/instructions, confirm start, and choose the peripheral as listed by the phone's Bluetooth name on the Kindle. Confirm that the pairing code appears and can be accepted on both devices.
4. Verify the remote reports connected and test next/previous on-screen, volume UP/DOWN screen-on and screen-off, brightness, sleep, and battery reporting.
5. Close/reopen the app and verify only the enrolled Kindle reconnects. Attempt another bonded Central and confirm it is rejected.
6. Start pairing a new Kindle without removing the old bond; verify the app rejects the pre-bonded connection with actionable guidance. Then remove the bond on both devices and verify a new bond transition permits enrollment.
7. Cancel pairing and verify no address is saved; restart setup and complete it.
8. Inspect a BLE scanner's local name and read Device Information Model Number. The scanner name may be the phone's global Bluetooth name; the app deliberately does not change that system setting.
