package com.neuromix.ai;

/**
 * Cadena de efectos de un deck, dentro del motor propio (fase 3).
 *
 * Hasta la 1.4 el EQ, el filtro y el reverb eran {@code AudioEffect} de Android
 * colgados de la sesion del {@code MediaPlayer}. Con el motor activo ese
 * reproductor esta en pausa, asi que los tres mandos no hacian nada (BUG-18).
 * Aqui van en la ruta de la senal: se aplican a las muestras antes de la
 * ganancia del deck, en el mismo hilo de audio.
 *
 * Orden: EQ de 3 bandas (estante de graves, campana de medios, estante de
 * agudos) -> filtro paso bajo con barrido -> reverb corto. Las bandas, el
 * filtro y el reverb se suman; con todo a cero la cadena no toca la senal
 * (identidad exacta).
 *
 * Los parametros se escriben desde el hilo principal y se leen en el hilo de
 * audio. Cada cambio sube {@link #generation}; el hilo de audio recalcula los
 * coeficientes al principio del bloque solo si cambio algo.
 */
final class DeckFx {

    static final int LOW = 0;
    static final int MID = 1;
    static final int HIGH = 2;

    /** Frecuencias de las tres bandas, las de un EQ de DJ. */
    private static final double LOW_HZ = 120;
    private static final double MID_HZ = 1000;
    private static final double HIGH_HZ = 8000;
    /**
     * El boton BASS. Un estante a 120 Hz no se oye en el altavoz del movil,
     * que no baja de ~200 Hz. Por eso el empuje principal va en un pico ancho
     * a 150 Hz (+10 dB, lo que suena a "mas graves" incluso en un altavoz
     * pequeno) y se suma un estante en 80 Hz para los sistemas con subgrave.
     */
    private static final double BASS_HZ = 150;
    private static final double BASS_DB = 10;
    private static final double BASS_Q = 0.75;
    private static final double BASS_SUB_HZ = 80;
    private static final double BASS_SUB_DB = 6;
    /** El boton EQ: curva suave encima del EQ manual. */
    private static final double[] PRESET_CLASSIC = {4, -3, 4};
    private static final double[] PRESET_ISOLATOR = {6, -6, 6};
    /** El boton REVERB: mas presencia que el 30 % inicial, que apenas se oia. */
    private static final float REVERB_MIX = 0.42f;
    /** Extremos del barrido del filtro, en Hz. */
    private static final double FILTER_OPEN = 18000;
    private static final double FILTER_CLOSED = 180;
    private static final double MAX_DB = 18;

    private final int rate;
    private final Biquad low = new Biquad();
    private final Biquad mid = new Biquad();
    private final Biquad high = new Biquad();
    /** Empuje del boton BASS: pico audible en altavoz + subgrave para equipo. */
    private final Biquad bassPeak = new Biquad();
    private final Biquad bassSub = new Biquad();
    private final Biquad filter = new Biquad();
    private final SchroederReverb reverb;

    private volatile int generation = 1;
    private volatile int lowDb;
    private volatile int midDb;
    private volatile int highDb;
    private volatile boolean bassOn;
    private volatile boolean eqPresetOn;
    private volatile boolean presetIsolator;
    private volatile boolean filterOn;
    private volatile int filterStrength;
    private volatile int filterQ = 2;
    private volatile boolean reverbOn;

    private int applied;
    /** Ultima mezcla de reverb pedida, para no recalcular en cada bloque. */
    private boolean appliedReverb;

    /**
     * Diagnostico de niveles por banda en logcat (tag NeuroMixFx). Se dejo en
     * false tras medir el FX en el movil: activarlo escribe una linea por
     * segundo y no debe viajar en el build de release.
     */
    private static final boolean TRACE = false;
    private double trIn, trLow, trMid, trHigh, trOut, trPost;
    private int trN;

    DeckFx(int rate) {
        this.rate = rate;
        this.reverb = new SchroederReverb(rate);
    }

    // ------------------------------------------------------------- parametros

    /** Ganancia de una banda en dB (-18..+18). A 0 la banda no colorea nada. */
    void setBand(int band, int db) {
        int v = Math.max((int) -MAX_DB, Math.min((int) MAX_DB, db));
        if (band == LOW) {
            if (lowDb == v) return;
            lowDb = v;
        } else if (band == MID) {
            if (midDb == v) return;
            midDb = v;
        } else if (band == HIGH) {
            if (highDb == v) return;
            highDb = v;
        } else {
            return;
        }
        generation++;
    }

    /** Boton BASS. */
    void setBass(boolean on) {
        if (bassOn == on) return;
        bassOn = on;
        generation++;
    }

    /** Boton EQ: curva fija encima de las bandas. */
    void setEqPreset(boolean on) {
        if (eqPresetOn == on) return;
        eqPresetOn = on;
        generation++;
    }

    /** 0 = clasico, 1 = isolator (curva mas marcada). */
    void setEqType(int index) {
        boolean isolator = index == 1;
        if (presetIsolator == isolator) return;
        presetIsolator = isolator;
        generation++;
    }

