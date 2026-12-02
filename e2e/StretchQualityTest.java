package com.neuromix.ai;

import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;

/**
 * Mide la calidad del estirado: cuanto ensucia el espectro (ese timbre
 * metalico del que se queja el oido) y como trata los transitorios.
 *
 * No es un test de "pasa o falla" estricto, es una medida que se compara entre
 * versiones del motor. Imprime los numeros y solo falla si se pasa de un
 * umbral amplio (asi detecta regresiones gordas).
 */
public final class StretchQualityTest {

    private static final int RATE = 44100;
    private static int fails;

    public static void main(String[] args) throws Exception {
        File dir = new File("build\\stretch");
        dir.mkdirs();

        // 1. Un tono puro: todo lo que salga fuera de 440 Hz es ruido del motor.
        File tone = writeTone(dir, "tono440.pcm", 3.0, new double[] {440});
        double leak13 = leakage(tone, 1.3, 440, 12);
        double leak08 = leakage(tone, 0.8, 440, 12);
        System.out.println("  fuga fuera de banda, seno 440 a 1.3x: " + fmt(leak13) + " dB");
        System.out.println("  fuga fuera de banda, seno 440 a 0.8x: " + fmt(leak08) + " dB");

        // 2. Dos tonos: los productos de intermodulacion son la otra cara del
        //    mismo defecto y suenan como una tercera nota fantasma.
        File two = writeTone(dir, "dos.pcm", 3.0, new double[] {440, 660});
        double inter = intermod(two, 1.3, new double[] {440, 660}, 12);
        System.out.println("  intermodulacion, 440+660 a 1.3x: " + fmt(inter) + " dB");

        // 3. Armonicos con fases distintas: es lo que rompe el solape a secas.
        //    Si la fase entre ventanas no cuadra, los armonicos se cancelan o
        //    se refuerzan a saltos: eso es el timbre metalico del oido.
        File harm = writeHarmonics(dir, "arm.pcm", 3.0, 220, 12);
        double hl = armonicError(harm, 1.3, 220, 12);
        double hl08 = armonicError(harm, 0.8, 220, 12);
        System.out.println("  desvio armonico a 1.3x: " + fmt(hl) + " dB rms");
        System.out.println("  desvio armonico a 0.8x: " + fmt(hl08) + " dB rms");

        // 4. Transitorios: golpes secos. Se mide que todos los ataques salgan
        //    con la misma fuerza y con el mismo filo (nada de arrastres).
        File hits = writeHits(dir, "golpes.pcm", 3.0);
        double[] t = transients(hits, 1.3);
        System.out.println("  golpes a 1.3x: nivel " + fmt(20 * Math.log10(t[0]))
                + " dB, dispersion " + fmt(20 * Math.log10(t[1])) + " dB, filo " + fmt(t[2]));
        // Comprimir (0,8x) es el caso que el oido nota como arrastre.
        double[] t08 = transients(hits, 0.8);
        System.out.println("  golpes a 0.8x: nivel " + fmt(20 * Math.log10(t08[0]))
                + " dB, dispersion " + fmt(20 * Math.log10(t08[1])) + " dB, filo " + fmt(t08[2]));

        // Umbrales amplios: solo avisan de una regresion clara.
        check("fuga a 1.3x por debajo de -35 dB", leak13 < -35, fmt(leak13));
        check("fuga a 0.8x por debajo de -35 dB", leak08 < -35, fmt(leak08));
        check("intermodulacion por debajo de -35 dB", inter < -35, fmt(inter));
        check("armonicos a 1.3x sin cancelarse", hl < 0.5, fmt(hl));
        check("armonicos a 0.8x sin cancelarse", hl08 < 0.5, fmt(hl08));
        check("los golpes salen parejos", 20 * Math.log10(t[1]) < 1.5, fmt(20 * Math.log10(t[1])));
        check("los golpes mantienen el filo", t[2] > 0.25, fmt(t[2]));
        check("los golpes a 0.8x salen parejos", 20 * Math.log10(t08[1]) < 3.5, fmt(20 * Math.log10(t08[1])));
        check("a 0.8x los golpes mantienen el filo", t08[2] > 0.25, fmt(t08[2]));

        File[] left = dir.listFiles();
        if (left != null) {
            for (File f : left) f.delete();
        }
        dir.delete();

        System.out.println("StretchQualityTest: " + (fails == 0 ? "OK" : fails + " fallos"));
        if (fails != 0) System.exit(1);
    }

