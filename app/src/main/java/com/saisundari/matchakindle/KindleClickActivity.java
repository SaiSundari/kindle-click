package com.saisundari.matchakindle;

/*
 * Copyright 2026 SaiSundari. Modified from Open Kindle Click Android by K. Shoji and contributors.
 * Licensed under the Apache License, Version 2.0; see the project LICENSE and NOTICE.
 */

import android.annotation.SuppressLint;
import android.app.KeyguardManager;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.View.OnClickListener;
import android.view.View.OnLongClickListener;
import android.view.View.OnTouchListener;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.CompoundButton.OnCheckedChangeListener;
import android.widget.SeekBar;
import android.widget.SeekBar.OnSeekBarChangeListener;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.content.IntentCompat;
import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.Lifecycle;

import java.util.Arrays;

import jp.kshoji.blehid.HidPeripheral;
import jp.kshoji.blehid.KindleClickPeripheral;
import com.saisundari.matchakindle.R.id;
import com.saisundari.matchakindle.R.layout;
import com.saisundari.matchakindle.R.string;

/**
 * Activity for the Kindle Click page turner
 */
public class KindleClickActivity extends AbstractBleActivity {

    // The Kindle, and the remote's GATT handles, when the Kindle last subscribed to input reports, i.e. last
    // discovered the remote. Until its Bluetooth restarts (every sleep), a Kindle reuses those handles on
    // reconnection, even if the remote's have moved.
    private static final int MAX_KINDLE_HANDLE = 0xFF; // a Kindle keeps report handles in 8 bits
    private static final long PAIRING_TIMEOUT_MS = 120_000L;