    /**
     * Filtro paso bajo con barrido: strength 0 = abierto, 1000 = 180 Hz.
     * qIndex es la resonancia de Ajustes: 0 baja, 1 media, 2 alta.
     */
    void setFilter(boolean on, int strength, int qIndex) {
        int s = Math.max(0, Math.min(1000, strength));
        int q = Math.max(0, Math.min(2, qIndex));
        if (filterOn == on && filterStrength == s && filterQ == q) return;
        filterOn = on;
        filterStrength = s;
        filterQ = q;
        generation++;
    }

    void setReverb(boolean on) {
        if (reverbOn == on) return;
        reverbOn = on;
        generation++;
    }

    /** Limpia estados: la pista salto y no debe arrastrar la cola anterior. */
    void reset() {
        low.reset();
        mid.reset();
        high.reset();
        bassPeak.reset();
        bassSub.reset();
        filter.reset();
        reverb.reset();
        appliedReverb = false;
    }

    // -------------------------------------------------------------- proceso

    /** Aplica la cadena a un bloque estereo intercalado, en el sitio. */
    void process(float[] buf, int frames) {
        update();
        for (int i = 0; i < frames; i++) {
            int k = i * 2;
            float inL = buf[k];
            float inR = buf[k + 1];
            float l = low.left(inL);
            float lLow = l;
            l = mid.left(l);
            float lMid = l;
            l = high.left(l);
            float lHigh = l;
            l = bassPeak.left(l);
            l = bassSub.left(l);
            l = filter.left(l);
            float r = low.right(inR);
            float rLow = r;
            r = mid.right(r);
            float rMid = r;
            r = high.right(r);
            float rHigh = r;
            r = bassPeak.right(r);
            r = bassSub.right(r);
            r = filter.right(r);
            buf[k] = l;
            buf[k + 1] = r;
            if (TRACE) {
                trIn += (double) inL * inL + (double) inR * inR;
                trLow += (double) lLow * lLow + (double) rLow * rLow;
                trMid += (double) lMid * lMid + (double) rMid * rMid;
                trHigh += (double) lHigh * lHigh + (double) rHigh * rHigh;
                trOut += (double) l * l + (double) r * r;
            }
        }
        reverb.process(buf, frames);
        if (TRACE) {
            for (int i = 0; i < frames * 2; i++) {
                trPost += (double) buf[i] * buf[i];
            }
            trN += frames;
            if (trN >= rate) {
                double in = Math.sqrt(trIn / (trN * 2)) + 1e-12;
                double out = Math.sqrt(trOut / (trN * 2)) + 1e-12;
                double post = Math.sqrt(trPost / (trN * 2)) + 1e-12;
                android.util.Log.d("NeuroMixFx", String.format(java.util.Locale.US,
                        "h=%x in=%.1fdB out=%.1fdB post=%.1fdB low=%.1fdB mid=%.1fdB high=%.1fdB bass=%b eq=%b rv=%b lowDb=%d midDb=%d highDb=%d",
                        System.identityHashCode(this), 20 * Math.log10(in), 20 * Math.log10(out),
                        20 * Math.log10(post),
                        20 * Math.log10(Math.sqrt(trLow / (trN * 2)) + 1e-12),
                        20 * Math.log10(Math.sqrt(trMid / (trN * 2)) + 1e-12),
                        20 * Math.log10(Math.sqrt(trHigh / (trN * 2)) + 1e-12),
                        bassOn, eqPresetOn, reverbOn, lowDb, midDb, highDb));
                trIn = trLow = trMid = trHigh = trOut = trPost = 0;
                trN = 0;
            }
        }
    }

    private void update() {
        int gen = generation;
        if (gen == applied) return;
        applied = gen;

        double l = lowDb;
        double m = midDb;
        double h = highDb;
        if (eqPresetOn) {
            double[] preset = presetIsolator ? PRESET_ISOLATOR : PRESET_CLASSIC;
            l += preset[0];
            m += preset[1];
            h += preset[2];
        }
        if (bassOn) {
            bassPeak.peaking(rate, BASS_HZ, BASS_DB, BASS_Q);
            bassSub.lowShelf(rate, BASS_SUB_HZ, BASS_SUB_DB, 0.7);
        } else {
            bassPeak.identity();
            bassSub.identity();
        }

        low.lowShelf(rate, LOW_HZ, clampDb(l), 0.7);
        mid.peaking(rate, MID_HZ, clampDb(m), 0.9);
        high.highShelf(rate, HIGH_HZ, clampDb(h), 0.7);

        if (filterOn && filterStrength > 0) {
            double amount = filterStrength / 1000.0;
            double cutoff = FILTER_OPEN * Math.pow(FILTER_CLOSED / FILTER_OPEN, amount);
            double q = filterQ == 0 ? 0.6 : (filterQ == 1 ? 0.9 : 1.4);
            filter.lowPass(rate, cutoff, q);
        } else {
            filter.identity();
        }

        if (reverbOn != appliedReverb) {
            reverb.setMix(reverbOn ? REVERB_MIX : 0f);
            appliedReverb = reverbOn;
        }
    }

    private static double clampDb(double db) {
        if (Double.isNaN(db)) return 0;
        return Math.max(-MAX_DB, Math.min(MAX_DB, db));
    }
}
