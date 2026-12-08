package jp.kshoji.blehid;

/*
 * Copyright 2026 SaiSundari. Modified from Open Kindle Click Android by K. Shoji and contributors.
 * Licensed under the Apache License, Version 2.0; see the project LICENSE and NOTICE.
 */

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattServer;
import android.bluetooth.BluetoothGattServerCallback;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.BluetoothStatusCodes;
import android.bluetooth.le.AdvertiseCallback;
import android.bluetooth.le.AdvertiseData;
import android.bluetooth.le.AdvertiseData.Builder;
import android.bluetooth.le.AdvertiseSettings;
import android.bluetooth.le.BluetoothLeAdvertiser;
import android.content.Context;
import android.os.Build;
import android.os.Build.VERSION_CODES;
import android.os.Handler;
import android.os.ParcelUuid;
import android.os.SystemClock;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import android.util.Log;

import java.nio.charset.StandardCharsets;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.Timer;
import java.util.TimerTask;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.ConcurrentLinkedQueue;

import jp.kshoji.blehid.util.BleUuidUtils;

/**
 * BLE HID over GATT base features
 *
 * @author K.Shoji
 */
public abstract class HidPeripheral {
    private static final String TAG = HidPeripheral.class.getSimpleName();

    /**
     * Main items
     */
    protected static byte INPUT(final int size) {
        return (byte) (0x80 | size);
    }
    protected static byte OUTPUT(final int size) {
        return (byte) (0x90 | size);
    }
    protected static byte COLLECTION(final int size) {
        return (byte) (0xA0 | size);
    }
    protected static byte FEATURE(final int size) {
        return (byte) (0xB0 | size);
    }
    protected static byte END_COLLECTION(final int size) {
        return (byte) (0xC0 | size);
    }

    /**
     * Global items
     */
    protected static byte USAGE_PAGE(final int size) {
        return (byte) (0x04 | size);
    }
    protected static byte LOGICAL_MINIMUM(final int size) {
        return (byte) (0x14 | size);
    }
    protected static byte LOGICAL_MAXIMUM(final int size) {
        return (byte) (0x24 | size);
    }
    protected static byte PHYSICAL_MINIMUM(final int size) {
        return (byte) (0x34 | size);
    }
    protected static byte PHYSICAL_MAXIMUM(final int size) {
        return (byte) (0x44 | size);
    }
    protected static byte UNIT_EXPONENT(final int size) {
        return (byte) (0x54 | size);
    }
    protected static byte UNIT(final int size) {
        return (byte) (0x64 | size);
    }
    protected static byte REPORT_SIZE(final int size) {
        return (byte) (0x74 | size);
    }
    protected static byte REPORT_ID(final int size) {
        return (byte) (0x84 | size);
    }
    protected static byte REPORT_COUNT(final int size) {
        return (byte) (0x94 | size);
    }

    /**
     * Local items
     */
    protected static byte USAGE(final int size) {
        return (byte) (0x08 | size);
    }
    protected static byte USAGE_MINIMUM(final int size) {
        return (byte) (0x18 | size);
    }
    protected static byte USAGE_MAXIMUM(final int size) {
        return (byte) (0x28 | size);
    }

    protected static byte LSB(final int value) {
        return (byte) (value & 0xff);
    }
    protected static byte MSB(final int value) {
        return (byte) (value >> 8 & 0xff);
    }

    /**
     * Device Information Service
     */
    private static final UUID SERVICE_DEVICE_INFORMATION = BleUuidUtils.fromShortValue(0x180A);
    private static final UUID CHARACTERISTIC_MANUFACTURER_NAME = BleUuidUtils.fromShortValue(0x2A29);
    private static final UUID CHARACTERISTIC_MODEL_NUMBER = BleUuidUtils.fromShortValue(0x2A24);
    private static final UUID CHARACTERISTIC_SERIAL_NUMBER = BleUuidUtils.fromShortValue(0x2A25);
    private static final UUID CHARACTERISTIC_PNP_ID = BleUuidUtils.fromShortValue(0x2A50);
    private static final UUID CHARACTERISTIC_FIRMWARE_REVISION = BleUuidUtils.fromShortValue(0x2A26);
    private static final int DEVICE_INFO_MAX_LENGTH = 20;

    private String manufacturer = "kshoji.jp";
    private String deviceName = "BLE HID";
    private String serialNumber = "12345678";

    /**
     * Battery Service
     */
    private static final UUID SERVICE_BATTERY = BleUuidUtils.fromShortValue(0x180F);
    private static final UUID CHARACTERISTIC_BATTERY_LEVEL = BleUuidUtils.fromShortValue(0x2A19);
    private static final long BATTERY_NOTIFY_DELAY = 2000; // ms after a subscription or a level change
    private static final long BATTERY_NOTIFY_DELAY_CONNECTED = 5000; // ms after a bonded Central connects
    private static final long BATTERY_RENOTIFY_INTERVAL = 15 * 60 * 1000; // ms

    /**
     * HID Service
     */
    private static final UUID SERVICE_BLE_HID = BleUuidUtils.fromShortValue(0x1812);
    private static final UUID CHARACTERISTIC_HID_INFORMATION = BleUuidUtils.fromShortValue(0x2A4A);
    private static final UUID CHARACTERISTIC_REPORT_MAP = BleUuidUtils.fromShortValue(0x2A4B);
    private static final UUID CHARACTERISTIC_HID_CONTROL_POINT = BleUuidUtils.fromShortValue(0x2A4C);
    private static final UUID CHARACTERISTIC_REPORT = BleUuidUtils.fromShortValue(0x2A4D);
    private static final UUID CHARACTERISTIC_PROTOCOL_MODE = BleUuidUtils.fromShortValue(0x2A4E);

    /**
     * Represents Report Map byte array
     * @return Report Map data
     */
    protected abstract byte[] getReportMap();

    /**
     * Report ID sent in the Report Reference descriptors; must match the Report Map
     * @return the Report ID, or 0 if the Report Map has none
     */
    protected int getReportId() {
        return 0;
    }

    /**
     * Value of the Device Information 'PnP ID' characteristic
     * @return 7 bytes (vendor ID source, vendor ID, product ID, product version), or null to leave it out
     */
    @Nullable
    protected byte[] getPnpId() {
        return null;
    }

    /**
     * Value of the Device Information 'Firmware Revision String' characteristic
     * @return the revision (up to 20 bytes), or null to leave it out
     */
    @Nullable
    protected String getFirmwareRevision() {
        return null;
    }

    /**
     * Adds extra fields, such as manufacturer data, to the advertisement
     * @param advertiseData the advertisement being built
     */
    protected void addAdvertiseData(@NonNull final Builder advertiseData) {
    }

