package com.neuromix.ai;

/**
 * Convierte paquetes BLE MIDI (con timestamps de 13 bits) a flujo MIDI 1.0.
 *
 * Se deja aparte, sin importar nada de Android, para poder probarlo en la
 * suite de la JVM con paquetes reales. {@link MidiBle} solo se encarga del
 * Bluetooth y le pasa los bytes.
 *
 * Formato de un paquete según la especificación BLE MIDI:
 *   [0b10 t12..t7] [0b1 t6..t0]  <mensajes MIDI>
 * y el mismo par de timestamp puede aparecer entre mensajes o incluso entre
 * el byte de estado y sus datos. El truco para deshacerlo:
 *   - un dato MIDI siempre es < 0x80;
 *   - un estado (0x80-0xEF) siempre va seguido de datos;
 *   - un timestamp va seguido de otro byte con el bit 7 alto.
 */
final class MidiBleCodec {

    private MidiBleCodec() {
    }

    /**
     * Escribe en {@code out} el MIDI 1.0 equivalente y devuelve cuántos bytes
     * se han escrito. Si el paquete no trae nada útil devuelve 0.
     */
    static int decode(byte[] data, byte[] out) {
        if (data == null || out == null || data.length < 3 || out.length < 4) return 0;
        int n = Math.min(data.length, out.length);
        int i = 0;
        int count = 0;
        // Cabecera: dos bytes de timestamp al principio de cada paquete.
        if ((data[0] & 0x80) != 0 && (data[1] & 0x80) != 0) {
            i = 2;
        }
        int need = 0; // bytes de datos que faltan del mensaje en curso
        while (i < n && count < out.length - 2) {
            int b = data[i] & 0xFF;
            if (b < 0x80) {
                out[count++] = (byte) b;
                if (need > 0) need--;
                i++;
                continue;
            }
            if (b >= 0xF0) {
                if (b >= 0xF8) {
                    i++;            // reloj y activo: un byte, no sirven aquí
                    continue;
                }
                break;              // SysEx y system common: se ignoran
            }
            if (need > 0) {
                i += 2;             // timestamp a mitad del mensaje
                continue;
            }
            // Frontera de mensaje: ver comentario de la clase.
            if (b <= 0xBF && i + 1 < n && (data[i + 1] & 0x80) != 0) {
                i += 2;
                continue;
            }
            out[count++] = (byte) b;
            need = (b >= 0xC0 && b <= 0xDF) ? 1 : 2;
            i++;
        }
        return count;
    }
}
