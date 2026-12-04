package com.neuromix.ai;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/**
 * Onda propia con lectura por energía: los picos se colorean con el acento
 * cálido y los transitorios con el acento del deck. Rejilla de compases y
 * marcadores del Automix. Sin tocar el analizador.
 */
final class WaveformView extends View {

    private final Paint dimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint accentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint highlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint headPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint markPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rangePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strongGridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barLabelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sectionPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint loopPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF barRect = new RectF();

    private float[] data = new float[0];
    private float progress;
    private int accent = Color.CYAN;
    private int highlight = Color.YELLOW;
    private int backgroundColor = Color.argb(40, 255, 255, 255);
    private float startMark = -1f;
    private float endMark = -1f;
    private float transitionMark = -1f;
    private float dropMark = -1f;
    private double bpmGrid;
    private double durationGrid;
    private double phase;
    private Sections.Section[] sections;
    private int sectionBars;
    /** Posiciones 0..1 de los hot cues fijados. */
    private float[] cueMarks = new float[0];
    /** Region de loop en 0..1; loopOut <= loopIn = sin loop. */
    private float loopIn = -1f;
    private float loopOut = -1f;

    WaveformView(Context ctx) {
        super(ctx);
        dimPaint.setColor(Color.argb(120, 255, 255, 255));
        headPaint.setColor(Color.WHITE);
        headPaint.setStrokeWidth(3f);
        markPaint.setColor(Color.argb(210, 255, 255, 255));
        markPaint.setStrokeWidth(2f);
        rangePaint.setColor(Color.argb(45, 255, 255, 255));
        rangePaint.setStyle(Paint.Style.FILL);
        gridPaint.setColor(Color.argb(26, 255, 255, 255));
        gridPaint.setStrokeWidth(1f);
        strongGridPaint.setColor(Color.argb(55, 255, 255, 255));
        strongGridPaint.setStrokeWidth(1.5f);
        barLabelPaint.setColor(Color.argb(170, 255, 255, 255));
        barLabelPaint.setTextSize(11f * ctx.getResources().getDisplayMetrics().density);
        accentPaint.setColor(accent);
        highlightPaint.setColor(highlight);
        hotPaint.setColor(Color.WHITE);
        loopPaint.setColor(Color.argb(48, 120, 220, 255));
        loopPaint.setStyle(Paint.Style.FILL);
        cuePaint.setColor(Color.argb(215, 255, 255, 255));
        cuePaint.setStrokeWidth(2f);
    }

    void setAccent(int color) {
        accent = color;
        accentPaint.setColor(color);
        invalidate();
    }

    /** Compatibilidad con el constructor anterior. */
    void setColors(int accentColor, int dimColor, int headColor, int background) {
        setColors(accentColor, dimColor, headColor, accentColor, background);
    }

