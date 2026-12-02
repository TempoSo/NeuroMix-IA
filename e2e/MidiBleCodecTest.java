package com.neuromix.ai;

import java.util.ArrayList;
import java.util.List;

/**
 * Pruebas del traductor BLE MIDI a MIDI 1.0 en JVM pura.
 *
 * Los paquetes de ejemplo se construyen a mano siguiendo la especificación
 * (cabecera de timestamp de 13 bits en dos bytes), que es exactamente lo que
 * manda una controladora BLE real. No sustituye a probar con hardware: cubre
 * que el parser no se coma notas ni confunda un estado con un timestamp.
 */
public final class MidiBleCodecTest {

    private static int passed;
    private static final List<String> failures = new ArrayList<String>();

    private static void check(String name, boolean ok, String detail) {
        if (ok) {
            passed++;
        } else {
            failures.add(name + (detail == null ? "" : " -> " + detail));
        }
    }

    private static String hex(byte[] data, int count) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < count; i++) {
            if (i > 0) sb.append(' ');
            sb.append(String.format("%02X", data[i] & 0xFF));
        }
        return sb.toString();
    }

    private static void expect(String name, byte[] packet, String expectedHex) {
        byte[] out = new byte[64];
        int n = MidiBleCodec.decode(packet, out);
        String got = hex(out, n);
        check(name, got.equals(expectedHex),
                "esperado [" + expectedHex + "] obtenido [" + got + "]");
    }

    private static byte[] bytes(int... values) {
        byte[] out = new byte[values.length];
        for (int i = 0; i < values.length; i++) out[i] = (byte) values[i];
        return out;
    }

    public static void main(String[] args) {
        // Nota con cabecera de timestamp: [ts][ts] 90 3C 7F
        expect("note on con cabecera",
                bytes(0x81, 0x80, 0x90, 0x3C, 0x7F), "90 3C 7F");

        // Note off: 0x80 es un estado, no debe confundirse con un timestamp.
        expect("note off no se come la nota",
                bytes(0x81, 0x80, 0x80, 0x3C, 0x00), "80 3C 00");

        // Control change: 0xB0 también cae en el rango de los timestamps.
        expect("control change",
                bytes(0x81, 0x80, 0xB0, 0x07, 0x64), "B0 07 64");

        // Timestamp entre dos mensajes completos.
        expect("timestamp entre mensajes",
                bytes(0x81, 0x80, 0x90, 0x3C, 0x7F, 0x82, 0x81, 0x90, 0x3E, 0x7F),
                "90 3C 7F 90 3E 7F");

        // Recuperación: un timestamp metido entre los datos de un mensaje.
        // La especificación no lo permite, pero hay mandos que lo hacen.
        expect("timestamp entre datos",
                bytes(0x81, 0x80, 0x90, 0x3C, 0x82, 0x81, 0x7F),
                "90 3C 7F");

        // Running status: otra nota sin repetir el 0x90.
        expect("running status",
                bytes(0x81, 0x80, 0x90, 0x3C, 0x7F, 0x3E, 0x7F),
                "90 3C 7F 3E 7F");

        // Program change: un solo byte de datos.
        expect("program change",
                bytes(0x81, 0x80, 0xC0, 0x05), "C0 05");

        // Pitch bend: dos datos, y el estado 0xE0 va tras un timestamp.
        expect("pitch bend",
                bytes(0x81, 0x80, 0xE0, 0x00, 0x40), "E0 00 40");

        // SysEx: no se usa para controlar decks y no debe romper nada.
        expect("sysex se ignora",
                bytes(0x81, 0x80, 0xF0, 0x7D, 0x01, 0xF7), "");

        // Reloj MIDI (0xF8) intercalado: un solo byte, se descarta.
        expect("reloj intercalado",
                bytes(0x81, 0x80, 0x90, 0x3C, 0xF8, 0x7F), "90 3C 7F");

        // Paquete solo con timestamps (keepalive): no produce nada.
        expect("paquete vacio", bytes(0x81, 0x80), "");

        // Un paquete truncado a mitad de nota no debe desbordar.
        byte[] out = new byte[64];
        int n = MidiBleCodec.decode(bytes(0x81, 0x80, 0x90), out);
        check("paquete truncado", n == 1 && (out[0] & 0xFF) == 0x90,
                "obtenido " + hex(out, n));

        // Sin cabecera de timestamp también se acepta (algunos stacks la omiten).
        expect("sin cabecera",
                bytes(0x90, 0x40, 0x7F), "90 40 7F");

        // Búfer de salida pequeño: no debe escribir fuera ni colgarse.
        byte[] tiny = new byte[4];
        int count = MidiBleCodec.decode(
                bytes(0x81, 0x80, 0x90, 0x3C, 0x7F, 0x90, 0x3E, 0x7F), tiny);
        check("buffer pequeno no desborda", count <= tiny.length,
                "count=" + count);

        // Entradas nulas o vacías.
        check("nulo no rompe", MidiBleCodec.decode(null, out) == 0, null);
        check("corto no rompe", MidiBleCodec.decode(bytes(0x81), out) == 0, null);

        System.out.println("MidiBleCodecTest: " + passed + " casos OK, "
                + failures.size() + " fallos");
        for (String f : failures) System.out.println("  FALLO " + f);
        if (!failures.isEmpty()) System.exit(1);
    }
}