    private KindleClickPeripheral kindleClick;
    private ScreenOffVolumeKeys screenOffVolumeKeys;
    private boolean restartWhenBluetoothOn;
    private int phoneBatteryLevel = -1;
    private TextView statusText;
    private TextView batteryText;
    private Button pairingButton;
    private PairingSession pairingSession;
    private String pairingStatusOverride;
    private final Handler pairingHandler = new Handler(Looper.getMainLooper());
    private final Runnable pairingTimeout = new Runnable() {
        @Override public void run() {
            final PairingSession session = pairingSession();
            if (!session.isPairingArmed()) return;
            session.cancelFreshPairing();
            stopRemote();
            pairingStatusOverride = getString(string.pairing_timed_out);
            updateStatus();
        }
    };

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Over the lock screen, so the remote works as soon as the phone wakes
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
        }
        setContentView(layout.activity_kindle_click);

        setTitle(getString(string.app_name));
        screenOffVolumeKeys = new ScreenOffVolumeKeys(this, new ScreenOffVolumeKeys.Listener() {
            @Override
            public void onVolumeKey(final boolean up) {
                turnPageWithVolumeKey(up);
            }
        });
        statusText = findViewById(id.statusText);
        batteryText = findViewById(id.batteryText);

        findViewById(id.nextPageButton).setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(final View view) {
                if (kindleClick != null) {
                    kindleClick.pageNext();
                }
            }
        });
        findViewById(id.previousPageButton).setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(final View view) {
                if (kindleClick != null) {
                    kindleClick.pagePrevious();
                }
            }
        });
        setUpBrightnessButton(id.brightnessUpButton, true);
        setUpBrightnessButton(id.brightnessDownButton, false);
        final View sleepButton = findViewById(id.sleepButton);
        sleepButton.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(final View view) {
                Toast.makeText(KindleClickActivity.this, string.sleep_hint, Toast.LENGTH_SHORT).show();
            }
        });
        sleepButton.setOnLongClickListener(new OnLongClickListener() {
            @Override
            public boolean onLongClick(final View view) {
                if (kindleClick != null) {
                    kindleClick.sleep();
                }
                return true;
            }
        });

        final SeekBar batterySeekBar = findViewById(id.batterySeekBar);
        batterySeekBar.setProgress(preferences().getInt(PairingSession.KEY_BATTERY_LEVEL, 100));
        batterySeekBar.setOnSeekBarChangeListener(new OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(final SeekBar seekBar, final int progress, final boolean fromUser) {
                preferences().edit().putInt(PairingSession.KEY_BATTERY_LEVEL, progress).apply();
                updateBatteryLevel();
            }

            @Override
            public void onStartTrackingTouch(final SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(final SeekBar seekBar) {
            }
        });
        final CheckBox phoneBatteryCheckBox = findViewById(id.phoneBatteryCheckBox);
        phoneBatteryCheckBox.setChecked(preferences().getBoolean(PairingSession.KEY_PHONE_BATTERY, true));
        batterySeekBar.setVisibility(phoneBatteryCheckBox.isChecked() ? View.GONE : View.VISIBLE);
        phoneBatteryCheckBox.setOnCheckedChangeListener(new OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(final CompoundButton buttonView, final boolean isChecked) {
                preferences().edit().putBoolean(PairingSession.KEY_PHONE_BATTERY, isChecked).apply();
                batterySeekBar.setVisibility(isChecked ? View.GONE : View.VISIBLE);
                updateBatteryLevel();
            }
        });
        final IntentFilter systemFilter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        systemFilter.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
        systemFilter.addAction(Intent.ACTION_SCREEN_ON);
        systemFilter.addAction(Intent.ACTION_SCREEN_OFF);
        systemFilter.addAction(Intent.ACTION_USER_PRESENT);
        systemFilter.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
        // Exported: SystemUI sends USER_PRESENT, and a non-exported receiver only gets the system's broadcasts.
        // These are all protected broadcasts, so no app can send them.
        ContextCompat.registerReceiver(this, systemReceiver, systemFilter, ContextCompat.RECEIVER_EXPORTED);

        updateBatteryLevel();
        pairingButton = findViewById(id.pairingButton);
        pairingButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(final View view) { showFreshPairingInstructions(); }
        });
        updateStatus();
    }

    @Override
    void setupBlePeripheralProvider() {
        final PairingSession session = pairingSession();
        if (!session.hasEnrolledDevice() && !session.isPairingArmed()) {
            runOnUiThread(statusUpdater);
            return;
        }
        if (kindleClick != null) return;
        kindleClick = new KindleClickPeripheral(this);
        kindleClick.setDeviceName(getString(string.app_name));
        kindleClick.setConnectionPolicy(new HidPeripheral.ConnectionPolicy() {
            @Override public boolean allowConnection(@NonNull final BluetoothDevice device) {
                final String address = device.getAddress();
                final int bondState;
                try {
                    bondState = device.getBondState();
                } catch (final SecurityException permissionRevoked) {
                    pairingStatusOverride = getString(string.pairing_permission_required);
                    runOnUiThread(statusUpdater);
                    return false;
                }
                final boolean allow = session.allowConnection(address, bondState);
                if (!allow) {
                    pairingStatusOverride = getString(string.pairing_existing_bond);
                    runOnUiThread(statusUpdater);
                } else {
                    pairingStatusOverride = null;
                }
                return allow;
            }

        });
        kindleClick.setConnectionStateCallback(new HidPeripheral.ConnectionStateCallback() {
            @Override
            public void onConnectionStateChanged(@NonNull final HidPeripheral.ConnectionState connectionState) {
                if (connectionState.newState == BluetoothProfile.STATE_DISCONNECTED
                        && session.isPairingCandidate(connectionState.device.getAddress())) {
                    session.resetAttempt();
                    pairingStatusOverride = getString(string.pairing_connection_lost);
                }
                runOnUiThread(statusUpdater);
            }
        });
        kindleClick.setSubscriptionCallback(new HidPeripheral.SubscriptionCallback() {
            @Override
            public void onSubscribed(@NonNull final BluetoothDevice device) {
                // The Kindle discovered the remote again: it now uses the current handles
                final int[] handles = kindleClick.getGattHandles();
                if (handles != null) {
                    if (session.onInputSubscribed(device.getAddress())
                            || session.isEnrolledAddress(device.getAddress())) {
                        saveEnrolledDevice(device.getAddress(), handles);
                    }
                }
                runOnUiThread(statusUpdater);
            }
        });
        kindleClick.startAdvertising();
        updateBatteryLevel();
        updateStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // On screen again: the volume keys come here
        screenOffVolumeKeys.setEnabled(false);
        updateKeepScreenOn();
    }

    @Override
    protected void onPause() {
        super.onPause();
        // The phone went to sleep with the remote on screen: keep the volume keys
        if (!isInteractive() && !isFinishing()) {
            screenOffVolumeKeys.setEnabled(true);
        }
    }

    /**
     * Keep the screen on while the phone is unlocked. Over the lock screen it times out as usual: the phone may have
     * woken in a pocket.
     */
    private void updateKeepScreenOn() {
        findViewById(id.activity_kindle_click)
                .setKeepScreenOn(!((KeyguardManager) getSystemService(KEYGUARD_SERVICE)).isKeyguardLocked());
    }

    /**
     * @return true while the phone is awake
     */
    private boolean isInteractive() {
        return ((PowerManager) getSystemService(POWER_SERVICE)).isInteractive();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (statusText != null) statusText.removeCallbacks(statusUpdater);
        pairingHandler.removeCallbacks(pairingTimeout);
        unregisterReceiver(systemReceiver);
        screenOffVolumeKeys.release();
        stopRemote();
    }

    private SharedPreferences preferences() {
        return getSharedPreferences(PairingSession.PREFERENCES_NAME, MODE_PRIVATE);
    }

    private PairingSession pairingSession() {
        if (pairingSession == null) {
            String address;
            try {
                address = preferences().getString(PairingSession.KEY_APPROVED_ADDRESS, null);
            } catch (final ClassCastException malformed) {
                address = null;
            }
            pairingSession = new PairingSession(address);
            if (address != null && !PairingSession.isValidAddress(address)) {
                preferences().edit()
                        .remove(PairingSession.KEY_APPROVED_ADDRESS)
                        .remove(PairingSession.KEY_GATT_HANDLES)
                        .apply();
            }
        }
        return pairingSession;
    }

    private void saveEnrolledDevice(final String address, final int[] handles) {
        preferences().edit()
                .putString(PairingSession.KEY_APPROVED_ADDRESS, address)
                .putString(PairingSession.KEY_GATT_HANDLES, Arrays.toString(handles))
                .apply();
        pairingHandler.removeCallbacks(pairingTimeout);
        pairingStatusOverride = null;
    }

    private String savedHandles() {
        try {
            return preferences().getString(PairingSession.KEY_GATT_HANDLES, null);
        } catch (final ClassCastException malformed) {
            preferences().edit().remove(PairingSession.KEY_GATT_HANDLES).apply();
            return "<invalid>";
        }
    }

    private void showFreshPairingInstructions() {
        new AlertDialog.Builder(this)
                .setTitle(string.pairing_dialog_title)
                .setMessage(string.pairing_dialog_message)
                .setNeutralButton(string.open_bluetooth_settings, (dialog, which) ->
                        startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)))
                .setNegativeButton(string.cancel, null)
                .setPositiveButton(string.start_pairing, (dialog, which) -> startFreshPairing())
                .show();
    }

    private void startFreshPairing() {
        stopRemote();
        final PairingSession session = pairingSession();
        session.beginFreshPairing();
        preferences().edit()
                .remove(PairingSession.KEY_APPROVED_ADDRESS)
                .remove(PairingSession.KEY_GATT_HANDLES)
                .apply();
        pairingStatusOverride = null;
        setupBlePeripheralProvider();
        pairingHandler.removeCallbacks(pairingTimeout);
        pairingHandler.postDelayed(pairingTimeout, PAIRING_TIMEOUT_MS);
        updateStatus();
    }

    private final Runnable statusUpdater = new Runnable() {
        @Override
        public void run() {
            updateStatus();
        }
    };

    private void updateStatus() {
        if (statusText == null || isDestroyed()) {
            return;
        }
        final PairingSession session = pairingSession();
        if (pairingButton != null) {
            pairingButton.setVisibility(View.VISIBLE);
            pairingButton.setText(session.hasEnrolledDevice() ? string.pairing_again : string.pairing_setup);
        }
        if (pairingStatusOverride != null) {
            statusText.setText(pairingStatusOverride);
            return;
        }
        if (!session.hasEnrolledDevice() && !session.isPairingArmed()) {
            statusText.setText(string.pairing_required);
            return;
        }
        if (session.isPairingArmed() && !session.hasEnrolledDevice()) {
            statusText.setText(string.pairing_in_progress);
            return;
        }
        final int[] handles = kindleClick == null ? null : kindleClick.getGattHandles();
        if (handles == null) {
            statusText.setText(restartWhenBluetoothOn ? string.status_bluetooth_off : string.status_starting);
            if (kindleClick != null) {
                // services are still being added
                statusText.removeCallbacks(statusUpdater);
                statusText.postDelayed(statusUpdater, 500);
            }
            return;
        }
        final String kindleHandles = savedHandles();
        final boolean connected = isKindleConnected();

        if (handles[0] > MAX_KINDLE_HANDLE || handles[1] > MAX_KINDLE_HANDLE) {
            statusText.setText(string.status_handles_too_high);
        } else if (!connected) {
            statusText.setText(kindleClick.hasStaleLink() ? string.status_stale_link : string.status_waiting);
        } else if (PairingSession.handlesChanged(kindleHandles, handles)) {
            statusText.setText(string.status_handles_moved);
        } else {
            statusText.setText(string.status_connected);
        }
    }

    /**
     * @return true if the Kindle is connected to the remote
     */
    @SuppressLint("MissingPermission") // the remote only starts once Bluetooth permissions are granted
    private boolean isKindleConnected() {
        final String address = pairingSession().enrolledAddress();
        return address != null && kindleClick != null && kindleClick.isConnected(address);
    }

    private void stopRemote() {
        if (kindleClick != null) {
            kindleClick.setConnectionStateCallback(null);
            kindleClick.setSubscriptionCallback(null);
            kindleClick.setConnectionPolicy(null);
            kindleClick.stopAdvertising();
            kindleClick = null;
        }
    }

    /**
     * Report the phone's battery level, or the level set with the slider
     */
    private void updateBatteryLevel() {
        final int level = preferences().getBoolean(PairingSession.KEY_PHONE_BATTERY, true) && phoneBatteryLevel >= 0
                ? phoneBatteryLevel : preferences().getInt(PairingSession.KEY_BATTERY_LEVEL, 100);
        if (kindleClick != null) {
            kindleClick.setBatteryLevel(level);
        }
        if (batteryText != null) {
            batteryText.setText(getString(string.battery_level, level));
        }
    }

    private final BroadcastReceiver systemReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(final Context context, final Intent intent) {
            if (BluetoothDevice.ACTION_BOND_STATE_CHANGED.equals(intent.getAction())) {
                final BluetoothDevice device = IntentCompat.getParcelableExtra(
                        intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice.class);
                if (device != null) {
                    final int bondState = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, -1);
                    final boolean candidateCanceled = bondState == BluetoothDevice.BOND_NONE
                            && pairingSession().hasObservedBonding(device.getAddress());
                    if (pairingSession().onBondStateChanged(device.getAddress(), bondState)) {
                        final int[] handles = kindleClick == null ? null : kindleClick.getGattHandles();
                        if (handles != null) saveEnrolledDevice(device.getAddress(), handles);
                    }
                    if (candidateCanceled) pairingStatusOverride = getString(string.pairing_cancelled);
                    runOnUiThread(statusUpdater);
                }
                return;
            }
            if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())) {
                // Awake again, maybe with a call or an alarm on screen instead of the remote: give the keys back
                // (unless the phone is already asleep again)
                if (isInteractive()) {
                    screenOffVolumeKeys.setEnabled(false);
                }
                return;
            }
            if (Intent.ACTION_USER_PRESENT.equals(intent.getAction())) {
                updateKeepScreenOn();
                return;
            }
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                // Asleep before the remote was paused (onPause takes the keys otherwise)
                if (!isInteractive() && getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.RESUMED)) {
                    screenOffVolumeKeys.setEnabled(true);
                }
                return;
            }
            if (BluetoothAdapter.ACTION_STATE_CHANGED.equals(intent.getAction())) {
                // Turning Bluetooth off removes the remote: stop it while its GATT server is still registered,
                // and start it again when Bluetooth is back. (If Bluetooth was off when this screen opened,
                // AbstractBleActivity starts the remote instead.)
                final int state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR);
                if (state == BluetoothAdapter.STATE_TURNING_OFF && kindleClick != null) {
                    stopRemote();
                    restartWhenBluetoothOn = true;
                } else if (state == BluetoothAdapter.STATE_ON && restartWhenBluetoothOn) {
                    restartWhenBluetoothOn = false;
                    setupBlePeripheralProvider();
                }
                updateStatus();
                return;
            }
            final int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            final int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
            if (level >= 0 && scale > 0) {
                phoneBatteryLevel = level * 100 / scale;
                updateBatteryLevel();
            }
        }
    };

    /**
     * A light button holds its key while touched, like the Click's side buttons
     */
    // Returning false lets Button#onTouchEvent generate its normal click/accessibility action; the touch listener
    // also has to observe down/up so the Kindle light key can be held continuously.
    @SuppressLint("ClickableViewAccessibility")
    private void setUpBrightnessButton(final int buttonId, final boolean up) {
        findViewById(buttonId).setOnTouchListener(new OnTouchListener() {
            @Override
            public boolean onTouch(final View view, final MotionEvent event) {
                if (kindleClick != null) {
                    final int action = event.getActionMasked();
                    if (action == MotionEvent.ACTION_DOWN) {
                        kindleClick.pressBrightness(up);
                    } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                        kindleClick.releaseBrightness();
                    }
                }
                return false; // the Button still shows itself pressed
            }
        });
    }

    @Override
    public boolean dispatchKeyEvent(final KeyEvent event) {
        final int keyCode = event.getKeyCode();
        if ((keyCode != KeyEvent.KEYCODE_VOLUME_DOWN && keyCode != KeyEvent.KEYCODE_VOLUME_UP)
                || ScreenOffVolumeKeys.isInCall((AudioManager) getSystemService(AUDIO_SERVICE))) {
            return super.dispatchKeyEvent(event);
        }
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            turnPageWithVolumeKey(keyCode == KeyEvent.KEYCODE_VOLUME_UP);
        }
        return true; // swallow key up too, or Android shows the volume panel
    }

    /** Volume UP advances; volume DOWN goes back, both on screen and via the screen-off session. */
    private void turnPageWithVolumeKey(final boolean up) {
        if (kindleClick == null) {
            return;
        }
        if (PageTurnMapper.actionForVolumeUp(up) == PageTurnMapper.Action.NEXT) {
            kindleClick.pageNext();
        } else {
            kindleClick.pagePrevious();
        }
    }
}
