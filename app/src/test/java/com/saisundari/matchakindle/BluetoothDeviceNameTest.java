package com.saisundari.matchakindle;

import org.junit.Test;
import static org.junit.Assert.*;

public final class BluetoothDeviceNameTest {
    @Test public void acceptsDefaultAndTrimsWhitespace() {
        assertTrue(BluetoothDeviceName.isValid("Sai's Matcha Kindle"));
        assertEquals("Kindle Click", BluetoothDeviceName.normalize("  Kindle Click  "));
    }

    @Test public void rejectsBlankAndNamesOverTwentyUtf8Bytes() {
        assertFalse(BluetoothDeviceName.isValid("   "));
        assertFalse(BluetoothDeviceName.isValid("123456789012345678901"));
        assertFalse(BluetoothDeviceName.isValid("ééééééééééé"));
    }
}
