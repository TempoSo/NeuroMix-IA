package com.neuromix.ai;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.View;

/**
 * Plato propio: vinilo con surcos, arco de progreso y una carátula generada
 * en el dispositivo a partir del nombre de la pista. No se copian portadas.
 */
final class PlatterView extends View {

    private final Paint disc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint groove = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Palette palette;

    private int accent = Color.CYAN;
    private float rotation;
    private String letter = "A";
    private String coverText = "A";

    PlatterView(Context ctx, Palette palette) {
        super(ctx);
        this.palette = palette;
        ring.setStyle(Paint.Style.STROKE);
        groove.setStyle(Paint.Style.STROKE);
        groove.setStrokeWidth(1.5f);
        groove.setColor(Color.argb(30, 255, 255, 255));
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setFakeBoldText(true);
    }

    void setAccent(int color) {
        accent = color;
        invalidate();
    }

    void setLetter(String value) {
        letter = value == null || value.isEmpty() ? "?" : value.substring(0, 1).toUpperCase();
        // Se llama una sola vez al construir el deck; sin pista, el plato debe
        // mostrar la letra de SU deck (antes el B heredaba la A del campo inicial).
        coverText = letter;
        invalidate();
    }

    /** Iniciales del nombre de la pista, con fallback a la letra del deck. */
    void setCover(String name) {
        if (name == null || name.trim().isEmpty()) {
            coverText = letter;
        } else {
            String clean = name.replaceAll("\\.[^.]+$", "").trim();
            String[] words = clean.split("[\\s_\\-]+");
            StringBuilder sb = new StringBuilder();
            for (String w : words) {
                if (w.isEmpty()) continue;
                sb.append(Character.toUpperCase(w.charAt(0)));
                if (sb.length() == 2) break;
            }
            coverText = sb.length() == 0 ? letter : sb.substring(0, Math.min(2, sb.length()));
        }
        invalidate();
    }

    void setSpin(float degrees) {
        rotation = degrees % 360f;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float cx = w / 2f;
        float cy = h / 2f;
        float radius = Math.min(w, h) / 2f - 2f;
        if (radius <= 4f) return;

        // Base, aro estroboscópico y aro claro: no giran.
        disc.setColor(palette.outline);
        canvas.drawCircle(cx, cy, radius, disc);
        dot.setColor(palette.muted);
        for (int i = 0; i < 90; i++) {
            double a = Math.toRadians(i * 4 + rotation);
            canvas.drawCircle(cx + (float) Math.cos(a) * radius * 0.935f,
                    cy + (float) Math.sin(a) * radius * 0.935f,
                    Math.max(1f, radius * 0.012f), dot);
        }
        ring.setColor(palette.text);
        ring.setStrokeWidth(Math.max(2f, radius * 0.022f));
        canvas.drawCircle(cx, cy, radius * 0.87f, ring);

        // Vinilo con surcos.
        disc.setColor(palette.header);
        canvas.drawCircle(cx, cy, radius * 0.85f, disc);
        for (float g = 0.50f; g < 0.83f; g += 0.055f) {
            canvas.drawCircle(cx, cy, radius * g, groove);
        }

        // Etiqueta central (gira con la pista).
        canvas.save();
        canvas.rotate(rotation, cx, cy);
        float labelR = radius * 0.42f;
        label.setShader(new LinearGradient(cx - labelR, cy - labelR, cx + labelR, cy + labelR,
                accent, darken(accent, 0.40f), Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, labelR, label);
        label.setShader(null);
        textPaint.setColor(palette.text);
        textPaint.setTextSize(labelR * 0.55f);
        canvas.drawText(coverText, cx, cy - labelR * 0.30f, textPaint);
        dot.setColor(palette.text);
        canvas.drawCircle(cx, cy + labelR * 0.68f, Math.max(2f, radius * 0.025f), dot);
        canvas.restore();

        // Eje.
        dot.setColor(palette.text);
        canvas.drawCircle(cx, cy, Math.max(3f, radius * 0.055f), dot);
    }

    private static int darken(int color, float factor) {
        return Color.rgb(
                (int) (Color.red(color) * factor),
                (int) (Color.green(color) * factor),
                (int) (Color.blue(color) * factor));
    }
}
