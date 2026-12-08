# Bluetooth pairing investigation

## Repository identity and comparison

- App namespace and `applicationId`: `com.saisundari.matchakindle` in `app/build.gradle`.
- Library namespace: `jp.kshoji.blehid` in `lib/build.gradle`.
- The upstream [Open Kindle Click Android](https://github.com/zuyan9/Open-Kindle-Click-Android) currently uses app namespace `jp.kshoji.blehid.sample` and application ID `io.github.zuyan9.openkindleclick`. Android therefore does not install this app as an update over that upstream application.
- This project declares no release signing key. A debug APK is signed by the local Android debug key; the repository cannot establish which key was used for an APK distributed elsewhere.
- The app manifest disables backup and excludes app-private data from both legacy backup and Android 12+ cloud/device transfer rules.
- Code references: `app/build.gradle:7-15` (namespace/application ID/build type), `app/src/main/AndroidManifest.xml:3-19` (permissions, launcher label, backup), `app/src/main/res/xml/backup_rules.xml` and `data_extraction_rules.xml`.

## State found before the workflow change

`KindleClickActivity` used Activity-private preferences (`KindleClickActivity.xml`) with these values:

| Key | Value | Use |
|---|---|---|
| `kindleAddress` | Kindle Central Bluetooth address | Read only to choose which currently connected Central to show as connected; written after an input-report subscription. |
| `kindleHandles` | Input report and battery characteristic handles | Compared with the phone's current local GATT handles to show a stale-layout warning; not used to connect. |
| `phoneBattery` | Boolean | Chooses phone battery vs fixed battery reporting. |
| `batteryLevel` | Integer | Fixed battery value. |

The app had no migration/copy code. Search of the whole app and library found no `connectGatt()` or `createBond()` calls and no saved-address connection path. `HidPeripheral` advertises a GATT HID peripheral; the Kindle is the BLE Central. The OS/Kindle Central can reconnect to a bond/peer it remembers. The app accepts a bonded Central and holds its GATT link, so an existing system bond can result in a connection without another pairing prompt.

Code references before this change: `KindleClickActivity.java` stored/wrote the address in `onSubscribed`, read both fields in `updateStatus`, and used the address in `isKindleConnected`; `HidPeripheral.java` included the adapter name in advertising and accepted an already bonded Central in `onConnectionStateChange`. The application did not call `connectGatt` or `createBond`.

The saved address and handles were app-private, but their presence did not establish or initiate an OS bond. They could affect the displayed connected status and stale-layout warning. The application ID differs from upstream, so upstream app-private preferences are not shared by Android. The previous app's own old preference values are also not imported by the new preference namespace now used below.

## Identity and advertised name

- Launcher label: `Sai's Matcha Kindle` (`app/src/main/res/values/strings.xml`).
- Device Information Service Model Number: set to the same app label through `HidPeripheral.setDeviceName()`.
- BLE advertising local name: `HidPeripheral` uses `AdvertiseData.Builder.setIncludeDeviceName(true)`. Android supplies this from the phone's system Bluetooth name; it is not independently set by the app. The local name may be placed in the scan response when the primary advertising packet is full.
- HID PnP ID and HID service/report identity remain the Kindle Click identity for protocol compatibility.

An ordinary app cannot set an independent BLE local advertising name through this advertising API. Changing the adapter name would change the phone's global Bluetooth name, which this app does not do. Therefore a scanner may show the phone's Bluetooth name even though the launcher and Model Number say `Sai's Matcha Kindle`. This behavior is distinct from the upstream app ID or saved preferences.

## Root-cause analysis and platform limit

The repository supports a code-level finding: the old saved address was only for status display and did not trigger reconnection. The pairing prompt is controlled by Android's system bond state and the Kindle's remembered Central state, independently of this app's preferences, application ID, or launcher label. That is the likely reason a reconnect did not prompt for pairing again. The source alone cannot determine which device retained the bond in this specific case; that requires inspecting the phone and Kindle.

An app with ordinary Bluetooth permissions cannot reliably distinguish a bond created by an earlier app from one just created by the current setup if it only observes `BOND_BONDED`, and it cannot silently erase the OS-managed bond. This implementation requires the user to remove the old peer on both devices, explicitly arm setup, observe a new `BOND_BONDING` → `BOND_BONDED` transition, and see the Kindle subscribe before saving that address. A pre-bonded Central is rejected during setup. This is the strongest practical source-level check, but fresh pairing still requires physical acceptance testing.

## New workflow

The app now uses `sais_matcha_kindle_private` with namespaced keys. No old pairing preference is migrated. On first launch, it does not advertise until the user opens **Pair Kindle** and confirms removal of old pairings. Setup provides a shortcut to Android Bluetooth settings and instructions to forget the remote on the Kindle. Pairing times out after two minutes; a disconnect or canceled bond is reported so setup can be retried. The app enrolls only a Central that completes a new bond transition and subscribes to input reports. Later launches may reconnect to that enrolled address only while Android still reports it bonded. Other Centrals and stale addresses are rejected. Starting a new pairing explicitly clears the prior enrollment.

Saved GATT handles are only a diagnostic snapshot, not a connection credential or handle lookup. Missing snapshots are allowed; malformed snapshots are treated as changed and shown as a stale-layout warning. The Android Central/Kindle controls service discovery and cache invalidation; when the phone's local handles move, the UI directs the user to reconnect or restart Bluetooth on the Kindle rather than trusting the old snapshot.

## Security and verification limits

The app retains only the approved Central address, its last handle snapshot, and existing battery preferences in private app data. Backup and transfer remain disabled. It adds no Bluetooth scan/location permission, no background service, no hidden bond-deletion API, no telemetry, and no network access. Bluetooth address and report payloads are not logged.

Automated tests cover the pairing state policy and handle-snapshot validation. They do not exercise framework broadcasts, Android's pairing dialog, BLE advertising packets, actual phone bond storage, or Kindle service-cache behavior. See `TESTING.md` for build results and the physical-device checklist.
