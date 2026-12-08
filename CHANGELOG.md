# Changelog

## Focused engineering follow-up

- Add an explicit fresh-pairing setup: do not advertise on first launch until requested, enroll only after a new bond transition plus HID input subscription, allow later reconnections only to the enrolled Central, and report cancellation, disconnect, and timeout.
- Move app settings to a new dedicated private preference file with no migration from the old address/handle keys; document that system Bluetooth bonds must be forgotten manually.
- Name generated APK outputs with the app label and variant.
- Revert the editable Bluetooth name UI, preference, validation, and documentation; restore the pre-feature advertising and Device Information Service Model Number behavior.
- Validate GATT read offsets, supported characteristic/descriptor ownership, CCCD values, and HID single-byte writes; reject unsupported prepared writes and indications instead of acknowledging them.
- Track notification subscriptions per Central and characteristic, remove them on disable/disconnect/stop, and deliver queued input reports only to Centrals subscribed when each report was queued and still subscribed at delivery.
- Guard battery and delayed page-key tasks against teardown; serialize disconnect cancellation with GATT server close to avoid using a closed server.
- Add callback-shared GATT request/status tests, report-queue recipient tests, and stop-gate tests. These JVM tests do not invoke Android Binder callbacks.
- Serialize service-registration callbacks and invalidate pending screen-off volume events across pause/resume and teardown.
- Remove verbose BLE protocol debug logs while retaining operational advertising and notification errors.
- Add unit coverage for request rules, subscription state, page mapping, and stale volume event invalidation.
- Keep the exported dynamic receiver because Android documents that non-exported receivers can miss broadcasts from privileged apps; the receiver listens only to protected system actions.

## Sai's Matcha Kindle (initial independent adaptation)

Based on Open Kindle Click Android commit `f0c27cab9b3769e5a8f2aff011c282816da955ad`.

- Created independent application ID `com.saisundari.matchakindle`, app label, and BLE device name.
- Removed generic mouse, keyboard, and joystick sample screens while retaining the Kindle BLE HID peripheral.
- Corrected volume mapping: UP → next page; DOWN → previous page, for both foreground and screen-off media-session input.
- Preserved pairing, reconnection, battery reporting, brightness, sleep, and screen-off volume handling.
- Disabled application backup and explicitly excluded private pairing state from backup and device transfer.
- Removed the unused Bluetooth scan permission and its runtime request.
- Removed logs containing Bluetooth addresses and HID/report payload values.
- Added a shared volume mapping function and unit tests, and wrote project documentation.
