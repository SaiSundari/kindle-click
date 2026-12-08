# Changelog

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
