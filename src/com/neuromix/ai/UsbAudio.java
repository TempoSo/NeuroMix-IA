package com.neuromix.ai;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.usb.UsbConstants;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbInterface;
import android.hardware.usb.UsbManager;
import android.os.Build;

import java.util.ArrayList;
import java.util.List;

/**
 * Vigila las interfaces USB conectadas: tarjetas de audio, controladoras MIDI
 * y cualquier otro dispositivo que Android vea por OTG.
 *
 * Es lo que hace UsbConnectionManager en djay por el lado del sistema: saber
 * cuándo aparece o desaparece una interfaz (USB_DEVICE_ATTACHED / DETACHED) y
 * qué clases expone. Allí el aviso va al motor C++ para reabrir la salida;
 * aquí sirve para mostrarlo y para que la app lo diga en voz alta al usuario,
 * que es lo que se puede hacer sin motor propio.
 *
 * Solo lee descriptores públicos del dispositivo. No pide permiso USB, no abre
 * el dispositivo y no reclama interfaces: MIDI USB ya lo gestiona la API de
 * MIDI de Android ({@link MidiControl}) y el audio lo abre el sistema.
 */
final class UsbAudio {

    interface Host {
        /** Cambió la lista de dispositivos USB; el texto ya viene listo. */
        void onUsbChanged(String summary, boolean newAudioInterface);
    }

    private final Context ctx;
    private final UsbManager manager;
    private final Host host;

    private BroadcastReceiver receiver;
    private String summary = "Sin dispositivos USB";
    private String lastSignature = "";
    private int lastAudioCount;

    UsbAudio(Context ctx, Host host) {
        this.ctx = ctx;
        this.manager = (UsbManager) ctx.getSystemService(Context.USB_SERVICE);
        this.host = host;
    }

    void start() {
        if (manager == null || receiver != null) return;
        receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                refresh(true);
            }
        };
        IntentFilter filter = new IntentFilter();
        filter.addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED);
        filter.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED);
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                ctx.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                ctx.registerReceiver(receiver, filter);
            }
        } catch (Exception ignored) {
        }
        refresh(false);
    }

    void stop() {
        if (receiver != null) {
            try {
                ctx.unregisterReceiver(receiver);
            } catch (Exception ignored) {
            }
        }
        receiver = null;
    }

    String summary() {
        return summary;
    }

    private void refresh(boolean notifyHost) {
        List<String> parts = new ArrayList<>();
        int audioCount = 0;
        try {
            for (UsbDevice d : manager.getDeviceList().values()) {
                if (d == null) continue;
                List<String> classes = new ArrayList<>();
                boolean audio = false;
                boolean midi = false;
                int count = d.getInterfaceCount();
                for (int i = 0; i < count; i++) {
                    UsbInterface itf = d.getInterface(i);
                    if (itf == null) continue;
                    int c = itf.getInterfaceClass();
                    if (c == UsbConstants.USB_CLASS_AUDIO) {
                        audio = true;
                        if (!classes.contains("audio")) classes.add("audio");
                    } else if (c == UsbConstants.USB_CLASS_HID) {
                        if (!classes.contains("HID")) classes.add("HID");
                    } else if (c == 0x0B) { // clase base MIDI (no está en UsbConstants antiguos)
                        midi = true;
                        if (!classes.contains("MIDI")) classes.add("MIDI");
                    }
                }
                if (audio) audioCount++;
                String label = deviceLabel(d);
                if (!classes.isEmpty()) label += " (" + join(classes) + ")";
                parts.add(label);
            }
        } catch (Exception e) {
            parts.clear();
        }
        summary = parts.isEmpty() ? "Sin dispositivos USB" : join(parts);
        String signature = summary;
        boolean changed = !signature.equals(lastSignature);
        lastSignature = signature;
        boolean newAudio = audioCount > lastAudioCount;
        lastAudioCount = audioCount;
        if (notifyHost && changed) {
            host.onUsbChanged(summary, newAudio);
        }
    }

    private String deviceLabel(UsbDevice d) {
        String name = null;
        try {
            name = d.getProductName();
        } catch (Exception ignored) {
        }
        if (name == null || name.trim().isEmpty()) name = d.getDeviceName();
        if (name == null) name = "USB";
        // El nombre del producto suele traer basura de descriptor: se limpia.
        name = name.replaceAll("\\p{Cntrl}", "").trim();
        return name.isEmpty() ? "USB" : name;
    }

    private static String join(List<String> parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(p);
        }
        return sb.toString();
    }
}