    // ------------------------------------------------------------ medidas

    /**
     * Energia fuera de las bandas de interes respecto a la energia dentro,
     * en dB. Cuanto mas negativo, mas limpio.
     */
    private static double leakage(File file, double step, double hz, double tol)
            throws Exception {
        PcmTrack p = PcmTrack.open(file);
        p.setKeyLock(true);
        p.setGainImmediate(1f);
        float[] out = render(p, 4096 + 8192, step);
        double[] re = new double[8192];
        double[] im = new double[8192];
        fill(out, 4096, re, im);
        fft(re, im);
        double total = power(re, im, 0, 8192 / 2); // solo la mitad positiva
        double main = band(re, im, 8192, hz - tol, hz + tol);
        return 10 * Math.log10(Math.max(1e-30, (total - main) / Math.max(1e-30, main)));
    }

    /** Energia fuera de las dos notas (una fuga por debajo no vale si crea notas). */
    private static double intermod(File file, double step, double[] hz, double tol)
            throws Exception {
        PcmTrack p = PcmTrack.open(file);
        p.setKeyLock(true);
        p.setGainImmediate(1f);
        float[] out = render(p, 4096 + 8192, step);
        double[] re = new double[8192];
        double[] im = new double[8192];
        fill(out, 4096, re, im);
        fft(re, im);
        double total = power(re, im, 0, 8192 / 2); // solo la mitad positiva
        double main = 0;
        for (double f : hz) main += band(re, im, 8192, f - tol, f + tol);
        return 10 * Math.log10(Math.max(1e-30, (total - main) / Math.max(1e-30, main)));
    }

    /**
     * Devuelve {nivel medio de los ataques, dispersion entre ellos, filo}.
     * El filo es pico / rms de 5 ms centrado en el pico: cerca de 1 significa
     * que el golpe se ha desparramado.
     */
    private static double[] transients(File file, double step) throws Exception {
        PcmTrack p = PcmTrack.open(file);
        p.setKeyLock(true);
        p.setGainImmediate(1f);
        // La salida dura 1/step de lo que dura la entrada: los golpes, que en
        // la fuente van cada 0,5 s, salen cada 0,5/step segundos.
        float[] out = render(p, 4096 + (int) (RATE * 3 / step), step);
        int n = RATE * 3;
        int from = 4096;
        int period = (int) (0.5 * RATE / step);
        double[] peaks = new double[16];
        double[] sharp = new double[16];
        int found = 0;
        // Los golpes van cada 0,5 s: se busca el maximo en cada ventana.
        for (int k = 0; k < 16 && found < 16; k++) {
            int lo = from + k * period;
            int hi = Math.min(out.length / 2, lo + (int) (period * 0.85));
            if (hi - lo < 1000) break;
            int at = lo;
            double best = 0;
            for (int i = lo; i < hi; i++) {
                double v = Math.abs(out[i * 2]);
                if (v > best) {
                    best = v;
                    at = i;
                }
            }
            if (best < 0.02) continue;
            double e = 0;
            int a = Math.max(from, at - 110);
            int b = Math.min(n + from, at + 110);
            for (int i = a; i < b; i++) e += out[i * 2] * out[i * 2];
            double rms = Math.sqrt(e / Math.max(1, b - a));
            peaks[found] = best;
            sharp[found] = rms > 0 ? rms / best : 0;
            found++;
        }
        if (found == 0) return new double[] {1e-9, 1e9, 0};
        // El ultimo tramo puede cortarse antes de que entre el golpe: se
        // descarta lo que este 6 dB por debajo del mas fuerte.
        double top = 0;
        for (int i = 0; i < found; i++) top = Math.max(top, peaks[i]);
        int kept = 0;
        double sum = 0, mn = 1e9, mx = 0, sh = 0;
        for (int i = 0; i < found; i++) {
            if (peaks[i] < top * 0.5) continue;
            kept++;
            sum += peaks[i];
            mn = Math.min(mn, peaks[i]);
            mx = Math.max(mx, peaks[i]);
            sh += sharp[i];
        }
        if (kept == 0) return new double[] {1e-9, 1e9, 0};
        // dispersion: relacion max/min (1 significa todos iguales).
        return new double[] {sum / kept, mx / Math.max(1e-9, mn), 1.0 - sh / kept};
    }

