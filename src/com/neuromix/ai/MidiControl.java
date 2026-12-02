package com.neuromix.ai;

import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.midi.MidiDevice;
import android.media.midi.MidiDeviceInfo;
import android.media.midi.MidiDeviceStatus;
import android.media.midi.MidiManager;
import android.media.midi.MidiOutputPort;
import android.media.midi.MidiReceiver;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;

/**
 * Puente MIDI de entrada usando solo la API pública de Android (API 23+).
 * El controlador envía notas y CC; esta clase los traduce a acciones de DeckView.
 * No hay drivers, JNI ni dispositivos específicos: si no hay hardware, la app
 * sigue funcionando con la pantalla táctil.
 */
final class MidiControl {

    interface Host {
        void onMidiNote(int note, int velocity);
        void onMidiControl(int cc, int value);
        void onMidiState(String message);
    }

    private final Context context;
    private final Handler handler;
    private final Host host;

    private MidiManager manager;
    private MidiDevice device;
    private MidiOutputPort port;
    private boolean connecting;

    MidiControl(Context context, Handler handler, Host host) {
        this.context = context;
        this.handler = handler;
        this.host = host;
    }

    boolean isConnected() { return device != null; }

    boolean supported() {
        return context.getSystemService(Context.MIDI_SERVICE) instanceof MidiManager;
    }

    boolean connect() {
        if (device != null) return true;
        try {
            Object service = context.getSystemService(Context.MIDI_SERVICE);
            if (!(service instanceof MidiManager)) {
                host.onMidiState("MIDI no disponible en este dispositivo");
                return false;
            }
            manager = (MidiManager) service;
            MidiDeviceInfo[] infos;
            try {
                infos = manager.getDevices();
            } catch (SecurityException se) {
                if (Build.VERSION.SDK_INT >= 31 && context instanceof Activity
                        && context.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT)
                        != PackageManager.PERMISSION_GRANTED) {
                    ((Activity) context).requestPermissions(
                            new String[]{android.Manifest.permission.BLUETOOTH_CONNECT}, 4242);
                    host.onMidiState("Solicitando permiso Bluetooth para MIDI…");
                } else {
                    host.onMidiState("Sin permiso para consultar dispositivos MIDI");
                }
                return false;
            }
            if (infos == null || infos.length == 0) {
                host.onMidiState("Sin dispositivos MIDI. Conecta un controlador USB o Bluetooth.");
                return false;
            }
            MidiDeviceInfo target = null;
            for (MidiDeviceInfo info : infos) {
                if (info.getOutputPortCount() > 0) { target = info; break; }
            }
            if (target == null) {
                host.onMidiState("El dispositivo MIDI no tiene puertos de salida");
                return false;
            }
            try {
                manager.registerDeviceCallback(callback, handler);
            } catch (Exception ignored) {
                // Los dispositivos ya conectados se abren igualmente.
            }
            connecting = true;
            host.onMidiState("Abriendo MIDI…");
            manager.openDevice(target, openedListener, handler);
            return true;
        } catch (Exception e) {
            host.onMidiState("No se pudo iniciar MIDI");
            return false;
        }
    }

    void disconnect() {
        if (port != null) {
            try {
                port.disconnect(receiver);
                port.close();
            } catch (Exception ignored) {
            }
            port = null;
        }
        if (device != null) {
            try { device.close(); } catch (Exception ignored) { }
            device = null;
        }
        if (manager != null) {
            try { manager.unregisterDeviceCallback(callback); } catch (Exception ignored) { }
            manager = null;
        }
        connecting = false;
        host.onMidiState("MIDI desconectado");
    }

    private final MidiManager.OnDeviceOpenedListener openedListener =
            new MidiManager.OnDeviceOpenedListener() {
        public void onDeviceOpened(MidiDevice opened) {
            connecting = false;
            if (opened == null) {
                host.onMidiState("No se pudo abrir el dispositivo MIDI");
                return;
            }
            MidiOutputPort openedPort = null;
            try {
                openedPort = opened.openOutputPort(0);
                if (openedPort == null) {
                    opened.close();
                    host.onMidiState("El dispositivo MIDI no tiene puerto de salida");
                    return;
                }
                openedPort.connect(receiver);
                device = opened;
                port = openedPort;
                host.onMidiState("MIDI conectado: " + label(opened.getInfo()));
            } catch (Exception e) {
                if (openedPort != null) {
                    try { openedPort.close(); } catch (Exception ignored) { }
                }
                try { opened.close(); } catch (Exception ignored) { }
                host.onMidiState("No se pudo escuchar el puerto MIDI");
            }
        }
    };

    private final MidiManager.DeviceCallback callback = new MidiManager.DeviceCallback() {
        public void onDeviceAdded(MidiDeviceInfo info) {
            if (device == null && !connecting && info.getOutputPortCount() > 0) connect();
        }

        public void onDeviceRemoved(MidiDeviceInfo info) {
            if (device != null && info.getId() == device.getInfo().getId()) disconnect();
        }

        public void onDeviceStatusChanged(MidiDeviceStatus status) {
            // No hace falta reaccionar: los puertos siguen abiertos.
        }
    };

    private final MidiReceiver receiver = new MidiReceiver() {
        public void onSend(byte[] msg, int offset, int count, long timestamp) {
            process(msg, offset, count);
        }
    };

    /**
     * Interpreta un flujo MIDI 1.0 y lo reparte entre notas y CC.
     * Se usa tanto para USB/BLE del sistema como para los paquetes BLE MIDI
     * del adaptador propio ({@link MidiBle}), que ya llegan sin timestamps.
     */
    void process(byte[] msg, int offset, int count) {
        int i = offset;
        int end = offset + count;
        int running = 0;
        while (i < end) {
            int first = msg[i++] & 0xFF;
            if (first >= 0xF0) {
                if (first == 0xF8 || first == 0xFE || first == 0xFF) {
                    running = 0; // realtime: un solo byte
                    continue;
                }
                break; // SysEx / system common: se ignora
            }
            if (first < 0x80) {
                if (running == 0 || i >= end) break;
                dispatch(running, first, msg[i++] & 0xFF);
                continue;
            }
            running = first;
            if (i + 1 < end) {
                int d1 = msg[i++] & 0xFF;
                int d2 = msg[i++] & 0xFF;
                dispatch(running, d1, d2);
            }
        }
    }

    private void dispatch(int status, int d1, int d2) {
        int kind = status & 0xF0;
        if (kind == 0x90 && d2 > 0) host.onMidiNote(d1, d2);
        else if (kind == 0xB0) host.onMidiControl(d1, d2);
    }

    private static String label(MidiDeviceInfo info) {
        if (info == null) return "dispositivo MIDI";
        Bundle props = info.getProperties();
        if (props != null) {
            Object name = props.get(MidiDeviceInfo.PROPERTY_NAME);
            if (name != null && name.toString().length() > 0) return name.toString();
        }
        return "MIDI #" + info.getId();
    }
}