    /** Colores del tema: acento del deck, apagado, head, pico y fondo. */
    void setColors(int accentColor, int dimColor, int headColor,
                   int highlightColor, int background) {
        accent = accentColor;
        highlight = highlightColor;
        accentPaint.setColor(accentColor);
        highlightPaint.setColor(highlightColor);
        dimPaint.setColor(dimColor);
        headPaint.setColor(headColor);
        hotPaint.setColor(hotColor(highlightColor));
        backgroundColor = background;
        loopPaint.setColor(Color.argb(48,
                Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)));
        cuePaint.setColor(hotColor(accentColor));
        invalidate();
    }

    private static int hotColor(int color) {
        return Color.rgb(
                Math.min(255, Color.red(color) + 40),
                Math.min(255, Color.green(color) + 40),
                Math.min(255, Color.blue(color) + 40));
    }

    void setData(float[] values) {
        data = values == null ? new float[0] : values;
        invalidate();
    }

    int getDataLength() {
        return data.length;
    }

    void setProgress(float value) {
        progress = Math.max(0f, Math.min(1f, value));
        invalidate();
    }

    /** Rejilla de barras (4 beats) y acento cada 4 barras. */
    void setBeatGrid(double trackBpm, double durationSec) {
        setBeatGrid(trackBpm, durationSec, 0);
    }

    /** Rejilla con fase: el primer beat cae en {@code phaseSec}. */
    void setBeatGrid(double trackBpm, double durationSec, double phaseSec) {
        bpmGrid = trackBpm > 0 ? trackBpm : 0;
        durationGrid = durationSec > 0 ? durationSec : 0;
        phase = phaseSec > 0 ? phaseSec : 0;
        invalidate();
    }

    /** Marca del drop detectado, en segundos. */
    void setDropMark(float seconds) {
        dropMark = seconds;
        invalidate();
    }

    /**
     * Mapa de secciones: banda de color en la parte alta de la onda. Se pasa
     * null cuando la pista no tiene analisis profundo.
     */
    void setSections(Sections.Section[] value, int bars) {
        sections = value;
        sectionBars = value == null ? 0 : Math.max(1, bars);
        invalidate();
    }

    /** Rangos del Automix: inicio, fin y zona de transición (0..1). */
    void setMarkers(float start, float end, float transition) {
        startMark = start;
        endMark = end;
        transitionMark = transition;
        invalidate();
    }

    /** Hot cues fijados, en fracciones 0..1 de la duración. */
    void setHotCues(float[] fractions) {
        cueMarks = fractions == null ? new float[0] : fractions;
        invalidate();
    }

    /** Zona de loop en fracciones 0..1; fuera de rango la apaga. */
    void setLoopRange(float in, float out) {
        boolean valid = in >= 0f && out > in;
        loopIn = valid ? Math.min(1f, in) : -1f;
        loopOut = valid ? Math.min(1f, out) : -1f;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        canvas.drawColor(backgroundColor);
        int bars = Math.max(24, w / 4);
        float barW = (float) w / bars;
        float mid = h / 2f;
        float peak = 0.0001f;
        float floor = Float.MAX_VALUE;
        if (data.length > 0) {
            for (float v : data) {
                peak = Math.max(peak, v);
                floor = Math.min(floor, v);
            }
        }
        boolean usable = data.length > 8 && peak > 0.005f;
        float span = Math.max(0.0008f, peak - floor);

        for (int i = 0; i < bars; i++) {
            float amp;
            float onset = 0f;
            if (!usable) {
                amp = (float) (0.18 + 0.16 * Math.sin(i * 0.7) + 0.09 * Math.sin(i * 0.23)
                        + 0.05 * Math.sin(i * 1.9));
            } else {
                int index = (int) ((long) i * data.length / bars);
                index = Math.min(data.length - 1, index);
                amp = (data[index] - floor) / span;
                int prev = Math.max(0, index - 1);
                onset = Math.abs(data[index] - data[prev]) / span;
            }
            amp = Math.max(0.08f, Math.min(1f, amp));
            float half = amp * mid * 0.88f;
            float x = i * barW;
            boolean played = (float) i / bars <= progress;
            float energy = Math.max(0f, Math.min(1f, amp * 0.72f + onset * 1.4f));
            Paint paint;
            if (!played) paint = dimPaint;
            else if (energy > 0.78f) paint = hotPaint;
            else if (energy > 0.42f) paint = highlightPaint;
            else paint = accentPaint;
            barRect.set(x + 0.5f, mid - half, x + barW - 1.2f, mid + half);
            canvas.drawRoundRect(barRect, Math.min(barW / 2f, 2f),
                    Math.min(barW / 2f, 2f), paint);
        }

        drawBeatGrid(canvas, w, h);

        if (sections != null && sectionBars > 0) {
            // Banda de secciones arriba: se lee de un vistazo sin tapar la onda.
            float strip = Math.max(4f * getResources().getDisplayMetrics().density,
                    h * 0.12f);
            strip = Math.min(strip, h * 0.22f);
            for (Sections.Section s : sections) {
                float x0 = (float) s.startBar / sectionBars * w;
                float x1 = (float) (s.endBar + 1) / sectionBars * w;
                sectionPaint.setColor(sectionColor(s.type));
                canvas.drawRect(x0, 0, Math.max(x0 + 1f, x1), strip, sectionPaint);
            }
        }

        if (loopOut > loopIn) {
            // Zona del loop: tinte suave y dos lineas en los bordes.
            float x0 = loopIn * w;
            float x1 = loopOut * w;
            canvas.drawRect(x0, 0, x1, h, loopPaint);
            canvas.drawLine(x0, 0, x0, h, cuePaint);
            canvas.drawLine(x1, 0, x1, h, cuePaint);
        }
        for (float cue : cueMarks) {
            if (cue < 0f || cue > 1f) continue;
            float x = cue * w;
            canvas.drawLine(x, 0, x, Math.max(3f, h * 0.32f), cuePaint);
        }

        if (endMark >= 0f && transitionMark > 0f) {
            float x0 = Math.max(0f, Math.min(1f, endMark - transitionMark)) * w;
            float x1 = Math.max(0f, Math.min(1f, endMark)) * w;
            canvas.drawRect(x0, 0, x1, h, rangePaint);
        }
        if (startMark >= 0f) {
            float x = Math.max(0f, Math.min(1f, startMark)) * w;
            canvas.drawLine(x, 0, x, h, markPaint);
        }
        if (endMark >= 0f) {
            float x = Math.max(0f, Math.min(1f, endMark)) * w;
            canvas.drawLine(x, 0, x, h, markPaint);
        }
        if (dropMark > 0f && durationGrid > 0f) {
            float x = Math.max(0f, Math.min(1f, (float) (dropMark / durationGrid))) * w;
            int prior = markPaint.getColor();
            float priorWidth = markPaint.getStrokeWidth();
            markPaint.setColor(highlight);
            markPaint.setStrokeWidth(3f);
            canvas.drawLine(x, 0, x, h, markPaint);
            markPaint.setColor(prior);
            markPaint.setStrokeWidth(priorWidth);
        }

        float hx = progress * w;
        canvas.drawLine(hx, 0, hx, h, headPaint);
    }

    /** Colores fijos por tipo de seccion (no dependen del acento del deck). */
    static int sectionColor(int type) {
        switch (type) {
            case Sections.INTRO: return Color.argb(205, 120, 138, 156);
            case Sections.BUILD: return Color.argb(215, 232, 184, 75);
            case Sections.DROP: return Color.argb(225, 226, 87, 76);
            case Sections.BREAK: return Color.argb(215, 74, 143, 224);
            case Sections.OUTRO: return Color.argb(205, 107, 114, 128);
            default: return Color.argb(205, 63, 182, 139);
        }
    }

    private void drawBeatGrid(Canvas canvas, int w, int h) {
        if (bpmGrid <= 0 || durationGrid <= 0) return;
        double barSec = 4.0 * 60.0 / bpmGrid;
        int count = 0;
        for (int bar = 0; bar < 400; bar++) {
            double t = phase + bar * barSec;
            if (t >= durationGrid) break;
            if (t < 0) continue;
            float x = (float) (t / durationGrid) * w;
            boolean strong = bar % 4 == 0;
            canvas.drawLine(x, 0, x, h, strong ? strongGridPaint : gridPaint);
            // Número de compás sobre la línea fuerte (4 barras), estilo consola.
            if (strong && x + 22f < w && h >= 40) {
                canvas.drawText(String.valueOf(bar / 4 + 1), x + 2f, h - 4f, barLabelPaint);
            }
            count++;
            if (count > 120) break;
        }
    }
}