    private static float[] render(PcmTrack p, int frames, double step) {
        int block = 512;
        float[] all = new float[frames * 2];
        float[] b = new float[block * 2];
        int at = 0;
        while (at < frames) {
            java.util.Arrays.fill(b, 0f);
            int n = Math.min(block, frames - at);
            if (!p.render(b, n, (float) step, 1f)) break;
            System.arraycopy(b, 0, all, at * 2, n * 2);
            at += n;
        }
        return all;
    }

    // ------------------------------------------------------------- senales

    private static File writeTone(File dir, String name, double seconds, double[] hz)
            throws Exception {
        File f = new File(dir, name);
        int frames = (int) (RATE * seconds);
        DataOutputStream out = openPcm(f, frames);
        for (int i = 0; i < frames; i++) {
            double v = 0;
            for (double h : hz) v += Math.sin(2.0 * Math.PI * h * i / RATE);
            v = v / hz.length * 0.45;
            writeStereo(out, v);
        }
        out.close();
        return f;
    }

    /**
     * Compara el peso relativo de cada armonico con el de la misma pista a
     * 1,0x (donde el WSOLA reconstruye la senal exacta). Devuelve la desviacion
     * rms en dB: 0 seria un estirado transparente.
     */
    private static double armonicError(File file, double step, double f0, int count)
            throws Exception {
        double[] ref = armonicPower(file, 1.0, f0, count);
        double[] out = armonicPower(file, step, f0, count);
        double sr = 0, so = 0;
        for (int k = 0; k < count; k++) {
            sr += ref[k];
            so += out[k];
        }
        double err = 0;
        int n = 0;
        for (int k = 0; k < count; k++) {
            double a = ref[k] / Math.max(1e-30, sr);
            double b = out[k] / Math.max(1e-30, so);
            if (a < 1e-8) continue;
            double d = 10 * Math.log10(Math.max(1e-12, b) / a);
            err += d * d;
            n++;
        }
        return n == 0 ? 0 : Math.sqrt(err / n);
    }

    private static double[] armonicPower(File file, double step, double f0, int count)
            throws Exception {
        PcmTrack p = PcmTrack.open(file);
        p.setKeyLock(true);
        p.setGainImmediate(1f);
        float[] out = render(p, 4096 + 8192, step);
        double[] re = new double[8192];
        double[] im = new double[8192];
        fill(out, 4096, re, im);
        fft(re, im);
        double[] r = new double[count];
        for (int k = 1; k <= count; k++) {
            r[k - 1] = band(re, im, 8192, f0 * k - 8, f0 * k + 8);
        }
        return r;
    }

    /** Armonicos de una fundamental con fases repartidas (senal tipo instrumento). */
    private static File writeHarmonics(File dir, String name, double seconds,
                                       double f0, int count) throws Exception {
        File f = new File(dir, name);
        int frames = (int) (RATE * seconds);
        DataOutputStream out = openPcm(f, frames);
        for (int i = 0; i < frames; i++) {
            double v = 0;
            for (int h = 1; h <= count; h++) {
                // fase pseudoaleatoria pero fija: el ataque no es simetrico
                double ph = (h * 7 % 11) * 0.61;
                v += Math.sin(2.0 * Math.PI * f0 * h * i / RATE + ph) / h;
            }
            writeStereo(out, v * 0.22);
        }
        out.close();
        return f;
    }