    /**
     * Called on the main thread after a Central enables input report notifications, which a HID host does once
     * it has set this device up
     */
    protected void onInputReportSubscribed() {
    }

    /** Called on the main thread after the peripheral begins teardown. */
    protected void onPeripheralStopped() { }

    protected final boolean isPeripheralStopped() { return taskGate.isStopped(); }

    /**
     * HID Input Report
     */
    protected final void addInputReport(final byte[] inputReport) {
        inputReportQueue.offer(inputReport);
    }

    /**
     * HID Output Report
     *
     * @param outputReport the report data
     */
    protected abstract void onOutputReport(final byte[] outputReport);

    /**
     * Gatt Characteristic Descriptor
     */
    private static final UUID DESCRIPTOR_REPORT_REFERENCE = BleUuidUtils.fromShortValue(0x2908);
    private static final UUID DESCRIPTOR_CLIENT_CHARACTERISTIC_CONFIGURATION = BleUuidUtils.fromShortValue(0x2902);

    private static final byte[] EMPTY_BYTES = {};
    private static final byte[] RESPONSE_HID_INFORMATION = {0x11, 0x01, 0x00, 0x03};

    /**
     * Instances for the peripheral
     */
    private final Context applicationContext;
    private final Handler handler;
    private final BluetoothLeAdvertiser bluetoothLeAdvertiser;
    private BluetoothGattCharacteristic inputReportCharacteristic;
    private BluetoothGattCharacteristic batteryLevelCharacteristic;
    private volatile int batteryLevel = 100;
    private final Timer dataSendTimer;
    @Nullable
    private volatile BluetoothGattServer gattServer;
    private final Map<String, BluetoothDevice> bluetoothDevicesMap = new HashMap<>();
    private final Map<String, BluetoothDevice> activeConnections = new HashMap<>();
    private final SubscriptionRegistry subscriptions = new SubscriptionRegistry();
    private final InputReportQueue inputReportQueue = new InputReportQueue(subscriptions, CHARACTERISTIC_REPORT);
    private final PeripheralTaskGate taskGate = new PeripheralTaskGate();

    /**
     * Links reported before the services were added, until they drop: address, time first seen
     */
    private final Map<String, Long> oldLinks = new HashMap<>();
    private static final long STALE_LINK_DELAY = 5000; // ms an old link may take to drop

    /**
     * GATT services must be added one-by-one, waiting for {@link BluetoothGattServerCallback#onServiceAdded}.
     */
    private final Deque<BluetoothGattService> pendingGattServices = new ConcurrentLinkedDeque<>();
    @Nullable
    private BluetoothGattService gattServiceBeingAdded;
    private volatile boolean gattServicesReady;
    private boolean advertisingRequested;
    private boolean useReducedAdvertiseData;

    /**
     * Connection state reported to client code (from PR #10).
     */
    public static final class ConnectionState {
        public final BluetoothDevice device;
        public final int status;
        public final int newState;

        public ConnectionState(@NonNull final BluetoothDevice device, final int status, final int newState) {
            this.device = device;
            this.status = status;
            this.newState = newState;
        }
    }

    /**
     * Listener for GATT connection state changes.
     * Prefer this over {@code java.util.function.Consumer} so minSdk 21 stays supported without desugaring.
     */
    public interface ConnectionStateCallback {
        void onConnectionStateChanged(@NonNull ConnectionState connectionState);
    }

    /** Optional application policy that can reject a Central before it is registered or served. */
    public interface ConnectionPolicy {
        boolean allowConnection(@NonNull BluetoothDevice device);
    }

    @Nullable
    private ConnectionStateCallback connectionStateCallback;
    private volatile ConnectionPolicy connectionPolicy;

    /**
     * Sets a callback invoked when a Central connects or disconnects.
     *
     * @param connectionStateCallback the callback, or null to clear
     */
    public void setConnectionStateCallback(@Nullable final ConnectionStateCallback connectionStateCallback) {
        this.connectionStateCallback = connectionStateCallback;
    }

    public void setConnectionPolicy(@Nullable final ConnectionPolicy connectionPolicy) {
        this.connectionPolicy = connectionPolicy;
    }

    private void notifyConnectionState(@NonNull final BluetoothDevice device, final int status, final int newState) {
        final ConnectionStateCallback callback = connectionStateCallback;
        if (callback != null) {
            callback.onConnectionStateChanged(new ConnectionState(device, status, newState));
        }
    }

    /**
     * Listener for a Central enabling input report notifications, as a HID host does when it discovers this
     * device. Connection callbacks, by contrast, report every device linked to the phone.
     */
    public interface SubscriptionCallback {
        void onSubscribed(@NonNull BluetoothDevice device);
    }

    @Nullable
    private SubscriptionCallback subscriptionCallback;

    /**
     * Sets a callback invoked when a Central enables notifications.
     *
     * @param subscriptionCallback the callback, or null to clear
     */
    public void setSubscriptionCallback(@Nullable final SubscriptionCallback subscriptionCallback) {
        this.subscriptionCallback = subscriptionCallback;
    }

    /**
     * @return true if a Central that input reports are sent to is connected (it is bonded, or subscribed)
     */
    public final boolean isConnected() {
        synchronized (bluetoothDevicesMap) {
            return !bluetoothDevicesMap.isEmpty();
        }
    }

    /**
     * @param address the Central's address, as its callbacks report it
     * @return true if that Central is connected and input reports are sent to it
     */
    public final boolean isConnected(@NonNull final String address) {
        synchronized (bluetoothDevicesMap) {
            return bluetoothDevicesMap.containsKey(address);
        }
    }

