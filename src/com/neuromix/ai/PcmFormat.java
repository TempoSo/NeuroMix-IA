package com.neuromix.ai;

/**
 * Formato del PCM decodificado que guarda el motor en la caché.
 *
 * Sin una sola importación de Android a propósito: así la suite puede probar el
 * mapeo y el remuestreo en la JVM, sin emulador ni dispositivo.
 *
 * Cabecera de 20 bytes, big-endian (la lee RandomAccessFile):
 *   int  magic "NMX1"
 *   int  frecuencia (Hz)
 *   int  canales originales (informativo)
 *   long frames
 * Después, {@code frames * 4} bytes de PCM estéreo 16 bits little-endian.
 */
final class PcmFormat {

    static final int MAGIC = 0x4E4D5831; // "NMX1"
    static final int HEADER = 20;
    static final int BYTES_PER_FRAME = 4; // 2 canales x 2 bytes

    private PcmFormat() {
    }
}