    /** Golpes secos cada 0,5 s con decaimiento corto: un ataque y su cola. */
    private static File writeHits(File dir, String name, double seconds) throws Exception {
        File f = new File(dir, name);
        int frames = (int) (RATE * seconds);
        DataOutputStream out = openPcm(f, frames);
        double period = 0.5 * RATE;
        for (int i = 0; i < frames; i++) {
            double t = i % period;
            double v = 0;
            if (t < 0.25 * RATE) {
                // ruido filtrado con caida exponencial de 120 ms
                double env = Math.exp(-t / (0.035 * RATE));
                double rnd = ((i * 1103515245L + 12345) & 0x7FFFFFFF) / 2147483648.0 - 0.5;
                v = rnd * env * 0.9;
            }
            writeStereo(out, v);
        }
        out.close();
        return f;
    }

    private static DataOutputStream openPcm(File f, int frames) throws Exception {
        DataOutputStream out = new DataOutputStream(new FileOutputStream(f));
        out.writeInt(0x4E4D5831);
        out.writeInt(RATE);
        out.writeInt(2);
        out.writeLong(frames);
        return out;
    }

    private static void writeStereo(DataOutputStream out, double v) throws Exception {
        short s = (short) Math.max(-32768, Math.min(32767, Math.round(v * 32000.0)));
        out.writeByte(s & 0xFF);
        out.writeByte((s >> 8) & 0xFF);
        out.writeByte(s & 0xFF);
        out.writeByte((s >> 8) & 0xFF);
    }

    // ---------------------------------------------------------- analisis

    private static void fill(float[] out, int from, double[] re, double[] im) {
        int n = re.length;
        for (int i = 0; i < n; i++) {
            double w = 0.5 - 0.5 * Math.cos(2.0 * Math.PI * i / n);
            re[i] = out[(from + i) * 2] * w;
            im[i] = 0;
        }
    }

    /** FFT radix-2 iterativa (n potencia de dos). */
    private static void fft(double[] re, double[] im) {
        int n = re.length;
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) {
                double t = re[i]; re[i] = re[j]; re[j] = t;
                t = im[i]; im[i] = im[j]; im[j] = t;
            }
        }
        for (int len = 2; len <= n; len <<= 1) {
            double ang = -2 * Math.PI / len;
            double wr = Math.cos(ang), wi = Math.sin(ang);
            for (int i = 0; i < n; i += len) {
                double cr = 1, ci = 0;
                for (int k = 0; k < len / 2; k++) {
                    int a = i + k, b = i + k + len / 2;
                    double xr = re[b] * cr - im[b] * ci;
                    double xi = re[b] * ci + im[b] * cr;
                    re[b] = re[a] - xr;
                    im[b] = im[a] - xi;
                    re[a] += xr;
                    im[a] += xi;
                    double nr = cr * wr - ci * wi;
                    ci = cr * wi + ci * wr;
                    cr = nr;
                }
            }
        }
    }

    private static double power(double[] re, double[] im, int from, int to) {
        double s = 0;
        for (int i = from; i < to; i++) s += re[i] * re[i] + im[i] * im[i];
        return s;
    }

    /** Suma de potencia en las frecuencias de la banda [lo, hi]. */
    private static double band(double[] re, double[] im, int n, double lo, double hi) {
        double s = 0;
        double bin = (double) RATE / n;
        int a = Math.max(1, (int) Math.floor(lo / bin));
        int b = Math.min(n / 2 - 1, (int) Math.ceil(hi / bin));
        for (int i = a; i <= b; i++) s += re[i] * re[i] + im[i] * im[i];
        return s;
    }

    private static String fmt(double v) {
        return String.format(java.util.Locale.US, "%.2f", v);
    }

    private static void check(String name, boolean ok, String got) {
        if (!ok) {
            fails++;
            System.out.println("  FALLO " + name + " -> " + got);
        }
    }
}