    /**
     * @return true if a link opened before this peripheral started is still up some seconds after it was dropped.
     * Android keeps such a link while another app uses it, and a Kindle ignores the input reports on it until it
     * reconnects.
     */
    public final boolean hasStaleLink() {
        synchronized (oldLinks) {
            for (final long since : oldLinks.values()) {
                if (SystemClock.elapsedRealtime() - since >= STALE_LINK_DELAY) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Handles of the input report and battery level values. Android places services after the last one
     * registered, so they can change when the peripheral restarts; some hosts (e.g. a Kindle) keep old ones.
     *
     * @return {input report handle, battery level handle}, or null until all services are added
     */
    @Nullable
    public final int[] getGattHandles() {
        if (!gattServicesReady || inputReportCharacteristic == null || batteryLevelCharacteristic == null) {
            return null;
        }
        return new int[]{inputReportCharacteristic.getInstanceId(), batteryLevelCharacteristic.getInstanceId()};
    }

    /**
     * Constructor<br />
     * Before constructing the instance, check the Bluetooth availability.
     *
     * @param context the ApplicationContext
     * @param needInputReport true: serves 'Input Report' BLE characteristic
     * @param needOutputReport true: serves 'Output Report' BLE characteristic
     * @param needFeatureReport true: serves 'Feature Report' BLE characteristic
     * @param dataSendingRate sending rate in milliseconds
     * @throws UnsupportedOperationException if starting Bluetooth LE Peripheral failed
     */
    protected HidPeripheral(final Context context, final boolean needInputReport, final boolean needOutputReport, final boolean needFeatureReport, final int dataSendingRate) throws UnsupportedOperationException {
        applicationContext = context.getApplicationContext();
        handler = new Handler(applicationContext.getMainLooper());

        final BluetoothManager bluetoothManager = (BluetoothManager) applicationContext.getSystemService(Context.BLUETOOTH_SERVICE);

        final BluetoothAdapter bluetoothAdapter = bluetoothManager.getAdapter();
        if (bluetoothAdapter == null) {
            throw new UnsupportedOperationException("Bluetooth is not available.");
        }

        if (!bluetoothAdapter.isEnabled()) {
            throw new UnsupportedOperationException("Bluetooth is disabled.");
        }

        if (!bluetoothAdapter.isMultipleAdvertisementSupported()) {
            throw new UnsupportedOperationException("Bluetooth LE Advertising not supported on this device.");
        }

        bluetoothLeAdvertiser = bluetoothAdapter.getBluetoothLeAdvertiser();
        if (bluetoothLeAdvertiser == null) {
            throw new UnsupportedOperationException("Bluetooth LE Advertising not supported on this device.");
        }

        gattServer = bluetoothManager.openGattServer(applicationContext, gattServerCallback);
        if (gattServer == null) {
            throw new UnsupportedOperationException("gattServer is null, check Bluetooth is ON.");
        }

        // Queue services; add sequentially in onServiceAdded to avoid flaky GATT setup
        pendingGattServices.offerLast(setUpHidService(needInputReport, needOutputReport, needFeatureReport));
        pendingGattServices.offerLast(setUpDeviceInformationService(getPnpId(), getFirmwareRevision()));
        final BluetoothGattService batteryService = setUpBatteryService();
        batteryLevelCharacteristic = batteryService.getCharacteristic(CHARACTERISTIC_BATTERY_LEVEL);
        pendingGattServices.offerLast(batteryService);
        handler.post(new Runnable() {
            @Override
            public void run() {
                addNextGattService();
            }
        });

        // send report each dataSendingRate, if data available
        dataSendTimer = new Timer();
        dataSendTimer.schedule(new TimerTask() {
            @Override
            public void run() {
                if (taskGate.isStopped()) return;
                final InputReportQueue.PendingReport polled = inputReportQueue.poll();
                if (polled != null && inputReportCharacteristic != null) {
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (inputReportQueue.canDeliver(polled) && taskGate.isRunning()) {
                                notifyCharacteristic(inputReportCharacteristic, polled.value, polled.recipients);
                            }
                        }
                    });
                }
            }
        }, 0, dataSendingRate);
    }

    /**
     * Mark the link as used by this app, so it stays up while the peripheral runs and drops when it stops.
     * Without a user, Android keeps a link that a Central opened even after this app closes.
     */
    private void holdLink(@NonNull final BluetoothDevice device) {
        handler.post(new Runnable() {
            @Override
            public void run() {
                synchronized (bluetoothDevicesMap) {
                    // On a live link connect() only marks it used. Skip it once disconnected: it would start a
                    // 30 s connection attempt instead (onConnectionStateChange cancels one that slipped through).
                    if (gattServer != null && bluetoothDevicesMap.containsKey(device.getAddress())) {
                        gattServer.connect(device, false);
                    }
                }
            }
        });
    }

    /**
     * Drop a link this app doesn't want: mark it used, then release it, so Android closes it unless another app
     * uses it.
     */
    private void dropLink(@NonNull final BluetoothDevice device) {
        handler.post(new Runnable() {
            @Override
            public void run() {
                if (gattServer != null) {
                    gattServer.connect(device, false);
                    gattServer.cancelConnection(device);
                }
            }
        });
    }

    /**
     * Track a Central so input reports can be notified to it.
     */
    private void registerDevice(@NonNull final BluetoothDevice device) {
        synchronized (bluetoothDevicesMap) {
            bluetoothDevicesMap.put(device.getAddress(), device);
        }
    }

    /**
     * Send one notification (e.g. an HID input report) to all registered Centrals.
     */
    private void notifyCharacteristic(@Nullable final BluetoothGattCharacteristic characteristic, @NonNull final byte[] report) {
        notifyCharacteristic(characteristic, report, null);
    }

