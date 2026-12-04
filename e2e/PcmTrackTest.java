package com.neuromix.ai;

import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

/**
 * Pruebas del acceso al PCM y del remuestreo lineal, en JVM pura.
 *
 * Comprueba la interpolación, la rampa de ganancia (que evita el chasquido al
 * arrancar), los saltos y el final de pista. No sustituye a oírlo en el móvil:
 * aquí solo se verifica la aritmética del motor.
 */
public final class PcmTrackTest {

    private static final float FULL = 32768f;
    private static int passed;
    private static final List<String> failures = new ArrayList<String>();

    private static void check(String name, boolean ok, String detail) {
        if (ok) passed++;
        else failures.add(name + (detail == null ? "" : " -> " + detail));
    }

    private static void near(String name, double got, double want, double eps) {
        check(name, Math.abs(got - want) <= eps, "esperado " + want + " obtenido " + got);
    }

    /** Compara con un valor PCM crudo, ya normalizado por el motor. */
    private static void nearRaw(String name, double got, double raw) {
        near(name, got, raw / FULL, 1e-6);
    }

    private static void header(DataOutputStream out, int rate, int frames) throws Exception {
        out.writeInt(0x4E4D5831); // NMX1
        out.writeInt(rate);
        out.writeInt(2);
        out.writeLong(frames);
    }

    /** Muestra PCM en little-endian, igual que escribe el decodificador. */
    private static void le(DataOutputStream out, short v) throws Exception {
        out.writeByte(v & 0xFF);
        out.writeByte((v >> 8) & 0xFF);
    }

    /** Izquierda = número de frame, derecha = negativo. Sirve para la interpolación. */
    private static File writeRamp(File dir, String name, int rate, int frames) throws Exception {
        File f = new File(dir, name);
        DataOutputStream out = new DataOutputStream(new FileOutputStream(f));
        header(out, rate, frames);
        for (int i = 0; i < frames; i++) {
            le(out, (short) i);
            le(out, (short) -i);
        }
        out.close();
        return f;
    }

    /** Tono constante en 16384 (0.5 exacto): sirve para medir solo la ganancia. */
    private static File writeTone(File dir, String name, int rate, int frames, short value)
            throws Exception {
        File f = new File(dir, name);
        DataOutputStream out = new DataOutputStream(new FileOutputStream(f));
        header(out, rate, frames);
        for (int i = 0; i < frames; i++) {
            le(out, value);
            le(out, (short) -value);
        }
        out.close();
        return f;
    }

    private static void blank(float[] buf) {
        java.util.Arrays.fill(buf, 0f);
    }

