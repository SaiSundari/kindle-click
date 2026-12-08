package jp.kshoji.blehid;

import android.bluetooth.BluetoothGatt;
import org.junit.Test;
import java.util.UUID;
import static org.junit.Assert.*;

public final class GattRequestProcessorTest {
    private static final UUID INPUT = UUID.randomUUID();

    @Test public void validatesCharacteristicWritesThroughTheCallbackDecisionPath() {
        assertWrite(GattRequestProcessor.CharacteristicTarget.PROTOCOL_MODE, 0, new byte[]{0},
                GattRequestProcessor.Status.SUCCESS);
        assertWrite(GattRequestProcessor.CharacteristicTarget.PROTOCOL_MODE, 0, new byte[]{1},
                GattRequestProcessor.Status.SUCCESS);
        assertWrite(GattRequestProcessor.CharacteristicTarget.PROTOCOL_MODE, 0, new byte[]{2},
                GattRequestProcessor.Status.INVALID_ATTRIBUTE_LENGTH);
        assertWrite(GattRequestProcessor.CharacteristicTarget.PROTOCOL_MODE, 0, new byte[]{1, 0},
                GattRequestProcessor.Status.INVALID_ATTRIBUTE_LENGTH);
        assertWrite(GattRequestProcessor.CharacteristicTarget.PROTOCOL_MODE, 0, null,
                GattRequestProcessor.Status.INVALID_ATTRIBUTE_LENGTH);
        assertWrite(GattRequestProcessor.CharacteristicTarget.PROTOCOL_MODE, 0, new byte[0],
                GattRequestProcessor.Status.INVALID_ATTRIBUTE_LENGTH);
        assertWrite(GattRequestProcessor.CharacteristicTarget.PROTOCOL_MODE, 0, new byte[513],
                GattRequestProcessor.Status.INVALID_ATTRIBUTE_LENGTH);

        assertWrite(GattRequestProcessor.CharacteristicTarget.HID_CONTROL_POINT, 0, new byte[]{0},
                GattRequestProcessor.Status.SUCCESS);
        assertWrite(GattRequestProcessor.CharacteristicTarget.HID_CONTROL_POINT, 0, new byte[]{1},
                GattRequestProcessor.Status.SUCCESS);
        assertWrite(GattRequestProcessor.CharacteristicTarget.HID_CONTROL_POINT, 0, new byte[]{2},
                GattRequestProcessor.Status.INVALID_ATTRIBUTE_LENGTH);
    }

    @Test public void rejectsUnsupportedOffsetsPreparedWritesAndDisconnectedClients() {
        assertWrite(GattRequestProcessor.CharacteristicTarget.UNSUPPORTED, 0, new byte[]{1},
                GattRequestProcessor.Status.REQUEST_NOT_SUPPORTED);
        assertEquals(GattRequestProcessor.Status.INVALID_OFFSET,
                GattRequestProcessor.characteristicWrite(GattRequestProcessor.CharacteristicTarget.PROTOCOL_MODE,
                        true, false, 1, new byte[]{1}).status);
        assertEquals(GattRequestProcessor.Status.REQUEST_NOT_SUPPORTED,
                GattRequestProcessor.characteristicWrite(GattRequestProcessor.CharacteristicTarget.PROTOCOL_MODE,
                        true, true, 0, new byte[]{1}).status);
        assertEquals(GattRequestProcessor.Status.FAILURE,
                GattRequestProcessor.characteristicWrite(GattRequestProcessor.CharacteristicTarget.PROTOCOL_MODE,
                        false, false, 0, new byte[]{1}).status);
        assertEquals(GattRequestProcessor.Status.INVALID_ATTRIBUTE_LENGTH,
                GattRequestProcessor.characteristicWrite(GattRequestProcessor.CharacteristicTarget.OUTPUT_REPORT,
                        true, false, 0, new byte[513]).status);
    }

    @Test public void sendsTheCorrectAndroidResponseOnlyWhenRequested() {
        final int[] response = {-1};
        final int[] calls = {0};
        GattRequestProcessor.respondIfRequested(true, GattRequestProcessor.Status.INVALID_OFFSET,
                new GattRequestProcessor.ResponseSink() {
                    @Override public void send(final int status) { response[0] = status; calls[0]++; }
                });
        assertEquals(BluetoothGatt.GATT_INVALID_OFFSET, response[0]);
        assertEquals(1, calls[0]);
        GattRequestProcessor.respondIfRequested(false, GattRequestProcessor.Status.SUCCESS,
                new GattRequestProcessor.ResponseSink() {
                    @Override public void send(final int status) { calls[0]++; }
                });
        assertEquals(1, calls[0]);
        assertEquals(BluetoothGatt.GATT_INVALID_ATTRIBUTE_LENGTH,
                GattRequestProcessor.androidStatus(GattRequestProcessor.Status.INVALID_ATTRIBUTE_LENGTH));
        assertEquals(BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED,
                GattRequestProcessor.androidStatus(GattRequestProcessor.Status.REQUEST_NOT_SUPPORTED));
    }

