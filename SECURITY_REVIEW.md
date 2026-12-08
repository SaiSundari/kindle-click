# Security review

## Scope and method

Reviewed the pinned upstream source before adaptation and the resulting focused application, including manifests, runtime permission flow, BLE GATT lifecycle and callbacks, preferences, logs, WakeLock and MediaSession lifecycle, dependencies, network access, and repository contents. This is a source-level review; it is not a penetration test or hardware certification.

## Findings addressed

| Severity | Finding | Remediation / status |
|---|---|---|
| Medium | Android backup was enabled while preferences stored a Kindle Bluetooth address and GATT handles. | Disabled backup and supplied both legacy full-backup and Android 12+ extraction rules excluding app data. |
| Low | Bluetooth scan permission was declared/requested although the focused remote advertises as a peripheral and has no scan call path. | Removed `BLUETOOTH_SCAN` from app and library manifests and runtime request. Retained legacy Bluetooth permissions through API 30 and runtime CONNECT/ADVERTISE permissions on API 31+. |
| Low | BLE and keyboard paths logged Bluetooth addresses or report/write payload bytes. | Removed address and payload logging. Operational logs retain state/status codes only. |
| Low | The Android manifest did not explicitly disable cleartext traffic. | No INTERNET permission, network client, analytics, or telemetry is present; therefore the app has no app-level network path. |
| Low | The upstream sample exposed generic HID demo screens not needed by this application. | Removed those activities and library peripheral implementations from the packaged project. The only exported app activity is the launcher; internal app components remain unexported. |
| Informational | AndroidX ProfileInstaller contributes an exported receiver to the merged manifest. | The receiver requires `android.permission.DUMP`, a signature/system permission. AndroidX Startup provider is not exported. No application-defined static receivers, services, or providers are exported. |
| Informational | Cleartext traffic policy is not needed for API 21–22, where the manifest attribute is unavailable. | No INTERNET permission, network client, analytics, or telemetry exists in this app; removed the version-limited attribute. |

## Reviewed controls

- Bluetooth permissions are limited to BLE peripheral operation. The only exported activity is the launcher. A dynamic receiver listens for protected system broadcasts used for battery, Bluetooth, screen, and user-present state; it is unregistered in `onDestroy`.
- Pairing address and handle preferences remain private app data. Backup is disabled and extraction rules exclude data. These values are not credentials, but they can identify a paired device.
- `HidPeripheral` owns the GATT server and advertising lifecycle; the Activity stops the peripheral on teardown and Bluetooth-off. No protocol fields or device addresses are written to logs after adaptation. Physical lifecycle behavior still needs device testing.
- Screen-off key handling uses a partial WakeLock acquired with a five-second timeout and releases any held lock during teardown. The MediaSession and call-mode watcher are released in `ScreenOffVolumeKeys.release()`.
- Direct dependencies and build tools use fixed versions. Gradle dependency locking is enabled; generated lockfiles are committed when dependency resolution is available.
- No secrets, credentials, network permission, analytics, or telemetry are intentionally included. Local SDK configuration, Gradle outputs, APKs, and signing files are ignored.

## Remaining risks

- Android OEMs vary in whether screen-off media-session volume events reach the app, especially around calls, alarms, and other media sessions. This needs physical-phone testing.
- BLE HID pairing, Kindle reconnection, battery report, brightness, sleep, and handle behavior require a supported Kindle and BLE-peripheral phone to verify end to end.
- The BLE stack relies on Android framework behavior and OS-managed pairing. This review does not assess Android platform vulnerabilities or the security of a paired Kindle.

## Verification status

Build, lint, unit-test, dependency, and merged-manifest results are recorded in `TESTING.md`. No hardware verification was possible in this session.
