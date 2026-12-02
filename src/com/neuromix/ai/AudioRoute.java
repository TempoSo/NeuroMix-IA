package com.neuromix.ai;

import android.content.Context;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Handler;

import java.util.ArrayList;
import java.util.List;

/**
 * Vigila las salidas de audio del sistema: altavoz, auriculares, Bluetooth, USB.
 *
 * Es lo que hace AudioDeviceHandler en djay (allí avisa al motor C++ para que
 * reabra la salida). Aquí no hay motor que reabrir, así que se usa para dos
 * cosas honestas: enseñar por dónde está sonando y avisar cuando se enchufa
 * una interfaz USB o unos auriculares, que es cuando el usuario espera que
 * la app reaccione.
 */
final class AudioRoute {

    interface Host {
        /** Cambió la salida; el texto ya viene listo para mostrar. */
        void onRouteChanged(String summary, boolean newDevice);
    }

    private final AudioManager audio;
    private final Handler handler;
    private final Host host;

    private AudioDeviceCallback callback;
    private String summary = "Sin datos";
    private String lastSignature = "";
    private int lastUsbCount;

    AudioRoute(Context ctx, Handler handler, Host host) {
        this.audio = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        this.handler = handler;
        this.host = host;
    }

    void start() {
        if (audio == null || callback != null) return;
        callback = new AudioDeviceCallback() {
            @Override
            public void onAudioDevicesAdded(AudioDeviceInfo[] added) {
                boolean usb = false;
                for (AudioDeviceInfo d : added) usb |= isUsb(d);
                refresh(true, usb);
            }

            @Override
            public void onAudioDevicesRemoved(AudioDeviceInfo[] removed) {
                boolean usb = false;
                for (AudioDeviceInfo d : removed) usb |= isUsb(d);
                refresh(true, usb);
            }
        };
        try {
            audio.registerAudioDeviceCallback(callback, handler);
        } catch (Exception ignored) {
        }
        refresh(false, false);
    }

    void stop() {
        if (audio != null && callback != null) {
            try {
                audio.unregisterAudioDeviceCallback(callback);
            } catch (Exception ignored) {
            }
        }
        callback = null;
    }

    String summary() {
        return summary;
    }

    /** Relee las salidas activas y avisa si cambió algo. */
    void refresh(boolean notifyHost, boolean usbChanged) {
        if (audio == null) return;
        AudioDeviceInfo[] outs;
        try {
            outs = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS);
        } catch (Exception e) {
            return;
        }
        List<String> names = new ArrayList<>();
        int usbCount = 0;
        for (AudioDeviceInfo d : outs) {
            if (d == null) continue;
            if (d.isSink()) {
                String n = name(d);
                if (!names.contains(n)) names.add(n);
                if (isUsb(d)) usbCount++;
            }
        }
        String text = names.isEmpty() ? "Sin salidas detectadas" : join(names);
        summary = text;
        String signature = text + "#" + usbCount;
        boolean changed = !signature.equals(lastSignature);
        lastSignature = signature;
        boolean newUsb = usbCount > lastUsbCount;
        lastUsbCount = usbCount;
        if (notifyHost && (changed || usbChanged)) {
            host.onRouteChanged(text, newUsb);
        }
    }

    /** Lista detallada con el tipo de cada salida, para el panel de Sonido. */
    String detail() {
        if (audio == null) return "Audio no disponible";
        StringBuilder sb = new StringBuilder();
        try {
            for (AudioDeviceInfo d : audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
                if (d == null || !d.isSink()) continue;
                if (sb.length() > 0) sb.append(" · ");
                sb.append(name(d));
                if (isUsb(d)) sb.append(" (USB)");
            }
        } catch (Exception ignored) {
        }
        return sb.length() == 0 ? "Sin salidas detectadas" : sb.toString();
    }

    private static boolean isUsb(AudioDeviceInfo d) {
        if (d == null) return false;
        int t = d.getType();
        return t == AudioDeviceInfo.TYPE_USB_DEVICE
                || t == AudioDeviceInfo.TYPE_USB_HEADSET
                || t == AudioDeviceInfo.TYPE_USB_ACCESSORY;
    }

    private static String name(AudioDeviceInfo d) {
        CharSequence product = d.getProductName();
        String base;
        switch (d.getType()) {
            case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER: base = "Altavoz"; break;
            case AudioDeviceInfo.TYPE_BUILTIN_EARPIECE: base = "Auricular interno"; break;
            case AudioDeviceInfo.TYPE_WIRED_HEADPHONES: base = "Auriculares"; break;
            case AudioDeviceInfo.TYPE_WIRED_HEADSET: base = "Auriculares con micro"; break;
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP: base = "Bluetooth"; break;
            case AudioDeviceInfo.TYPE_BLUETOOTH_SCO: base = "Bluetooth (manos libres)"; break;
            case AudioDeviceInfo.TYPE_USB_DEVICE: base = "USB"; break;
            case AudioDeviceInfo.TYPE_USB_HEADSET: base = "USB auriculares"; break;
            case AudioDeviceInfo.TYPE_USB_ACCESSORY: base = "USB accesorio"; break;
            case AudioDeviceInfo.TYPE_HDMI: base = "HDMI"; break;
            case AudioDeviceInfo.TYPE_DOCK: base = "Dock"; break;
            case AudioDeviceInfo.TYPE_LINE_ANALOG: base = "Línea"; break;
            case AudioDeviceInfo.TYPE_LINE_DIGITAL: base = "Línea digital"; break;
            default: base = "Salida " + d.getType(); break;
        }
        if (product != null && product.length() > 0) {
            String p = product.toString();
            if (!p.equalsIgnoreCase(base)) return base + ": " + p;
        }
        return base;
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
