package com.neuromix.ai;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.ParcelUuid;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * MIDI por Bluetooth LE con la API pública de Android.
 *
 * Equivale a MidiBluetoothManager de djay: escanea el servicio MIDI estándar
 * (03B80E5A-…), conecta por GATT, activa notificaciones en la característica
 * MIDI (7772E5DB-…) y traduce los paquetes BLE MIDI a MIDI 1.0, que se entrega
 * al mismo intérprete que usa el MIDI USB ({@link MidiControl}).
 *
 * Formato del paquete BLE MIDI: [0x80|ts(13..7)] [0x80|ts(6..0)] y a
 * continuación bytes MIDI normales, con la posibilidad de intercalar otro par
 * de timestamp donde cabría un byte de estado. El parser quita esos pares
 * usando el estado del mensaje en curso, porque 0x90 puede ser tanto un
 * timestamp como un Note On.
 */
final class MidiBle {

    static final int REQ_BLE = 4203;

    private static final String TAG = "NeuroMix";
    private static final UUID SERVICE =
            UUID.fromString("03B80E5A-EDE8-4B33-A751-6CE34EC4C700");
    private static final UUID CHARACTERISTIC =
            UUID.fromString("7772E5DB-3868-4112-A1A9-F2669D106BF3");
    private static final UUID CCCD =
            UUID.fromString("00002902-0000-1000-8000-00805F9B34FB");

    private final Context ctx;
    private final Handler handler;
    private final MidiControl midi;
    private final BluetoothManager btManager;

    private BluetoothLeScanner scanner;
    private ScanCallback scanCallback;
    private BluetoothGatt gatt;
    private BluetoothGattCharacteristic midiChar;
    private final List<String> found = new ArrayList<>();
    private String state = "MIDI BLE sin iniciar";
    private boolean scanning;

    private final byte[] scratch = new byte[512];

    MidiBle(Context context, Handler handler, MidiControl midi) {
        this.ctx = context;
        this.handler = handler;
        this.midi = midi;
        this.btManager = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
    }

    boolean supported() {
        return btManager != null && btManager.getAdapter() != null;
    }

    boolean isConnected() {
        return gatt != null && midiChar != null;
    }

    boolean isScanning() {
        return scanning;
    }

    String state() {
        return state;
    }

    List<String> devices() {
        return new ArrayList<>(found);
    }

    static String[] permissions() {
        if (Build.VERSION.SDK_INT >= 31) {
            return new String[]{Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_CONNECT};
        }
        return new String[]{Manifest.permission.ACCESS_FINE_LOCATION};
    }

    static boolean hasPermissions(Context ctx) {
        for (String p : permissions()) {
            if (ctx.checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) return false;
        }
        return true;
    }

    private void say(String message) {
        state = message;
        Log.d(TAG, "BLE MIDI: " + message);
    }

    /** Pide permiso si hace falta y, si ya lo hay, empieza a buscar. */
    void scan(Activity activity) {
        if (!supported()) {
            say("Este dispositivo no tiene Bluetooth");
            return;
        }
        BluetoothAdapter adapter = btManager.getAdapter();
        if (!hasPermissions(ctx)) {
            if (activity != null) {
                activity.requestPermissions(permissions(), REQ_BLE);
                say("Solicitando permiso Bluetooth…");
            }
            return;
        }
        if (adapter == null || !adapter.isEnabled()) {
            say("Activa el Bluetooth para buscar controladoras");
            return;
        }
        if (scanning) {
            stopScan();
            say("Búsqueda detenida");
            return;
        }
        scanner = adapter.getBluetoothLeScanner();
        if (scanner == null) {
            say("El escáner BLE no está disponible");
            return;
        }
        found.clear();
        scanned.clear();
        scanCallback = new ScanCallback() {
            @Override
            public void onScanResult(int type, ScanResult result) {
                BluetoothDevice dev = result.getDevice();
                String name = null;
                try {
                    name = dev.getName();
                } catch (SecurityException ignored) {
                }
                String label = (name == null || name.isEmpty())
                        ? "BLE " + dev.getAddress() : name;
                if (!found.contains(label)) {
                    found.add(label);
                    scanned.add(dev);
                    say("Encontrados: " + found.size() + " (" + label + ")");
                }
            }

            @Override
            public void onScanFailed(int errorCode) {
                scanning = false;
                say("La búsqueda BLE falló (código " + errorCode + ")");
            }
        };
        try {
            List<ScanFilter> filters = new ArrayList<>();
            filters.add(new ScanFilter.Builder()
                    .setServiceUuid(new ParcelUuid(SERVICE))
                    .build());
            ScanSettings settings = new ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                    .build();
            scanner.startScan(filters, settings, scanCallback);
            scanning = true;
            say("Buscando controladoras BLE MIDI…");
            handler.postDelayed(new Runnable() {
                public void run() {
                    if (scanning) {
                        stopScan();
                        say(found.isEmpty()
                                ? "Sin controladoras BLE. Enciende la tuya y reintenta."
                                : "Búsqueda terminada: " + found.size() + " dispositivo(s)");
                    }
                }
            }, 10000);
        } catch (SecurityException e) {
            say("Sin permiso para buscar por Bluetooth");
        } catch (Exception e) {
            say("No se pudo iniciar el escáner BLE");
        }
    }