    @Test public void validatesCccdOwnershipValuesOffsetsAndPreparedWrites() {
        final SubscriptionRegistry subscriptions = new SubscriptionRegistry();
        assertDescriptor(subscriptions, true, true, true, false, 0, new byte[]{1, 0},
                GattRequestProcessor.Status.SUCCESS);
        assertTrue(subscriptions.contains(INPUT, "central-a"));
        assertDescriptor(subscriptions, true, true, true, false, 0, new byte[]{0, 0},
                GattRequestProcessor.Status.SUCCESS);
        assertFalse(subscriptions.contains(INPUT, "central-a"));

        for (byte[] invalid : new byte[][]{null, new byte[]{1}, new byte[]{1, 0, 0}, new byte[]{2, 0}, new byte[]{3, 0}}) {
            assertDescriptor(subscriptions, true, true, true, false, 0, invalid,
                    GattRequestProcessor.Status.INVALID_ATTRIBUTE_LENGTH);
        }
        assertDescriptor(subscriptions, false, true, true, false, 0, new byte[]{1, 0},
                GattRequestProcessor.Status.REQUEST_NOT_SUPPORTED);
        assertDescriptor(subscriptions, true, false, true, false, 0, new byte[]{1, 0},
                GattRequestProcessor.Status.REQUEST_NOT_SUPPORTED);
        assertDescriptor(subscriptions, true, true, false, false, 0, new byte[]{1, 0},
                GattRequestProcessor.Status.REQUEST_NOT_SUPPORTED);
        assertDescriptor(subscriptions, true, true, true, false, 1, new byte[]{1, 0},
                GattRequestProcessor.Status.INVALID_OFFSET);
        assertDescriptor(subscriptions, true, true, true, true, 0, new byte[]{1, 0},
                GattRequestProcessor.Status.REQUEST_NOT_SUPPORTED);
        assertFalse(subscriptions.contains(INPUT, "central-a"));
    }

    @Test public void keepsCentralSubscriptionsIndependentAcrossEnableDisableAndDisconnect() {
        final SubscriptionRegistry subscriptions = new SubscriptionRegistry();
        assertDescriptorResult(subscriptions, "central-a", true, true);
        assertDescriptorResult(subscriptions, "central-b", true, true);
        assertDescriptorResult(subscriptions, "central-a", false, true);
        assertFalse(subscriptions.contains(INPUT, "central-a"));
        assertTrue(subscriptions.contains(INPUT, "central-b"));
        subscriptions.removeDevice("central-b");
        assertTrue(subscriptions.addresses(INPUT).isEmpty());
    }

    private static void assertWrite(final GattRequestProcessor.CharacteristicTarget target, final int offset,
                                    final byte[] value, final GattRequestProcessor.Status expected) {
        assertEquals(expected, GattRequestProcessor.characteristicWrite(target, true, false, offset, value).status);
    }

    private static void assertDescriptor(final SubscriptionRegistry subscriptions, final boolean owner,
                                         final boolean cccdUuid, final boolean notify, final boolean prepared,
                                         final int offset, final byte[] value,
                                         final GattRequestProcessor.Status expected) {
        assertEquals(expected, GattRequestProcessor.clientConfigurationWrite(subscriptions, INPUT, "central-a",
                true, owner, cccdUuid, notify, prepared, offset, value).status);
    }

    private static void assertDescriptorResult(final SubscriptionRegistry subscriptions, final String address,
                                               final boolean enable, final boolean expectedChanged) {
        final byte[] value = enable ? new byte[]{1, 0} : new byte[]{0, 0};
        final GattRequestProcessor.DescriptorWriteResult result = GattRequestProcessor.clientConfigurationWrite(
                subscriptions, INPUT, address, true, true, true, true, false, 0, value);
        assertEquals(GattRequestProcessor.Status.SUCCESS, result.status);
        assertEquals(expectedChanged, result.changed);
        assertEquals(enable, result.enabled);
    }
}
