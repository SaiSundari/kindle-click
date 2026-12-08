package com.saisundari.matchakindle;

import java.nio.charset.StandardCharsets;

/** Validation for the BLE local name, limited to a safe 20-byte advertising name. */
final class BluetoothDeviceName {
    static final int MAX_UTF8_BYTES = 20;

    private BluetoothDeviceName() { }

    static String normalize(final String value) {
        return value == null ? "" : value.trim();
    }

    static boolean isValid(final String value) {
        final String normalized = normalize(value);
        return !normalized.isEmpty()
                && normalized.getBytes(StandardCharsets.UTF_8).length <= MAX_UTF8_BYTES;
    }
}
