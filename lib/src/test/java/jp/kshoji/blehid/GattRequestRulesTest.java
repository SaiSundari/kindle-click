package jp.kshoji.blehid;

import org.junit.Test;
import static org.junit.Assert.*;

public final class GattRequestRulesTest {
    @Test public void acceptsReadOffsetsInRangeIncludingEnd() {
        assertTrue(GattRequestRules.isValidReadOffset(0, 4));
        assertTrue(GattRequestRules.isValidReadOffset(4, 4));
    }

    @Test public void rejectsNegativeAndPastEndReadOffsets() {
        assertFalse(GattRequestRules.isValidReadOffset(-1, 4));
        assertFalse(GattRequestRules.isValidReadOffset(5, 4));
    }

    @Test public void boundsAttributeValuesToAttMaximum() {
        assertTrue(GattRequestRules.isValidValueLength(0));
        assertTrue(GattRequestRules.isValidValueLength(512));
        assertFalse(GattRequestRules.isValidValueLength(-1));
        assertFalse(GattRequestRules.isValidValueLength(513));
    }

    @Test public void acceptsOnlyDisableOrNotificationCccdValues() {
        assertEquals(GattRequestRules.CCCD_DISABLED, GattRequestRules.cccdMode(0, false, new byte[]{0, 0}));
        assertEquals(GattRequestRules.CCCD_NOTIFY, GattRequestRules.cccdMode(0, false, new byte[]{1, 0}));
        assertEquals(GattRequestRules.CCCD_INVALID, GattRequestRules.cccdMode(0, false, new byte[]{2, 0}));
        assertEquals(GattRequestRules.CCCD_INVALID, GattRequestRules.cccdMode(0, false, new byte[]{3, 0}));
        assertEquals(GattRequestRules.CCCD_INVALID, GattRequestRules.cccdMode(0, false, new byte[]{1}));
        assertEquals(GattRequestRules.CCCD_INVALID, GattRequestRules.cccdMode(1, false, new byte[]{1, 0}));
        assertEquals(GattRequestRules.CCCD_INVALID, GattRequestRules.cccdMode(0, true, new byte[]{1, 0}));
        assertEquals(GattRequestRules.CCCD_INVALID, GattRequestRules.cccdMode(0, false, null));
    }

    @Test public void validatesSingleByteWritesAndRejectsPreparedWrites() {
        assertTrue(GattRequestRules.isValidSingleByte(0, false, new byte[]{1}, 0, 1));
        assertFalse(GattRequestRules.isValidSingleByte(0, true, new byte[]{1}, 0, 1));
        assertFalse(GattRequestRules.isValidSingleByte(1, false, new byte[]{1}, 0, 1));
        assertFalse(GattRequestRules.isValidSingleByte(0, false, new byte[]{2}, 0, 1));
        assertFalse(GattRequestRules.isValidSingleByte(0, false, new byte[0], 0, 1));
    }
}