    public static void main(String[] args) throws Exception {
        File dir = new File(System.getProperty("java.io.tmpdir"), "nmx-pcm-test-" + System.nanoTime());
        if (!dir.mkdirs()) throw new IllegalStateException("sin directorio temporal");

        // ------------------------------------------------ cabecera y metadatos
        File f = writeRamp(dir, "ok.pcm", 8000, 800);
        PcmTrack t = PcmTrack.open(f);
        check("abre el PCM", t != null, null);
        if (t == null) {
            finish();
            return;
        }
        // Aquí se mide el remuestreo lineal, no el key lock.
        t.setKeyLock(false);
        check("rate", t.rate == 8000, "got " + t.rate);
        check("frames", t.frames == 800, "got " + t.frames);
        near("duracion", t.durationSec(), 0.1, 1e-9);
        near("posicion inicial", t.positionMs(), 0, 0);

        // -------------------------------------------------- interpolación 1:1
        float[] mix = new float[400 * 2];
        t.setGainImmediate(1f);
        blank(mix);
        boolean alive = t.render(mix, 100, 1.0, 1f);
        check("render 100 sigue vivo", alive, null);
        near("muestra 0 izquierda", mix[0], 0, 1e-9);
        nearRaw("muestra 1 izquierda", mix[2], 1);
        nearRaw("muestra 50 izquierda", mix[100], 50);
        nearRaw("muestra 50 derecha", mix[101], -50);
        near("posicion tras 100 frames", t.positionMs(), 12, 0.001); // 100/8000 s

        // ------------------------------------------------ velocidad 0.5 (mitad)
        t.rewind();
        t.setGainImmediate(1f);
        blank(mix);
        t.render(mix, 10, 0.5, 1f);
        nearRaw("interpola 0", mix[0], 0);
        nearRaw("interpola 0.5", mix[2], 0.5);
        nearRaw("interpola 1", mix[4], 1);
        nearRaw("interpola 1.5", mix[6], 1.5);
        nearRaw("interpola 2", mix[8], 2);

        // ---------------------------------------------- velocidad 2 (doble)
        t.rewind();
        t.setGainImmediate(1f);
        blank(mix);
        t.render(mix, 5, 2.0, 1f);
        nearRaw("doble 0", mix[0], 0);
        nearRaw("doble 2", mix[2], 2);
        nearRaw("doble 4", mix[4], 4);
        nearRaw("doble 8", mix[8], 8);

        // ------------------------------------------------- rampa de ganancia
        PcmTrack tone = PcmTrack.open(writeTone(dir, "tono.pcm", 8000, 800, (short) 16384));
        check("abre el tono", tone != null, null);
        if (tone != null) {
            tone.setKeyLock(false);
            // De 0 a 1 en cuatro frames: 0.125, 0.25, 0.375 y 0.5.
            blank(mix);
            tone.render(mix, 4, 1.0, 1f);
            near("rampa 1/4", mix[0], 0.125, 1e-6);
            near("rampa 2/4", mix[2], 0.25, 1e-6);
            near("rampa 3/4", mix[4], 0.375, 1e-6);
            near("rampa 4/4", mix[6], 0.5, 1e-6);
            // La siguiente llamada ya arranca a ganancia plena: sin nuevo fundido.
            blank(mix);
            tone.render(mix, 2, 1.0, 1f);
            near("ganancia persiste", mix[0], 0.5, 1e-6);
            near("ganancia persiste 2", mix[2], 0.5, 1e-6);
            // Bajar la ganancia también es suave.
            blank(mix);
            tone.render(mix, 4, 1.0, 0f);
            near("baja a 0 sin salto", mix[0], 0.375, 1e-6);
            near("baja a 0 final", mix[6], 0.0, 1e-6);
        }

        // ------------------------------------------------------------ saltos
        t.seekMs(-500);
        near("seek negativo a 0", t.positionMs(), 0, 0);
        t.seekMs(50); // 400 frames de 800
        near("seek a 50 ms", t.positionMs(), 50, 0.001);
        t.seekMs(999999);
        check("seek mas alla del final se recorta",
                t.positionMs() <= (int) (t.frames * 1000 / t.rate), "got " + t.positionMs());

        // ------------------------------------------------------------- loop
        t.setKeyLock(false);
        t.seekMs(15);
        t.setGainImmediate(1f);
        t.setLoopSec(0.010, 0.020);
        check("loop activo", t.hasLoop(), null);
        near("loop inicio", t.loopStartSec(), 0.010, 1e-6);
        near("loop fin", t.loopEndSec(), 0.020, 1e-6);
        blank(mix);
        boolean loopAlive = t.render(mix, 200, 1.0, 1f);
        check("loop sigue sonando", loopAlive, null);
        check("loop no pasa del fin", t.positionMs() <= 20, "got " + t.positionMs());
        check("loop no vuelve antes del inicio", t.positionMs() >= 10, "got " + t.positionMs());
        // A los 40 frames (15 -> 20 ms) el bucle salta al frame 80 (10 ms).
        nearRaw("loop salta al inicio", mix[80], 80);
        nearRaw("loop continua", mix[82], 81);
        t.clearLoop();
        check("loop borrado", !t.hasLoop(), null);

        // ------------------------------------------------------------- final
        t.seekMs(99);
        check("no esta al final antes de renderizar", !t.atEnd(), null);
        boolean more = t.render(mix, 400, 1.0, 1f);
        check("render avisa del final", !more, null);
        check("atEnd tras renderizar", t.atEnd(), null);
        // Volver a renderizar no explota ni escribe fuera del búfer.
        java.util.Arrays.fill(mix, 0f);
        check("render en el final no revienta", !t.render(mix, 10, 1.0, 1f), null);

        // ---------------------------------------- archivos que no deben abrir
        File wrongMagic = new File(dir, "magic.pcm");
        DataOutputStream bad = new DataOutputStream(new FileOutputStream(wrongMagic));
        bad.writeInt(0x12345678);
        bad.writeInt(8000);
        bad.writeInt(2);
        bad.writeLong(10);
        bad.close();
        check("magic incorrecto se rechaza", PcmTrack.open(wrongMagic) == null, null);

        File truncated = new File(dir, "corto.pcm");
        DataOutputStream cut = new DataOutputStream(new FileOutputStream(truncated));
        cut.writeInt(0x4E4D5831);
        cut.writeInt(8000);
        cut.close();
        check("cabecera corta se rechaza", PcmTrack.open(truncated) == null, null);

        File lying = new File(dir, "miente.pcm");
        DataOutputStream lie = new DataOutputStream(new FileOutputStream(lying));
        lie.writeInt(0x4E4D5831);
        lie.writeInt(8000);
        lie.writeInt(2);
        lie.writeLong(1000); // dice 1000 frames pero no los trae
        lie.writeShort(1);
        lie.close();
        check("tamano que no cuadra se rechaza", PcmTrack.open(lying) == null, null);

        File wrongRate = new File(dir, "rate.pcm");
        DataOutputStream wr = new DataOutputStream(new FileOutputStream(wrongRate));
        wr.writeInt(0x4E4D5831);
        wr.writeInt(10); // 10 Hz no es audio
        wr.writeInt(2);
        wr.writeLong(4);
        wr.write(new byte[16]);
        wr.close();
        check("rate absurdo se rechaza", PcmTrack.open(wrongRate) == null, null);

        check("archivo inexistente se rechaza",
                PcmTrack.open(new File(dir, "no-existe.pcm")) == null, null);

        // -------------------------------------------- PCM de 16 bits extremo
        File loud = new File(dir, "fuerte.pcm");
        RandomAccessFile raf = new RandomAccessFile(loud, "rw");
        raf.writeInt(0x4E4D5831);
        raf.writeInt(8000);
        raf.writeInt(2);
        raf.writeLong(4);
        ByteBuffer bb = ByteBuffer.allocate(16).order(ByteOrder.nativeOrder());
        for (int i = 0; i < 4; i++) {
            bb.putShort((short) 32767);
            bb.putShort((short) -32768);
        }
        raf.write(bb.array());
        raf.close();
        PcmTrack full = PcmTrack.open(loud);
        check("abre PCM a tope", full != null, null);
        if (full != null) {
            full.setKeyLock(false);
            full.setGainImmediate(1f);
            float[] m = new float[8];
            full.render(m, 3, 1.0, 1f);
            near("32767 normalizado", m[0], 32767.0 / FULL, 1e-6);
            near("-32768 es -1 exacto", m[1], -1.0, 1e-6);
            check("entrada a tope no se sale de rango",
                    Math.abs(m[0]) <= 1f && Math.abs(m[1]) <= 1f, null);
        }

        delete(dir);
        finish();
    }

    private static void delete(File dir) {
        File[] files = dir.listFiles();
        if (files != null) for (File f : files) f.delete();
        dir.delete();
    }

    private static void finish() {
        System.out.println("PcmTrackTest: " + passed + " casos OK, " + failures.size() + " fallos");
        for (String f : failures) System.out.println("  FALLO " + f);
        if (!failures.isEmpty()) System.exit(1);
    }
}
