package jp.kshoji.blehid;

/** Framework-independent validation used before accepting ATT/GATT requests. */
final class GattRequestRules {
    static final int MAX_ATTRIBUTE_LENGTH = 512;
    static final int CCCD_INVALID = -1;
    static final int CCCD_DISABLED = 0;
    static final int CCCD_NOTIFY = 1;

    private GattRequestRules() { }

    static boolean isValidReadOffset(final int offset, final int valueLength) {
        return offset >= 0 && isValidValueLength(valueLength) && offset <= valueLength;
    }

    static boolean isValidValueLength(final int valueLength) {
        return valueLength >= 0 && valueLength <= MAX_ATTRIBUTE_LENGTH;
    }

    static int cccdMode(final int offset, final boolean preparedWrite, final byte[] value) {
        if (offset != 0 || preparedWrite || value == null || value.length != 2 || value[1] != 0) {
            return CCCD_INVALID;
        }
        if (value[0] == 0) return CCCD_DISABLED;
        return value[0] == 1 ? CCCD_NOTIFY : CCCD_INVALID;
    }

    static boolean isValidSingleByte(final int offset, final boolean preparedWrite, final byte[] value,
                                     final int minimum, final int maximum) {
        return offset == 0 && !preparedWrite && value != null && value.length == 1
                && (value[0] & 0xff) >= minimum && (value[0] & 0xff) <= maximum;
    }
}
