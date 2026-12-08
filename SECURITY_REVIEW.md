# Security review

## Scope and method

Reviewed the pinned upstream source before adaptation and the resulting focused application, including manifests, runtime permission flow, BLE GATT lifecycle and callbacks, preferences, logs, WakeLock and MediaSession lifecycle, dependencies, network access, and repository contents. This is a source-level review; it is not a penetration test or hardware certification.

The fresh-pairing state and upstream identity comparison are documented in [PAIRING_INVESTIGATION.md](PAIRING_INVESTIGATION.md). Android OS-level bonds are separate from app-private preferences and cannot be deleted through a supported app API here.

## Findings addressed

| Severity | Finding | Remediation / status |
|---|---|---|
| Medium | Android backup was enabled while preferences stored a Kindle Bluetooth address and GATT handles. | Disabled backup and supplied both legacy full-backup and Android 12+ extraction rules excluding app data. |
| Low | Bluetooth scan permission was declared/requested although the focused remote advertises as a peripheral and has no scan call path. | Removed `BLUETOOTH_SCAN` from app and library manifests and runtime request. Retained legacy Bluetooth permissions through API 30 and runtime CONNECT/ADVERTISE permissions on API 31+. |
| Low | BLE and keyboard paths logged Bluetooth addresses or report/write payload bytes. | Removed address and payload logging. Operational logs retain state/status codes only. |
| Medium | GATT read/write callbacks could return success for malformed offsets, writes, and unsupported descriptors; CCCD disable did not clear per-Central notification state. | Added offset and payload validation, rejected prepared writes, restricted CCCD to notification enable/disable on the two notify characteristics, returned errors for unsupported descriptors/requests, and tracked subscriptions per device and characteristic. Disconnect and stop clear subscriptions. |
| Low | Queued page reports could cross a disconnect/re-subscribe boundary, and handler work could outlive peripheral shutdown. | Snapshot intended Central recipients when reports are queued and filter against current subscriptions at delivery. Make stop terminal for the queue, subscription registry, and peripheral task gate; remove handler callbacks and guard battery/page-resend work. Serialize disconnect cancellation with GATT server teardown on the main handler. |
| Low | The upstream sample exposed generic HID demo screens not needed by this application. | Removed those activities and library peripheral implementations. Kindle Click is the only user-facing feature. |
| Low | AppCompat transitively added AndroidX ProfileInstaller's exported receiver to the merged manifest. | Excluded ProfileInstaller, an optional startup optimization. Only the launcher activity is exported; the remaining AndroidX Startup provider is not exported. |

## Reviewed controls

- Bluetooth permissions are limited to BLE peripheral operation. The only exported component is the launcher activity. A dynamic receiver listens for system broadcasts used for battery, Bluetooth, screen, and user-present state; it is unregistered in `onDestroy`.
- Pairing address and handle preferences remain private app data. Backup is disabled and extraction rules exclude data. These values are not credentials, but they can identify a paired device.
- Fresh enrollment is gated on an explicit user action, a newly observed bond transition, and HID input subscription. Only the enrolled Central is allowed on later starts; old Activity preference keys are not migrated. The app cannot erase an OS-managed bond, so users are directed to forget the peer in Android and Kindle settings.
- `HidPeripheral` owns the GATT server and advertising lifecycle; the Activity stops the peripheral on teardown and Bluetooth-off. Prepared writes and indications are deliberately unsupported; notification mode, supported CCCDs, offsets, and single-byte HID mode/control writes are validated. Diagnostic logs retain operational notification and advertising failures; removed debug protocol traces contained GATT UUIDs, adapter capabilities, state codes, and device name, but no addresses, pairing material, HID report bytes, or characteristic values.
- Callback write validation is shared with `GattRequestProcessor`, whose JVM tests verify input decisions and Android ATT status mapping. Descriptor ownership is checked by identity against the characteristic's descriptor; subscriptions remain keyed by Central address and characteristic UUID. The report queue captures recipients at enqueue time so a later subscriber does not receive an earlier queued report. The callback adapter itself and Binder/thread races are not exercised by these JVM tests.
- Disconnect callback work no longer calls `BluetoothGattServer.cancelConnection` directly from the Binder callback thread. It posts the server call to the main Handler and checks the terminal task gate and server reference there, serializing it with teardown/close. Queued notification and callback work checks the same stop gate. This was a concrete close/use race found in source review; Android runtime race behavior remains unverified.
- The editable Bluetooth name change from `ace278a1ad1c16fc57dbe02b6a0455c3a6779f52` was reverted. The earlier advertising and Model Number setup are restored without changing the phone's global Bluetooth name or adding permissions/APIs.
- The Activity receiver remains exported because Bluetooth adapter state can be sent by the privileged Bluetooth app, which a non-exported receiver may miss. Its four actions (`ACTION_BATTERY_CHANGED`, screen on/off, user present, Bluetooth state changed) are protected system broadcasts. It is dynamically registered and unregistered with the Activity.
- Screen-off key handling uses a partial WakeLock acquired with a five-second timeout and releases any held lock during teardown. The MediaSession and call-mode watcher are released in `ScreenOffVolumeKeys.release()`.
- Direct dependencies and build tools use fixed versions. Gradle dependency locking is enabled; generated lockfiles are committed when dependency resolution is available.
- No secrets, credentials, network permission, analytics, or telemetry are intentionally included. The build does not read local release signing credentials. Local SDK configuration, Gradle outputs, and APKs are ignored.

## Investigated and not treated as vulnerabilities

- The earlier GATT debug traces showed service/characteristic UUIDs, status codes, and adapter state, not Bluetooth addresses, pairing values, report bytes, or user data. They were removed to reduce routine release logging; operational failures remain logged.
- The dynamic receiver is exported, but it accepts only protected platform actions. AOSP marks Bluetooth adapter state as a protected broadcast; AndroidX guidance warns that a non-exported receiver may miss broadcasts from privileged Bluetooth apps. No arbitrary custom action or app data is accepted.

## Remaining risks

- Android OEMs vary in whether screen-off media-session volume events reach the app, especially around calls, alarms, and other media sessions. This needs physical-phone testing.
- Immediate call-mode changes are observed with `AudioManager.OnModeChangedListener` on API 31+. On API 21–30, the session checks mode when the next volume event arrives, then deactivates or routes that event to the call stream; the transition behavior, especially while ringing, needs device verification.
- GATT request validation and subscription tracking have unit coverage through callback-shared framework-independent seams. Android's Binder callback ordering, actual ATT status delivery, advertising payload/name, Model Number reads, and behavior with more than one real Central still require instrumentation or device testing.
- BLE HID pairing, Kindle reconnection, battery report, brightness, sleep, and handle behavior require a supported Kindle and BLE-peripheral phone to verify end to end.
- The BLE stack relies on Android framework behavior and OS-managed pairing. This review does not assess Android platform vulnerabilities or the security of a paired Kindle.

## Verification status

Build, lint, unit-test, dependency, and merged-manifest results are recorded in `TESTING.md`. No hardware verification was possible in this session.