    private void notifyCharacteristic(@Nullable final BluetoothGattCharacteristic characteristic,
                                      @NonNull final byte[] report, @Nullable final Set<String> recipientAddresses) {
        final BluetoothGattServer server = gattServer;
        if (taskGate.isStopped() || server == null || characteristic == null) {
            return;
        }

        // Keep legacy setter for older stacks / descriptors that read the characteristic value
        characteristic.setValue(report);

        final Set<BluetoothDevice> devices = getSubscribedDevices(characteristic.getUuid(), recipientAddresses);
        if (devices.isEmpty()) {
            return;
        }

        for (final BluetoothDevice device : devices) {
            if (taskGate.isStopped() || server != gattServer || !subscriptions.contains(characteristic.getUuid(), device.getAddress())) {
                continue;
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    // Android 13+: value must be passed explicitly or notifications are empty/ignored
                    final int status = server.notifyCharacteristicChanged(
                            device, characteristic, false, report);
                    if (status != BluetoothStatusCodes.SUCCESS) {
                        Log.w(TAG, "notifyCharacteristicChanged failed, status=" + status);
                    }
                } else {
                    final boolean sent = server.notifyCharacteristicChanged(
                            device, characteristic, false);
                    if (!sent) {
                        Log.w(TAG, "notifyCharacteristicChanged failed.");
                    }
                }
            } catch (final RuntimeException e) {
                Log.w(TAG, "notifyCharacteristicChanged error.", e);
            }
        }
    }

    private Set<BluetoothDevice> getSubscribedDevices(@NonNull final UUID characteristicUuid,
                                                       @Nullable final Set<String> recipientAddresses) {
        final Set<BluetoothDevice> devices = new HashSet<>();
        final Set<String> addresses = subscriptions.activeAddresses(characteristicUuid, recipientAddresses);
        synchronized (bluetoothDevicesMap) {
            for (final String address : addresses) {
                final BluetoothDevice device = bluetoothDevicesMap.get(address);
                if (device != null) devices.add(device);
            }
        }
        return devices;
    }

    /**
     * Add the next queued GATT service, or mark ready when the queue is empty.
     */
    private void addNextGattService() {
        if (taskGate.isStopped() || gattServer == null) {
            return;
        }

        final BluetoothGattService service = pendingGattServices.pollFirst();
        gattServiceBeingAdded = service;
        if (service == null) {
            gattServicesReady = true;
            if (advertisingRequested) {
                startAdvertisingInternal();
            }
            return;
        }

        final boolean accepted = gattServer.addService(service);
        if (!accepted) {
            gattServiceBeingAdded = null;
            pendingGattServices.offerFirst(service);
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (!taskGate.isStopped()) addNextGattService();
                }
            }, 100);
        }
    }

    /**
     * Setup Device Information Service
     *
     * @param pnpId the PnP ID value, or null for none
     * @param firmwareRevision the Firmware Revision String, or null for none
     * @return the service
     */
    private static BluetoothGattService setUpDeviceInformationService(@Nullable final byte[] pnpId, @Nullable final String firmwareRevision) {
        final BluetoothGattService service = new BluetoothGattService(SERVICE_DEVICE_INFORMATION, BluetoothGattService.SERVICE_TYPE_PRIMARY);
        {
            final BluetoothGattCharacteristic characteristic = new BluetoothGattCharacteristic(CHARACTERISTIC_MANUFACTURER_NAME, BluetoothGattCharacteristic.PROPERTY_READ, BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED);
            while (!service.addCharacteristic(characteristic));
        }
        {
            final BluetoothGattCharacteristic characteristic = new BluetoothGattCharacteristic(CHARACTERISTIC_MODEL_NUMBER, BluetoothGattCharacteristic.PROPERTY_READ, BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED);
            while (!service.addCharacteristic(characteristic));
        }
        {
            final BluetoothGattCharacteristic characteristic = new BluetoothGattCharacteristic(CHARACTERISTIC_SERIAL_NUMBER, BluetoothGattCharacteristic.PROPERTY_READ, BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED);
            while (!service.addCharacteristic(characteristic)) ;
        }
        if (pnpId != null) {
            final BluetoothGattCharacteristic characteristic = new BluetoothGattCharacteristic(CHARACTERISTIC_PNP_ID, BluetoothGattCharacteristic.PROPERTY_READ, BluetoothGattCharacteristic.PERMISSION_READ);
            characteristic.setValue(pnpId);
            while (!service.addCharacteristic(characteristic));
        }
        if (firmwareRevision != null) {
            final BluetoothGattCharacteristic characteristic = new BluetoothGattCharacteristic(CHARACTERISTIC_FIRMWARE_REVISION, BluetoothGattCharacteristic.PROPERTY_READ, BluetoothGattCharacteristic.PERMISSION_READ);
            characteristic.setValue(firmwareRevision.getBytes(StandardCharsets.UTF_8));
            while (!service.addCharacteristic(characteristic));
        }

        return service;
    }

    /**
     * Setup Battery Service
     *
     * @return the service
     */
    private static BluetoothGattService setUpBatteryService() {
        final BluetoothGattService service = new BluetoothGattService(SERVICE_BATTERY, BluetoothGattService.SERVICE_TYPE_PRIMARY);

        // Battery Level
        final BluetoothGattCharacteristic characteristic = new BluetoothGattCharacteristic(
                CHARACTERISTIC_BATTERY_LEVEL,
                BluetoothGattCharacteristic.PROPERTY_NOTIFY | BluetoothGattCharacteristic.PROPERTY_READ,
                BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED);

        final BluetoothGattDescriptor clientCharacteristicConfigurationDescriptor = new BluetoothGattDescriptor(
                DESCRIPTOR_CLIENT_CHARACTERISTIC_CONFIGURATION,
                BluetoothGattDescriptor.PERMISSION_READ | BluetoothGattDescriptor.PERMISSION_WRITE);
        clientCharacteristicConfigurationDescriptor.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
        characteristic.addDescriptor(clientCharacteristicConfigurationDescriptor);

        while (!service.addCharacteristic(characteristic));

        return service;
    }

    /**
     * Setup HID Service
     *
     * @param isNeedInputReport true: serves 'Input Report' BLE characteristic
     * @param isNeedOutputReport true: serves 'Output Report' BLE characteristic
     * @param isNeedFeatureReport true: serves 'Feature Report' BLE characteristic
     * @return the service
     */
    private BluetoothGattService setUpHidService(final boolean isNeedInputReport, final boolean isNeedOutputReport, final boolean isNeedFeatureReport) {
        final BluetoothGattService service = new BluetoothGattService(SERVICE_BLE_HID, BluetoothGattService.SERVICE_TYPE_PRIMARY);

        // HID Information
        {
            final BluetoothGattCharacteristic characteristic = new BluetoothGattCharacteristic(
                    CHARACTERISTIC_HID_INFORMATION,
                    BluetoothGattCharacteristic.PROPERTY_READ,
                    BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED);

            while (!service.addCharacteristic(characteristic));
        }

        // Report Map
        {
            final BluetoothGattCharacteristic characteristic = new BluetoothGattCharacteristic(
                    CHARACTERISTIC_REPORT_MAP,
                    BluetoothGattCharacteristic.PROPERTY_READ,
                    BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED);

            while (!service.addCharacteristic(characteristic));
        }

        // Protocol Mode
        {
            final BluetoothGattCharacteristic characteristic = new BluetoothGattCharacteristic(
                    CHARACTERISTIC_PROTOCOL_MODE,
                    BluetoothGattCharacteristic.PROPERTY_READ | BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
                    BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED | BluetoothGattCharacteristic.PERMISSION_WRITE_ENCRYPTED);
            characteristic.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE);
            characteristic.setValue(new byte[]{0x01}); // Report Protocol (required by Windows HID stack)

            while(!service.addCharacteristic(characteristic));
        }

        // HID Control Point
        {
            final BluetoothGattCharacteristic characteristic = new BluetoothGattCharacteristic(
                    CHARACTERISTIC_HID_CONTROL_POINT,
                    BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
                    BluetoothGattCharacteristic.PERMISSION_WRITE_ENCRYPTED);
            characteristic.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE);

            while (!service.addCharacteristic(characteristic));
        }

        // Input Report
        if (isNeedInputReport) {
            final BluetoothGattCharacteristic characteristic = new BluetoothGattCharacteristic(
                    CHARACTERISTIC_REPORT,
                    BluetoothGattCharacteristic.PROPERTY_NOTIFY | BluetoothGattCharacteristic.PROPERTY_READ | BluetoothGattCharacteristic.PROPERTY_WRITE,
                    BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED | BluetoothGattCharacteristic.PERMISSION_WRITE_ENCRYPTED);

            final BluetoothGattDescriptor clientCharacteristicConfigurationDescriptor = new BluetoothGattDescriptor(
                    DESCRIPTOR_CLIENT_CHARACTERISTIC_CONFIGURATION,
                    BluetoothGattDescriptor.PERMISSION_READ_ENCRYPTED | BluetoothGattDescriptor.PERMISSION_WRITE_ENCRYPTED); //  | BluetoothGattDescriptor.PERMISSION_WRITE
            clientCharacteristicConfigurationDescriptor.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
            characteristic.addDescriptor(clientCharacteristicConfigurationDescriptor);

            final BluetoothGattDescriptor reportReferenceDescriptor = new BluetoothGattDescriptor(
                    DESCRIPTOR_REPORT_REFERENCE,
                    BluetoothGattDescriptor.PERMISSION_READ_ENCRYPTED | BluetoothGattDescriptor.PERMISSION_WRITE_ENCRYPTED);
            characteristic.addDescriptor(reportReferenceDescriptor);

            while (!service.addCharacteristic(characteristic));
            inputReportCharacteristic = characteristic;
        }

        // Output Report
        if (isNeedOutputReport) {
            final BluetoothGattCharacteristic characteristic = new BluetoothGattCharacteristic(
                    CHARACTERISTIC_REPORT,
                    BluetoothGattCharacteristic.PROPERTY_READ | BluetoothGattCharacteristic.PROPERTY_WRITE | BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
                    BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED | BluetoothGattCharacteristic.PERMISSION_WRITE_ENCRYPTED);
            characteristic.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE);

            final BluetoothGattDescriptor descriptor = new BluetoothGattDescriptor(
                    DESCRIPTOR_REPORT_REFERENCE,
                    BluetoothGattDescriptor.PERMISSION_READ_ENCRYPTED | BluetoothGattDescriptor.PERMISSION_WRITE_ENCRYPTED);
            characteristic.addDescriptor(descriptor);

            while (!service.addCharacteristic(characteristic));
        }

        // Feature Report
        if (isNeedFeatureReport) {
            final BluetoothGattCharacteristic characteristic = new BluetoothGattCharacteristic(
                    CHARACTERISTIC_REPORT,
                    BluetoothGattCharacteristic.PROPERTY_READ | BluetoothGattCharacteristic.PROPERTY_WRITE,
                    BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED | BluetoothGattCharacteristic.PERMISSION_WRITE_ENCRYPTED);

            final BluetoothGattDescriptor descriptor = new BluetoothGattDescriptor(
                    DESCRIPTOR_REPORT_REFERENCE,
                    BluetoothGattDescriptor.PERMISSION_READ_ENCRYPTED | BluetoothGattDescriptor.PERMISSION_WRITE_ENCRYPTED);
            characteristic.addDescriptor(descriptor);

            while (!service.addCharacteristic(characteristic));
        }

        return service;
    }

    /**
     * Starts advertising.<br />
     * If GATT services are still being registered, advertising starts after they are ready.
     */
    public final void startAdvertising() {
        if (taskGate.isStopped()) return;
        handler.post(new Runnable() {
            @Override
            public void run() {
                if (taskGate.isStopped()) return;
                advertisingRequested = true;
                useReducedAdvertiseData = false;
                if (!gattServicesReady) {
                    return;
                }
                startAdvertisingInternal();
            }
        });
    }

    /**
     * Build and start LE advertising. Prefer a small ADV payload so startAdvertising does not fail with DATA_TOO_LARGE.
     */
    private void startAdvertisingInternal() {
        if (taskGate.isStopped() || gattServer == null) return;
        try {
            bluetoothLeAdvertiser.stopAdvertising(advertiseCallback);
        } catch (final Exception ignored) {
            // not advertising / BT off
        }

        final AdvertiseSettings advertiseSettings = new AdvertiseSettings.Builder()
                .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
                .setConnectable(true)
                .setTimeout(0)
                .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
                .build();

        // ADV (~31 bytes): HID UUID is enough for discovery; put extras in scan response
        final Builder advertiseDataBuilder = new Builder()
                .setIncludeTxPowerLevel(false)
                .addServiceUuid(new ParcelUuid(SERVICE_BLE_HID));
        addAdvertiseData(advertiseDataBuilder);

        final Builder scanResultBuilder = new Builder()
                .addServiceUuid(new ParcelUuid(SERVICE_BATTERY));

        if (useReducedAdvertiseData) {
            // Device name often makes ADV exceed the limit; move it to scan response
            advertiseDataBuilder.setIncludeDeviceName(false);
            scanResultBuilder.setIncludeDeviceName(true);
        } else {
            advertiseDataBuilder.setIncludeDeviceName(true);
            scanResultBuilder.setIncludeDeviceName(false);
        }

        final AdvertiseData advertiseData = advertiseDataBuilder.build();
        final AdvertiseData scanResult = scanResultBuilder.build();

        bluetoothLeAdvertiser.startAdvertising(advertiseSettings, advertiseData, scanResult, advertiseCallback);
    }

    /**
     * Stops advertising
     */
    public final void stopAdvertising() {
        if (!taskGate.stop()) return;
        handler.post(new Runnable() {
            @Override
            public void run() {
                handler.removeCallbacksAndMessages(null);
                advertisingRequested = false;
                onPeripheralStopped();
                handler.removeCallbacks(batteryNotifier);
                dataSendTimer.cancel();
                inputReportQueue.stop();
                subscriptions.clear();
                final Set<BluetoothDevice> connectedDevices;
                synchronized (bluetoothDevicesMap) {
                    connectedDevices = new HashSet<>(activeConnections.values());
                    bluetoothDevicesMap.clear();
                    activeConnections.clear();
                }
                synchronized (oldLinks) {
                    oldLinks.clear();
                }
                try {
                    bluetoothLeAdvertiser.stopAdvertising(advertiseCallback);
                } catch (final IllegalStateException ignored) {
                    // BT Adapter is not turned ON
                }
                try {
                    if (gattServer != null) {
                        for (final BluetoothDevice device : connectedDevices) {
                            gattServer.cancelConnection(device);
                        }

                        gattServer.close();
                        gattServer = null;
                    }
                } catch (final IllegalStateException ignored) {
                    // BT Adapter is not turned ON
                }
            }
        });
    }

    /**
     * Callback for BLE advertising
     */
    private final AdvertiseCallback advertiseCallback = new AdvertiseCallback() {
        @Override
        public void onStartSuccess(final AdvertiseSettings settingsInEffect) {
        }

        @Override
        public void onStartFailure(final int errorCode) {
            final String reason;
            switch (errorCode) {
                case ADVERTISE_FAILED_DATA_TOO_LARGE:
                    reason = "DATA_TOO_LARGE";
                    break;
                case ADVERTISE_FAILED_TOO_MANY_ADVERTISERS:
                    reason = "TOO_MANY_ADVERTISERS";
                    break;
                case ADVERTISE_FAILED_ALREADY_STARTED:
                    reason = "ALREADY_STARTED";
                    break;
                case ADVERTISE_FAILED_INTERNAL_ERROR:
                    reason = "INTERNAL_ERROR";
                    break;
                case ADVERTISE_FAILED_FEATURE_UNSUPPORTED:
                    reason = "FEATURE_UNSUPPORTED";
                    break;
                default:
                    reason = "UNKNOWN(" + errorCode + ")";
                    break;
            }
            Log.e(TAG, "Advertising failed: " + reason);

            if (!advertisingRequested) {
                return;
            }

            if (errorCode == ADVERTISE_FAILED_ALREADY_STARTED) {
                return;
            }

            if (errorCode == ADVERTISE_FAILED_DATA_TOO_LARGE && !useReducedAdvertiseData) {
                useReducedAdvertiseData = true;
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (advertisingRequested && gattServicesReady) {
                            startAdvertisingInternal();
                        }
                    }
                });
                return;
            }

            if (errorCode == ADVERTISE_FAILED_TOO_MANY_ADVERTISERS
                    || errorCode == ADVERTISE_FAILED_INTERNAL_ERROR) {
                handler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        if (advertisingRequested && gattServicesReady) {
                            startAdvertisingInternal();
                        }
                    }
                }, 500);
            }
        }
    };

    /**
     * Callback for BLE data transfer
     */
    private final BluetoothGattServerCallback gattServerCallback = new BluetoothGattServerCallback() {

        @Override
        public void onConnectionStateChange(final BluetoothDevice device, final int status, final int newState) {
            super.onConnectionStateChange(device, status, newState);
            if (taskGate.isStopped()) return;
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                final ConnectionPolicy policy = connectionPolicy;
                if (policy != null && !policy.allowConnection(device)) {
                    handler.post(new Runnable() {
                        @Override public void run() {
                            final BluetoothGattServer server = gattServer;
                            if (!taskGate.isRunning() || server == null) return;
                            try {
                                server.cancelConnection(device);
                            } catch (final IllegalStateException ignored) {
                                // The adapter may already be turning off.
                            }
                        }
                    });
                    return;
                }
            }
            final String address = device.getAddress();
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                synchronized (bluetoothDevicesMap) { activeConnections.put(address, device); }
            }

            switch (newState) {
                case BluetoothProfile.STATE_CONNECTED:
                    // check bond status
                    if (!gattServicesReady) {
                        // A link opened before this server added its services, reported when it registered. On
                        // that link a Kindle keeps its setup for the previous services and ignores the new input
                        // reports. Drop the link, so that the Central reconnects and sets them up again.
                        synchronized (oldLinks) {
                            oldLinks.put(device.getAddress(), SystemClock.elapsedRealtime());
                        }
                        dropLink(device);
                        // Android keeps the link while another app uses it: report it if it is still up then
                        handler.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                if (!taskGate.isStopped()) notifyConnectionState(device, status, newState);
                            }
                        }, STALE_LINK_DELAY);
                        break;
                    }
                    // A new Central pairs by itself and is registered when it enables notifications. Don't call
                    // createBond() for it: that fails while the Central is pairing, and the stack then deletes
                    // the Central's new bond when the link drops (seen on Android 15).
                    if (device.getBondState() == BluetoothDevice.BOND_BONDED) {
                        registerDevice(device);
                        holdLink(device);
                    } else if (device.getBondState() == BluetoothDevice.BOND_BONDING) {
                        // Stay connected while pairing UI is shown
                        registerDevice(device);
                    }

                    notifyConnectionState(device, status, newState);
                    break;

                case BluetoothProfile.STATE_DISCONNECTED:
                    final String deviceAddress = device.getAddress();

                    // The Central reconnects by itself (a HID host keeps a background connection to it)
                    synchronized (bluetoothDevicesMap) {
                        bluetoothDevicesMap.remove(deviceAddress);
                        activeConnections.remove(deviceAddress);
                    }
                    // Serialize server access with shutdown; this callback arrives on a Binder thread.
                    handler.post(new Runnable() {
                        @Override public void run() {
                            final BluetoothGattServer server = gattServer;
                            if (!taskGate.isRunning() || server == null) return;
                            try {
                                // The link may have dropped just before holdLink() ran.
                                server.cancelConnection(device);
                            } catch (final IllegalStateException ignored) {
                                // The adapter may already be turning off.
                            }
                        }
                    });
                    subscriptions.removeDevice(deviceAddress);
                    inputReportQueue.subscriptionsChanged();
                    synchronized (oldLinks) {
                        oldLinks.remove(deviceAddress);
                    }
                    notifyConnectionState(device, status, newState);
                    break;

                default:
                    // do nothing
                    break;
            }
        }

        @Override
        public void onCharacteristicReadRequest(final BluetoothDevice device, final int requestId, final int offset, final BluetoothGattCharacteristic characteristic) {
            super.onCharacteristicReadRequest(device, requestId, offset, characteristic);
            if (taskGate.isStopped() || gattServer == null || characteristic == null) {
                return;
            }
            handler.post(new Runnable() {
                @Override
                public void run() {
                    final BluetoothGattServer server = gattServer;
                    if (taskGate.isStopped() || server == null) return;
                    if (!isActiveConnection(device.getAddress())) {
                        server.sendResponse(device, requestId, BluetoothGatt.GATT_FAILURE, 0, EMPTY_BYTES);
                        return;
                    }
                    final UUID characteristicUuid = characteristic.getUuid();
                    byte[] value;
                    if (BleUuidUtils.matches(CHARACTERISTIC_HID_INFORMATION, characteristicUuid)) {
                        value = RESPONSE_HID_INFORMATION;
                    } else if (BleUuidUtils.matches(CHARACTERISTIC_REPORT_MAP, characteristicUuid)) {
                        value = getReportMap();
                    } else if (BleUuidUtils.matches(CHARACTERISTIC_PROTOCOL_MODE, characteristicUuid)) {
                        value = characteristic.getValue();
                        if (value == null || value.length != 1) value = new byte[]{0x01}; // Report Protocol
                    } else if (BleUuidUtils.matches(CHARACTERISTIC_HID_CONTROL_POINT, characteristicUuid)) {
                        value = new byte[]{0};
                    } else if (BleUuidUtils.matches(CHARACTERISTIC_REPORT, characteristicUuid)) {
                        value = characteristic.getValue();
                        if (value == null) value = EMPTY_BYTES;
                    } else if (BleUuidUtils.matches(CHARACTERISTIC_MANUFACTURER_NAME, characteristicUuid)) {
                        value = manufacturer.getBytes(StandardCharsets.UTF_8);
                    } else if (BleUuidUtils.matches(CHARACTERISTIC_SERIAL_NUMBER, characteristicUuid)) {
                        value = serialNumber.getBytes(StandardCharsets.UTF_8);
                    } else if (BleUuidUtils.matches(CHARACTERISTIC_PNP_ID, characteristicUuid)
                            || BleUuidUtils.matches(CHARACTERISTIC_FIRMWARE_REVISION, characteristicUuid)) {
                        value = characteristic.getValue();
                    } else if (BleUuidUtils.matches(CHARACTERISTIC_MODEL_NUMBER, characteristicUuid)) {
                        value = deviceName.getBytes(StandardCharsets.UTF_8);
                    } else if (BleUuidUtils.matches(CHARACTERISTIC_BATTERY_LEVEL, characteristicUuid)) {
                        value = new byte[] {(byte) batteryLevel};
                    } else {
                        server.sendResponse(device, requestId, BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED, 0, EMPTY_BYTES);
                        return;
                    }
                    sendReadResponse(server, device, requestId, offset, value);
                }
            });
        }

        private void sendReadResponse(final BluetoothGattServer server, final BluetoothDevice device,
                                      final int requestId, final int offset, final byte[] value) {
            if (value == null || !GattRequestRules.isValidValueLength(value.length)) {
                server.sendResponse(device, requestId, BluetoothGatt.GATT_INVALID_ATTRIBUTE_LENGTH, 0, EMPTY_BYTES);
                return;
            }
            if (!GattRequestRules.isValidReadOffset(offset, value.length)) {
                server.sendResponse(device, requestId, BluetoothGatt.GATT_INVALID_OFFSET, 0, EMPTY_BYTES);
                return;
            }
            final byte[] slice = new byte[value.length - offset];
            System.arraycopy(value, offset, slice, 0, slice.length);
            server.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, slice);
        }

        @Override
        public void onDescriptorReadRequest(final BluetoothDevice device, final int requestId, final int offset, final BluetoothGattDescriptor descriptor) {
            super.onDescriptorReadRequest(device, requestId, offset, descriptor);
            if (taskGate.isStopped() || gattServer == null || descriptor == null || descriptor.getCharacteristic() == null) {
                return;
            }

            handler.post(new Runnable() {
                @Override
                public void run() {
                    final BluetoothGattServer server = gattServer;
                    if (taskGate.isStopped() || server == null) return;
                    if (!isActiveConnection(device.getAddress())) {
                        server.sendResponse(device, requestId, BluetoothGatt.GATT_FAILURE, 0, EMPTY_BYTES);
                        return;
                    }
                    final BluetoothGattCharacteristic owner = descriptor.getCharacteristic();
                    if (owner.getDescriptor(descriptor.getUuid()) != descriptor) {
                        server.sendResponse(device, requestId, BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED, 0, EMPTY_BYTES);
                        return;
                    }
                    final UUID descriptorUuid = descriptor.getUuid();
                    final byte[] value;
                    if (BleUuidUtils.matches(DESCRIPTOR_REPORT_REFERENCE, descriptorUuid)
                            && BleUuidUtils.matches(CHARACTERISTIC_REPORT, owner.getUuid())) {
                        final int properties = owner.getProperties();
                        final byte type;
                        if ((properties & BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) type = 1;
                        else if ((properties & BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) type = 2;
                        else if ((properties & BluetoothGattCharacteristic.PROPERTY_WRITE) != 0) type = 3;
                        else {
                            server.sendResponse(device, requestId, BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED, 0, EMPTY_BYTES);
                            return;
                        }
                        value = new byte[]{(byte) getReportId(), type};
                    } else if (BleUuidUtils.matches(DESCRIPTOR_CLIENT_CHARACTERISTIC_CONFIGURATION, descriptorUuid)
                            && (owner == inputReportCharacteristic || owner == batteryLevelCharacteristic)) {
                        value = subscriptions.contains(owner.getUuid(), device.getAddress())
                                ? BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE : BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE;
                    } else {
                        server.sendResponse(device, requestId, BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED, 0, EMPTY_BYTES);
                        return;
                    }
                    sendReadResponse(server, device, requestId, offset, value);
                }
            });
        }

        @Override
        public void onCharacteristicWriteRequest(final BluetoothDevice device, final int requestId, final BluetoothGattCharacteristic characteristic, final boolean preparedWrite, final boolean responseNeeded, final int offset, final byte[] value) {
            super.onCharacteristicWriteRequest(device, requestId, characteristic, preparedWrite, responseNeeded, offset, value);
            if (taskGate.isStopped() || gattServer == null || characteristic == null) return;
            handler.post(new Runnable() {
                @Override public void run() {
                    final BluetoothGattServer server = gattServer;
                    if (taskGate.isStopped() || server == null) return;
                    final GattRequestProcessor.CharacteristicTarget target;
                    if (BleUuidUtils.matches(CHARACTERISTIC_REPORT, characteristic.getUuid())
                            && (characteristic.getProperties() & BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) {
                        target = GattRequestProcessor.CharacteristicTarget.OUTPUT_REPORT;
                    } else if (BleUuidUtils.matches(CHARACTERISTIC_PROTOCOL_MODE, characteristic.getUuid())) {
                        target = GattRequestProcessor.CharacteristicTarget.PROTOCOL_MODE;
                    } else if (BleUuidUtils.matches(CHARACTERISTIC_HID_CONTROL_POINT, characteristic.getUuid())) {
                        target = GattRequestProcessor.CharacteristicTarget.HID_CONTROL_POINT;
                    } else target = GattRequestProcessor.CharacteristicTarget.UNSUPPORTED;
                    final GattRequestProcessor.WriteResult result = GattRequestProcessor.characteristicWrite(
                            target, isActiveConnection(device.getAddress()), preparedWrite, offset, value);
                    if (result.status == GattRequestProcessor.Status.SUCCESS) {
                        if (target == GattRequestProcessor.CharacteristicTarget.OUTPUT_REPORT) onOutputReport(value);
                        else if (target == GattRequestProcessor.CharacteristicTarget.PROTOCOL_MODE) characteristic.setValue(value);
                    }
                    sendGattResponseIfRequested(server, device, requestId, responseNeeded, result.status);
                }
            });
        }

        @Override
        public void onDescriptorWriteRequest(final BluetoothDevice device, final int requestId, final BluetoothGattDescriptor descriptor, final boolean preparedWrite, final boolean responseNeeded, final int offset, final byte[] value) {
            super.onDescriptorWriteRequest(device, requestId, descriptor, preparedWrite, responseNeeded, offset, value);
            if (taskGate.isStopped() || gattServer == null || descriptor == null || descriptor.getCharacteristic() == null) return;
            handler.post(new Runnable() {
                @Override public void run() {
                    final BluetoothGattServer server = gattServer;
                    if (taskGate.isStopped() || server == null) return;
                    final BluetoothGattCharacteristic owner = descriptor.getCharacteristic();
                    final boolean expectedCharacteristic = owner == inputReportCharacteristic || owner == batteryLevelCharacteristic;
                    final boolean ownsDescriptor = owner.getDescriptor(descriptor.getUuid()) == descriptor;
                    final boolean isClientConfiguration = BleUuidUtils.matches(DESCRIPTOR_CLIENT_CHARACTERISTIC_CONFIGURATION, descriptor.getUuid());
                    final GattRequestProcessor.DescriptorWriteResult result = GattRequestProcessor.clientConfigurationWrite(
                            subscriptions, owner.getUuid(), device.getAddress(), isActiveConnection(device.getAddress()),
                            expectedCharacteristic && ownsDescriptor, isClientConfiguration,
                            (owner.getProperties() & BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0,
                            preparedWrite, offset, value);
                    if (result.status == GattRequestProcessor.Status.SUCCESS) {
                        if (result.enabled) {
                            registerDevice(device);
                            holdLink(device);
                            if (owner == batteryLevelCharacteristic) scheduleBatteryNotification(BATTERY_NOTIFY_DELAY);
                        }
                        if (result.changed && owner == inputReportCharacteristic) inputReportQueue.subscriptionsChanged();
                    }
                    sendGattResponseIfRequested(server, device, requestId, responseNeeded, result.status);
                    if (result.status == GattRequestProcessor.Status.SUCCESS && result.enabled
                            && owner == inputReportCharacteristic) {
                        final SubscriptionCallback callback = subscriptionCallback;
                        if (callback != null) callback.onSubscribed(device);
                        handler.post(new Runnable() {
                            @Override public void run() { if (taskGate.isRunning()) onInputReportSubscribed(); }
                        });
                    }
                }
            });
        }

        @Override
        public void onServiceAdded(final int status, final BluetoothGattService service) {
            super.onServiceAdded(status, service);
            if (taskGate.isStopped()) return;
            handler.post(new Runnable() {
                @Override
                public void run() {
                    if (taskGate.isStopped()) return;
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        final BluetoothGattService failed = gattServiceBeingAdded != null ? gattServiceBeingAdded : service;
                        gattServiceBeingAdded = null;
                        if (failed != null) pendingGattServices.offerFirst(failed);
                        handler.postDelayed(new Runnable() {
                            @Override public void run() { if (!taskGate.isStopped()) addNextGattService(); }
                        }, 100);
                        return;
                    }
                    gattServiceBeingAdded = null;
                    addNextGattService();
                }
            });
        }
    };

    private boolean isActiveConnection(@NonNull final String address) {
        synchronized (bluetoothDevicesMap) { return activeConnections.containsKey(address); }
    }

    private void sendGattResponseIfRequested(final BluetoothGattServer server, final BluetoothDevice device,
                                             final int requestId, final boolean responseNeeded,
                                             final GattRequestProcessor.Status status) {
        GattRequestProcessor.respondIfRequested(responseNeeded, status, new GattRequestProcessor.ResponseSink() {
            @Override public void send(final int androidStatus) {
                server.sendResponse(device, requestId, androidStatus, 0, EMPTY_BYTES);
            }
        });
    }

    /**
     * Set the manufacturer name
     *
     * @param newManufacturer the name
     */
    public final void setManufacturer(@NonNull final String newManufacturer) {
        // length check
        final byte[] manufacturerBytes = newManufacturer.getBytes(StandardCharsets.UTF_8);
        if (manufacturerBytes.length > DEVICE_INFO_MAX_LENGTH) {
            // shorten
            final byte[] bytes = new byte[DEVICE_INFO_MAX_LENGTH];
            System.arraycopy(manufacturerBytes, 0, bytes, 0, DEVICE_INFO_MAX_LENGTH);
            manufacturer = new String(bytes, StandardCharsets.UTF_8);
        } else {
            manufacturer = newManufacturer;
        }
    }

    /**
     * Set the device name
     *
     * @param newDeviceName the name
     */
    public final void setDeviceName(@NonNull final String newDeviceName) {
        // length check
        final byte[] deviceNameBytes = newDeviceName.getBytes(StandardCharsets.UTF_8);
        if (deviceNameBytes.length > DEVICE_INFO_MAX_LENGTH) {
            // shorten
            final byte[] bytes = new byte[DEVICE_INFO_MAX_LENGTH];
            System.arraycopy(deviceNameBytes, 0, bytes, 0, DEVICE_INFO_MAX_LENGTH);
            deviceName = new String(bytes, StandardCharsets.UTF_8);
        } else {
            deviceName = newDeviceName;
        }
    }

    /**
     * Set the serial number
     *
     * @param newSerialNumber the number
     */
    public final void setSerialNumber(@NonNull final String newSerialNumber) {
        // length check
        final byte[] deviceNameBytes = newSerialNumber.getBytes(StandardCharsets.UTF_8);
        if (deviceNameBytes.length > DEVICE_INFO_MAX_LENGTH) {
            // shorten
            final byte[] bytes = new byte[DEVICE_INFO_MAX_LENGTH];
            System.arraycopy(deviceNameBytes, 0, bytes, 0, DEVICE_INFO_MAX_LENGTH);
            serialNumber = new String(bytes, StandardCharsets.UTF_8);
        } else {
            serialNumber = newSerialNumber;
        }
    }

    /**
     * Set the battery level, and notify it to the Centrals
     *
     * @param level the level in percent, 0 to 100
     */
    public final void setBatteryLevel(final int level) {
        final int newLevel = Math.max(0, Math.min(100, level));
        if (newLevel != batteryLevel) {
            batteryLevel = newLevel;
            scheduleBatteryNotification(BATTERY_NOTIFY_DELAY);
        }
    }

    /**
     * Notify the battery level after the delay, then every {@link #BATTERY_RENOTIFY_INTERVAL}.<br />
     * Some Centrals (e.g. a Kindle) only show notified levels, and drop them until their HID connection is open.
     *
     * @param delay the delay in milliseconds
     */
    private synchronized void scheduleBatteryNotification(final long delay) {
        handler.removeCallbacks(batteryNotifier);
        handler.postDelayed(batteryNotifier, delay);
    }

    private final Runnable batteryNotifier = new Runnable() {
        @Override
        public void run() {
            if (taskGate.isRunning() && gattServer != null && !subscriptions.addresses(CHARACTERISTIC_BATTERY_LEVEL).isEmpty()) {
                notifyCharacteristic(batteryLevelCharacteristic, new byte[]{(byte) batteryLevel});
                scheduleBatteryNotification(BATTERY_RENOTIFY_INTERVAL);
            }
        }
    };
}
