# Testing and verification

## Build and automated checks

Environment: macOS arm64, Oracle JDK 17.0.11, Android SDK Platform 35 / Build Tools 35.0.1, pinned Gradle 9.6.0 and Android Gradle Plugin 9.4.1.

Command run from the project root:

```sh
./gradlew --no-daemon assembleDebug testDebugUnitTest :lib:testDebugUnitTest lint
```

Result: **BUILD SUCCESSFUL**. The debug APK was generated at `app/build/outputs/apk/debug/app-debug.apk`. Fourteen unit tests passed: six app tests and eight BLE-library tests, with zero failures. App and library lint completed with zero errors; reports show five app warnings and two library warnings. Gradle also reports inherited deprecated Android Gradle Plugin compatibility properties. The library's JUnit 4.13.2 dependency is test-only and locked; it does not enter the app runtime.

Dependency resolution was inspected with `:app:dependencies --configuration debugRuntimeClasspath`. Gradle dependency locking is enabled and app/library lockfiles are committed. SHA-256 artifact verification metadata is in `gradle/verification-metadata.xml`; the wrapper distribution SHA-256 is also pinned in `gradle/wrapper/gradle-wrapper.properties`. On 2026-12-08, all 47 locked runtime artifacts were queried against OSV; no matching advisories were returned. This check is advisory-database matching, not a full code audit or guarantee that no vulnerability exists.

The merged debug manifest and APK metadata were inspected. The package is `com.saisundari.matchakindle`, min SDK 21, target SDK 35. App permissions are legacy Bluetooth / Bluetooth Admin through API 30, Bluetooth Connect, Bluetooth Advertise, and Wake Lock. The manifest has backup disabled and private-data backup/extraction rules. ProfileInstaller is excluded; the launcher is the only exported component, and the AndroidX Startup provider is not exported. The project build does not read local release signing credentials. The Activity's dynamic receiver is exported to reliably receive the protected Bluetooth adapter state broadcast from the privileged Bluetooth app; the other registered actions are protected system broadcasts.

## Source and behavior checks

- Confirmed the app launcher, on-screen controls, foreground volume handler, and screen-off media-session callback all route through the shared mapping: volume UP → next page; volume DOWN → previous page.
- Added framework-independent tests for Bluetooth name validation, malformed read offsets and attribute lengths, CCCD enable/disable/indication/prepared-write values, protocol mode/control-point byte validation, per-characteristic and multi-Central subscription state, stale-recipient filtering, disconnect/teardown cleanup, and invalidation of queued screen-off volume events. The existing two mapping tests remain. Total: 14 passed, 0 failed.
- BLE callbacks now reject unsupported prepared writes and malformed values, derive CCCD read values per Central, validate descriptor ownership, and only notify current subscribers. Stop invalidates queued reports and delayed work. These unit tests exercise helper rules/state; they do not emulate Android GATT callbacks.
- Reviewed screen-off media-session state, call-mode handling, timed 5-second WakeLock, teardown, BLE advertising restart on Bluetooth restoration, and report resend-on-reconnect flow.
- Scanned app/library sources for report-byte/address logging, network permission/calls, and embedded secret patterns. No sensitive log output, Internet permission, telemetry, or credentials were found.

## Not verified on physical hardware

No Android phone/emulator or Kindle was available in this session. BLE pairing and reconnection, multiple-Central callback ordering, CCCD responses on Android stacks, Android-version/OEM screen-off volume routing, call/ringing transitions (especially API 21–30), live page turns, battery display, front-light adjustments, sleep, and behavior after Bluetooth reconnect still require testing on a compatible phone and Kindle. A successful build does not establish hardware compatibility.
