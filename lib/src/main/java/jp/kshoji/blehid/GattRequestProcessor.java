package jp.kshoji.blehid;

import android.bluetooth.BluetoothGatt;

import java.util.UUID;

/** Testable decisions shared by the Android GATT callbacks and JVM unit tests. */
final class GattRequestProcessor {
    enum Status { SUCCESS, FAILURE, INVALID_OFFSET, INVALID_ATTRIBUTE_LENGTH, REQUEST_NOT_SUPPORTED }
    enum CharacteristicTarget { PROTOCOL_MODE, HID_CONTROL_POINT, OUTPUT_REPORT, UNSUPPORTED }

    interface ResponseSink { void send(int androidStatus); }

    static final class WriteResult {
        final Status status;
        final CharacteristicTarget target;

        WriteResult(final Status status, final CharacteristicTarget target) {
            this.status = status;
            this.target = target;
        }
    }

    static final class DescriptorWriteResult {
        final Status status;
        final boolean enabled;
        final boolean changed;

        DescriptorWriteResult(final Status status, final boolean enabled, final boolean changed) {
            this.status = status;
            this.enabled = enabled;
            this.changed = changed;
        }
    }

    private GattRequestProcessor() { }

    static WriteResult characteristicWrite(final CharacteristicTarget target, final boolean connected,
                                           final boolean preparedWrite, final int offset, final byte[] value) {
        if (!connected) return new WriteResult(Status.FAILURE, target);
        if (preparedWrite) return new WriteResult(Status.REQUEST_NOT_SUPPORTED, target);
        if (offset != 0) return new WriteResult(Status.INVALID_OFFSET, target);
        if (value == null || value.length == 0 || !GattRequestRules.isValidValueLength(value.length)) {
            return new WriteResult(Status.INVALID_ATTRIBUTE_LENGTH, target);
        }
        if (target == CharacteristicTarget.UNSUPPORTED) {
            return new WriteResult(Status.REQUEST_NOT_SUPPORTED, target);
        }
        if (target == CharacteristicTarget.PROTOCOL_MODE || target == CharacteristicTarget.HID_CONTROL_POINT) {
            if (!GattRequestRules.isValidSingleByte(offset, false, value, 0, 1)) {
                return new WriteResult(Status.INVALID_ATTRIBUTE_LENGTH, target);
            }
        }
        return new WriteResult(Status.SUCCESS, target);
    }

    static DescriptorWriteResult clientConfigurationWrite(final SubscriptionRegistry subscriptions,
                                                          final UUID characteristic,
                                                          final String address,
                                                          final boolean connected,
                                                          final boolean belongsToSupportedCharacteristic,
                                                          final boolean isClientConfigurationDescriptor,
                                                          final boolean supportsNotifications,
                                                          final boolean preparedWrite,
                                                          final int offset,
                                                          final byte[] value) {
        if (!belongsToSupportedCharacteristic || !isClientConfigurationDescriptor || !supportsNotifications) {
            return new DescriptorWriteResult(Status.REQUEST_NOT_SUPPORTED, false, false);
        }
        if (!connected) return new DescriptorWriteResult(Status.FAILURE, false, false);
        final int mode = GattRequestRules.cccdMode(offset, preparedWrite, value);
        if (mode == GattRequestRules.CCCD_INVALID) {
            final Status status = preparedWrite ? Status.REQUEST_NOT_SUPPORTED
                    : offset != 0 ? Status.INVALID_OFFSET : Status.INVALID_ATTRIBUTE_LENGTH;
            return new DescriptorWriteResult(status, false, false);
        }
        final boolean enabled = mode == GattRequestRules.CCCD_NOTIFY;
        final boolean changed = subscriptions.set(characteristic, address, enabled);
        return new DescriptorWriteResult(Status.SUCCESS, enabled, changed);
    }

    static void respondIfRequested(final boolean responseNeeded, final Status status, final ResponseSink sink) {
        if (responseNeeded) sink.send(androidStatus(status));
    }

    static int androidStatus(final Status status) {
        switch (status) {
            case SUCCESS: return BluetoothGatt.GATT_SUCCESS;
            case FAILURE: return BluetoothGatt.GATT_FAILURE;
            case INVALID_OFFSET: return BluetoothGatt.GATT_INVALID_OFFSET;
            case INVALID_ATTRIBUTE_LENGTH: return BluetoothGatt.GATT_INVALID_ATTRIBUTE_LENGTH;
            case REQUEST_NOT_SUPPORTED: return BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED;
            default: throw new IllegalArgumentException("Unknown GATT status");
        }
    }
}