    void stopScan() {
        if (scanner != null && scanCallback != null) {
            try {
                scanner.stopScan(scanCallback);
            } catch (Exception ignored) {
            }
        }
        scanning = false;
    }

    /** Conecta con la primera controladora encontrada. */
    void connectFirst() {
        useDevice(0);
    }

    /** Expuesto para la UI: conecta con el dispositivo encontrado en esa posición. */
    void useDevice(int index) {
        if (index < 0 || index >= scanned.size()) {
            say("Busca primero una controladora");
            return;
        }
        if (!supported()) return;
        BluetoothDevice dev = scanned.get(index);
        try {
            if (gatt != null) {
                gatt.close();
                gatt = null;
                midiChar = null;
            }
            say("Conectando con " + label(dev) + "…");
            gatt = dev.connectGatt(ctx, false, gattCallback,
                    BluetoothDevice.TRANSPORT_LE);
        } catch (SecurityException e) {
            say("Sin permiso para conectar por Bluetooth");
        } catch (Exception e) {
            say("No se pudo conectar con la controladora");
        }
    }

    private final List<BluetoothDevice> scanned = new ArrayList<>();

    private static String label(BluetoothDevice d) {
        try {
            String n = d.getName();
            if (n != null && !n.isEmpty()) return n;
            return d.getAddress();
        } catch (SecurityException e) {
            return "dispositivo BLE";
        }
    }

    void disconnect() {
        stopScan();
        if (gatt != null) {
            try {
                gatt.disconnect();
                gatt.close();
            } catch (Exception ignored) {
            }
            gatt = null;
        }
        midiChar = null;
        say("MIDI BLE desconectado");
    }

    private final BluetoothGattCallback gattCallback = new BluetoothGattCallback() {
        @Override
        public void onConnectionStateChange(BluetoothGatt g, int status, int newState) {
            if (newState == BluetoothGatt.STATE_CONNECTED) {
                say("Conectado, descubriendo servicios…");
                try {
                    g.discoverServices();
                } catch (SecurityException e) {
                    say("Sin permiso para descubrir servicios");
                }
            } else if (newState == BluetoothGatt.STATE_DISCONNECTED) {
                midiChar = null;
                say(status == BluetoothGatt.GATT_SUCCESS
                        ? "Controladora desconectada" : "Conexión perdida (" + status + ")");
            }
        }

        @Override
        public void onServicesDiscovered(BluetoothGatt g, int status) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                say("No se pudieron leer los servicios BLE");
                return;
            }
            BluetoothGattService service = g.getService(SERVICE);
            if (service == null) {
                say("El dispositivo no expone el servicio MIDI BLE");
                return;
            }
            midiChar = service.getCharacteristic(CHARACTERISTIC);
            if (midiChar == null) {
                say("Falta la característica MIDI del servicio");
                return;
            }
            try {
                g.setCharacteristicNotification(midiChar, true);
                BluetoothGattDescriptor cccd = midiChar.getDescriptor(CCCD);
                if (cccd != null) {
                    cccd.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
                    g.writeDescriptor(cccd);
                }
                say("MIDI BLE listo: " + label(g.getDevice()));
            } catch (SecurityException e) {
                say("Sin permiso para activar las notificaciones");
            }
        }

        @Override
        public void onCharacteristicChanged(BluetoothGatt g,
                                            BluetoothGattCharacteristic ch) {
            byte[] value = ch.getValue();
            if (value != null) feed(value);
        }

        /** Android 13+ entrega el valor aquí; el método de dos argumentos queda
         *  para versiones anteriores y su implementación por defecto llama a este. */
        @Override
        public void onCharacteristicChanged(BluetoothGatt g,
                                            BluetoothGattCharacteristic ch,
                                            byte[] value) {
            if (value != null) feed(value);
        }
    };

    /** Traduce un paquete BLE MIDI a MIDI 1.0 y lo pasa al intérprete común. */
    void feed(byte[] data) {
        if (data == null || midi == null) return;
        int count = MidiBleCodec.decode(data, scratch);
        if (count > 0) midi.process(scratch, 0, count);
    }
}
